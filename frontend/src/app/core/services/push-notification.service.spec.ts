import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router } from '@angular/router';
import { SwPush } from '@angular/service-worker';
import { signal } from '@angular/core';
import { Observable, Subject, of } from 'rxjs';
import { PushNotificationService } from './push-notification.service';
import { AuthService } from '../auth/auth.service';
import { environment } from '../../../environments/environment';

describe('PushNotificationService', () => {
  let service: PushNotificationService;
  let httpMock: HttpTestingController;
  let routerSpy: jasmine.SpyObj<Router>;
  let messages$: Subject<object>;
  let notificationClicks$: Subject<{
    action: string;
    notification: NotificationOptions & { title: string };
  }>;
  let swPushMock: {
    isEnabled: boolean;
    messages: Subject<object>;
    notificationClicks: Subject<{
      action: string;
      notification: NotificationOptions & { title: string };
    }>;
    subscription: Observable<PushSubscription | null>;
    requestSubscription: jasmine.Spy;
    unsubscribe: jasmine.Spy;
  };
  let isLoggedInSignal: ReturnType<typeof signal<boolean>>;

  beforeEach(() => {
    localStorage.clear();
    messages$ = new Subject<object>();
    notificationClicks$ = new Subject();
    isLoggedInSignal = signal(false);

    routerSpy = jasmine.createSpyObj('Router', ['navigateByUrl']);
    routerSpy.navigateByUrl.and.resolveTo(true);

    swPushMock = {
      isEnabled: true,
      messages: messages$,
      notificationClicks: notificationClicks$,
      subscription: of(null),
      requestSubscription: jasmine.createSpy('requestSubscription'),
      unsubscribe: jasmine.createSpy('unsubscribe').and.resolveTo(),
    };

    TestBed.configureTestingModule({
      providers: [
        PushNotificationService,
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: Router, useValue: routerSpy },
        { provide: SwPush, useValue: swPushMock },
        { provide: AuthService, useValue: { isLoggedIn: isLoggedInSignal } },
      ],
    });

    service = TestBed.inject(PushNotificationService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
    localStorage.clear();
  });

  it('Test : permission demandée au premier lancement et via requestPermissionAndSubscribe', async () => {
    spyOnProperty(Notification, 'permission', 'get').and.returnValue('default');
    service.isSupported.set(true);
    service.permission.set('default');
    isLoggedInSignal.set(true);

    const statusPromise = service.syncOnLaunch();
    const statusReq = httpMock.expectOne(`${environment.apiUrl}/push/status`);
    statusReq.flush({
      subscribed: false,
      subscriptionCount: 0,
      optOut: false,
      unreadCount: 0,
      vapidPublicKey: 'VAPID_PUBLIC_TEST_KEY',
    });
    await statusPromise;

    expect(service.showFirstLaunchPrompt()).toBeTrue();
    expect(service.canPrompt()).toBeTrue();

    const requestPermSpy = spyOn(Notification, 'requestPermission').and.resolveTo('granted');
    swPushMock.requestSubscription.and.resolveTo({
      endpoint: 'https://fcm.googleapis.com/fcm/send/token-123',
      toJSON: () => ({
        endpoint: 'https://fcm.googleapis.com/fcm/send/token-123',
        keys: { p256dh: 'p256dh-val', auth: 'auth-val' },
      }),
    });

    const subPromise = service.requestPermissionAndSubscribe();
    await new Promise((resolve) => setTimeout(resolve, 0));

    const subReq = httpMock.expectOne(`${environment.apiUrl}/push/subscribe`);
    subReq.flush({
      id: 1,
      userId: 10,
      endpoint: 'https://fcm.googleapis.com/fcm/send/token-123',
      subscribed: true,
      optOut: false,
      unreadCount: 0,
    });

    const subscribed = await subPromise;
    expect(requestPermSpy).toHaveBeenCalled();
    expect(swPushMock.requestSubscription).toHaveBeenCalledWith({
      serverPublicKey: 'VAPID_PUBLIC_TEST_KEY',
    });
    expect(subscribed).toBeTrue();
    expect(service.permission()).toBe('granted');
  });

  it('Test : token enregistré côté backend via POST /api/push/subscribe', async () => {
    service.isSupported.set(true);
    swPushMock.requestSubscription.and.resolveTo({
      endpoint: 'https://fcm.googleapis.com/fcm/send/my-device-token',
      toJSON: () => ({
        endpoint: 'https://fcm.googleapis.com/fcm/send/my-device-token',
        keys: { p256dh: 'my-p256dh', auth: 'my-auth' },
      }),
    });

    const promise = service.subscribe();

    const keyReq = httpMock.expectOne(`${environment.apiUrl}/push/vapid-public-key`);
    keyReq.flush({ publicKey: 'VAPID_KEY_FROM_API' });

    await new Promise((resolve) => setTimeout(resolve, 0));

    const subReq = httpMock.expectOne(`${environment.apiUrl}/push/subscribe`);
    expect(subReq.request.method).toBe('POST');
    expect(subReq.request.body.endpoint).toBe('https://fcm.googleapis.com/fcm/send/my-device-token');
    expect(subReq.request.body.p256dh).toBe('my-p256dh');
    expect(subReq.request.body.auth).toBe('my-auth');

    subReq.flush({
      id: 42,
      userId: 7,
      endpoint: 'https://fcm.googleapis.com/fcm/send/my-device-token',
      subscribed: true,
      optOut: false,
      unreadCount: 0,
    });

    const result = await promise;
    expect(result).toBeTrue();
    expect(service.isSubscribed()).toBeTrue();
    expect(service.optOut()).toBeFalse();
  });

  it('Test : notification reçue met à jour la liste et le badge compteur', () => {
    const navWithBadge = navigator as unknown as {
      setAppBadge?: (count?: number) => Promise<void>;
    };
    const originalSetBadge = navWithBadge.setAppBadge;
    const badgeSpy = jasmine.createSpy('setAppBadge').and.resolveTo();
    navWithBadge.setAppBadge = badgeSpy;

    try {
      messages$.next({
        notification: {
          title: 'Réservation confirmée',
          body: 'Votre réservation #42 est confirmée.',
          data: {
            url: '/reservations/42',
            type: 'RESERVATION_CONFIRMED',
            badgeCount: 3,
          },
        },
      });

      expect(service.unreadCount()).toBe(3);
      expect(service.recentNotifications().length).toBe(1);
      expect(service.recentNotifications()[0].title).toBe('Réservation confirmée');
      expect(service.recentNotifications()[0].url).toBe('/reservations/42');
      expect(badgeSpy).toHaveBeenCalledWith(3);
    } finally {
      navWithBadge.setAppBadge = originalSetBadge;
    }
  });

  it('Test : clic sur notification ouvre la bonne page et réinitialise le badge', () => {
    notificationClicks$.next({
      action: '',
      notification: {
        title: 'Rappel J-1',
        data: {
          url: '/reservations/88',
          type: 'REMINDER_J1',
        },
      },
    });

    expect(routerSpy.navigateByUrl).toHaveBeenCalledWith('/reservations/88');
    expect(service.unreadCount()).toBe(0);

    notificationClicks$.next({
      action: '',
      notification: {
        title: 'Réponse chatbot',
        data: {
          url: '/vehicles?openChatbot=true',
          type: 'CHATBOT_REPLY',
        },
      },
    });

    expect(routerSpy.navigateByUrl).toHaveBeenCalledWith('/vehicles?openChatbot=true');
    expect(service.chatbotOpenRequested()).toBeGreaterThan(0);

    notificationClicks$.next({
      action: '',
      notification: {
        title: 'Nouvelle annonce',
        data: {
          onActionClick: {
            default: {
              operation: 'navigateLastFocusedOrOpen',
              url: '/sale/15',
            },
          },
          type: 'FAVORITE_NEW_LISTING',
        },
      },
    });

    expect(routerSpy.navigateByUrl).toHaveBeenCalledWith('/sale/15');
  });

  it('Test : gestion opt-out désabonne le service worker et informe le backend', async () => {
    service.isSubscribed.set(true);

    const optOutPromise = service.optOutNotifications();
    await new Promise((resolve) => setTimeout(resolve, 0));

    const optOutReq = httpMock.expectOne(`${environment.apiUrl}/push/opt-out`);
    expect(optOutReq.request.method).toBe('PUT');
    expect(optOutReq.request.body).toEqual({ optOut: true });
    optOutReq.flush({
      subscribed: false,
      subscriptionCount: 0,
      optOut: true,
      unreadCount: 0,
      vapidPublicKey: '',
    });

    await optOutPromise;

    expect(swPushMock.unsubscribe).toHaveBeenCalled();
    expect(service.optOut()).toBeTrue();
    expect(service.isSubscribed()).toBeFalse();
    expect(localStorage.getItem('locavite_push_opt_out')).toBe('true');
  });
});
