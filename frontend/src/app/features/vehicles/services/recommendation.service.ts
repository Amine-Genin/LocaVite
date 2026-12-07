import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Observable, catchError, from, of, switchMap, tap, throwError } from 'rxjs';

import { Vehicle, VehicleFilter } from '../models/vehicle.model';
import { NetworkService } from '../../../core/services/network.service';
import { OfflineStorageService } from '../../../core/services/offline-storage.service';
import { OfflineSyncService } from '../../../core/services/offline-sync.service';

export const OFFLINE_FAVORITES_KEY = 'favorites:ids';
export const OFFLINE_RECOMMENDED_KEY = 'favorites:recommended';

@Injectable({ providedIn: 'root' })
export class RecommendationService {
  private readonly http = inject(HttpClient);
  private readonly networkService = inject(NetworkService);
  private readonly offlineStorage = inject(OfflineStorageService);
  private readonly offlineSync = inject(OfflineSyncService);
  private readonly apiUrl = '/api/recommendations';

  getRecommendedVehicles(limit = 5): Observable<Vehicle[]> {
    if (!this.networkService.isOnline()) {
      return from(this.offlineStorage.getCache<Vehicle[]>(OFFLINE_RECOMMENDED_KEY)).pipe(
        switchMap((entry) => of(entry?.data ?? []))
      );
    }

    const params = new HttpParams().set('limit', limit);
    return this.http.get<Vehicle[]>(`${this.apiUrl}/vehicles`, { params }).pipe(
      tap((vehicles) => {
        void this.offlineStorage.setCache(OFFLINE_RECOMMENDED_KEY, vehicles);
      }),
      catchError((err: HttpErrorResponse) => {
        if (err?.status === 0) {
          return from(this.offlineStorage.getCache<Vehicle[]>(OFFLINE_RECOMMENDED_KEY)).pipe(
            switchMap((entry) => (entry?.data ? of(entry.data) : throwError(() => err)))
          );
        }
        return throwError(() => err);
      })
    );
  }

  getSimilarVehicles(vehicleId: number, limit = 3): Observable<Vehicle[]> {
    const params = new HttpParams().set('limit', limit);
    return this.http.get<Vehicle[]>(`${this.apiUrl}/similar/${vehicleId}`, { params });
  }

  setFavorite(vehicleId: number, favorite: boolean): Observable<void> {
    void this.updateCachedFavorites(vehicleId, favorite);

    if (!this.networkService.isOnline()) {
      return from(
        this.offlineSync.enqueueAction({
          type: 'TOGGLE_FAVORITE',
          method: 'PUT',
          url: `${this.apiUrl}/favorites/${vehicleId}?favorite=${favorite}`,
          body: {},
          label: favorite
            ? `Ajout aux favoris (véhicule #${vehicleId})`
            : `Retrait des favoris (véhicule #${vehicleId})`,
          resourceId: vehicleId,
        })
      ).pipe(switchMap(() => of(undefined)));
    }

    const params = new HttpParams().set('favorite', favorite);
    return this.http.put<void>(`${this.apiUrl}/favorites/${vehicleId}`, {}, { params });
  }

  async getCachedFavoriteIds(): Promise<number[]> {
    const entry = await this.offlineStorage.getCache<number[]>(OFFLINE_FAVORITES_KEY);
    return entry?.data ?? [];
  }

  recordSearch(filter: Partial<VehicleFilter>): Observable<void> {
    return this.http.post<void>(`${this.apiUrl}/searches`, {
      categoryId: filter.categoryId,
      brandId: filter.brandId,
      category: filter.categorie,
      brand: filter.marque,
      city: filter.ville,
      priceMin: filter.prixMin,
      priceMax: filter.prixMax,
    });
  }

  private async updateCachedFavorites(vehicleId: number, favorite: boolean): Promise<void> {
    const current = new Set(await this.getCachedFavoriteIds());
    if (favorite) {
      current.add(vehicleId);
    } else {
      current.delete(vehicleId);
    }
    await this.offlineStorage.setCache(OFFLINE_FAVORITES_KEY, [...current]);
  }
}
