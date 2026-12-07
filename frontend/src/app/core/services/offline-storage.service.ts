import { Injectable } from '@angular/core';

export interface CachedEntry<T = unknown> {
  key: string;
  data: T;
  updatedAt: string;
}

export type OfflineActionType =
  | 'CANCEL_RESERVATION'
  | 'CANCEL_RESERVATION_REFUND'
  | 'UPDATE_PROFILE'
  | 'TOGGLE_FAVORITE';

export interface PendingOfflineAction {
  id: string;
  type: OfflineActionType;
  method: 'DELETE' | 'POST' | 'PUT';
  url: string;
  body?: unknown;
  label: string;
  createdAt: string;
  resourceId?: number;
}

const DB_NAME = 'locavite_offline_db';
const DB_VERSION = 1;
const CACHE_STORE = 'cache';
const QUEUE_STORE = 'pending_actions';

@Injectable({
  providedIn: 'root',
})
export class OfflineStorageService {
  private dbPromise: Promise<IDBDatabase | null> | null = null;
  private readonly memoryCache = new Map<string, CachedEntry>();
  private readonly memoryQueue = new Map<string, PendingOfflineAction>();

  async setCache<T>(key: string, data: T): Promise<void> {
    const entry: CachedEntry<T> = {
      key,
      data,
      updatedAt: new Date().toISOString(),
    };
    this.memoryCache.set(key, entry);

    const db = await this.openDb();
    if (!db) {
      return;
    }
    try {
      await this.runTransaction(db, CACHE_STORE, 'readwrite', (store) => store.put(entry));
    } catch {
      // Fallback to memory cache if IndexedDB quota/write fails
    }
  }

  async getCache<T>(key: string): Promise<CachedEntry<T> | null> {
    const db = await this.openDb();
    if (db) {
      try {
        const result = await this.runTransaction<CachedEntry<T> | undefined>(
          db,
          CACHE_STORE,
          'readonly',
          (store) => store.get(key)
        );
        if (result) {
          this.memoryCache.set(key, result);
          return result;
        }
      } catch {
        // Fallback to memory cache
      }
    }
    return (this.memoryCache.get(key) as CachedEntry<T> | undefined) ?? null;
  }

  async removeCache(key: string): Promise<void> {
    this.memoryCache.delete(key);
    const db = await this.openDb();
    if (!db) {
      return;
    }
    try {
      await this.runTransaction(db, CACHE_STORE, 'readwrite', (store) => store.delete(key));
    } catch {
      // Ignore
    }
  }

  async addPendingAction(action: PendingOfflineAction): Promise<void> {
    this.memoryQueue.set(action.id, action);
    const db = await this.openDb();
    if (!db) {
      return;
    }
    try {
      await this.runTransaction(db, QUEUE_STORE, 'readwrite', (store) => store.put(action));
    } catch {
      // Fallback to memory queue
    }
  }

  async getPendingActions(): Promise<PendingOfflineAction[]> {
    const db = await this.openDb();
    if (db) {
      try {
        const results = await this.runTransaction<PendingOfflineAction[]>(
          db,
          QUEUE_STORE,
          'readonly',
          (store) => store.getAll()
        );
        if (Array.isArray(results)) {
          this.memoryQueue.clear();
          for (const item of results) {
            this.memoryQueue.set(item.id, item);
          }
          return results.sort((a, b) => a.createdAt.localeCompare(b.createdAt));
        }
      } catch {
        // Fallback to memory queue
      }
    }
    return [...this.memoryQueue.values()].sort((a, b) => a.createdAt.localeCompare(b.createdAt));
  }

  async removePendingAction(id: string): Promise<void> {
    this.memoryQueue.delete(id);
    const db = await this.openDb();
    if (!db) {
      return;
    }
    try {
      await this.runTransaction(db, QUEUE_STORE, 'readwrite', (store) => store.delete(id));
    } catch {
      // Ignore
    }
  }

  async clearAll(): Promise<void> {
    this.memoryCache.clear();
    this.memoryQueue.clear();
    const db = await this.openDb();
    if (!db) {
      return;
    }
    try {
      await this.runTransaction(db, CACHE_STORE, 'readwrite', (store) => store.clear());
      await this.runTransaction(db, QUEUE_STORE, 'readwrite', (store) => store.clear());
    } catch {
      // Ignore
    }
  }

  private openDb(): Promise<IDBDatabase | null> {
    if (typeof indexedDB === 'undefined') {
      return Promise.resolve(null);
    }
    if (this.dbPromise) {
      return this.dbPromise;
    }

    this.dbPromise = new Promise<IDBDatabase | null>((resolve) => {
      try {
        const request = indexedDB.open(DB_NAME, DB_VERSION);
        request.onupgradeneeded = () => {
          const db = request.result;
          if (!db.objectStoreNames.contains(CACHE_STORE)) {
            db.createObjectStore(CACHE_STORE, { keyPath: 'key' });
          }
          if (!db.objectStoreNames.contains(QUEUE_STORE)) {
            db.createObjectStore(QUEUE_STORE, { keyPath: 'id' });
          }
        };
        request.onsuccess = () => resolve(request.result);
        request.onerror = () => resolve(null);
      } catch {
        resolve(null);
      }
    });

    return this.dbPromise;
  }

  private runTransaction<T>(
    db: IDBDatabase,
    storeName: string,
    mode: IDBTransactionMode,
    operation: (store: IDBObjectStore) => IDBRequest<T>
  ): Promise<T> {
    return new Promise<T>((resolve, reject) => {
      const tx = db.transaction(storeName, mode);
      const store = tx.objectStore(storeName);
      const req = operation(store);
      req.onsuccess = () => resolve(req.result);
      req.onerror = () => reject(req.error);
    });
  }
}
