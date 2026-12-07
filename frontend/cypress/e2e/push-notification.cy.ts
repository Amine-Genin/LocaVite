describe('Notifications Push PWA (permission, opt-out et réception mock)', () => {
  beforeEach(() => {
    cy.task('db:reset');
    cy.clearLocalStorage();

    cy.intercept('GET', '/api/brands', { statusCode: 200, body: [] });
    cy.intercept('GET', '/api/categories', { statusCode: 200, body: [] });
    cy.intercept('GET', /\/api\/vehicles(\?.*)?$/, {
      statusCode: 200,
      body: { content: [], totalElements: 0, totalPages: 0, size: 12, number: 0 },
    });
    cy.intercept('GET', '/api/recommendations/vehicles*', { statusCode: 200, body: [] });

    cy.intercept('GET', '/api/push/status', {
      statusCode: 200,
      body: {
        subscribed: false,
        subscriptionCount: 0,
        optOut: false,
        unreadCount: 0,
        vapidPublicKey: 'TEST_VAPID_PUBLIC_KEY',
      },
    }).as('getPushStatus');

    cy.intercept('GET', '/api/push/vapid-public-key', {
      statusCode: 200,
      body: { publicKey: 'TEST_VAPID_PUBLIC_KEY' },
    }).as('getVapidKey');

    cy.intercept('PUT', '/api/push/opt-out', {
      statusCode: 200,
      body: {
        subscribed: false,
        subscriptionCount: 0,
        optOut: true,
        unreadCount: 0,
        vapidPublicKey: 'TEST_VAPID_PUBLIC_KEY',
      },
    }).as('updateOptOut');

    cy.intercept('POST', '/api/push/badge/reset', {
      statusCode: 200,
      body: { unreadCount: 0 },
    }).as('resetBadge');
  });

  it('affiche le prompt de permission au premier lancement et demande la permission au clic', () => {
    cy.loginAsClient();

    cy.visit('/vehicles', {
      onBeforeLoad(win) {
        Object.defineProperty(win, 'PushManager', { value: function PushManager() {}, configurable: true });
        Object.defineProperty(win.Notification, 'permission', {
          get: () => 'default',
          configurable: true,
        });
        cy.stub(win.Notification, 'requestPermission').as('requestPermission').resolves('granted');
      },
    });

    cy.wait('@getPushStatus');
    cy.get('[data-cy="push-permission-prompt"]').should('be.visible');
    cy.get('[data-cy="push-enable-btn"]').click();

    cy.get('@requestPermission').should('have.been.calledOnce');
    cy.get('[data-cy="push-permission-prompt"]').should('not.exist');
  });

  it('permet l’opt-out depuis le prompt de premier lancement', () => {
    cy.loginAsClient();

    cy.visit('/vehicles', {
      onBeforeLoad(win) {
        Object.defineProperty(win, 'PushManager', { value: function PushManager() {}, configurable: true });
        Object.defineProperty(win.Notification, 'permission', {
          get: () => 'default',
          configurable: true,
        });
      },
    });

    cy.wait('@getPushStatus');
    cy.get('[data-cy="push-permission-prompt"]').should('be.visible');
    cy.get('[data-cy="push-optout-btn"]').click();

    cy.wait('@updateOptOut').its('request.body').should('deep.equal', { optOut: true });
    cy.get('[data-cy="push-permission-prompt"]').should('not.exist');
  });

  it('affiche le badge compteur pour une notification reçue et ouvre la page cible au clic', () => {
    cy.loginAsClient();

    cy.intercept('GET', '/api/reservations/42', {
      statusCode: 200,
      body: {
        id: 42,
        code: 'LV-PUSH-42',
        userId: 2,
        vehicleId: 1,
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
      },
    }).as('getReservation42');

    cy.visit('/vehicles', {
      onBeforeLoad(win) {
        win.localStorage.setItem('locavite_push_prompted', 'true');
        win.localStorage.setItem('locavite_push_unread_count', '2');
        win.localStorage.setItem(
          'locavite_push_items',
          JSON.stringify([
            {
              id: 'notif-1',
              title: 'Réservation confirmée',
              body: 'Votre réservation LV-PUSH-42 est confirmée.',
              url: '/reservations/42',
              type: 'RESERVATION_CONFIRMED',
              timestamp: new Date().toISOString(),
              read: false,
            },
          ]),
        );
      },
    });

    cy.wait('@getPushStatus');
    cy.get('[data-cy="nav-push-bell"]').should('be.visible');
    cy.get('[data-cy="nav-push-badge"]').should('be.visible').and('contain.text', '2');

    cy.get('[data-cy="nav-push-bell"]').click();
    cy.get('[data-cy="nav-push-dropdown"]').should('be.visible').and('contain.text', 'Réservation confirmée');
    cy.get('[data-cy="nav-push-dropdown"] .push-item').first().click();

    cy.url().should('include', '/reservations/42');
  });
});
