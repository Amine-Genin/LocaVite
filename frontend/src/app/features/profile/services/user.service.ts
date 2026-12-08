import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, catchError, forkJoin, from, map, of, switchMap, tap, throwError } from 'rxjs';

import {
  DocumentStatus,
  DocumentType,
  UpdateProfileRequest,
  User,
  UserDocument,
  NotificationPreference,
  PreferredLanguage,
} from '../models/user.model';
import { NetworkService } from '../../../core/services/network.service';
import { OfflineStorageService } from '../../../core/services/offline-storage.service';
import { OfflineSyncService } from '../../../core/services/offline-sync.service';

export const OFFLINE_PROFILE_KEY = 'profile:me';

const API_URL = '/api/users/me';

/** Contrat du backend (UserResponse). */
interface UserApi {
  id: number;
  nom: string;
  prenom: string;
  email: string;
  telephone: string;
  roles: string[];
  createdAt: string;
  preferenceNotification?: NotificationPreference;
  notificationOptIn?: boolean;
  preferredLanguage?: PreferredLanguage;
}

/** Contrat du backend (DocumentResponse). */
interface DocumentApi {
  id: number;
  type: string;
  status: string;
  url: string;
  uploadedAt: string;
}

const toDocument = (d: DocumentApi): UserDocument => ({
  id: d.id,
  type: (d.type || '').toLowerCase() as DocumentType,
  status: (d.status || '').toLowerCase() as DocumentStatus,
  url: d.url,
  uploadedAt: d.uploadedAt,
});

const toUser = (u: UserApi, docs: DocumentApi[]): User => {
  // Le backend renvoie les documents du plus récent au plus ancien :
  // on conserve le premier rencontré pour chaque type.
  const latest = new Map<DocumentType, UserDocument>();
  for (const d of (docs || []).map(toDocument)) {
    if (!latest.has(d.type)) latest.set(d.type, d);
  }
  return {
    id: u.id,
    firstName: u.prenom || '',
    lastName: u.nom || '',
    email: u.email || '',
    phone: u.telephone || '',
    role: Array.isArray(u.roles) ? u.roles.join(', ') : (u.roles || ''),
    createdAt: u.createdAt,
    documents: [...latest.values()],
    preferenceNotification: u.preferenceNotification || 'SMS',
    notificationOptIn: u.notificationOptIn ?? true,
    preferredLanguage: u.preferredLanguage || 'FR',
  };
};

@Injectable({ providedIn: 'root' })
export class UserService {
  private http = inject(HttpClient);
  private networkService = inject(NetworkService);
  private offlineStorage = inject(OfflineStorageService);
  private offlineSync = inject(OfflineSyncService);

  getProfile(): Observable<User> {
    if (!this.networkService.isOnline()) {
      return from(this.offlineStorage.getCache<User>(OFFLINE_PROFILE_KEY)).pipe(
        switchMap((entry) =>
          entry?.data
            ? of(entry.data)
            : throwError(() => new HttpErrorResponse({ status: 0, statusText: 'Offline' }))
        )
      );
    }

    return forkJoin({
      user: this.http.get<UserApi>(API_URL),
      docs: this.http.get<DocumentApi[]>(`${API_URL}/documents`).pipe(
        catchError(() => of([] as DocumentApi[]))
      ),
    }).pipe(
      map(({ user, docs }) => toUser(user, docs)),
      tap((profile) => {
        void this.offlineStorage.setCache(OFFLINE_PROFILE_KEY, profile);
      }),
      catchError((err: HttpErrorResponse) => {
        if (err?.status === 0) {
          return from(this.offlineStorage.getCache<User>(OFFLINE_PROFILE_KEY)).pipe(
            switchMap((entry) => (entry?.data ? of(entry.data) : throwError(() => err)))
          );
        }
        return throwError(() => err);
      })
    );
  }

  updateProfile(data: UpdateProfileRequest): Observable<User> {
    const body = {
      nom: data.lastName,
      prenom: data.firstName,
      telephone: data.phone,
      preferenceNotification: data.preferenceNotification,
      notificationOptIn: data.notificationOptIn,
      preferredLanguage: data.preferredLanguage,
    };

    if (!this.networkService.isOnline()) {
      return from(
        this.offlineSync
          .enqueueAction({
            type: 'UPDATE_PROFILE',
            method: 'PUT',
            url: API_URL,
            body,
            label: 'Mise à jour du profil',
          })
          .then(async () => {
            const existing = await this.offlineStorage.getCache<User>(OFFLINE_PROFILE_KEY);
            const updated: User = {
              ...(existing?.data ?? {
                id: 0,
                email: '',
                role: 'CLIENT',
                createdAt: new Date().toISOString(),
                documents: [],
              }),
              firstName: data.firstName,
              lastName: data.lastName,
              phone: data.phone,
              preferenceNotification: data.preferenceNotification ?? existing?.data?.preferenceNotification ?? 'SMS',
              notificationOptIn: data.notificationOptIn ?? existing?.data?.notificationOptIn ?? true,
              preferredLanguage: data.preferredLanguage ?? existing?.data?.preferredLanguage ?? 'FR',
            };
            await this.offlineStorage.setCache(OFFLINE_PROFILE_KEY, updated);
            return updated;
          })
      );
    }

    return this.http.put<UserApi>(API_URL, body).pipe(switchMap(() => this.getProfile()));
  }

  uploadDocument(type: DocumentType, file: File): Observable<UserDocument> {
    const formData = new FormData();
    formData.append('type', type.toUpperCase());
    formData.append('file', file);
    // Pas de Content-Type manuel : le navigateur ajoute le boundary multipart.
    return this.http.post<DocumentApi>(`${API_URL}/documents`, formData).pipe(map(toDocument));
  }

  deleteDocument(id: number): Observable<void> {
    return this.http.delete<void>(`${API_URL}/documents/${id}`);
  }
}
