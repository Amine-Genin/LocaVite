describe('Statistiques Avancées Admin (/admin/statistics)', () => {
  beforeEach(() => {
    cy.clearLocalStorage();

    cy.seedDatabase('admin-statistics.json').then((data: any) => {
      cy.intercept('GET', '/api/admin/stats/revenue*', {
        statusCode: 200,
        body: data.revenue,
      }).as('getRevenue');

      cy.intercept('GET', '/api/admin/stats/reservations*', {
        statusCode: 200,
        body: data.reservations,
      }).as('getReservations');

      cy.intercept('GET', '/api/admin/stats/vehicles/top*', {
        statusCode: 200,
        body: data.topVehicles,
      }).as('getTopVehicles');

      cy.intercept('GET', '/api/admin/stats/customers/top*', {
        statusCode: 200,
        body: data.topCustomers,
      }).as('getTopCustomers');

      cy.intercept('GET', '/api/admin/stats/occupancy*', {
        statusCode: 200,
        body: data.occupancy,
      }).as('getOccupancy');

      cy.intercept('GET', '/api/admin/stats/sales*', {
        statusCode: 200,
        body: data.sales,
      }).as('getSales');
    });
  });

  it('refuse l’accès aux clients et aux agences', () => {
    cy.loginAsClient();
    cy.visit('/admin/statistics');
    cy.url().should('not.include', '/admin/statistics');

    cy.login('agence@locavite.ma', 'Motdepasse123!', ['AGENCE']);
    cy.visit('/admin/statistics');
    cy.url().should('not.include', '/admin/statistics');
  });

  it('affiche les KPIs, les 7 graphiques, les tableaux et rafraîchit sur changement de période', () => {
    cy.loginAsAdmin();
    cy.visit('/admin/statistics');
    cy.wait(['@getRevenue', '@getReservations', '@getTopVehicles', '@getTopCustomers', '@getOccupancy', '@getSales']);

    cy.get('[data-cy="admin-statistics-page"]').should('be.visible');
    cy.get('[data-cy="stats-charts-grid"] canvas').should('have.length', 7);
    cy.get('[data-cy="revenue-by-vehicle-table"]').should('contain', 'Toyota RAV4 (2024)');
    cy.get('[data-cy="reservations-by-category-table"]').should('contain', 'SUV');

    cy.get('[data-cy="period-7d"]').click();
    cy.wait('@getRevenue');
    cy.get('[data-cy="kpi-revenue"]').should('be.visible');

    cy.get('[data-cy="stats-export-menu-btn"]').click();
    cy.intercept('GET', '/api/admin/export/statistics*', {
      statusCode: 202,
      body: { id: 1, status: 'PENDING', statusUrl: '/api/admin/export/jobs/1' },
    }).as('queueStatsExport');
    cy.get('[data-cy="export-csv-btn"]').click();
    cy.wait('@queueStatsExport');
    cy.contains('Export en cours').should('be.visible');
  });
});
