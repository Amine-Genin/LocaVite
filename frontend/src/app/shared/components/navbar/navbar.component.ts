import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { AuthService } from '../../../core/auth/auth.service';
import { NetworkService } from '../../../core/services/network.service';
import { OfflineSyncService } from '../../../core/services/offline-sync.service';
import {
  PushNotificationItem,
  PushNotificationService,
} from '../../../core/services/push-notification.service';
import { LanguageSwitcherComponent } from '../language-switcher/language-switcher.component';

interface NavLinkItem {
  labelKey: string;
  route: string;
  exact?: boolean;
}

const NAV_FALLBACKS: Record<string, { NAV: Record<string, string> }> = {
  fr: {
    NAV: {
      CATALOGUE: 'Catalogue',
      BUY_CAR: 'Acheter une voiture',
      MY_RESERVATIONS: 'Mes réservations',
      MY_PAYMENTS: 'Mes paiements',
      ADMIN_VEHICLES: 'Flotte véhicules',
      ADD_VEHICLE: 'Ajouter véhicule',
      ADMIN_SALES: 'Annonces de vente',
      ADD_SALE: 'Publier une annonce',
      ADMIN_RESERVATIONS: 'Réservations',
      ADMIN_PAYMENTS: 'Paiements',
      ADMIN_USERS: 'Utilisateurs',
      ADMIN_STATISTICS: 'Statistiques',
      ADMIN_PRICING: 'Tarifs',
      ADMIN_MAINTENANCE: 'Maintenances',
      PROFILE: 'Mon profil',
      LOGIN: 'Connexion',
      REGISTER: 'Inscription',
      LOGOUT: 'Déconnexion',
      MENU_TOGGLE: 'Ouvrir le menu',
      QUICK_ACCESS: 'Accès rapide',
    },
  },
  en: {
    NAV: {
      CATALOGUE: 'Vehicles',
      BUY_CAR: 'Buy a car',
      MY_RESERVATIONS: 'My Reservations',
      MY_PAYMENTS: 'My Payments',
      ADMIN_VEHICLES: 'Fleet',
      ADD_VEHICLE: 'Add Vehicle',
      ADMIN_SALES: 'Sale listings',
      ADD_SALE: 'Publish listing',
      ADMIN_RESERVATIONS: 'Reservations',
      ADMIN_PAYMENTS: 'Payments',
      ADMIN_USERS: 'Users',
      ADMIN_STATISTICS: 'Statistics',
      ADMIN_PRICING: 'Pricing',
      ADMIN_MAINTENANCE: 'Maintenance',
      PROFILE: 'Profile',
      LOGIN: 'Sign in',
      REGISTER: 'Register',
      LOGOUT: 'Sign out',
      MENU_TOGGLE: 'Toggle menu',
      QUICK_ACCESS: 'Quick access',
    },
  },
  ar: {
    NAV: {
      CATALOGUE: 'الكتالوج',
      BUY_CAR: 'شراء سيارة',
      MY_RESERVATIONS: 'حجوزاتي',
      MY_PAYMENTS: 'مدفوعاتي',
      ADMIN_VEHICLES: 'الأسطول',
      ADD_VEHICLE: 'إضافة سيارة',
      ADMIN_SALES: 'إعلانات البيع',
      ADD_SALE: 'نشر إعلان',
      ADMIN_RESERVATIONS: 'الحجوزات',
      ADMIN_PAYMENTS: 'المدفوعات',
      ADMIN_USERS: 'المستخدمون',
      ADMIN_STATISTICS: 'الإحصائيات',
      ADMIN_PRICING: 'التسعير',
      ADMIN_MAINTENANCE: 'الصيانة',
      PROFILE: 'ملفي الشخصي',
      LOGIN: 'تسجيل الدخول',
      REGISTER: 'إنشاء حساب',
      LOGOUT: 'تسجيل الخروج',
      MENU_TOGGLE: 'فتح القائمة',
      QUICK_ACCESS: 'وصول سريع',
    },
  },
};

