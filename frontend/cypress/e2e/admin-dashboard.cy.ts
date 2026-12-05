import { adminDateOffset, adminIsoOffset } from '../support/admin-fixtures';

describe('Tableau de bord Back-Office Admin (/admin/dashboard)', () => {
  beforeEach(() => {
    cy.clearLocalStorage();

    cy.seedDatabase('admin-dashboard.json').then((data: any) => {
      const payments = data.payments.map((p: any) => ({
        ...p,
        createdAt: adminIsoOffset(p.createdAtOffsetDays),
      }));

      cy.intercept('GET', /\/api\/reservations(\?.*)?$/, {
        statusCode: 200,
        body: {
          content: data.reservations,
          totalElements: data.reservations.length,
          totalPages: 1,
          size: 500,
          number: 0,
        },
      }).as('getDashboardReservations');

      cy.intercept('GET', /\/api\/payments(\?.*)?$/, {
        statusCode: 200,
        body: {
          content: payments,
          totalElements: payments.length,
          totalPages: 1,
          size: 500,
          number: 0,
        },
      }).as('getDashboardPayments');

      cy.intercept('GET', /\/api\/vehicles(\?.*)?$/, {
        statusCode: 200,
        body: {
          content: data.vehicles,
          totalElements: data.vehicles.length,
          totalPages: 1,
          size: 500,
          number: 0,
        },
      }).as('getDashboardVehicles');

      cy.intercept('GET', /\/api\/sale-listings(\?.*)?$/, {
        statusCode: 200,
        body: {
          content: data.sales,
          totalElements: data.sales.length,
          totalPages: 1,
          size: 500,
          number: 0,
        },
      }).as('getDashboardSales');

      cy.intercept('GET', '/api/admin/contact-requests', {
        statusCode: 200,
        body: data.contacts,
      }).as('getDashboardContacts');
    });
  });

  const waitForDashboardApis = () =>
    cy.wait([
      '@getDashboardReservations',
      '@getDashboardPayments',
      '@getDashboardVehicles',
      '@getDashboardSales',
      '@getDashboardContacts',
    ]);

  it('protège la route /admin/dashboard et refuse un utilisateur CLIENT', () => {
    cy.loginAsClient();
    cy.visit('/admin/dashboard');
    cy.url().should('not.include', '/admin/dashboard');
  });

  it('affiche les 6 KPIs, les 5 graphiques et les tableaux récents pour ADMIN', () => {
    cy.loginAsAdmin();
    cy.visit('/admin/dashboard');
    waitForDashboardApis();

    cy.contains('h1', 'Vue d’ensemble').should('be.visible');

    // Vérification des 6 cartes KPI
    cy.get('.kpis article.kpi').should('have.length', 6);
    cy.get('.kpis article.kpi').eq(0).should('contain.text', '2,300');
    cy.get('.kpis article.kpi').eq(1).should('contain.text', '2');
    cy.get('.kpis article.kpi').eq(2).should('contain.text', '2').and('contain.text', '/ 4');
    cy.get('.kpis article.kpi').eq(3).should('contain.text', '25%');
    cy.get('.kpis article.kpi').eq(4).should('contain.text', '2');
    cy.get('.kpis article.kpi').eq(5).should('contain.text', '2');

    // Vérification des 5 graphiques Chart.js
    cy.get('.charts canvas').should('have.length', 5);
    cy.get('#revenue-chart').should('be.visible');
    cy.get('#status-chart').should('be.visible');
    cy.get('#category-chart').should('be.visible');
    cy.get('#top-chart').should('be.visible');
    cy.get('#occupancy-chart').should('be.visible');

    // Vérification des tableaux récents
    cy.get('.tables').should('contain.text', 'LV-DASH01');
    cy.get('.tables').should('contain.text', 'Ahmed Benali');
    cy.get('.tables').should('contain.text', 'Youssef Berrada');
  });

  it('met à jour les KPIs lors du changement de période et via la plage personnalisée', () => {
    cy.loginAsAdmin();
    cy.visit('/admin/dashboard');
    waitForDashboardApis();

    // Période 7 jours : seul le paiement de -2 jours (1400 MAD) reste inclus
    cy.contains('.periods button', '7j').click();
    waitForDashboardApis();
    cy.contains('.periods button', '7j').should('have.class', 'selected');
    cy.get('.kpis article.kpi').eq(0).should('contain.text', '1,400');

    // Plage personnalisée incluant les 60 derniers jours (tous les paiements: 3500 MAD)
    cy.get('.custom-period input[type="date"]').eq(0).type(adminDateOffset(-60));
    cy.get('.custom-period input[type="date"]').eq(1).type(adminDateOffset(1));
    cy.contains('.custom-period button', 'Appliquer').click();
    waitForDashboardApis();
    cy.get('.kpis article.kpi').eq(0).should('contain.text', '3,500');
  });

  it('déclenche l’impression PDF au clic sur Exporter PDF', () => {
    cy.loginAsAdmin();
    cy.visit('/admin/dashboard', {
      onBeforeLoad(win) {
        cy.stub(win, 'print').as('windowPrint');
      },
    });
    waitForDashboardApis();

    cy.get('button.export').click();
    cy.get('@windowPrint').should('have.been.calledOnce');
  });

  it('affiche un message d’erreur si le chargement des indicateurs échoue', () => {
    cy.intercept('GET', /\/api\/reservations(\?.*)?$/, {
      statusCode: 500,
      body: { message: 'Erreur serveur' },
    }).as('getDashboardReservationsFail');

    cy.loginAsAdmin();
    cy.visit('/admin/dashboard');
    cy.wait('@getDashboardReservationsFail');

    cy.get('p.error').should('contain.text', 'Impossible de charger les indicateurs.');
  });
});
