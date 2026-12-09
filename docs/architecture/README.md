# Architecture technique de LocaVite

## Vue d'ensemble

LocaVite est une plateforme web académique de location et de vente de voitures au Maroc. Le produit regroupe :

- l'authentification et les rôles `CLIENT`, `AGENCE`/`AGENT` et `ADMIN` ;
- le catalogue, les véhicules, les photos et les disponibilités ;
- les réservations, contrats, cautions, paiements et factures ;
- les annonces de vente, contacts et demandes de visite ;
- les statistiques, exports, notifications et audit ;
- l'OCR des documents d'identité ;
- le chatbot FAQ, les recommandations, les notifications push et le suivi IoT ;
- un service Python d'estimation du prix des véhicules d'occasion.

## Architecture retenue

Le backend est un **monolithe modulaire Spring Boot** organisé par domaines métier. Chaque domaine possède ses contrôleurs, services, modèles JPA, repositories et DTO internes. Le déploiement reste atomique, tout en préparant une extraction ultérieure de certains modules.

Le frontend est une application **Angular 20** en composants autonomes. Il communique avec le backend via HTTP REST et utilise un proxy local vers `http://localhost:8082`.

Les données principales sont stockées dans PostgreSQL. Redis gère les jetons de rafraîchissement, les compteurs et le cache. MinIO stocke les documents, photos, contrats, factures, historiques et exports. Le service ML FastAPI est indépendant du backend Java.

```mermaid
flowchart LR
    User[Utilisateur navigateur] --> Frontend[Frontend Angular]
    Frontend -->|HTTPS / REST| Backend[Backend Spring Boot]
    Backend --> PostgreSQL[(PostgreSQL)]
    Backend --> Redis[(Redis)]
    Backend --> MinIO[(MinIO)]
    Backend --> Mail[SMTP / MailHog]
    Backend --> CMI[Passerelle CMI]
    Backend --> ML[Service ML FastAPI]
    Backend --> Twilio[WhatsApp / SMS]
    Backend --> Push[Web Push]
```

## Stack

| Couche | Technologie | Rôle |
|---|---|---|
| Interface | Angular 20, TypeScript 5.8, Angular Material | SPA responsive, PWA et internationalisation |
| API | Java 21, Spring Boot 3.3.4 | API REST, sécurité, orchestration métier |
| Données | PostgreSQL 16, Flyway | Persistance transactionnelle et migrations |
| Cache | Redis 7 | Cache, refresh tokens, rate limiting |
| Stockage objet | MinIO | Documents, images, PDF et exports |
| IA/ML | Python, FastAPI, scikit-learn/XGBoost | Estimation du prix de vente |
| Paiement | CMI | Paiement en ligne au Maroc |
| Livraison | Docker, Docker Compose, Kubernetes/Helm | Packaging et déploiement |
| CI/CD | GitHub Actions, GHCR | Builds, tests, scans et staging |
| Qualité | Maven, npm, JUnit, JaCoCo, Jasmine, Cypress, SonarCloud | Qualité et automatisation |

## Modules backend

| Module | Responsabilités |
|---|---|
| `auth` | inscription, connexion, JWT, refresh tokens, CSRF |
| `user`/`document` | profil, préférences et justificatifs |
| `vehicle`/`catalog` | flotte, photos, recherche, disponibilité |
| `reservation` | devis, réservation, saisons, options, cautions, contrats |
| `payment` | paiements espèces/CMI, factures, avoirs, remboursements |
| `sale` | annonces de vente, contact, visite et historique |
| `admin` | utilisateurs, statistiques, maintenance, exports, notifications |
| `chatbot` | FAQ multilingue et escalade |
| `ocr` | extraction des données de documents |
| `recommendation` | favoris, véhicules similaires et historiques de recherche |
| `iot` | localisation, géofencing et alertes véhicules |
| `notification` | e-mail, SMS, WhatsApp et Web Push |
| `audit` | piste d'audit et événements sensibles |

## Principes transverses

- API REST versionnées par chemins `/api/...`, non par entêtes.
- Transactions applicatives aux frontières des services métier.
- Flyway comme source de vérité pour le schéma PostgreSQL.
- validation côté contrôleur et à la persistance.
- secrets externalisés par variables d'environnement ou Vault/Kubernetes.
- aucune donnée sensible dans les logs ou les réponses d'erreur.
- santé et observabilité exposées via Spring Actuator.
- dégradation contrôlée des intégrations externes (CMI, ML, WhatsApp).

## Navigation documentaire

- [Modèle C4](c4-model.md)
- [Modèle de données](data-model.md)
- [API REST](api.md)
- [Sécurité](security.md)
- [Décisions d'architecture](../adr/)
