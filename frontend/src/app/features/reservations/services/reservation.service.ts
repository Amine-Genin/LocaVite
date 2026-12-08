import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Observable, catchError, from, of, switchMap, tap, throwError } from 'rxjs';

import {
  PriceQuote,
  Reservation,
  ReservationFilterParams,
  ReservationPageResponse,
  ReservationRequest,
  QuoteRequest,
} from '../models/reservation.model';
import { AvailabilityResponse } from '../../vehicles/models/vehicle.model';
import { NetworkService } from '../../../core/services/network.service';
import { OfflineStorageService } from '../../../core/services/offline-storage.service';
import { OfflineSyncService } from '../../../core/services/offline-sync.service';

export const OFFLINE_RESERVATIONS_LIST_KEY = 'reservations:me';
export const OFFLINE_RESERVATION_DETAIL_PREFIX = 'reservation:';

@Injectable({ providedIn: 'root' })
export class ReservationService {
  private readonly http = inject(HttpClient);
  private readonly networkService = inject(NetworkService);
  private readonly offlineStorage = inject(OfflineStorageService);
  private readonly offlineSync = inject(OfflineSyncService);
  private readonly apiUrl = '/api/reservations';

  getQuote(request: QuoteRequest): Observable<PriceQuote> {
    return this.http.post<PriceQuote>(`${this.apiUrl}/quote`, request);
  }

  checkAvailability(
    vehicleId: number,
    from: string,
    to: string,
  ): Observable<AvailabilityResponse> {
    return this.http.get<AvailabilityResponse>(`/api/vehicles/${vehicleId}/availability`, {
      params: { from, to },
    });
  }

  create(request: ReservationRequest): Observable<Reservation> {
    return this.http.post<Reservation>(this.apiUrl, request);
  }

  getMyReservations(page = 0, size = 20): Observable<ReservationPageResponse> {
    const cacheKey = `${OFFLINE_RESERVATIONS_LIST_KEY}:${page}:${size}`;

    if (!this.networkService.isOnline()) {
      return from(this.loadCachedReservationPage(cacheKey)).pipe(
        switchMap((cached) =>
          cached
            ? of(cached)
            : throwError(() => new HttpErrorResponse({ status: 0, statusText: 'Offline' }))
        )
      );
    }

    const params = new HttpParams()
      .set('page', page.toString())
      .set('size', size.toString())
      .set('sort', 'createdAt,desc');
    return this.http.get<ReservationPageResponse>(`${this.apiUrl}/me`, { params }).pipe(
      tap((res) => {
        void this.offlineStorage.setCache(cacheKey, res);
        void this.offlineStorage.setCache(OFFLINE_RESERVATIONS_LIST_KEY, res);
        for (const item of res?.content ?? []) {
          if (item?.id != null) {
            void this.offlineStorage.setCache(`${OFFLINE_RESERVATION_DETAIL_PREFIX}${item.id}`, item);
          }
        }
      }),
      catchError((err: HttpErrorResponse) => {
        if (err?.status === 0) {
          return from(this.loadCachedReservationPage(cacheKey)).pipe(
            switchMap((cached) => (cached ? of(cached) : throwError(() => err)))
          );
        }
        return throwError(() => err);
      })
    );
  }

  getAll(filterParams: ReservationFilterParams = {}): Observable<ReservationPageResponse> {
    let params = new HttpParams();
    if (filterParams.page !== undefined) params = params.set('page', filterParams.page.toString());
    if (filterParams.size !== undefined) params = params.set('size', filterParams.size.toString());
    if (filterParams.sort) params = params.set('sort', filterParams.sort);
    if (filterParams.statut) params = params.set('statut', filterParams.statut);
    if (filterParams.code) params = params.set('code', filterParams.code);
    if (filterParams.userId) params = params.set('userId', filterParams.userId.toString());
    if (filterParams.vehicleId) params = params.set('vehicleId', filterParams.vehicleId.toString());
    if (filterParams.dateDebut) params = params.set('dateDebut', filterParams.dateDebut);
    if (filterParams.dateFin) params = params.set('dateFin', filterParams.dateFin);

    return this.http.get<ReservationPageResponse>(this.apiUrl, { params });
  }

  getById(id: number): Observable<Reservation> {
    const cacheKey = `${OFFLINE_RESERVATION_DETAIL_PREFIX}${id}`;

    if (!this.networkService.isOnline()) {
      return from(this.offlineStorage.getCache<Reservation>(cacheKey)).pipe(
        switchMap((entry) =>
          entry?.data
            ? of(entry.data)
            : throwError(() => new HttpErrorResponse({ status: 0, statusText: 'Offline' }))
        )
      );
    }

    return this.http.get<Reservation>(`${this.apiUrl}/${id}`).pipe(
      tap((res) => {
        if (res?.id != null) {
          void this.offlineStorage.setCache(cacheKey, res);
        }
      }),
      catchError((err: HttpErrorResponse) => {
        if (err?.status === 0) {
          return from(this.offlineStorage.getCache<Reservation>(cacheKey)).pipe(
            switchMap((entry) => (entry?.data ? of(entry.data) : throwError(() => err)))
          );
        }
        return throwError(() => err);
      })
    );
  }

  confirm(id: number): Observable<Reservation> {
    return this.http.patch<Reservation>(`${this.apiUrl}/${id}/confirm`, {});
  }

  complete(id: number): Observable<Reservation> {
    return this.http.patch<Reservation>(`${this.apiUrl}/${id}/complete`, {});
  }

  cancel(id: number): Observable<void> {
    if (!this.networkService.isOnline()) {
      return from(
        this.offlineSync.enqueueAction({
          type: 'CANCEL_RESERVATION',
          method: 'DELETE',
          url: `${this.apiUrl}/${id}`,
          label: `Annulation réservation #${id}`,
          resourceId: id,
        })
      ).pipe(switchMap(() => of(undefined)));
    }
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }

  cancelWithRefund(id: number): Observable<unknown> {
    if (!this.networkService.isOnline()) {
      return from(
        this.offlineSync.enqueueAction({
          type: 'CANCEL_RESERVATION_REFUND',
          method: 'POST',
          url: `${this.apiUrl}/${id}/cancel`,
          body: {},
          label: `Annulation réservation #${id}`,
          resourceId: id,
        })
      ).pipe(switchMap(() => of({ queued: true, reservationId: id })));
    }
    return this.http.post<unknown>(`${this.apiUrl}/${id}/cancel`, {});
  }

  private async loadCachedReservationPage(key: string): Promise<ReservationPageResponse | null> {
    const exact = await this.offlineStorage.getCache<ReservationPageResponse>(key);
    if (exact?.data) {
      return exact.data;
    }
    const latest = await this.offlineStorage.getCache<ReservationPageResponse>(
      OFFLINE_RESERVATIONS_LIST_KEY
    );
    return latest?.data ?? null;
  }

  downloadContract(id: number): Observable<Blob> {
    return this.http.get(`${this.apiUrl}/${id}/contract`, {
      responseType: 'blob',
    });
  }

  extendReservation(id: number, nouvelleDateFin: string): Observable<unknown> {
    return this.http.post<unknown>(`${this.apiUrl}/${id}/extend`, { nouvelleDateFin });
  }
}
