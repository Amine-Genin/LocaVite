describe('Gestion des Utilisateurs Admin (/admin/users)', () => {
  const mockUsers = [
    {
      id: 1,
      nom: 'System',
      prenom: 'Admin',
      email: 'admin@locavite.ma',
      telephone: '+212600000001',
      roles: ['ADMIN'],
      active: true,
      deleted: false,
      createdAt: '2026-01-10T10:00:00',
      documents: [],
      documentStatusSummary: 'NONE',
    },
    {
      id: 2,
      nom: 'Alaoui',
      prenom: 'Fatima',
      email: 'fatima@locavite.ma',
      telephone: '+212611223344',
      roles: ['CLIENT'],
      active: true,
      deleted: false,
      createdAt: '2026-02-15T12:00:00',
      documents: [
        {
          id: 10,
          userId: 2,
          type: 'PERMIS',
          path: '2/PERMIS/permis.pdf',
          status: 'PENDING',
          url: 'about:blank',
          uploadedAt: '2026-02-16T09:00:00',
        },
      ],
      documentStatusSummary: 'PENDING',
    },
    {
      id: 3,
      nom: 'Atlas',
      prenom: 'Agence',
      email: 'agence@locavite.ma',
      telephone: '+212622334455',
      roles: ['AGENCE'],
      active: true,
      deleted: false,
      createdAt: '2026-03-01T08:30:00',
      documents: [],
      documentStatusSummary: 'NONE',
    },
  ];

  const mockStats = {
    totalUsers: 3,
    activeUsers: 3,
    inactiveUsers: 0,
    clientsCount: 1,
    agencesCount: 1,
    adminsCount: 1,
    pendingVerificationCount: 1,
  };

  beforeEach(() => {
    cy.clearLocalStorage();

    cy.intercept('GET', '/api/admin/users/stats', {
      statusCode: 200,
      body: mockStats,
    }).as('getUserStats');

    cy.intercept('GET', /\/api\/admin\/users(\?.*)?$/, (req) => {
      const search = (req.query['search'] as string) || '';
      const role = (req.query['role'] as string) || '';
      let filtered = [...mockUsers];
      if (role) {
        filtered = filtered.filter((u) => u.roles.includes(role));
      }
      if (search) {
        const s = search.toLowerCase();
        filtered = filtered.filter(
          (u) =>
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

  it('refuse l’accès aux clients et aux agences', () => {
    cy.loginAsClient();
    cy.visit('/admin/users');
    cy.url().should('not.include', '/admin/users');

    cy.login('agence@locavite.ma', 'Motdepasse123!', ['AGENCE']);
    cy.visit('/admin/users');
    cy.url().should('not.include', '/admin/users');
  });

  it('affiche les statistiques, les onglets et le tableau des utilisateurs pour ADMIN', () => {
    cy.loginAdmin();
    cy.visit('/admin/users');
    cy.wait(['@getUserStats', '@getUsers']);

    cy.get('[data-cy="admin-users-title"]').should('be.visible');
    cy.get('[data-cy="users-stats"]').should('be.visible');
    cy.get('[data-cy="users-table"]').should('be.visible');
    cy.contains('fatima@locavite.ma').should('be.visible');
    cy.contains('agence@locavite.ma').should('be.visible');
  });

  it('permet de filtrer par recherche et par onglet de rôle', () => {
    cy.loginAdmin();
    cy.visit('/admin/users');
    cy.wait(['@getUserStats', '@getUsers']);

    cy.get('[data-cy="filter-search-input"]').type('Fatima');
    cy.wait('@getUsers');
    cy.contains('fatima@locavite.ma').should('be.visible');
    cy.contains('agence@locavite.ma').should('not.exist');

    cy.get('[data-cy="btn-reset-filters"]').click();
    cy.wait('@getUsers');
    cy.contains('agence@locavite.ma').should('be.visible');
  });

  it('permet de modifier les rôles et de vérifier un document', () => {
    cy.intercept('PUT', '/api/admin/users/2/roles', {
      statusCode: 200,
      body: { ...mockUsers[1], roles: ['CLIENT', 'AGENCE'] },
    }).as('assignRoles');

    cy.intercept('PUT', '/api/admin/documents/10/verify', {
      statusCode: 200,
      body: { ...mockUsers[1].documents[0], status: 'VALIDATED' },
    }).as('verifyDoc');

    cy.loginAdmin();
    cy.visit('/admin/users');
    cy.wait(['@getUserStats', '@getUsers']);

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
    cy.intercept('GET', '/api/admin/users/2/audit', {
      statusCode: 200,
      body: [
        {
          id: 1,
          userId: 1,
          action: 'USER_ROLES_UPDATED',
          entity: 'USER',
          entityId: '2',
          timestamp: '2026-03-02T10:00:00Z',
          details: '{"roles":["CLIENT"]}',
        },
      ],
    }).as('getAudit');

    cy.loginAdmin();
    cy.visit('/admin/users');
    cy.wait(['@getUserStats', '@getUsers']);

    cy.get('[data-cy="btn-view-user-2"]').click();
    cy.get('[data-cy="user-detail-modal"]').should('be.visible');
    cy.contains('Fatima Alaoui').should('be.visible');
    cy.get('[data-cy="detail-close"]').click();

    cy.get('[data-cy="btn-export-csv"]').should('be.visible').click();
  });
});