@Component({
  selector: 'app-navbar',
  standalone: true,
  imports: [
    RouterLink,
    RouterLinkActive,
    MatButtonModule,
    MatIconModule,
    TranslateModule,
    LanguageSwitcherComponent,
  ],
  template: `
    <header class="navbar-header" data-cy="app-navbar">
      <div class="navbar-inner">
        <a [routerLink]="homeRoute()" class="brand" (click)="closeMenu()">
          <svg
            class="brand-icon"
            width="26"
            height="26"
            viewBox="0 0 28 28"
            fill="none"
            xmlns="http://www.w3.org/2000/svg"
          >
            <path d="M14 2L2.5 25H7.5L14 11.5L20.5 25H25.5L14 2Z" fill="var(--c-primary)" />
            <path d="M14 16L10.5 23H17.5L14 16Z" fill="var(--c-primary)" />
          </svg>
          <span class="brand-text">LOCAVITE</span>
        </a>

        <nav class="desktop-nav" aria-label="Main navigation">
          @for (item of navLinks(); track item.route) {
            <a
              [routerLink]="item.route"
              routerLinkActive="active"
              [routerLinkActiveOptions]="{ exact: item.exact ?? false }"
              class="nav-link"
            >
              {{ item.labelKey | translate }}
            </a>
          }
        </nav>

        <div class="navbar-actions">
          <a
            routerLink="/offline"
            class="network-pill"
            [class.offline]="!networkService.isOnline()"
            [attr.title]="
              (networkService.isOnline() ? 'OFFLINE.STATUS_ONLINE' : 'OFFLINE.STATUS_OFFLINE')
                | translate
            "
            data-cy="network-status-indicator"
          >
            <span class="network-dot"></span>
            <span class="network-label">
              {{
                (networkService.isOnline() ? 'OFFLINE.STATUS_ONLINE' : 'OFFLINE.STATUS_OFFLINE')
                  | translate
              }}
            </span>
            @if (offlineSync.pendingCount() > 0) {
              <span class="network-pending">{{ offlineSync.pendingCount() }}</span>
            }
          </a>

          <app-language-switcher [variant]="'buttons'"></app-language-switcher>

          @if (auth.isLoggedIn()) {
            <div class="push-bell-wrapper">
              <button
                type="button"
                class="push-bell-btn"
                (click)="toggleNotifPanel()"
                [attr.aria-label]="'PUSH.NOTIFICATIONS_LABEL' | translate"
                data-cy="nav-push-bell"
              >
                <mat-icon>{{ pushService.optOut() ? 'notifications_off' : 'notifications' }}</mat-icon>
                @if (pushService.unreadCount() > 0) {
                  <span class="push-badge" data-cy="nav-push-badge">
                    {{ pushService.unreadCount() > 99 ? '99+' : pushService.unreadCount() }}
                  </span>
                }
              </button>

              @if (notifPanelOpen()) {
                <div class="push-dropdown" role="menu" data-cy="nav-push-dropdown">
                  <div class="push-dropdown-header">
                    <strong>{{ 'PUSH.NOTIFICATIONS_LABEL' | translate }}</strong>
                    @if (pushService.unreadCount() > 0) {
                      <button
                        type="button"
                        class="push-clear-btn"
                        (click)="onClearBadge()"
                        data-cy="push-clear-badge-btn"
                      >
                        {{ 'PUSH.MARK_ALL_READ' | translate }}
                      </button>
                    }
                  </div>

                  @if (pushService.recentNotifications().length > 0) {
                    <div class="push-list">
                      @for (item of pushService.recentNotifications(); track item.id) {
                        <button
                          type="button"
                          class="push-item"
                          [class.unread]="!item.read"
                          (click)="onOpenNotification(item)"
                        >
                          <span class="push-item-title">{{ item.title }}</span>
                          <span class="push-item-body">{{ item.body }}</span>
                        </button>
                      }
                    </div>
                  } @else {
                    <p class="push-empty">{{ 'PUSH.EMPTY' | translate }}</p>
                  }

                  <div class="push-dropdown-footer">
                    @if (pushService.optOut() || !pushService.isSubscribed()) {
                      <button
                        type="button"
                        class="push-toggle-link"
                        (click)="onEnablePush()"
                      >
                        {{ 'PUSH.ENABLE_BTN' | translate }}
                      </button>
                    } @else {
                      <button
                        type="button"
                        class="push-toggle-link opt-out"
                        (click)="onOptOutPush()"
                      >
                        {{ 'PUSH.DISABLE_BTN' | translate }}
                      </button>
                    }
                  </div>
                </div>
              }
            </div>

            <a
              routerLink="/profile"
              routerLinkActive="active"
              class="profile-pill"
              data-cy="nav-profile-link"
            >
              <mat-icon class="pill-icon">account_circle</mat-icon>
              <span>{{ 'NAV.PROFILE' | translate }}</span>
            </a>
            <button
              type="button"
              mat-stroked-button
              class="logout-btn"
              (click)="onLogout()"
              data-cy="nav-logout-btn"
            >
              {{ 'NAV.LOGOUT' | translate }}
            </button>
          } @else {
            <a routerLink="/login" routerLinkActive="active" class="nav-link auth-link">
              {{ 'NAV.LOGIN' | translate }}
            </a>
            <a routerLink="/register" class="register-btn">
              {{ 'NAV.REGISTER' | translate }}
            </a>
          }

          <button
            type="button"
            class="menu-toggle"
            (click)="toggleMenu()"
            [attr.aria-expanded]="menuOpen()"
            [attr.aria-label]="'NAV.MENU_TOGGLE' | translate"
          >
            <mat-icon>{{ menuOpen() ? 'close' : 'menu' }}</mat-icon>
          </button>
        </div>
      </div>

      @if (menuOpen()) {
        <div class="mobile-drawer" data-cy="mobile-nav-drawer">
          <nav class="mobile-nav">
            @for (item of navLinks(); track item.route) {
              <a
                [routerLink]="item.route"
                routerLinkActive="active"
                [routerLinkActiveOptions]="{ exact: item.exact ?? false }"
                class="mobile-link"
                (click)="closeMenu()"
              >
                {{ item.labelKey | translate }}
              </a>
            }

            <div class="mobile-divider"></div>

            @if (auth.isLoggedIn()) {
              <a
                routerLink="/profile"
                routerLinkActive="active"
                class="mobile-link"
                (click)="closeMenu()"
              >
                {{ 'NAV.PROFILE' | translate }}
              </a>
              <button type="button" class="mobile-link mobile-logout" (click)="onLogout()">
                {{ 'NAV.LOGOUT' | translate }}
              </button>
            } @else {
              <a routerLink="/login" class="mobile-link" (click)="closeMenu()">
                {{ 'NAV.LOGIN' | translate }}
              </a>
              <a routerLink="/register" class="mobile-link" (click)="closeMenu()">
                {{ 'NAV.REGISTER' | translate }}
              </a>
            }
          </nav>
        </div>
      }
    </header>
  `,
  styles: [
    `
      .navbar-header {
        background: #ffffff;
        border-bottom: 1px solid #edf1f6;
        position: sticky;
        top: 0;
        z-index: 100;
      }

      .navbar-inner {
        max-width: 1360px;
        margin: 0 auto;
        padding: 12px 24px;
        display: flex;
        align-items: center;
        justify-content: space-between;
        gap: 20px;
      }

      .brand {
        display: inline-flex;
        align-items: center;
        gap: 10px;
        text-decoration: none;
        flex-shrink: 0;
      }

      .brand-icon {
        display: block;
      }

      .brand-text {
        font-size: 20px;
        font-weight: 800;
        letter-spacing: 0.8px;
        color: var(--c-navy, #0f172a);
      }

      .desktop-nav {
        display: flex;
        align-items: center;
        gap: 10px;
        flex-wrap: wrap;
      }

      .nav-link {
        font-size: 14px;
        font-weight: 500;
        color: var(--c-navy, #0f172a);
        text-decoration: none;
        padding: 6px 8px;
        white-space: nowrap;
        border-radius: 8px;
        transition:
          color 0.15s ease,
          background-color 0.15s ease;

        &:hover {
          color: var(--c-primary, #1d4ed8);
          background: #f1f5f9;
        }

        &.active {
          color: var(--c-primary, #1d4ed8);
          background: rgba(29, 78, 216, 0.08);
          font-weight: 600;
        }
      }

      .navbar-actions {
        display: flex;
        align-items: center;
        gap: 12px;
        flex-shrink: 0;
      }

      .network-pill {
        display: inline-flex;
        align-items: center;
        gap: 6px;
        padding: 4px 10px;
        border-radius: 999px;
        font-size: 12px;
        font-weight: 600;
        text-decoration: none;
        color: #166534;
        background: #dcfce7;
        border: 1px solid #bbf7d0;
      }

      .network-pill.offline {
        color: #991b1b;
        background: #fee2e2;
        border-color: #fecaca;
      }

      .network-dot {
        width: 8px;
        height: 8px;
        border-radius: 999px;
        background: #16a34a;
      }

      .network-pill.offline .network-dot {
        background: #dc2626;
      }

      .network-pending {
        padding: 0 6px;
        border-radius: 999px;
        background: #f59e0b;
        color: #ffffff;
        font-size: 11px;
      }

      .push-bell-wrapper {
        position: relative;
      }

      .push-bell-btn {
        position: relative;
        display: inline-flex;
        align-items: center;
        justify-content: center;
        width: 38px;
        height: 38px;
        border-radius: 999px;
        border: 1px solid #e2e8f0;
        background: #ffffff;
        color: #334155;
        cursor: pointer;
      }

      .push-bell-btn:hover {
        background: #f8fafc;
      }

      .push-badge {
        position: absolute;
        top: -4px;
        right: -4px;
        min-width: 18px;
        height: 18px;
        padding: 0 5px;
        border-radius: 999px;
        background: #ef4444;
        color: #ffffff;
        font-size: 11px;
        font-weight: 700;
        display: inline-flex;
        align-items: center;
        justify-content: center;
      }

      .push-dropdown {
        position: absolute;
        top: calc(100% + 8px);
        right: 0;
        width: 320px;
        max-height: 400px;
        background: #ffffff;
        border: 1px solid #e2e8f0;
        border-radius: 12px;
        box-shadow: 0 12px 28px rgba(15, 23, 42, 0.14);
        z-index: 200;
        display: flex;
        flex-direction: column;
        overflow: hidden;
      }

      .push-dropdown-header {
        display: flex;
        align-items: center;
        justify-content: space-between;
        padding: 12px 14px;
        border-bottom: 1px solid #f1f5f9;
        font-size: 0.9rem;
      }

      .push-clear-btn,
      .push-toggle-link {
        background: transparent;
        border: none;
        color: var(--c-primary, #3f51b5);
        font-size: 0.8rem;
        font-weight: 600;
        cursor: pointer;
        padding: 0;
      }

      .push-toggle-link.opt-out {
        color: #dc2626;
      }

      .push-list {
        max-height: 260px;
        overflow-y: auto;
        display: flex;
        flex-direction: column;
      }

      .push-item {
        text-align: left;
        background: #ffffff;
        border: none;
        border-bottom: 1px solid #f1f5f9;
        padding: 10px 14px;
        cursor: pointer;
        display: flex;
        flex-direction: column;
        gap: 3px;
      }

      .push-item.unread {
        background: #eff6ff;
      }

      .push-item:hover {
        background: #f8fafc;
      }

      .push-item-title {
        font-size: 0.85rem;
        font-weight: 600;
        color: #0f172a;
      }

      .push-item-body {
        font-size: 0.78rem;
        color: #475569;
      }

      .push-empty {
        margin: 0;
        padding: 20px 14px;
        text-align: center;
        color: #64748b;
        font-size: 0.84rem;
      }

      .push-dropdown-footer {
        padding: 10px 14px;
        border-top: 1px solid #f1f5f9;
        display: flex;
        justify-content: flex-end;
      }

      .profile-pill {
        display: inline-flex;
        align-items: center;
        gap: 6px;
        padding: 6px 12px;
        border-radius: 999px;
        font-size: 13px;
        font-weight: 600;
        color: var(--c-navy, #0f172a);
        background: #f8fafc;
        border: 1px solid #e2e8f0;
        text-decoration: none;
        transition: all 0.15s ease;

        &:hover,
        &.active {
          border-color: var(--c-primary, #1d4ed8);
          color: var(--c-primary, #1d4ed8);
        }
      }

      .pill-icon {
        font-size: 18px;
        width: 18px;
        height: 18px;
      }

      .register-btn {
        display: inline-flex;
        align-items: center;
        padding: 8px 16px;
        border-radius: 8px;
        font-size: 13px;
        font-weight: 600;
        text-decoration: none;
        color: #ffffff;
        background: var(--c-primary, #1d4ed8);
        transition: opacity 0.15s ease;

        &:hover {
          opacity: 0.9;
        }
      }

      .logout-btn {
        font-size: 13px;
      }

      .menu-toggle {
        display: none;
        background: transparent;
        border: 1px solid #e2e8f0;
        border-radius: 8px;
        padding: 6px;
        cursor: pointer;
        color: var(--c-navy, #0f172a);
        align-items: center;
        justify-content: center;
      }

      .mobile-drawer {
        display: none;
        border-top: 1px solid #edf1f6;
        background: #ffffff;
        padding: 12px 24px 16px;
      }

      .mobile-nav {
        display: flex;
        flex-direction: column;
        gap: 6px;
      }

      .mobile-link {
        display: block;
        text-align: start;
        padding: 10px 12px;
        border-radius: 8px;
        font-size: 14px;
        font-weight: 500;
        color: var(--c-navy, #0f172a);
        text-decoration: none;
        background: transparent;
        border: none;
        cursor: pointer;

        &.active {
          color: var(--c-primary, #1d4ed8);
          background: rgba(29, 78, 216, 0.08);
          font-weight: 600;
        }
      }

      .mobile-logout {
        color: #dc2626;
      }

      .mobile-divider {
        height: 1px;
        background: #edf1f6;
        margin: 6px 0;
      }

      @media (max-width: 960px) {
        .desktop-nav,
        .profile-pill,
        .logout-btn,
        .auth-link,
        .register-btn {
          display: none;
        }

        .menu-toggle {
          display: inline-flex;
        }

        .mobile-drawer {
          display: block;
        }
      }
    `,
  ],
})
export class NavbarComponent {
  readonly auth = inject(AuthService);
  readonly networkService = inject(NetworkService);
  readonly offlineSync = inject(OfflineSyncService);
  readonly pushService = inject(PushNotificationService);
  readonly notifPanelOpen = signal(false);
  private readonly translate = inject(TranslateService, { optional: true });
  readonly menuOpen = signal(false);

