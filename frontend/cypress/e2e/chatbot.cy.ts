describe('Chatbot Widget Flottant (visiteur)', () => {
  beforeEach(() => {
    cy.task('db:reset');
    cy.clearLocalStorage();

    cy.intercept('GET', '/api/vehicles*', {
      statusCode: 200,
      body: { content: [], totalElements: 0, totalPages: 0, size: 12, number: 0 },
    });
    cy.intercept('GET', '/api/brands', { statusCode: 200, body: [] });
    cy.intercept('GET', '/api/categories', { statusCode: 200, body: [] });

    cy.fixture('chatbot-reply.json').then((replies) => {
      cy.intercept('POST', '/api/chatbot/message', (req) => {
        const msg = (req.body.message || '').toLowerCase();
        const template = msg.includes('document') ? replies.requiredDocuments : replies.bookingHowTo;
        req.reply({
          statusCode: 200,
          body: {
            ...template,
            sessionId: req.body.sessionId || template.sessionId,
          },
        });
      }).as('sendChatMessage');

      cy.intercept('POST', '/api/chatbot/escalate', {
        statusCode: 200,
        body: replies.escalation,
      }).as('escalateHuman');
    });
  });

  it('ouvre le widget, envoie un message, utilise un quick reply et persiste la session', () => {
    cy.visit('/vehicles');

    cy.get('[data-cy="chatbot-toggle-btn"]').should('be.visible').click();
    cy.get('[data-cy="chatbot-panel"]').should('be.visible');
    cy.get('[data-cy="chatbot-title"]').should('be.visible');

    cy.get('[data-cy="chatbot-input"]').type('Comment réserver ?', { force: true });
    cy.get('[data-cy="chatbot-send-btn"]').click();

    cy.wait('@sendChatMessage');
    cy.get('[data-cy="chatbot-messages"]').should(
      'contain',
      'Pour réserver un véhicule, choisissez vos dates dans le catalogue.',
    );

    cy.get('[data-cy="chatbot-quick-reply"]').first().click();
    cy.wait('@sendChatMessage');
    cy.get('[data-cy="chatbot-messages"]').should(
      'contain',
      'Vous devez fournir une CIN ou passeport et un permis valide.',
    );

    cy.window().then((win) => {
      const sessionId = win.localStorage.getItem('locavite_chatbot_session_id');
      expect(sessionId).to.be.a('string').and.not.be.empty;
      const historyRaw = win.localStorage.getItem(`locavite_chatbot_history_${sessionId}`);
      expect(historyRaw).to.contain('Comment réserver ?');
    });

    cy.get('[data-cy="chatbot-human-btn"]').click();
    cy.get('[data-cy="chatbot-human-email"]').type('visiteur@example.com', { force: true });
    cy.get('[data-cy="chatbot-human-submit"]').click();
    cy.wait('@escalateHuman');
    cy.get('[data-cy="chatbot-messages"]').should(
      'contain',
      'Votre demande a bien été transmise par email à notre agence.',
    );

    cy.get('[data-cy="chatbot-close-btn"]').click();
    cy.get('[data-cy="chatbot-panel"]').should('not.exist');
    cy.get('[data-cy="chatbot-toggle-btn"]').should('be.visible');
  });
});
