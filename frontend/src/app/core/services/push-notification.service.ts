import { Injectable, Injector, NgZone, computed, effect, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { SwPush } from '@angular/service-worker';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthService } from '../auth/auth.service';

export type PushNotificationType =
  | 'RESERVATION_CONFIRMED'
  | 'REMINDER_J1'
  | 'RENTAL_END'
  | 'CHATBOT_REPLY'
  | 'FAVORITE_NEW_LISTING';

export interface PushNotificationItem {
  id: string;
  title: string;
  body: string;
  url: string;
  type: PushNotificationType | string;
  timestamp: string;
  read: boolean;
}

export interface PushStatusResponse {
  subscribed: boolean;
  subscriptionCount: number;
  optOut: boolean;
  unreadCount: number;
  vapidPublicKey: string;
}

export interface PushSubscriptionResponse {
  id: number;
  userId: number;
  endpoint: string;
  subscribed: boolean;
  optOut: boolean;
  unreadCount: number;
}

interface NavigatorWithBadge {
  setAppBadge?: (contents?: number) => Promise<void>;
  clearAppBadge?: () => Promise<void>;
}

const STORAGE_PROMPTED_KEY = 'locavite_push_prompted';
const STORAGE_OPT_OUT_KEY = 'locavite_push_opt_out';
const STORAGE_UNREAD_KEY = 'locavite_push_unread_count';
const STORAGE_ITEMS_KEY = 'locavite_push_items';

@Injectable({
  providedIn: 'root',
})
export class PushNotificationService {
  private readonly http = inject(HttpClient, { optional: true });
  private readonly router = inject(Router, { optional: true });
  private readonly swPush = inject(SwPush, { optional: true });
  private readonly injector = inject(Injector);
  private readonly authService = this.http ? this.injector.get(AuthService, null) : null;
  private readonly ngZone = inject(NgZone);
  private readonly apiUrl = `${environment.apiUrl}/push`;

  private vapidPublicKeyCache = '';
  private initialized = false;

  readonly isSupported = signal<boolean>(this.detectSupport());
  readonly permission = signal<NotificationPermission>(this.detectPermission());
  readonly isSubscribed = signal<boolean>(false);
  readonly optOut = signal<boolean>(localStorage.getItem(STORAGE_OPT_OUT_KEY) === 'true');
  readonly unreadCount = signal<number>(this.loadInitialUnreadCount());
  readonly recentNotifications = signal<PushNotificationItem[]>(this.loadInitialItems());
  readonly showFirstLaunchPrompt = signal<boolean>(false);
  readonly chatbotOpenRequested = signal<number>(0);

  readonly canPrompt = computed(
    () =>
      this.isSupported() &&
      this.isAuthenticated() &&
      !this.optOut() &&
      !this.isSubscribed() &&
      this.permission() !== 'denied' &&
      this.showFirstLaunchPrompt()
  );

  constructor() {
    this.listenToSwPushMessages();
    this.listenToSwPushClicks();
    this.applyAppBadge(this.unreadCount());

    effect(() => {
      const loggedIn = this.isAuthenticated();
      if (!this.initialized) {
        return;
      }
      if (loggedIn) {
        void this.syncOnLaunch();
      } else {
        this.showFirstLaunchPrompt.set(false);
        this.isSubscribed.set(false);
      }
    });
  }

  init(): void {
    if (this.initialized) {
      return;
    }
    this.initialized = true;
    if (this.isAuthenticated()) {
      void this.syncOnLaunch();
    }
  }

  async syncOnLaunch(): Promise<void> {
    if (!this.isAuthenticated()) {
      return;
    }

    if (this.http) {
      try {
        const status = await firstValueFrom(this.http.get<PushStatusResponse>(`${this.apiUrl}/status`));
        this.optOut.set(status.optOut);
        localStorage.setItem(STORAGE_OPT_OUT_KEY, String(status.optOut));
        this.isSubscribed.set(status.subscribed);
        if (status.vapidPublicKey) {
          this.vapidPublicKeyCache = status.vapidPublicKey;
        }
        if (status.unreadCount > this.unreadCount()) {
          this.setUnreadCount(status.unreadCount);
        }
      } catch {
        // Offline or unauthenticated fallback: keep local state
      }
    }

    this.permission.set(this.detectPermission());

    if (!this.isSupported() || this.optOut()) {
      this.showFirstLaunchPrompt.set(false);
      return;
    }

    const alreadyPrompted = localStorage.getItem(STORAGE_PROMPTED_KEY) === 'true';
    if (this.permission() === 'default' && !alreadyPrompted) {
      this.showFirstLaunchPrompt.set(true);
    } else if (this.permission() === 'granted' && !this.isSubscribed() && this.swPush?.isEnabled) {
      await this.subscribe();
    }
  }