  constructor() {
    if (this.translate) {
      for (const [lang, dict] of Object.entries(NAV_FALLBACKS)) {
        this.translate.setTranslation(lang, dict, true);
      }
    }
  }

  readonly isAdmin = computed(() => {
    this.auth.isLoggedIn();
    this.auth.currentUser();
    return this.auth.hasRole('ADMIN');
  });

  readonly isAdminOrAgency = computed(() => {
    this.auth.isLoggedIn();
    this.auth.currentUser();
    return this.auth.hasAnyRole(['AGENCE', 'ADMIN']);
  });

  readonly isClient = computed(() => {
    this.auth.isLoggedIn();
    this.auth.currentUser();
    return this.auth.hasRole('CLIENT');
  });

  readonly homeRoute = computed(() =>
    this.isAdminOrAgency() ? '/admin/reservations' : '/vehicles',
  );

  readonly navLinks = computed<NavLinkItem[]>(() => {
    if (!this.auth.isLoggedIn()) {
      return [
        { labelKey: 'NAV.CATALOGUE', route: '/vehicles', exact: false },
        { labelKey: 'NAV.BUY_CAR', route: '/sale', exact: true },
      ];
    }

    if (this.isAdminOrAgency()) {
      const links: NavLinkItem[] = [
        { labelKey: 'NAV.ADMIN_VEHICLES', route: '/admin/fleet', exact: true },
        { labelKey: 'NAV.ADD_VEHICLE', route: '/admin/vehicles/new', exact: true },
        { labelKey: 'NAV.ADMIN_SALES', route: '/admin/sale', exact: true },
        { labelKey: 'NAV.ADD_SALE', route: '/admin/sale/new', exact: true },
        { labelKey: 'NAV.ADMIN_RESERVATIONS', route: '/admin/reservations', exact: true },
        { labelKey: 'NAV.ADMIN_PAYMENTS', route: '/admin/payments', exact: true },
        { labelKey: 'NAV.ADMIN_PRICING', route: '/admin/pricing', exact: true },
        { labelKey: 'NAV.ADMIN_MAINTENANCE', route: '/admin/maintenance', exact: true },
        { labelKey: 'NAV.CATALOGUE', route: '/vehicles', exact: false },
        { labelKey: 'NAV.BUY_CAR', route: '/sale', exact: true },
      ];
      if (this.isAdmin()) {
        links.splice(
          4,
          0,
          { labelKey: 'NAV.ADMIN_USERS', route: '/admin/users', exact: true },
          { labelKey: 'NAV.ADMIN_STATISTICS', route: '/admin/statistics', exact: true },
        );
      }
      return links;
    }

    if (this.isClient()) {
      return [
        { labelKey: 'NAV.CATALOGUE', route: '/vehicles', exact: false },
        { labelKey: 'NAV.BUY_CAR', route: '/sale', exact: true },
        { labelKey: 'NAV.MY_RESERVATIONS', route: '/my-reservations', exact: true },
        { labelKey: 'NAV.MY_PAYMENTS', route: '/my-payments', exact: true },
      ];
    }

    return [
      { labelKey: 'NAV.CATALOGUE', route: '/vehicles', exact: false },
      { labelKey: 'NAV.BUY_CAR', route: '/sale', exact: true },
    ];
  });

  toggleMenu(): void {
    this.menuOpen.update((open) => !open);
  }

  closeMenu(): void {
    this.menuOpen.set(false);
  }

  toggleNotifPanel(): void {
    this.notifPanelOpen.update((open) => !open);
  }

  onOpenNotification(item: PushNotificationItem): void {
    this.notifPanelOpen.set(false);
    this.pushService.openNotificationItem(item);
  }

  onClearBadge(): void {
    void this.pushService.clearBadge();
  }

  onEnablePush(): void {
    this.notifPanelOpen.set(false);
    void this.pushService.optInNotifications();
  }

  onOptOutPush(): void {
    this.notifPanelOpen.set(false);
    void this.pushService.optOutNotifications();
  }

  onLogout(): void {
    this.notifPanelOpen.set(false);
    this.closeMenu();
    this.auth.logout();
  }
}
