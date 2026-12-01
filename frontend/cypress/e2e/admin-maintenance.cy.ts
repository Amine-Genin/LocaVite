describe('Gestion des maintenances (/admin/maintenance)', () => {
  let created = false;
  const dateOffset = (days: number): string => {
    const date = new Date();
    date.setDate(date.getDate() + days);
    return date.toISOString().slice(0, 10);
  };

  const vehicle = {
    id: 12,
    matricule: 'TEST-12',
    marque: 'Dacia',
    modele: 'Duster',
    annee: 2024,
    categorie: 'SUV',
    statut: 'PUBLISHED',
    ville: 'Rabat',
    localisationActuelle: 'Rabat',
    kilometrage: 24000,
    revenusMois: 0,
    revenusAnnee: 0,
    tauxOccupation: 0,
    agenceId: 1,
  };

  const item = {
    id: 8,
    vehicleId: 12,
    type: 'PREVENTIVE',
    dateDebut: dateOffset(5),
    dateFin: dateOffset(5),
    kilometrage: 25000,
    cout: 450,
    statut: 'PLANNED',
    documents: [],
    echeance: dateOffset(5),
  };

  beforeEach(() => {
    cy.clearLocalStorage();
    created = false;
    cy.intercept('GET', /\/api\/admin\/maintenances(\?.*)?$/, (request) => {
      const content = created
        ? [item, { ...item, id: 9, dateDebut: dateOffset(20), echeance: dateOffset(20) }]
        : [item];
      request.reply({
        statusCode: 200,
        body: { content, totalElements: content.length, totalPages: 1, size: 500, number: 0 },
      });
    }).as('getMaintenances');
    cy.intercept('GET', '/api/admin/fleet*', { statusCode: 200, body: [vehicle] }).as('getFleet');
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
    cy.get(`[data-date="${dateOffset(5)}"]`).should('contain.text', 'Dacia Duster');
  });

  it('creates a maintenance and refreshes the list and alert counts', () => {
    cy.intercept('POST', '/api/admin/maintenances', (request) => {
      created = true;
      request.reply({
        statusCode: 201,
        body: { ...item, id: 9, dateDebut: dateOffset(20), echeance: dateOffset(20) },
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
    cy.get('input[formcontrolname="dateDebut"]').type(dateOffset(20));
    cy.get('input[formcontrolname="kilometrage"]').clear().type('26000');
    cy.get('mat-dialog-container button[type="submit"]').click();
    cy.wait('@createMaintenance');
    cy.wait('@getMaintenances');
    cy.get('[data-testid="maintenance-alerts"]').should('contain.text', '2');
  });
});
