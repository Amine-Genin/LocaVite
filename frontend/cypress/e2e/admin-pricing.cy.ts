describe('Configuration des tarifs saisonniers et options (/admin/pricing)', () => {
  let pricingFixture: any;

  beforeEach(() => {
    cy.clearLocalStorage();

    cy.seedDatabase('admin-pricing.json').then((data: any) => {
      pricingFixture = data;

      cy.intercept('GET', '/api/admin/seasons', { statusCode: 200, body: data.seasons }).as('getSeasons');
      cy.intercept('GET', '/api/admin/options', { statusCode: 200, body: data.options }).as('getOptions');
      cy.intercept('GET', '/api/admin/discounts', { statusCode: 200, body: data.discounts }).as('getDiscounts');
      cy.intercept('GET', /\/api\/vehicles(\?.*)?$/, { statusCode: 200, body: data.vehiclesPage }).as('getVehicles');
      cy.intercept('POST', '/api/admin/pricing/simulate', {
        statusCode: 200,
        body: data.simulation,
      }).as('simulatePrice');
    });
  });

  it('protège la route /admin/pricing et refuse un utilisateur CLIENT', () => {
    cy.loginAsClient();
    cy.visit('/admin/pricing');
    cy.url().should('not.include', '/admin/pricing');
  });

  it('affiche les onglets Saisons, Options, Remises et l’aperçu calendrier annuel', () => {
    cy.loginAsAdmin();
    cy.visit('/admin/pricing');
    cy.wait(['@getSeasons', '@getOptions', '@getDiscounts']);

    cy.get('[data-testid="seasons-table"]').should('contain.text', 'Haute saison été');
    cy.get('[data-testid="annual-calendar"]').should('be.visible');

    cy.contains('.mdc-tab', 'Options').click();
    cy.get('[data-testid="options-table"]').should('contain.text', 'GPS Navigation');

    cy.contains('.mdc-tab', 'Remises').click();
    cy.get('[data-testid="discounts-table"]').should('contain.text', 'ETE2026');
  });

  it('valide le chevauchement côté client et crée une nouvelle saison avec mise à jour du tableau', () => {
    cy.loginAsAdmin();
    cy.visit('/admin/pricing');
    cy.wait(['@getSeasons', '@getOptions', '@getDiscounts']);

    cy.intercept('POST', '/api/admin/seasons', {
      statusCode: 201,
      body: pricingFixture.createdSeason,
    }).as('createSeason');

    cy.get('[data-testid="add-season-btn"]').click();
    cy.get('[data-testid="season-form-modal"]').should('be.visible');

    cy.get('[data-testid="season-nom-input"]').type('Pic Août', { force: true });
    cy.get('[data-testid="season-start-input"]').type('8/1/2026', { force: true }).blur();
    cy.get('[data-testid="season-end-input"]').type('8/20/2026', { force: true }).blur();
    cy.get('[data-testid="season-coeff-input"]').clear({ force: true }).type('1.9', { force: true });
    cy.get('[data-testid="season-priority-input"]').clear({ force: true }).type('3', { force: true });

    // Même priorité + chevauchement -> bloqué côté client
    cy.get('[data-testid="season-overlap-error"]').should('be.visible');
    cy.get('[data-testid="season-submit-btn"]').should('be.disabled');

    // Priorité distincte -> autorisé
    cy.get('[data-testid="season-priority-input"]').clear({ force: true }).type('4', { force: true });
    cy.get('[data-testid="season-overlap-error"]').should('not.exist');

    cy.intercept('GET', '/api/admin/seasons', {
      statusCode: 200,
      body: [...pricingFixture.seasons, pricingFixture.createdSeason],
    }).as('refreshSeasons');

    cy.get('[data-testid="season-submit-btn"]').should('not.be.disabled').click();
    cy.wait('@createSeason');
    cy.wait('@refreshSeasons');
    cy.get('[data-testid="seasons-table"]').should('contain.text', 'Pic Août');
  });

  it('permet de basculer le statut actif d’une option et simule le prix en temps réel', () => {
    cy.loginAsAdmin();
    cy.visit('/admin/pricing');
    cy.wait(['@getSeasons', '@getOptions', '@getDiscounts', '@simulatePrice']);

    cy.intercept('PUT', '/api/admin/options/1', {
      statusCode: 200,
      body: { ...pricingFixture.options[0], actif: false },
    }).as('toggleOption');

    // Vérifier le simulateur de prix
    cy.get('[data-testid="sim-total"]').should('contain.text', '6,120.00 MAD');
    cy.get('[data-testid="sim-option-GPS"] input[type="checkbox"]').check({ force: true });
    cy.wait('@simulatePrice');

    // Basculer une option dans l'onglet Options
    cy.contains('.mdc-tab', 'Options').click();
    cy.get('[data-testid="option-toggle-1"] button[role="switch"]').click({ force: true });
    cy.wait('@toggleOption');
  });
});
