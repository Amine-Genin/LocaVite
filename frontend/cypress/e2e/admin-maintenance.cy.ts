import { adminDateOffset } from '../support/admin-fixtures';

describe('Gestion des maintenances (/admin/maintenance)', () => {
  let created = false;
  let item: any;

  beforeEach(() => {
    cy.clearLocalStorage();
    created = false;

    cy.seedDatabase('admin-maintenance.json').then((data: any) => {
      const targetDate = adminDateOffset(data.maintenanceItem.offsetDays);
      item = {
        ...data.maintenanceItem,
        dateDebut: targetDate,
        dateFin: targetDate,
        echeance: targetDate,
      };

      cy.intercept('GET', /\/api\/admin\/maintenances(\?.*)?$/, (request) => {
        const content = created
          ? [item, { ...item, id: 9, dateDebut: adminDateOffset(20), echeance: adminDateOffset(20) }]
          : [item];
        request.reply({
          statusCode: 200,
          body: { content, totalElements: content.length, totalPages: 1, size: 500, number: 0 },
        });
      }).as('getMaintenances');

      cy.intercept('GET', '/api/admin/fleet*', { statusCode: 200, body: [data.vehicle] }).as('getFleet');
    });
  });

  it('protects the page from client users', () => {
    cy.loginAsClient();
    cy.visit('/admin/maintenance');
    cy.url().should('not.include', '/admin/maintenance');
  });

  it('renders the maintenance table and the monthly calendar', () => {
    cy.loginAsAgence();
    cy.visit('/admin/maintenance');
    cy.wait('@getMaintenances');
    cy.wait('@getFleet');
    cy.get('[data-testid="maintenance-row-8"]').should('contain.text', 'Dacia Duster');
    cy.get('[data-testid="maintenance-alerts"]').should('contain.text', '1');

    cy.get('[data-testid="view-calendar"]').click();
    cy.get('[data-testid="maintenance-calendar"]').should('be.visible');
    cy.get(`[data-date="${adminDateOffset(5)}"]`).should('contain.text', 'Dacia Duster');
  });

  it('creates a maintenance and refreshes the list and alert counts', () => {
    cy.intercept('POST', '/api/admin/maintenances', (request) => {
      created = true;
      request.reply({
        statusCode: 201,
        body: { ...item, id: 9, dateDebut: adminDateOffset(20), echeance: adminDateOffset(20) },
      });
    }).as('createMaintenance');

    cy.loginAsAgence();
    cy.visit('/admin/maintenance');
    cy.wait('@getMaintenances');
    cy.wait('@getFleet');
    cy.get('[data-testid="new-maintenance"]').click();
    cy.get('mat-dialog-container').should('be.visible');
    cy.get('mat-dialog-container mat-select').first().click();
    cy.get('mat-option').contains('Dacia Duster').click();
    cy.get('mat-dialog-container mat-select').eq(1).click();
    cy.get('mat-option').contains('Préventive').click();
    cy.get('input[formcontrolname="dateDebut"]').type(adminDateOffset(20));
    cy.get('input[formcontrolname="kilometrage"]').clear().type('26000');
    cy.get('mat-dialog-container button[type="submit"]').click();
    cy.wait('@createMaintenance');
    cy.wait('@getMaintenances');
    cy.get('[data-testid="maintenance-alerts"]').should('contain.text', '2');
  });
});
