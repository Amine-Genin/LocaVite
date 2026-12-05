describe('Gestion des Utilisateurs Admin (/admin/users)', () => {
  let usersFixture: any;

  beforeEach(() => {
    cy.clearLocalStorage();

    cy.seedDatabase('admin-users.json').then((data: any) => {
      usersFixture = data;

      cy.intercept('GET', '/api/admin/users/stats', {
        statusCode: 200,
        body: data.stats,
      }).as('getUserStats');

      cy.intercept('GET', /\/api\/admin\/users(\?.*)?$/, (req) => {
        const search = (req.query['search'] as string) || '';
        const role = (req.query['role'] as string) || '';
        let filtered = [...data.users];
        if (role) {
          filtered = filtered.filter((u: any) => u.roles.includes(role));
        }
        if (search) {
          const s = search.toLowerCase();
          filtered = filtered.filter(
            (u: any) =>
              u.nom.toLowerCase().includes(s) ||
              u.prenom.toLowerCase().includes(s) ||
              u.email.toLowerCase().includes(s),
          );
        }
        req.reply({
          statusCode: 200,
          body: {
            content: filtered,
            totalElements: filtered.length,
            totalPages: 1,
            size: 10,
            number: 0,
          },
        });
      }).as('getUsers');
    });
  });

  it('refuse l’accès aux clients et aux agences', () => {
    cy.loginAsClient();
    cy.visit('/admin/users');
    cy.url().should('not.include', '/admin/users');

    cy.login('agence@locavite.ma', 'Motdepasse123!', ['AGENCE']);
    cy.visit('/admin/users');
    cy.url().should('not.include', '/admin/users');
  });

  it('affiche les statistiques, les onglets et le tableau des utilisateurs pour ADMIN', () => {
    cy.loginAsAdmin();
    cy.visit('/admin/users');
    cy.wait(['@getUserStats', '@getUsers']);

    cy.get('[data-cy="admin-users-title"]').should('be.visible');
    cy.get('[data-cy="users-stats"]').should('be.visible');
    cy.get('[data-cy="users-table"]').should('be.visible');
    cy.contains('fatima@locavite.ma').should('be.visible');
    cy.contains('agence@locavite.ma').should('be.visible');
  });

  it('permet de filtrer par recherche et par onglet de rôle', () => {
    cy.loginAsAdmin();
    cy.visit('/admin/users');
    cy.wait(['@getUserStats', '@getUsers']);

    cy.get('[data-cy="filter-search-input"]').type('Fatima', { force: true });
    cy.wait('@getUsers');
    cy.contains('fatima@locavite.ma').should('be.visible');
    cy.contains('agence@locavite.ma').should('not.exist');

    cy.get('[data-cy="btn-reset-filters"]').click({ force: true });
    cy.wait('@getUsers');
    cy.contains('agence@locavite.ma').should('be.visible');
  });

  it('permet de modifier les rôles et de vérifier un document', () => {
    cy.loginAsAdmin();
    cy.visit('/admin/users');
    cy.wait(['@getUserStats', '@getUsers']);

    cy.intercept('PUT', '/api/admin/users/2/roles', {
      statusCode: 200,
      body: { ...usersFixture.users[1], roles: ['CLIENT', 'AGENCE'] },
    }).as('assignRoles');

    cy.intercept('PUT', '/api/admin/documents/10/verify', {
      statusCode: 200,
      body: { ...usersFixture.users[1].documents[0], status: 'VALIDATED' },
    }).as('verifyDoc');

    // Changement de rôle
    cy.get('[data-cy="btn-edit-roles-2"]').click();
    cy.get('[data-cy="role-change-modal"]').should('be.visible');
    cy.get('[data-cy="role-option-AGENCE"] input[type="checkbox"]').check({ force: true });
    cy.get('[data-cy="btn-save-role"]').click();
    cy.wait('@assignRoles');

    // Vérification document
    cy.get('[data-cy="btn-verify-docs-2"]').click();
    cy.get('[data-cy="document-viewer-modal"]').should('be.visible');
    cy.get('[data-cy="btn-validate-doc"]').click();
    cy.wait('@verifyDoc');
    cy.get('[data-cy="btn-close-viewer"]').click();
  });

  it('permet d’exporter la liste en CSV et de consulter le détail + historique', () => {
    cy.loginAsAdmin();
    cy.visit('/admin/users');
    cy.wait(['@getUserStats', '@getUsers']);

    cy.intercept('GET', '/api/admin/users/2/audit', {
      statusCode: 200,
      body: usersFixture.auditLogs,
    }).as('getAudit');

    cy.get('[data-cy="btn-view-user-2"]').click({ force: true });
    cy.get('[data-cy="user-detail-modal"]').should('be.visible').and('contain.text', 'Fatima Alaoui');
    cy.get('[data-cy="detail-close"]').click({ force: true });

    cy.get('[data-cy="btn-export-csv"]').should('be.visible').click({ force: true });
  });
});
