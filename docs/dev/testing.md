# Stratégie de tests

## Pyramide

```mermaid
flowchart BT
    Unit[Tests unitaires] --> Integration[Tests d'intégration]
    Integration --> Component[Tests composants Angular]
    Component --> E2E[Tests E2E Cypress]
    E2E --> Manual[Recette manuelle]
```

## Backend

Le backend utilise JUnit, Spring Boot Test, Spring Security Test, Mockito et Testcontainers.

```powershell
cd backend
mvn clean verify
```

Les rapports sont disponibles sous `backend/target/site/jacoco/`.

Types attendus :

- services métier ;
- validations ;
- sécurité et rôles ;
- intégrations repositories ;
- contrôleurs REST ;
- migrations avec PostgreSQL ;
- idempotence et webhooks ;
- PDF, exports et fichiers.

## Frontend

Le frontend utilise Jasmine/Karma et Cypress.

```powershell
cd frontend
npm run lint
npm run test:ci
npm run build
```

Les tests unitaires doivent couvrir les guards, services, validateurs, pipelines HTTP et composants critiques.

## Cypress

```powershell
cd frontend
npm run e2e:ci
npm run e2e:payments
npm run e2e:reservations
npm run e2e:admin
npm run e2e:sale
npm run e2e:catalogue
npm run e2e:innovations
```

Avant les E2E, la base peut être réinitialisée et peuplée avec :

```powershell
npm run db:reset
```

Les scénarios couvrent notamment :

- authentification et profil ;
- recherche et fiche véhicule ;
- réservation et annulation ;
- paiement CMI, espèces, facture et remboursement ;
- vente, contact et visite ;
- administration, flotte, maintenance et utilisateurs ;
- OCR, chatbot, recommandations, push et mode hors ligne.

## Tests ML

```powershell
cd ml
pytest
```

Vérifier `/health`, `/ml/estimate` et `/ml/retrain` avec les tests du service.

## Qualité

- Quality Gate SonarCloud ;
- couverture JaCoCo ;
- aucune nouvelle vulnérabilité critique ;
- tests E2E des parcours critiques ;
- rapport Mochawesome conservé comme artefact CI.

## Recette manuelle

Pour chaque release, vérifier au minimum :

- les parcours principaux sur Chrome/Edge ;
- les rôles `CLIENT`, `AGENCE` et `ADMIN` ;
- mobile et bureau ;
- français, anglais et arabe ;
- les erreurs réseau et le mode hors ligne ;
- le téléchargement des PDF ;
- la sécurité des documents sensibles ;
- la restauration d'une sauvegarde récente.
