import { withCurrentReservationDates } from '../support/reservation-fixtures';

describe('Mode hors-ligne PWA (/offline et synchronisation)', () => {
  beforeEach(() => {
    cy.task('db:reset');
    cy.clearLocalStorage();

    cy.fixture('reservations.json').then((resData) => {
      const myReservations = withCurrentReservationDates(resData.myReservations);

      cy.intercept('GET', '/api/users/me', {
        statusCode: 200,
        body: resData.clientUser,
      }).as('getProfile');

      cy.intercept('GET', '/api/users/me/documents', {
        statusCode: 200,
        body: [],
      }).as('getDocuments');

      cy.intercept('GET', /\/api\/reservations\/me.*/, {
        statusCode: 200,
        body: {
          content: myReservations,
          totalElements: myReservations.length,
          totalPages: 1,
          size: 20,
          number: 0,
        },
      }).as('getMyReservations');

      cy.intercept('GET', '/api/push/status', {
        statusCode: 200,
        body: {
          subscribed: false,
          subscriptionCount: 0,
          optOut: false,
          unreadCount: 0,
          vapidPublicKey: '',
        },
      }).as('getPushStatus');
    });
  });

  it('affiche le bandeau hors-ligne, l’indicateur réseau et les réservations en cache sur /offline', () => {
    cy.loginAsClient();
    cy.visit('/my-reservations');
    cy.wait('@getMyReservations');

    // Vérifie l'indicateur réseau en ligne dans la navbar
    cy.get('[data-cy="network-status-indicator"]').should('be.visible').and('not.have.class', 'offline');

    // Simule le passage en mode hors-ligne (mode avion)
    cy.window().then((win) => {
      win.dispatchEvent(new Event('offline'));
    });

    // Bandeau "Mode hors-ligne" + indicateur réseau hors-ligne
    cy.get('[data-cy="offline-banner"]').should('be.visible');
    cy.get('[data-cy="network-status-indicator"]').should('have.class', 'offline');

    // Navigation vers la page /offline custom et consultation des réservations en cache
    cy.get('[data-cy="offline-banner-link"]').click();
    cy.url().should('include', '/offline');
    cy.get('[data-cy="offline-page"]').should('be.visible');
    cy.get('[data-cy="offline-cached-reservations"]').should('contain.text', 'LV-TEST01');

    // Retour en ligne : le bandeau hors-ligne disparaît et l'indicateur repasse en ligne
    cy.window().then((win) => {
      win.dispatchEvent(new Event('online'));
    });
    cy.get('[data-cy="offline-banner"]').should('not.exist');
    cy.get('[data-cy="network-status-indicator"]').should('not.have.class', 'offline');
  });
});
