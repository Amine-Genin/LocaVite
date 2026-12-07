describe('Recommandations personnalisées & véhicules similaires', () => {
  beforeEach(() => {
    cy.task('db:reset');
    cy.clearLocalStorage();

    cy.fixture('recommendations.json').then((recData) => {
      cy.intercept('GET', '/api/brands', { statusCode: 200, body: [] });
      cy.intercept('GET', '/api/categories', { statusCode: 200, body: [] });
      cy.intercept('GET', '/api/push/status', {
        statusCode: 200,
        body: {
          subscribed: false,
          subscriptionCount: 0,
          optOut: false,
          unreadCount: 0,
          vapidPublicKey: '',
        },
      });

      cy.intercept('GET', /\/api\/vehicles(\?.*)?$/, {
        statusCode: 200,
        body: {
          content: recData.recommended,
          totalElements: recData.recommended.length,
          totalPages: 1,
          size: 12,
          number: 0,
        },
      }).as('getVehicles');

      cy.intercept('GET', '/api/recommendations/vehicles*', {
        statusCode: 200,
        body: recData.recommended,
      }).as('getRecommendations');

      cy.intercept('GET', '/api/vehicles/901', {
        statusCode: 200,
        body: recData.recommended[0],
      }).as('getVehicleDetail');

      cy.intercept('GET', '/api/recommendations/similar/901*', {
        statusCode: 200,
        body: recData.similar,
      }).as('getSimilarVehicles');

      cy.intercept('PUT', '/api/recommendations/favorites/901*', {
        statusCode: 204,
        body: null,
      }).as('toggleFavorite');
    });
  });

  it('affiche les véhicules recommandés sur le catalogue et les véhicules similaires sur la fiche détail', () => {
    cy.loginAsClient();
    cy.visit('/vehicles');

    cy.wait(['@getVehicles', '@getRecommendations']);

    cy.get('[data-cy="recommended-vehicles"]').should('be.visible');
    cy.get('[data-cy="recommended-vehicles"]').should('contain.text', 'Duster');
    cy.get('[data-cy="recommended-vehicles"]').should('contain.text', 'Clio 5');

    // Navigation vers la fiche détail pour vérifier les véhicules similaires + favori
    cy.visit('/vehicles/901');
    cy.wait(['@getVehicleDetail', '@getSimilarVehicles']);

    cy.get('[data-cy="similar-vehicles"]').should('be.visible');
    cy.get('[data-cy="similar-vehicles"]').should('contain.text', '208');

    cy.get('[data-cy="action-card"] [data-cy="favorite-btn"]').click();
    cy.wait('@toggleFavorite').its('request.url').should('include', 'favorite=true');
  });
});
