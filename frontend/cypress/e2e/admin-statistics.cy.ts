describe('Statistiques Avancées Admin (/admin/statistics)', () => {
  const mockRevenue = {
    from: '2026-05-01',
    to: '2026-05-30',
    groupBy: 'day',
    totalRevenue: 24500,
    transactionCount: 8,
    timeline: [
      { period: '2026-05-05', revenue: 10000, paymentCount: 3 },
      { period: '2026-05-15', revenue: 14500, paymentCount: 5 },
    ],
    byVehicle: [
      {
        vehicleId: 1,
        label: 'Toyota RAV4 (2024)',
        categoryName: 'SUV',
        revenue: 16500,
        reservationCount: 5,
      },
      {
        vehicleId: 2,
        label: 'Dacia Logan (2023)',
        categoryName: 'Citadine',
        revenue: 8000,
        reservationCount: 3,
      },
    ],
    byCategory: [
      { categoryId: 1, categoryName: 'SUV', revenue: 16500, reservationCount: 5 },
      { categoryId: 2, categoryName: 'Citadine', revenue: 8000, reservationCount: 3 },
    ],
    seasonality: {
      currentValue: 24500,
      previousYearValue: 18000,
      changeAmount: 6500,
      changePercentage: 36.11,
    },
  };

  beforeEach(() => {
    cy.clearLocalStorage();

    cy.intercept('GET', '/api/admin/stats/revenue*', {
      statusCode: 200,
      body: mockRevenue,
    }).as('getRevenue');

    cy.intercept('GET', '/api/admin/stats/reservations*', {
      statusCode: 200,
      body: {
        from: '2026-05-01',
        to: '2026-05-30',
        totalCount: 10,
        cancelledCount: 2,
        cancellationRate: 20,
        averageDurationDays: 4.5,
        byStatus: { PENDING: 1, CONFIRMED: 3, ACTIVE: 2, COMPLETED: 2, CANCELLED: 2 },
        seasonality: { currentValue: 10, previousYearValue: 8, changeAmount: 2, changePercentage: 25 },
      },
    }).as('getReservations');

    cy.intercept('GET', '/api/admin/stats/vehicles/top*', {
      statusCode: 200,
      body: [
        {
          vehicleId: 1,
          brand: 'Toyota',
          modele: 'RAV4',
          annee: 2024,
          categoryName: 'SUV',
          ville: 'Casablanca',
          reservationCount: 5,
          totalRevenue: 16500,
        },
        {
          vehicleId: 2,
          brand: 'Dacia',
          modele: 'Logan',
          annee: 2023,
          categoryName: 'Citadine',
          ville: 'Rabat',
          reservationCount: 3,
          totalRevenue: 8000,
        },
      ],
    }).as('getTopVehicles');

    cy.intercept('GET', '/api/admin/stats/customers/top*', {
      statusCode: 200,
      body: {
        limit: 5,
        totalCustomers: 32,
        activeCustomers: 14,
        newCustomersLast30Days: 6,
        topCustomers: [
          {
            userId: 10,
            fullName: 'Sara Alami',
            email: 'sara@locavite.ma',
            reservationCount: 4,
            totalSpent: 12000,
          },
        ],
      },
    }).as('getTopCustomers');

    cy.intercept('GET', '/api/admin/stats/occupancy*', {
      statusCode: 200,
      body: {
        from: '2026-05-01',
        to: '2026-05-30',
        periodDays: 30,
        vehicleCount: 5,
        globalOccupancyRate: 58.3,
        byVehicle: [],
        seasonality: { currentValue: 58.3, previousYearValue: 45, changeAmount: 13.3, changePercentage: 29.5 },
      },
    }).as('getOccupancy');

    cy.intercept('GET', '/api/admin/stats/sales*', {
      statusCode: 200,
      body: {
        from: '2026-05-01',
        to: '2026-05-30',
        totalListings: 6,
        activeListings: 4,
        soldCount: 2,
        totalSalesRevenue: 410000,
        averageSaleAmount: 205000,
        averageTimeToSellDays: 14,
        seasonality: {
          currentValue: 410000,
          previousYearValue: 300000,
          changeAmount: 110000,
          changePercentage: 36.67,
        },
      },
    }).as('getSales');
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
    cy.loginAdmin();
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
