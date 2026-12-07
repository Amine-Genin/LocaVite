import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { NetworkService } from '../../core/services/network.service';
import { OfflineStorageService } from '../../core/services/offline-storage.service';
import { OfflineSyncService } from '../../core/services/offline-sync.service';
import { Reservation, ReservationPageResponse } from '../reservations/models/reservation.model';
import { OFFLINE_RESERVATIONS_LIST_KEY } from '../reservations/services/reservation.service';
import { User } from '../profile/models/user.model';
import { OFFLINE_PROFILE_KEY } from '../profile/services/user.service';
import { OFFLINE_FAVORITES_KEY } from '../vehicles/services/recommendation.service';

@Component({
  selector: 'app-offline',
  standalone: true,
  imports: [CommonModule, RouterLink, TranslateModule],
  template: `
    <div class="offline-container" data-cy="offline-page">
      <div class="offline-card">
        <div class="offline-icon-wrapper" [class.is-online]="networkService.isOnline()">
          @if (networkService.isOnline()) {
            <svg class="offline-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
              <path d="M5 12.55a11 11 0 0 1 14.08 0" />
              <path d="M1.42 9a16 16 0 0 1 21.16 0" />
              <path d="M8.53 16.11a6 6 0 0 1 6.95 0" />
              <line x1="12" y1="20" x2="12.01" y2="20" />
            </svg>
          } @else {
            <svg class="offline-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
              <line x1="1" y1="1" x2="23" y2="23" />
              <path d="M16.72 11.06A10.94 10.94 0 0 1 19 12.55" />
              <path d="M5 12.55a10.94 10.94 0 0 1 5.17-2.39" />
              <path d="M10.71 5.05A16 16 0 0 1 22.58 9" />
              <path d="M1.42 9a15.91 15.91 0 0 1 4.7-2.88" />
              <path d="M8.53 16.11a6 6 0 0 1 6.95 0" />
              <line x1="12" y1="20" x2="12.01" y2="20" />
            </svg>
          }
        </div>

        <h1 class="offline-title" data-cy="offline-page-title">
          {{ (networkService.isOnline() ? 'OFFLINE.BACK_ONLINE_TITLE' : 'OFFLINE.TITLE') | translate }}
        </h1>

        <p class="offline-description">
          {{ (networkService.isOnline() ? 'OFFLINE.BACK_ONLINE_DESC' : 'OFFLINE.DESC') | translate }}
        </p>

        <div class="offline-actions">
          <button type="button" class="btn-retry" (click)="retry()" data-cy="offline-retry-btn">
            {{ 'OFFLINE.RETRY_BTN' | translate }}
          </button>
          <a routerLink="/my-reservations" class="btn-home" data-cy="offline-reservations-link">
            {{ 'NAV.MY_RESERVATIONS' | translate }}
          </a>
        </div>

        <div class="offline-sections">
          <section class="offline-section" data-cy="offline-cached-reservations">
            <h2>{{ 'OFFLINE.CACHED_RESERVATIONS' | translate }} ({{ cachedReservations().length }})</h2>
            @if (cachedReservations().length > 0) {
              <ul class="cached-list">
                @for (res of cachedReservations(); track res.id) {
                  <li>
                    <a [routerLink]="['/reservations', res.id]" class="cached-link">
                      <span class="cached-code">{{ res.code || ('#' + res.id) }}</span>
                      <span class="cached-dates">{{ res.dateDebut }} → {{ res.dateFin }}</span>
                      <span class="cached-status">{{ res.statut }}</span>
                    </a>
                  </li>
                }
              </ul>
            } @else {
              <p class="cached-empty">{{ 'OFFLINE.NO_CACHED_RESERVATIONS' | translate }}</p>
            }
          </section>

          @if (cachedProfile(); as profile) {
            <section class="offline-section" data-cy="offline-cached-profile">
              <h2>{{ 'OFFLINE.CACHED_PROFILE' | translate }}</h2>
              <p class="cached-meta">
                <strong>{{ profile.firstName }} {{ profile.lastName }}</strong> · {{ profile.email }}
              </p>
              <a routerLink="/profile" class="inline-link">{{ 'NAV.PROFILE' | translate }}</a>
            </section>
          }

          <section class="offline-section" data-cy="offline-cached-favorites">
            <h2>{{ 'OFFLINE.CACHED_FAVORITES' | translate }} ({{ cachedFavoriteIds().length }})</h2>
          </section>

          <section class="offline-section" data-cy="offline-pending-actions">
            <div class="section-header">
              <h2>{{ 'OFFLINE.PENDING_ACTIONS' | translate }} ({{ offlineSync.pendingCount() }})</h2>
              @if (networkService.isOnline() && offlineSync.pendingCount() > 0) {
                <button
                  type="button"
                  class="btn-sync-now"
                  [disabled]="offlineSync.isSyncing()"
                  (click)="syncNow()"
                  data-cy="offline-sync-now-btn"
                >
                  {{ 'OFFLINE.SYNC_NOW' | translate }}
                </button>
              }
            </div>
            @if (offlineSync.pendingActions().length > 0) {
              <ul class="cached-list">
                @for (act of offlineSync.pendingActions(); track act.id) {
                  <li class="pending-item">
                    <span>{{ act.label }}</span>
                    <span class="pending-badge">{{ act.method }}</span>
                  </li>
                }
              </ul>
            } @else {
              <p class="cached-empty">{{ 'OFFLINE.NO_PENDING_ACTIONS' | translate }}</p>
            }
          </section>
        </div>
      </div>
    </div>
  `,
  styles: [
    `
      .offline-container {
        display: flex;
        align-items: center;
        justify-content: center;
        min-height: 80vh;
        padding: 24px;
        background: #f8fafc;
      }

      .offline-card {
        background: #ffffff;
        border-radius: 16px;
        box-shadow: 0 4px 20px rgba(0, 0, 0, 0.06);
        border: 1px solid #e2e8f0;
        max-width: 620px;
        width: 100%;
        padding: 36px 28px;
        text-align: center;
        display: flex;
        flex-direction: column;
        align-items: center;
      }

      .offline-icon-wrapper {
        width: 72px;
        height: 72px;
        border-radius: 50%;
        background: #fee2e2;
        color: #ef4444;
        display: flex;
        align-items: center;
        justify-content: center;
        margin-bottom: 20px;
        transition: all 0.3s ease;

        &.is-online {
          background: #dcfce7;
          color: #16a34a;
        }
      }

      .offline-svg {
        width: 36px;
        height: 36px;
      }

      .offline-title {
        font-size: 22px;
        font-weight: 700;
        color: #0f172a;
        margin: 0 0 10px;
      }

      .offline-description {
        font-size: 14px;
        color: #64748b;
        line-height: 1.6;
        margin: 0 0 24px;
      }

      .offline-actions {
        display: flex;
        gap: 12px;
        width: 100%;
        justify-content: center;
        flex-wrap: wrap;
        margin-bottom: 24px;
      }

      .btn-retry {
        padding: 10px 20px;
        border-radius: 8px;
        border: none;
        background: var(--c-primary, #3f51b5);
        color: #ffffff;
        font-weight: 600;
        cursor: pointer;
      }

      .btn-home {
        padding: 10px 20px;
        border-radius: 8px;
        border: 1px solid #cbd5e1;
        color: #1e293b;
        text-decoration: none;
        font-weight: 600;
      }

      .offline-sections {
        width: 100%;
        text-align: left;
        display: flex;
        flex-direction: column;
        gap: 16px;
      }

      .offline-section {
        border: 1px solid #e2e8f0;
        border-radius: 10px;
        padding: 14px 16px;
        background: #f8fafc;
      }

      .offline-section h2 {
        margin: 0 0 8px;
        font-size: 0.92rem;
        font-weight: 700;
        color: #0f172a;
      }

      .section-header {
        display: flex;
        align-items: center;
        justify-content: space-between;
        gap: 8px;
      }

      .cached-list {
        list-style: none;
        padding: 0;
        margin: 0;
        display: flex;
        flex-direction: column;
        gap: 8px;
      }

      .cached-link,
      .pending-item {
        display: flex;
        align-items: center;
        justify-content: space-between;
        gap: 10px;
        padding: 8px 10px;
        border-radius: 8px;
        background: #ffffff;
        border: 1px solid #e2e8f0;
        text-decoration: none;
        color: #0f172a;
        font-size: 0.84rem;
      }

      .cached-code {
        font-weight: 700;
      }

      .cached-dates {
        color: #475569;
      }

      .cached-status,
      .pending-badge {
        font-size: 0.75rem;
        font-weight: 600;
        padding: 2px 8px;
        border-radius: 999px;
        background: #e0e7ff;
        color: #3730a3;
      }

      .cached-empty,
      .cached-meta {
        margin: 0;
        font-size: 0.84rem;
        color: #64748b;
      }

      .inline-link {
        display: inline-block;
        margin-top: 6px;
        font-size: 0.82rem;
        color: var(--c-primary, #3f51b5);
        font-weight: 600;
      }

      .btn-sync-now {
        border: none;
        border-radius: 6px;
        padding: 5px 10px;
        background: #16a34a;
        color: #ffffff;
        font-size: 0.78rem;
        font-weight: 600;
        cursor: pointer;
      }
    `,
  ],
})
export class OfflineComponent implements OnInit {
  readonly networkService = inject(NetworkService);
  readonly offlineSync = inject(OfflineSyncService);
  private readonly offlineStorage = inject(OfflineStorageService);
  private readonly router = inject(Router);

  readonly cachedReservations = signal<Reservation[]>([]);
  readonly cachedProfile = signal<User | null>(null);
  readonly cachedFavoriteIds = signal<number[]>([]);

  ngOnInit(): void {
    void this.loadCachedData();
  }

  async loadCachedData(): Promise<void> {
    const [resEntry, profileEntry, favEntry] = await Promise.all([
      this.offlineStorage.getCache<ReservationPageResponse>(OFFLINE_RESERVATIONS_LIST_KEY),
      this.offlineStorage.getCache<User>(OFFLINE_PROFILE_KEY),
      this.offlineStorage.getCache<number[]>(OFFLINE_FAVORITES_KEY),
    ]);
    this.cachedReservations.set(resEntry?.data?.content ?? []);
    this.cachedProfile.set(profileEntry?.data ?? null);
    this.cachedFavoriteIds.set(favEntry?.data ?? []);
    await this.offlineSync.refreshPendingActions();
  }

  retry(): void {
    if (this.networkService.checkConnection()) {
      void this.offlineSync.syncPendingActions();
      void this.router.navigate(['/']);
    }
  }

  async syncNow(): Promise<void> {
    await this.offlineSync.syncPendingActions();
    await this.loadCachedData();
  }
}
