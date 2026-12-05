describe('Analyse OCR automatique des documents (/profile)', () => {
  const clientProfile = {
    id: 2,
    nom: 'Benali',
    prenom: 'Ahmed',
    email: 'ahmed.benali@locavite.ma',
    telephone: '0612345678',
    roles: ['CLIENT'],
    createdAt: '2026-01-15T10:00:00',
  };

  beforeEach(() => {
    cy.clearLocalStorage();
    cy.task('db:reset');

    cy.intercept('GET', '/api/users/me', {
      statusCode: 200,
      body: clientProfile,
    }).as('getProfile');

    cy.intercept('GET', '/api/users/me/documents', {
      statusCode: 200,
      body: [],
    }).as('getDocs');

    cy.loginAsClient();
  });

  const attachSampleDocument = (docType: 'cin' | 'permis', filename: string) => {
    cy.get(`[data-cy="doc-file-input-${docType}"]`).selectFile(
      {
        contents: Cypress.Buffer.from('fake-png-image-bytes'),
        fileName: filename,
        mimeType: 'image/png',
      },
      { force: true },
    );
  };

  it('upload CIN -> appel automatique OCR -> affiche champs pré-remplis, confiance et texte brut', () => {
    cy.intercept('POST', '/api/users/me/documents', {
      statusCode: 201,
      body: {
        id: 55,
        type: 'CIN',
        status: 'PENDING',
        url: 'http://minio/cin.png',
        uploadedAt: '2026-12-05T10:00:00',
      },
    }).as('uploadDoc');

    cy.intercept('POST', '/api/ocr/analyze', {
      statusCode: 200,
      body: {
        id: 101,
        documentId: 55,
        documentType: 'CIN',
        champs: {
          nom: 'BENALI',
          prenom: 'Ahmed',
          numeroCin: 'AB123456',
          dateNaissance: '1992-05-15',
          lieuNaissance: 'Casablanca',
          dateExpiration: '2032-08-20',
        },
        confiance: 0.94,
        texteBrut: 'ROYAUME DU MAROC\nCARTE NATIONALE\nAB123456\nBENALI Ahmed',
        verificationManuelleRequise: false,
        statutValidation: 'AUTO_VERIFIED',
        validationCroisee: {
          valide: true,
          correspondanceNom: true,
          correspondancePrenom: true,
          ecarts: [],
        },
        alertesFraude: [],
      },
    }).as('analyzeOcr');

    cy.visit('/profile');
    cy.wait(['@getProfile', '@getDocs']);

    attachSampleDocument('cin', 'cin-recto.png');

    cy.wait('@uploadDoc');
    cy.wait('@analyzeOcr');

    cy.get('[data-cy="ocr-result-card"]').should('be.visible');
    cy.get('[data-cy="ocr-confidence-chip"]').should('contain.text', '94%');
    cy.get('[data-cy="ocr-profile-comparison"]').should('contain.text', 'Informations confirmées');
    cy.get('[data-cy="ocr-field-numeroCin"]').should('have.value', 'AB123456');
    cy.get('[data-cy="ocr-field-nom"]').should('have.value', 'BENALI');
    cy.get('[data-cy="ocr-field-lieuNaissance"]').should('have.value', 'Casablanca');

    // Texte brut optionnel
    cy.get('[data-cy="ocr-raw-toggle"]').click({ force: true });
    cy.get('[data-cy="ocr-raw-text"]').should('be.visible').and('contain.text', 'AB123456');
  });

  it('permet la correction manuelle, signale un écart puis sauvegarde à la confirmation', () => {
    cy.intercept('POST', '/api/users/me/documents', {
      statusCode: 201,
      body: {
        id: 56,
        type: 'PERMIS',
        status: 'PENDING',
        url: 'http://minio/permis.png',
        uploadedAt: '2026-12-05T10:05:00',
      },
    }).as('uploadPermis');

    cy.intercept('POST', '/api/ocr/analyze', {
      statusCode: 200,
      body: {
        id: 102,
        documentId: 56,
        documentType: 'PERMIS',
        champs: {
          nom: 'BENALI',
          prenom: 'Karim',
          numeroPermis: '12/345678',
          categories: ['B'],
          dateDelivrance: '2020-03-10',
          dateExpiration: '2030-03-10',
        },
        confiance: 0.78,
        texteBrut: 'PERMIS DE CONDUIRE\n12/345678',
        verificationManuelleRequise: false,
        statutValidation: 'AUTO_VERIFIED',
        validationCroisee: {
          valide: false,
          correspondanceNom: true,
          correspondancePrenom: false,
          ecarts: ['Écart sur le prénom'],
        },
        alertesFraude: [],
      },
    }).as('analyzePermis');

    cy.intercept('PUT', '/api/users/me', {
      statusCode: 200,
      body: { ...clientProfile, prenom: 'Ahmed' },
    }).as('updateProfile');

    cy.visit('/profile');
    cy.wait(['@getProfile', '@getDocs']);

    attachSampleDocument('permis', 'permis.png');
    cy.wait(['@uploadPermis', '@analyzePermis']);

    cy.get('[data-cy="ocr-profile-comparison"]').should('contain.text', 'Veuillez vérifier');

    // Correction manuelle du prénom extrait
    cy.get('[data-cy="ocr-field-prenom"]').clear({ force: true }).type('Ahmed', { force: true });
    cy.get('[data-cy="ocr-profile-comparison"]').should('contain.text', 'Informations confirmées');

    cy.get('[data-cy="ocr-confirm-btn"]').click({ force: true });
    cy.wait('@updateProfile').its('request.body').should('deep.include', {
      nom: 'BENALI',
      prenom: 'Ahmed',
    });
    cy.get('[data-cy="ocr-confirmed-pill"]').should('be.visible');
  });

  it('affiche un avertissement "Vérification manuelle nécessaire" si la confiance est basse', () => {
    cy.intercept('POST', '/api/users/me/documents', {
      statusCode: 201,
      body: {
        id: 57,
        type: 'CIN',
        status: 'PENDING',
        url: 'http://minio/cin-flou.png',
        uploadedAt: '2026-12-05T10:10:00',
      },
    }).as('uploadBlurry');

    cy.intercept('POST', '/api/ocr/analyze', {
      statusCode: 200,
      body: {
        id: 103,
        documentId: 57,
        documentType: 'CIN',
        champs: { nom: 'BENALI', numeroCin: 'AB123456' },
        confiance: 0.49,
        texteBrut: 'AB123456',
        verificationManuelleRequise: true,
        statutValidation: 'MANUAL_REVIEW_REQUIRED',
        alertesFraude: [],
      },
    }).as('analyzeBlurry');

    cy.visit('/profile');
    cy.wait(['@getProfile', '@getDocs']);

    attachSampleDocument('cin', 'cin-flou.png');
    cy.wait(['@uploadBlurry', '@analyzeBlurry']);

    cy.get('[data-cy="ocr-confidence-chip"]').should('contain.text', '49%');
    cy.get('[data-cy="ocr-manual-warning"]').should('be.visible').and('contain.text', 'Vérification manuelle nécessaire');
  });

  it('affiche un message d’erreur clair lorsque le document est illisible (422)', () => {
    cy.intercept('POST', '/api/users/me/documents', {
      statusCode: 201,
      body: {
        id: 58,
        type: 'CIN',
        status: 'PENDING',
        url: 'http://minio/illisible.png',
        uploadedAt: '2026-12-05T10:15:00',
      },
    }).as('uploadUnreadable');

    cy.intercept('POST', '/api/ocr/analyze', {
      statusCode: 422,
      body: { message: 'Document non reconnu ou illisible.' },
    }).as('analyzeError');

    cy.visit('/profile');
    cy.wait(['@getProfile', '@getDocs']);

    attachSampleDocument('cin', 'illisible.png');
    cy.wait(['@uploadUnreadable', '@analyzeError']);

    cy.get('[data-cy="ocr-error"]').should('be.visible').and('contain.text', 'Document non reconnu ou illisible.');
  });
});
