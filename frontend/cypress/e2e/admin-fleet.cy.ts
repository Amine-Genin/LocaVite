import { adminDateOffset } from '../support/admin-fixtures';

describe('Gestion de la flotte back-office (/admin/fleet)', () => {
  let mockFleet: any[] = [];
  let mockHistory: any[] = [];

  beforeEach(() => {
    cy.clearLocalStorage();

    cy.seedDatabase('admin-fleet.json').then((data: any) => {
      mockFleet = data.fleet.map((v: any) => ({
        ...v,
        prochaineReservation:
          v.prochaineReservationOffsetDays !== undefined
            ? adminDateOffset(v.prochaineReservationOffsetDays)
            : v.prochaineReservation,
      }));
      mockHistory = data.history;

      const mockReservations = {
        content: data.reservations.map((r: any) => ({
          ...r,
          dateDebut: adminDateOffset(r.dateDebutOffsetDays),
          dateFin: adminDateOffset(r.dateFinOffsetDays),
        })),
        totalElements: data.reservations.length,
        totalPages: 1,
        size: 200,
        number: 0,
      };

      cy.intercept('GET', /\/api\/admin\/fleet(\?.*)?$/, {
        statusCode: 200,
        body: mockFleet,
      }).as('getFleet');

      cy.intercept('GET', /\/api\/reservations(\?.*)?$/, {
        statusCode: 200,
        body: mockReservations,
      }).as('getReservations');
    });
  });

  it('protège la route /admin/fleet et refuse les clients non autorisés', () => {
    cy.loginAsClient();
    cy.visit('/admin/fleet');
    cy.url().should('not.include', '/admin/fleet');
  });

  it('affiche les statistiques KPI et le tableau de la flotte', () => {
    cy.loginAsAgence();
    cy.visit('/admin/fleet');
    cy.wait('@getFleet');

    cy.get('[data-testid="stat-total"]').should('contain.text', '3');
    cy.get('[data-testid="stat-available"]').should('contain.text', '1');
    cy.get('[data-testid="stat-rented"]').should('contain.text', '1');
    cy.get('[data-testid="stat-maintenance"]').should('contain.text', '1');

    cy.get('[data-testid="fleet-table"]').should('be.visible');
    cy.get('[data-testid="fleet-row-1"]').should('contain.text', 'Dacia Duster');
    cy.get('[data-testid="fleet-row-1"]').should('contain.text', '12345-A-1');
    cy.get('[data-testid="fleet-row-2"]').should('contain.text', 'Peugeot 208');
  });

  it('permet de basculer entre la vue tableau et la vue grille et de rechercher rapidement', () => {
    cy.loginAsAgence();
    cy.visit('/admin/fleet');
    cy.wait('@getFleet');

    cy.get('[data-testid="view-toggle-grid"]').click();
    cy.get('[data-testid="fleet-grid"]').should('be.visible');
    cy.get('[data-testid="fleet-card-1"]').should('contain.text', 'Dacia Duster');

    cy.get('[data-testid="fleet-search-input"]').type('Peugeot', { force: true });
    cy.get('[data-testid="fleet-card-2"]').should('be.visible');
    cy.get('[data-testid="fleet-card-1"]').should('not.exist');

    cy.get('[data-testid="view-toggle-table"]').click();
    cy.get('[data-testid="fleet-table"]').should('be.visible');
  });

  it('permet de changer le statut d’un véhicule et rafraîchit la flotte', () => {
    cy.loginAsAgence();
    cy.visit('/admin/fleet');
    cy.wait('@getFleet');

    const updatedFleet = mockFleet.map((v) =>
      v.id === 1 ? { ...v, statut: 'MAINTENANCE' } : v,
    );

    cy.intercept('PUT', '/api/admin/vehicles/1/status', {
      statusCode: 200,
      body: updatedFleet[0],
    }).as('updateStatus');

    cy.intercept('GET', /\/api\/admin\/fleet(\?.*)?$/, {
      statusCode: 200,
      body: updatedFleet,
    }).as('refreshFleet');

    cy.get('[data-testid="status-dropdown-1"]').click({ force: true });
    cy.get('[data-testid="status-option-1-MAINTENANCE"]').click({ force: true });

    cy.wait('@updateStatus').its('request.body').should('deep.include', { statut: 'MAINTENANCE' });
    cy.wait('@refreshFleet');
    cy.get('[data-testid="stat-maintenance"]').should('contain.text', '2');
  });

  it('ouvre la modale historique timeline d’un véhicule', () => {
    cy.intercept('GET', '/api/admin/vehicles/1/history', {
      statusCode: 200,
      body: mockHistory,
    }).as('getHistory');

    cy.loginAsAgence();
    cy.visit('/admin/fleet');
    cy.wait('@getFleet');

    cy.get('[data-testid="actions-menu-1"]').click({ force: true });
    cy.get('[data-testid="action-history-1"]').click({ force: true });

    cy.wait('@getHistory');
    cy.get('[data-testid="vehicle-history-modal"]').should('be.visible');
    cy.get('[data-testid="history-timeline-item"]').should('have.length', 2);
    cy.contains('Vidange complète et plaquettes de frein').should('be.visible');
    cy.get('[data-testid="history-close-btn"]').click();
    cy.get('[data-testid="vehicle-history-modal"]').should('not.exist');
  });

  it('affiche la vue calendrier globale Gantt et le filtre calendrier par véhicule', () => {
    cy.loginAsAgence();
    cy.visit('/admin/fleet');
    cy.wait('@getFleet');

    cy.get('[data-testid="view-toggle-calendar"]').click();
    cy.wait('@getReservations');

    cy.get('[data-testid="fleet-calendar"]').should('be.visible');
    cy.get('[data-testid="gantt-bar-101"]').should('be.visible');
    cy.get('[data-testid="gantt-bar-102"]').should('be.visible');

    // Retour tableau puis ouverture du calendrier filtré sur le véhicule 1
    cy.get('[data-testid="view-toggle-table"]').click({ force: true });
    cy.get('[data-testid="actions-menu-1"]').click({ force: true });
    cy.get('[data-testid="action-calendar-1"]').click({ force: true });

    cy.get('[data-testid="calendar-vehicle-filter"]').should('contain.text', 'Dacia Duster');
    cy.get('[data-testid="calendar-row-1"]').should('be.visible');
    cy.get('[data-testid="calendar-row-2"]').should('not.exist');
  });
});
