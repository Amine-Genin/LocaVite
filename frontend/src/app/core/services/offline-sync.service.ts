import { Injectable, NgZone, computed, effect, inject, signal } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { SwUpdate, VersionReadyEvent } from '@angular/service-worker';
import { filter, firstValueFrom } from 'rxjs';
import { NetworkService } from './network.service';
import {
  OfflineActionType,
  OfflineStorageService,
  PendingOfflineAction,
} from './offline-storage.service';

export interface OfflineSyncConflict {
  action: PendingOfflineAction;
  status: number;
  message: string;
}

export type ConflictResolution = 'keep_server' | 'keep_local';

@Injectable({
  providedIn: 'root',
})
export class OfflineSyncService {
  private readonly http = inject(HttpClient, { optional: true });
  private readonly swUpdate = inject(SwUpdate, { optional: true });
  private readonly networkService = inject(NetworkService);
  private readonly storage = inject(OfflineStorageService);
  private readonly ngZone = inject(NgZone);

  private initialized = false;
  private wasOffline = !this.networkService.isOnline();

  readonly pendingActions = signal<PendingOfflineAction[]>([]);
  readonly pendingCount = computed(() => this.pendingActions().length);
  readonly isSyncing = signal<boolean>(false);
  readonly lastSyncedAt = signal<string | null>(null);
  readonly lastSyncError = signal<string | null>(null);
  readonly activeConflict = signal<OfflineSyncConflict | null>(null);
  readonly updateAvailable = signal<boolean>(false);

  constructor() {
    effect(() => {
      const online = this.networkService.isOnline();
      if (!this.initialized) {
        this.wasOffline = !online;
        return;
      }
      if (!online) {
        this.wasOffline = true;
      } else if (this.wasOffline) {
        this.wasOffline = false;
        void this.syncPendingActions();
      }
    });
  }

  init(): void {
    if (this.initialized) {
      return;
    }
    this.initialized = true;
    void this.refreshPendingActions().then(() => {
      if (this.networkService.isOnline() && this.pendingActions().length > 0) {
        void this.syncPendingActions();
      }
    });
    this.listenToSwUpdates();
  }

  async refreshPendingActions(): Promise<PendingOfflineAction[]> {
    const actions = await this.storage.getPendingActions();
    this.pendingActions.set(actions);
    return actions;
  }

  async enqueueAction(params: {
    type: OfflineActionType;
    method: 'DELETE' | 'POST' | 'PUT';
    url: string;
    body?: unknown;
    label: string;
    resourceId?: number;
  }): Promise<PendingOfflineAction> {
    const action: PendingOfflineAction = {
      id: `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
      type: params.type,
      method: params.method,
      url: params.url,
      body: params.body,
      label: params.label,
      createdAt: new Date().toISOString(),
      resourceId: params.resourceId,
    };

    await this.storage.addPendingAction(action);
    await this.refreshPendingActions();
    return action;
  }

  async syncPendingActions(): Promise<{ synced: number; conflicts: number; remaining: number }> {
    if (this.isSyncing() || !this.networkService.isOnline() || !this.http) {
      return { synced: 0, conflicts: 0, remaining: this.pendingActions().length };
    }

    const queue = await this.refreshPendingActions();
    if (queue.length === 0) {
      return { synced: 0, conflicts: 0, remaining: 0 };
    }

    this.isSyncing.set(true);
    this.lastSyncError.set(null);

    let synced = 0;
    let conflicts = 0;

    try {
      for (const action of queue) {
        if (!this.networkService.isOnline()) {
          break;
        }
        try {
          await this.executeAction(action, false);
          await this.storage.removePendingAction(action.id);
          synced++;
        } catch (err) {
          const httpErr = err as HttpErrorResponse;
          const status = httpErr?.status ?? 0;

          if (status === 0) {
            // Network dropped again mid-sync; keep remaining actions in queue
            this.lastSyncError.set('Connexion interrompue pendant la synchronisation.');
            break;
          }

          if (status === 409 || status === 412 || status === 400) {
            conflicts++;
            const message =
              (typeof httpErr?.error?.message === 'string' && httpErr.error.message) ||
              'Cette ressource a été modifiée sur le serveur pendant que vous étiez hors-ligne.';
            this.activeConflict.set({ action, status, message });
            // Pause queue so user can resolve the conflict
            break;
          }

          // Permanent client/auth error (e.g. 404/403): remove stale action and surface message
          await this.storage.removePendingAction(action.id);
          this.lastSyncError.set(
            (typeof httpErr?.error?.message === 'string' && httpErr.error.message) ||
              `Action ignorée (HTTP ${status}).`
          );
        }
      }

      if (synced > 0) {
        this.lastSyncedAt.set(new Date().toISOString());
      }
    } finally {
      await this.refreshPendingActions();
      this.isSyncing.set(false);
    }

    return { synced, conflicts, remaining: this.pendingActions().length };
  }

  async resolveConflict(resolution: ConflictResolution): Promise<void> {
    const conflict = this.activeConflict();
    if (!conflict) {
      return;
    }

    this.activeConflict.set(null);

    if (resolution === 'keep_server') {
      await this.storage.removePendingAction(conflict.action.id);
      await this.refreshPendingActions();
      if (this.pendingActions().length > 0 && this.networkService.isOnline()) {
        await this.syncPendingActions();
      }
      return;
    }

    // resolution === 'keep_local': force-retry with force header
    if (this.http && this.networkService.isOnline()) {
      try {
        await this.executeAction(conflict.action, true);
        await this.storage.removePendingAction(conflict.action.id);
        this.lastSyncedAt.set(new Date().toISOString());
      } catch (err) {
        const httpErr = err as HttpErrorResponse;
        this.lastSyncError.set(
          (typeof httpErr?.error?.message === 'string' && httpErr.error.message) ||
            'Impossible de forcer la synchronisation locale.'
        );
        await this.storage.removePendingAction(conflict.action.id);
      }
      await this.refreshPendingActions();
      if (this.pendingActions().length > 0) {
        await this.syncPendingActions();
      }
    }
  }

  async applyAppUpdate(): Promise<void> {
    if (!this.swUpdate?.isEnabled) {
      return;
    }
    try {
      await this.swUpdate.activateUpdate();
      this.updateAvailable.set(false);
      if (typeof window !== 'undefined') {
        window.location.reload();
      }
    } catch {
      // Ignore update errors
    }
  }

  private async executeAction(action: PendingOfflineAction, force: boolean): Promise<unknown> {
    if (!this.http) {
      return null;
    }
    const headers: Record<string, string> = force ? { 'X-Offline-Force': 'true' } : {};

    switch (action.method) {
      case 'DELETE':
        return firstValueFrom(this.http.delete(action.url, { headers }));
      case 'PUT':
        return firstValueFrom(this.http.put(action.url, action.body ?? {}, { headers }));
      case 'POST':
      default:
        return firstValueFrom(this.http.post(action.url, action.body ?? {}, { headers }));
    }
  }

  private listenToSwUpdates(): void {
    if (!this.swUpdate?.isEnabled || !this.swUpdate.versionUpdates) {
      return;
    }
    this.swUpdate.versionUpdates
      .pipe(filter((evt): evt is VersionReadyEvent => evt.type === 'VERSION_READY'))
      .subscribe(() => {
        this.ngZone.run(() => {
          this.updateAvailable.set(true);
        });
      });
  }
}