  async requestPermissionAndSubscribe(): Promise<boolean> {
    if (!this.isSupported()) {
      return false;
    }

    localStorage.setItem(STORAGE_PROMPTED_KEY, 'true');
    this.showFirstLaunchPrompt.set(false);

    if (typeof Notification !== 'undefined' && typeof Notification.requestPermission === 'function') {
      const perm = await Notification.requestPermission();
      this.permission.set(perm);
      if (perm !== 'granted') {
        return false;
      }
    }

    return this.subscribe();
  }

  async subscribe(): Promise<boolean> {
    if (!this.isSupported()) {
      return false;
    }

    try {
      const publicKey = await this.getVapidPublicKey();
      if (!publicKey) {
        return false;
      }

      if (!this.swPush?.isEnabled) {
        this.permission.set(this.detectPermission());
        return false;
      }

      const subscription = await this.swPush.requestSubscription({
        serverPublicKey: publicKey,
      });

      this.permission.set('granted');
      const json = subscription.toJSON();
      const payload = {
        endpoint: subscription.endpoint,
        p256dh: json.keys?.['p256dh'] ?? '',
        auth: json.keys?.['auth'] ?? '',
        keys: {
          p256dh: json.keys?.['p256dh'] ?? '',
          auth: json.keys?.['auth'] ?? '',
        },
      };

      if (!this.http) {
        return false;
      }

      const res = await firstValueFrom(
        this.http.post<PushSubscriptionResponse>(`${this.apiUrl}/subscribe`, payload)
      );

      this.isSubscribed.set(res.subscribed);
      this.optOut.set(res.optOut);
      localStorage.setItem(STORAGE_OPT_OUT_KEY, String(res.optOut));
      localStorage.setItem(STORAGE_PROMPTED_KEY, 'true');
      this.showFirstLaunchPrompt.set(false);
      return true;
    } catch {
      this.permission.set(this.detectPermission());
      return false;
    }
  }

  async optOutNotifications(): Promise<void> {
    this.showFirstLaunchPrompt.set(false);
    this.optOut.set(true);
    this.isSubscribed.set(false);
    localStorage.setItem(STORAGE_OPT_OUT_KEY, 'true');
    localStorage.setItem(STORAGE_PROMPTED_KEY, 'true');

    if (this.swPush?.isEnabled) {
      try {
        await this.swPush.unsubscribe();
      } catch {
        // Ignore if no active SW subscription
      }
    }

    if (this.http) {
      try {
        await firstValueFrom(
          this.http.put<PushStatusResponse>(`${this.apiUrl}/opt-out`, { optOut: true })
        );
      } catch {
        // Keep local opt-out even if request fails offline
      }
    }

    await this.clearBadge();
  }

  async optInNotifications(): Promise<boolean> {
    this.optOut.set(false);
    localStorage.setItem(STORAGE_OPT_OUT_KEY, 'false');

    if (this.http) {
      try {
        await firstValueFrom(
          this.http.put<PushStatusResponse>(`${this.apiUrl}/opt-out`, { optOut: false })
        );
      } catch {
        // Continue with subscription attempt
      }
    }

    return this.requestPermissionAndSubscribe();
  }

  dismissPrompt(): void {
    localStorage.setItem(STORAGE_PROMPTED_KEY, 'true');
    this.showFirstLaunchPrompt.set(false);
  }

  async clearBadge(): Promise<void> {
    this.setUnreadCount(0);
    const updated = this.recentNotifications().map((item) => ({ ...item, read: true }));
    this.recentNotifications.set(updated);
    localStorage.setItem(STORAGE_ITEMS_KEY, JSON.stringify(updated));

    if (this.isAuthenticated() && this.http) {
      try {
        await firstValueFrom(this.http.post(`${this.apiUrl}/badge/reset`, {}));
      } catch {
        // Best-effort server sync
      }
    }
  }

  openNotificationItem(item: PushNotificationItem): void {
    const updated = this.recentNotifications().map((n) =>
      n.id === item.id ? { ...n, read: true } : n
    );
    this.recentNotifications.set(updated);
    localStorage.setItem(STORAGE_ITEMS_KEY, JSON.stringify(updated));

    const remainingUnread = Math.max(0, this.unreadCount() - (item.read ? 0 : 1));
    this.setUnreadCount(remainingUnread);
    if (remainingUnread === 0 && this.isAuthenticated() && this.http) {
      void firstValueFrom(this.http.post(`${this.apiUrl}/badge/reset`, {})).catch(() => {});
    }

    this.navigateToTarget(item.url, item.type);
  }

