import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { SwUpdate, VersionEvent } from '@angular/service-worker';
import { Subject, firstValueFrom } from 'rxjs';
import { NetworkService } from './network.service';
import { OfflineStorageService } from './offline-storage.service';
import { OfflineSyncService } from './offline-sync.service';
import { ReservationService } from '../../features/reservations/services/reservation.service';
import { Reservation, ReservationPageResponse } from '../../features/reservations/models/reservation.model';

describe('OfflineMode & OfflineSyncService', () => {
  let networkService: NetworkService;
  let storageService: OfflineStorageService;
  let syncService: OfflineSyncService;
  let reservationService: ReservationService;
  let httpMock: HttpTestingController;
  let versionUpdates$: Subject<VersionEvent>;

  const sampleReservation: Reservation = {
    id: 101,
    code: 'LV-OFF-101',
    userId: 1,
    vehicleId: 5,
    dateDebut: '2026-12-20',
    dateFin: '2026-12-25',
    lieuPriseEnCharge: 'Casablanca',
    lieuRetour: 'Casablanca',
    prixTotal: 1500,
    caution: 3000,
    cautionStatut: 'PENDING',
    statut: 'CONFIRMED',
    options: [],
    createdAt: '2026-12-01T10:00:00Z',
    updatedAt: '2026-12-01T10:00:00Z',
  };

  const samplePage: ReservationPageResponse = {
    content: [sampleReservation],
    totalElements: 1,
    totalPages: 1,
    size: 20,
    number: 0,
  };

  beforeEach(async () => {
    versionUpdates$ = new Subject<VersionEvent>();

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        NetworkService,
        OfflineStorageService,
        OfflineSyncService,
        ReservationService,
        {
          provide: SwUpdate,
          useValue: {
            isEnabled: true,
            versionUpdates: versionUpdates$.asObservable(),
            activateUpdate: jasmine.createSpy('activateUpdate').and.resolveTo(true),
          },
        },
      ],
    });

    networkService = TestBed.inject(NetworkService);
    storageService = TestBed.inject(OfflineStorageService);
    syncService = TestBed.inject(OfflineSyncService);
    reservationService = TestBed.inject(ReservationService);
    httpMock = TestBed.inject(HttpTestingController);

    networkService.isOnline.set(true);
    await storageService.clearAll();
    await syncService.refreshPendingActions();
  });

  afterEach(async () => {
    httpMock.verify();
    await storageService.clearAll();
  });

  it('Test : mode avion → app utilisable et action d’annulation mise en file d’attente', async () => {
    networkService.isOnline.set(false);

    await firstValueFrom(reservationService.cancel(101));

    expect(syncService.pendingCount()).toBe(1);
    expect(syncService.pendingActions()[0].type).toBe('CANCEL_RESERVATION');
    expect(syncService.pendingActions()[0].url).toBe('/api/reservations/101');
  });

  it('Test : consultation réservations offline depuis le cache IndexedDB', async () => {
    // 1. Chargement en ligne -> mise en cache automatique (liste + détail)
    const onlinePromise = firstValueFrom(reservationService.getMyReservations(0, 20));
    const listReq = httpMock.expectOne((r) => r.url === '/api/reservations/me');
    listReq.flush(samplePage);
    const onlineRes = await onlinePromise;
    expect(onlineRes.content.length).toBe(1);

    await new Promise((resolve) => setTimeout(resolve, 0));

    // 2. Passage hors-ligne -> consultation sans appel réseau
    networkService.isOnline.set(false);

    const offlineList = await firstValueFrom(reservationService.getMyReservations(0, 20));
    expect(offlineList.content[0].code).toBe('LV-OFF-101');

    const offlineDetail = await firstValueFrom(reservationService.getById(101));
    expect(offlineDetail.id).toBe(101);
    expect(offlineDetail.code).toBe('LV-OFF-101');
  });

  const waitForRequest = async (url: string) => {
    for (let i = 0; i < 30; i++) {
      const matches = httpMock.match(url);
      if (matches.length > 0) {
        return matches[0];
      }
      await new Promise((resolve) => setTimeout(resolve, 10));
    }
    return httpMock.expectOne(url);
  };

  it('Test : sync au retour en ligne rejoue la file et gère les conflits', async () => {
    // Met en file une annulation hors-ligne
    networkService.isOnline.set(false);
    await firstValueFrom(reservationService.cancel(101));
    expect(syncService.pendingCount()).toBe(1);

    // Retour en ligne -> synchronisation réussie
    networkService.isOnline.set(true);
    const syncPromise = syncService.syncPendingActions();

    const deleteReq = await waitForRequest('/api/reservations/101');
    expect(deleteReq.request.method).toBe('DELETE');
    deleteReq.flush(null, { status: 204, statusText: 'No Content' });

    const result = await syncPromise;
    expect(result.synced).toBe(1);
    expect(result.remaining).toBe(0);
    expect(syncService.pendingCount()).toBe(0);
    expect(syncService.lastSyncedAt()).toBeTruthy();

    // Test conflit HTTP 409 -> demande à l'utilisateur puis résolution keep_server
    networkService.isOnline.set(false);
    await firstValueFrom(reservationService.cancel(202));
    networkService.isOnline.set(true);

    const conflictPromise = syncService.syncPendingActions();

    const conflictReq = await waitForRequest('/api/reservations/202');
    conflictReq.flush(
      { message: 'Réservation déjà annulée côté serveur' },
      { status: 409, statusText: 'Conflict' }
    );

    const conflictResult = await conflictPromise;
    expect(conflictResult.conflicts).toBe(1);
    expect(syncService.activeConflict()?.action.resourceId).toBe(202);

    await syncService.resolveConflict('keep_server');
    expect(syncService.activeConflict()).toBeNull();
    expect(syncService.pendingCount()).toBe(0);
  });

  it('Test : SwUpdate VERSION_READY active updateAvailable', () => {
    syncService.init();
    versionUpdates$.next({
      type: 'VERSION_READY',
      currentVersion: { hash: 'old' },
      latestVersion: { hash: 'new' },
    });

    expect(syncService.updateAvailable()).toBeTrue();
  });
});
