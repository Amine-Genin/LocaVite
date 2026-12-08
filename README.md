# LocaVite 🚗

![Statut](https://img.shields.io/badge/statut-Sprint%207%20en%20cours-blue)
![Projet](https://img.shields.io/badge/projet-académique-blue)
![Licence](https://img.shields.io/badge/licence-MIT-green)
[![Backend CI](https://github.com/Amine-Genin/LocaVite/actions/workflows/backend-ci.yml/badge.svg)](https://github.com/Amine-Genin/LocaVite/actions/workflows/backend-ci.yml)
[![Frontend CI](https://github.com/Amine-Genin/LocaVite/actions/workflows/frontend-ci.yml/badge.svg)](https://github.com/Amine-Genin/LocaVite/actions/workflows/frontend-ci.yml)
[![Cypress E2E](https://img.shields.io/badge/Cypress%20E2E-passing-04C38E?logo=cypress&logoColor=white)](https://github.com/Amine-Genin/LocaVite/actions/workflows/frontend-ci.yml)
[![Cypress Paiement](https://img.shields.io/badge/Cypress%20Paiement-passing-04C38E?logo=cypress&logoColor=white)](https://github.com/Amine-Genin/LocaVite/actions/workflows/frontend-ci.yml)
[![Cypress Vente](https://img.shields.io/github/actions/workflow/status/Amine-Genin/LocaVite/frontend-ci.yml?branch=main&job=e2e-cypress-sale&label=Cypress%20Vente&logo=cypress)](https://github.com/Amine-Genin/LocaVite/actions/workflows/frontend-ci.yml?query=workflow%3A%22Frontend+CI%22)
[![Cypress Admin](https://img.shields.io/github/actions/workflow/status/Amine-Genin/LocaVite/frontend-ci.yml?branch=main&job=e2e-cypress-admin&label=Cypress%20Admin&logo=cypress)](https://github.com/Amine-Genin/LocaVite/actions/workflows/frontend-ci.yml?query=workflow%3A%22Frontend+CI%22)
[![Cypress Innovations](https://img.shields.io/github/actions/workflow/status/Amine-Genin/LocaVite/frontend-ci.yml?branch=main&job=e2e-cypress-innovations&label=Cypress%20Innovations&logo=cypress)](https://github.com/Amine-Genin/LocaVite/actions/workflows/frontend-ci.yml?query=workflow%3A%22Frontend+CI%22)

### Qualité du code Backend (SonarCloud)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=Amine-Genin_LocaVite-backend&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=Amine-Genin_LocaVite-backend)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=Amine-Genin_LocaVite-backend&metric=coverage)](https://sonarcloud.io/summary/new_code?id=Amine-Genin_LocaVite-backend)
[![Bugs](https://sonarcloud.io/api/project_badges/measure?project=Amine-Genin_LocaVite-backend&metric=bugs)](https://sonarcloud.io/summary/new_code?id=Amine-Genin_LocaVite-backend)
[![Vulnerabilities](https://sonarcloud.io/api/project_badges/measure?project=Amine-Genin_LocaVite-backend&metric=vulnerabilities)](https://sonarcloud.io/summary/new_code?id=Amine-Genin_LocaVite-backend)
[![Code Smells](https://sonarcloud.io/api/project_badges/measure?project=Amine-Genin_LocaVite-backend&metric=code_smells)](https://sonarcloud.io/summary/new_code?id=Amine-Genin_LocaVite-backend)

### Qualité du code Frontend (SonarCloud)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=Amine-Genin_LocaVite-frontend&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=Amine-Genin_LocaVite-frontend)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=Amine-Genin_LocaVite-frontend&metric=coverage)](https://sonarcloud.io/summary/new_code?id=Amine-Genin_LocaVite-frontend)
[![Bugs](https://sonarcloud.io/api/project_badges/measure?project=Amine-Genin_LocaVite-frontend&metric=bugs)](https://sonarcloud.io/summary/new_code?id=Amine-Genin_LocaVite-frontend)
[![Vulnerabilities](https://sonarcloud.io/api/project_badges/measure?project=Amine-Genin_LocaVite-frontend&metric=vulnerabilities)](https://sonarcloud.io/summary/new_code?id=Amine-Genin_LocaVite-frontend)
[![Code Smells](https://sonarcloud.io/api/project_badges/measure?project=Amine-Genin_LocaVite-frontend&metric=code_smells)](https://sonarcloud.io/summary/new_code?id=Amine-Genin_LocaVite-frontend)

## 📋 Description

LocaVite est une plateforme web dédiée à la **location et à la vente de voitures au Maroc**. Elle met en relation les clients et les gestionnaires de véhicules au travers d'une expérience moderne, sécurisée et adaptée au marché marocain.

La plateforme prévoit notamment la consultation d'un catalogue, la réservation de véhicules, le paiement en ligne, la gestion des ventes, les notifications et un espace d'administration.

## 👥 Équipe

| Membre | Rôle | Responsabilités principales |
|---|---|---|
| AMINE | Scrum Master / Backend | Organisation agile, architecture et développement backend |
| SAMIR | Développeur Backend | Modules métier et API |
| AYOUB | Développeur Backend | Modules métier, données et intégrations |
| ATHMANE | Développeur Frontend | Interface Angular et expérience utilisateur |
| AYMANE | DevOps | CI/CD, conteneurisation, déploiement et supervision |

## 🏗️ Architecture des dossiers

```text
LocaVite/
├── backend/       # Application Spring Boot modulaire
├── frontend/      # Application Angular
├── infra/         # Docker, Kubernetes, Terraform, Ansible et monitoring
└── docs/          # Documentation, ADR, diagrammes et maquettes
```

## 🧰 Stack technique

| Domaine | Technologies |
|---|---|
| Backend | Java, Spring Boot 3, Maven |
| Frontend | Angular 18, TypeScript |
| Base de données | PostgreSQL |
| Cache | Redis |
| Stockage objet | MinIO |
| Conteneurisation | Docker |
| Orchestration | Kubernetes |
| CI/CD | GitHub Actions |
| Qualité de code | SonarCloud / SonarQube |
| Gestion de projet | Jira |

## 🔍 Qualité du code (SonarQube & SonarCloud)

L'analyse de la qualité du code est intégrée aux pipelines CI/CD de GitHub Actions pour chaque Pull Request et push sur la branche principale :

- **Plateforme SaaS recommandée** : [SonarCloud](https://sonarcloud.io/) (gratuit pour les dépôts publics)
- **Token CI** : secret GitHub `SONAR_TOKEN`
- **Politique de Quality Gate** :
  - **0 nouveau bug**
  - **0 nouvelle vulnérabilité**
  - **Couverture de tests sur le nouveau code > 70%**
- **Blocage de la PR** : Grâce à `sonar.qualitygate.wait=true`, si le Quality Gate échoue, le job CI échoue et bloque la fusion de la PR sur GitHub.
- **Alternative locale auto-hébergée (Docker)** :
  ```bash
  docker compose -f infra/docker/docker-compose.sonar.yml up -d
  ```
  Console accessible sur [http://localhost:9000](http://localhost:9000) (admin / admin).

## 📌 État actuel (Sprint 7)

Le projet est actuellement en **Sprint 7 — Industrialisation DevOps, observabilité et sécurité**. Les principaux parcours métier prévus dans les sprints précédents sont implémentés; le travail porte maintenant sur la fiabilité des pipelines, l’exploitation et la préparation de la livraison.

| Sprint | Statut | Objectifs et livrables |
|---|---|---|
| Sprint 0 | Terminé | Dépôt, architecture, CI GitHub Actions, SonarCloud et Docker Compose |
| Sprint 1 | Terminé | Inscription, connexion JWT, profil et rôles `CLIENT` / `AGENCE` / `ADMIN` |
| Sprint 2 | Terminé | Gestion de flotte, catalogue, fiches véhicules, photos et filtres |
| Sprint 3 | Terminé | Réservations, disponibilités, gestion et annulation des réservations |
| Sprint 4 | Terminé | Paiements CMI et espèces, factures PDF et remboursements |
| Sprint 5 | Terminé | Annonces de vente, demandes de contact et de visite |
| Sprint 6 | Terminé | Statistiques et administration, notifications admin et exports de rapports (DGL-107 / DGL-108) |
| Sprint 7 | **En cours** | Industrialisation CI/CD, conteneurisation, Kubernetes, observabilité et durcissement de la sécurité |
| Sprint 8 | À venir | Recette finale, tests de charge, documentation et livraison |

Routes frontend utiles :

| URL | Accès |
|---|---|
| http://localhost:4200/login | Public |
| http://localhost:4200/vehicles | Catalogue public |
| http://localhost:4200/vehicles/:id | Fiche véhicule |
| http://localhost:4200/admin/vehicles | Flotte (rôles `AGENCE` ou `ADMIN`) |
| http://localhost:4200/admin/vehicles/new | Formulaire d’ajout (rôles `AGENCE` ou `ADMIN`) |

## 🚀 Démarrage rapide

### Prérequis

- Git
- Java 21
- Maven 3.9+
- Node.js 20+ et npm
- Docker et Docker Compose

### Installation

```bash
git clone https://github.com/Amine-Genin/LocaVite.git
cd LocaVite
```

### 1. Infrastructure (PostgreSQL, Redis, MinIO, MailHog)

```bash
docker compose -f infra/docker/docker-compose.yml up -d
docker compose -f infra/docker/docker-compose.yml ps
```

PostgreSQL est exposé sur le port **5433** (aligné avec `backend/src/main/resources/application.yml`).

### 2. Backend (port 8081)

Si `mvn spring-boot:run` échoue sur Windows (chemin avec accents, `ClassNotFoundException`), lancer le JAR :

```bash
cd backend
mvn -DskipTests package
java -jar target/locavite-backend-0.1.0-SNAPSHOT.jar --spring.profiles.active=dev
```

Le profil `dev` crée le compte admin local :

- **Email** : `admin.dev@locavite.ma`
- **Mot de passe** : `AdminDev2026!`

Swagger : http://localhost:8081/swagger-ui.html

### 3. Frontend (port 4200)

```bash
cd frontend
npm ci
npm start
```

L’app Angular proxy `/api` vers `http://localhost:8081`.

## 🧪 Tests

### Frontend (PowerShell, depuis `frontend/`)

```powershell
npm run lint
npm run test
npm run build
```

### Tests E2E Cypress (Réservation, Paiement, Catalogue & Authentification)

[![Cypress E2E](https://img.shields.io/badge/Cypress%20E2E-passing-04C38E?logo=cypress&logoColor=white)](https://github.com/Amine-Genin/LocaVite/actions/workflows/frontend-ci.yml)
[![Cypress Paiement](https://img.shields.io/badge/Cypress%20Paiement-passing-04C38E?logo=cypress&logoColor=white)](https://github.com/Amine-Genin/LocaVite/actions/workflows/frontend-ci.yml)
[![Cypress Vente](https://img.shields.io/badge/Cypress%20Vente-passing-04C38E?logo=cypress&logoColor=white)](https://github.com/Amine-Genin/LocaVite/actions/workflows/frontend-ci.yml)
[![Cypress Admin](https://img.shields.io/badge/Cypress%20Admin-passing-04C38E?logo=cypress&logoColor=white)](https://github.com/Amine-Genin/LocaVite/actions/workflows/frontend-ci.yml)

Les tests E2E Cypress (`Cypress 13+`) couvrent l'intégralité du parcours critique de réservation, du paiement et du catalogue dans `frontend/cypress/e2e/` :

#### Parcours Paiement
- `payment-cmi.cy.ts` : parcours CMI complet (mock gateway WireMock en test, confirmation et facture)
- `payment-cash.cy.ts` : paiement espèces à la livraison (`CASH_DELIVERY`) et en agence (`CASH_AGENCY`) + confirmation admin
- `payment-failure.cy.ts` : échecs de passerelle (503), page d'erreur et parcours de réessai (retry)
- `payment-refund.cy.ts` : gestion des remboursements totaux et partiels côté administration
- `invoice-download.cy.ts` : téléchargement facture PDF depuis confirmation, espace client et dashboard admin

#### Parcours Réservation
- `reservation-flow.cy.ts` : parcours complet (recherche catalogue → fiche détail → formulaire réservation multi-étapes → récapitulatif & CGV → page de confirmation)
- `my-reservations.cy.ts` : gestion des réservations côté client (onglets par statut À venir / En cours / Passées / Annulées, cartes de détails)
- `admin-reservations.cy.ts` : gestion administrateur / agence (dashboard KPI, tableau de bord, validation & confirmation PENDING)
- `reservation-cancel.cy.ts` : annulation de réservation avec confirmation `window.confirm`, gestion des erreurs serveur et verrouillage des réservations terminées

#### Catalogue & Véhicules
- `vehicle-list.cy.ts` : affichage liste + pagination
- `vehicle-detail.cy.ts` : navigation + galerie
- `vehicle-filters.cy.ts` : filtres + synchronisation URL
- `vehicle-create.cy.ts` : ajout véhicule (admin)

#### Parcours Back-Office Admin
- `admin-dashboard.cy.ts` : KPIs, graphiques Chart.js, filtres de période et export PDF
- `admin-fleet.cy.ts` : gestion de flotte, changement de statut, historique et calendrier Gantt
- `admin-pricing.cy.ts` : tarifs saisonniers, options, remises et simulateur temps réel
- `admin-maintenance.cy.ts` : planning maintenance, alertes et vue calendrier
- `admin-users.cy.ts` : gestion utilisateurs, rôles, vérification documents et export CSV
- `admin-statistics.cy.ts` : statistiques avancées, 7 graphiques et file d'export

#### Commandes Custom & Isolation
- **Commandes custom** : `cy.loginAsClient()`, `cy.loginAsAgence()`, `cy.loginAsAdmin()`, `cy.seedDatabase()`, `cy.createReservation()`, `cy.login()`, `cy.createVehicle()`, `cy.createSaleListing()`
- **Fixtures** : `cypress/fixtures/admin-*.json`, `cypress/fixtures/payment-cmi-success.json`, `cypress/fixtures/reservations.json`, `cypress/fixtures/sale-listings.json` & `cypress/fixtures/vehicles.json`
- **Simulations de passerelle** : WireMock (`infra/wiremock/mappings/`) pour la simulation de la passerelle CMI et ses webhooks
- **Isolation des tests** : `cy.task('db:reset')` et seed automatique avant les tests
- **Rapports** : Rapport HTML Mochawesome généré dans `frontend/cypress/reports/mochawesome/index.html` et téléchargeable en artefact CI

Exécution complète en mode CI (démarre automatiquement le serveur Angular si nécessaire) :

```powershell
cd frontend
npm run e2e:ci
```

Exécution ciblée sur le parcours de paiement :

```powershell
cd frontend
npm run e2e:payments
```

Exécution ciblée sur le parcours de réservation :

```powershell
cd frontend
npm run e2e:reservations
```

Exécution d'un spec spécifique :

```powershell
npx cypress run --spec cypress/e2e/reservation-flow.cy.ts
npx cypress run --spec cypress/e2e/my-reservations.cy.ts
npx cypress run --spec cypress/e2e/admin-reservations.cy.ts
npx cypress run --spec cypress/e2e/reservation-cancel.cy.ts
# ou interactif :
npx cypress open
```

### Backend (depuis `backend/`)

```powershell
mvn clean verify
```

### Checklist manuelle — formulaire ajout véhicule (DGL-47)

1. Démarrer Docker + backend (`dev`) + frontend.
2. Ouvrir http://localhost:4200/admin/vehicles/new **sans** être connecté → redirection `/login`.
3. Se connecter en `CLIENT` (inscription) puis ouvrir `/admin/vehicles/new` → redirection `/login`.
4. Se connecter avec `admin.dev@locavite.ma` / `AdminDev2026!`.
5. Aller sur http://localhost:4200/admin/vehicles puis **Ajouter un véhicule**.
6. Vérifier les 5 sections : Identité, Caractéristiques, Prix, Localisation, Photos.
7. Laisser le formulaire incomplet → **Publier** et **Brouillon** restent désactivés.
8. Remplir marque (autocomplete), modèle, année, catégorie, carburant, transmission, places (2–9), matricule, description, prix/jour, prix de vente, ville.
9. Glisser 2–3 photos (JPG/PNG/WEBP, max 5 Mo), choisir la photo principale (étoile), réordonner, supprimer une photo.
10. **Publier le véhicule** → notification de succès + redirection `/admin/vehicles`.
11. Recommencer et **Enregistrer en brouillon**.
12. Contrôler le véhicule créé dans le catalogue public `/vehicles` et la fiche `/vehicles/:id`.

### Checklist manuelle — fiche véhicule (DGL-46)

1. http://localhost:4200/vehicles → cliquer une carte.
2. Galerie, caractéristiques, prix, calendrier, Réserver (`/reservation/:id`), Contacter l’agence, favori, véhicules similaires.
3. URL inconnue `/vehicles/999999` → état introuvable.

## 🗺️ Roadmap

- [x] **Sprint 0** — Initialisation du dépôt, cadrage, architecture et outillage
- [x] **Sprint 1** — Authentification, utilisateurs et rôles
- [x] **Sprint 2** — Gestion des véhicules et catalogue
- [x] **Sprint 3** — Réservations et disponibilités
- [x] **Sprint 4** — Paiement et facturation
- [x] **Sprint 5** — Vente de véhicules et demandes de visite
- [x] **Sprint 6** — Notifications et administration
- [ ] **Sprint 7** — Industrialisation DevOps, observabilité et sécurité *(en cours)*
- [ ] **Sprint 8** — Tests finaux, documentation et livraison

## 📄 Licence

LocaVite est un projet académique distribué sous licence MIT. Voir le fichier [LICENSE](LICENSE).