  handleIncomingMessage(rawMessage: unknown): void {
    const msg = rawMessage as Record<string, unknown> | null;
    if (!msg) {
      return;
    }
    const notif = (msg['notification'] as Record<string, unknown>) ?? msg;
    const data = (notif['data'] as Record<string, unknown>) ?? {};

    const title = typeof notif['title'] === 'string' ? notif['title'] : 'LocaVite';
    const body = typeof notif['body'] === 'string' ? notif['body'] : '';
    const url = this.extractTargetUrl(data);
    const type = typeof data['type'] === 'string' ? data['type'] : 'GENERAL';
    const timestamp =
      typeof data['timestamp'] === 'string' ? data['timestamp'] : new Date().toISOString();

    const item: PushNotificationItem = {
      id: `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
      title,
      body,
      url,
      type,
      timestamp,
      read: false,
    };

    const nextItems = [item, ...this.recentNotifications()].slice(0, 20);
    this.recentNotifications.set(nextItems);
    localStorage.setItem(STORAGE_ITEMS_KEY, JSON.stringify(nextItems));

    const payloadBadge = typeof data['badgeCount'] === 'number' ? data['badgeCount'] : null;
    const nextCount = payloadBadge !== null ? payloadBadge : this.unreadCount() + 1;
    this.setUnreadCount(nextCount);
  }

  handleNotificationClick(event: {
    action: string;
    notification: NotificationOptions & { title: string };
  }): void {
    const data = (event?.notification?.data as Record<string, unknown>) ?? {};
    const url = this.extractTargetUrl(data);
    const type = typeof data['type'] === 'string' ? data['type'] : '';

    void this.clearBadge();
    this.navigateToTarget(url, type);
  }

  private listenToSwPushMessages(): void {
    if (!this.swPush?.messages) {
      return;
    }
    this.swPush.messages.subscribe((message) => {
      this.ngZone.run(() => {
        this.handleIncomingMessage(message);
      });
    });
  }

  private listenToSwPushClicks(): void {
    if (!this.swPush?.notificationClicks) {
      return;
    }
    this.swPush.notificationClicks.subscribe((event) => {
      this.ngZone.run(() => {
        this.handleNotificationClick(event);
      });
    });
  }

  private navigateToTarget(url: string, type: string): void {
    const safeUrl = url && url.startsWith('/') ? url : '/vehicles';
    if (type === 'CHATBOT_REPLY' || safeUrl.includes('openChatbot=true')) {
      this.chatbotOpenRequested.update((v) => v + 1);
    }
    if (this.router) {
      void this.router.navigateByUrl(safeUrl);
    }
  }

  private extractTargetUrl(data: Record<string, unknown>): string {
    if (typeof data['url'] === 'string' && data['url'].trim()) {
      return data['url'].trim();
    }
    const onActionClick = data['onActionClick'] as Record<string, Record<string, unknown>> | undefined;
    const defaultUrl = onActionClick?.['default']?.['url'];
    if (typeof defaultUrl === 'string' && defaultUrl.trim()) {
      return defaultUrl.trim();
    }
    return '/vehicles';
  }

  private async getVapidPublicKey(): Promise<string> {
    if (this.vapidPublicKeyCache) {
      return this.vapidPublicKeyCache;
    }
    if (!this.http) {
      return '';
    }
    const res = await firstValueFrom(
      this.http.get<{ publicKey: string }>(`${this.apiUrl}/vapid-public-key`)
    );
    this.vapidPublicKeyCache = res?.publicKey ?? '';
    return this.vapidPublicKeyCache;
  }

  private setUnreadCount(count: number): void {
    const safe = Math.max(0, count);
    this.unreadCount.set(safe);
    localStorage.setItem(STORAGE_UNREAD_KEY, String(safe));
    this.applyAppBadge(safe);
  }

  private applyAppBadge(count: number): void {
    const nav = navigator as unknown as NavigatorWithBadge;
    if (count > 0 && typeof nav.setAppBadge === 'function') {
      void nav.setAppBadge(count).catch(() => {});
    } else if (count === 0 && typeof nav.clearAppBadge === 'function') {
      void nav.clearAppBadge().catch(() => {});
    }
  }

  private isAuthenticated(): boolean {
    return typeof this.authService?.isLoggedIn === 'function'
      ? this.authService.isLoggedIn()
      : false;
  }

  private detectSupport(): boolean {
    return (
      typeof window !== 'undefined' &&
      'Notification' in window &&
      'serviceWorker' in navigator &&
      'PushManager' in window
    );
  }

  private detectPermission(): NotificationPermission {
    if (typeof Notification === 'undefined') {
      return 'default';
    }
    return Notification.permission;
  }

  private loadInitialUnreadCount(): number {
    const raw = localStorage.getItem(STORAGE_UNREAD_KEY);
    const parsed = raw ? Number.parseInt(raw, 10) : 0;
    return Number.isFinite(parsed) && parsed > 0 ? parsed : 0;
  }

  private loadInitialItems(): PushNotificationItem[] {
    try {
      const raw = localStorage.getItem(STORAGE_ITEMS_KEY);
      if (!raw) {
        return [];
      }
      const parsed = JSON.parse(raw);
      return Array.isArray(parsed) ? parsed : [];
    } catch {
      return [];
    }
  }
}
