# Modèle de données

## Source de vérité

Le schéma est géré par les migrations Flyway de `backend/src/main/resources/db/migration/`, de `V1` à `V40`. La persistance est validée par Hibernate JPA avec `spring.jpa.hibernate.ddl-auto=validate`.

## Diagramme entités-relations simplifié

```mermaid
erDiagram
    USERS ||--o{ USER_ROLES : possède
    ROLES ||--o{ USER_ROLES : attribue
    USERS ||--o{ DOCUMENTS : téléverse
    USERS ||--o{ RESERVATIONS : effectue
    USERS ||--o{ PAYMENTS : réalise
    USERS ||--o{ NOTIFICATION_LOGS : reçoit

    VEHICLES ||--o{ VEHICLE_PHOTOS : contient
    VEHICLES ||--o{ RESERVATIONS : est_réservé
    VEHICLES ||--o{ MAINTENANCES : nécessite
    VEHICLES ||--o{ VEHICLE_HISTORY : conserve
    VEHICLES ||--o{ IOT_DEVICES : équipe

    BRANDS ||--o{ VEHICLES : fabrique
    CATEGORIES ||--o{ VEHICLES : classe
    SEASONS ||--o{ SEASON_PRICES : définit

    RESERVATIONS ||--o{ RESERVATION_OPTIONS : inclut
    RESERVATIONS ||--o| RESERVATION_CONTRACTS : génère
    RESERVATIONS ||--o{ PAYMENTS : déclenche
    RESERVATIONS ||--o{ CAUTION_TRANSACTIONS : garantie
    RESERVATIONS ||--o{ RESERVATION_EXTENSIONS : prolonge

    PAYMENTS ||--o{ REFUNDS : rembourse
    PAYMENTS ||--o| INVOICES : facture

    VEHICLES ||--o{ SALE_LISTINGS : peut_devenir
    SALE_LISTINGS ||--o{ CONTACT_REQUESTS : reçoit
    SALE_LISTINGS ||--o{ VISIT_REQUESTS : planifie

    USERS {
        bigint id PK
        string nom
        string prenom
        string email UK
        string telephone
        string password
        string status
    }
    VEHICLES {
        bigint id PK
        bigint brand_id FK
        bigint category_id FK
        string matricule UK
        decimal price_per_day
        string status
    }
    RESERVATIONS {
        bigint id PK
        string code UK
        bigint user_id FK
        bigint vehicle_id FK
        date date_debut
        date date_fin
        decimal prix_total
        string statut
    }
    PAYMENTS {
        bigint id PK
        bigint reservation_id FK
        bigint user_id FK
        decimal amount
        string method
        string status
    }
```

## Agrégats métier principaux

### Identité

`users`, `roles`, `user_roles`, les documents justificatifs et les préférences constituent l'identité et les droits. Les rôles principaux sont `CLIENT`, `AGENCE`/`AGENT` et `ADMIN`.

### Flotte

`vehicles`, `brands`, `categories`, `vehicle_photos`, `vehicle_history`, `maintenances` et `fleet_status_history` décrivent le cycle de vie des véhicules.

### Réservation

`reservations`, `reservation_options`, `seasons`, `discounts`, `reservation_contracts`, `reservation_extensions` et `caution_transactions` couvrent le devis, la réservation, les conditions, les contrats et les cautions.

### Paiement

`payments`, `invoices`, `refunds`, `caution_transactions` et `webhook_events` enregistrent les paiements et interactions CMI.

### Vente

`sale_listings`, `contact_requests`, `visit_requests` et `vehicle_history` portent les annonces et leurs prospects.

### Exploitation

`audit_logs`, `admin_notifications`, `notification_logs`, `email_logs`, `push_subscriptions`, `idempotency_keys`, `ocr_results`, `faq_entries`, `vehicle_interactions` et les tables IoT assurent la traçabilité et les fonctions innovantes.

## Contraintes importantes

- les migrations utilisent des contraintes d'unicité, clés étrangères et listes autorisées ;
- les réservations conservent des contrôles de cohérence sur les dates et montants ;
- les suppressions restent explicites : cascade pour les liens dépendants, restriction pour les entités métier référencées ;
- les identifiants techniques sont majoritairement numériques (`BIGSERIAL`/`IDENTITY`) ;
- les dates métier sont distinctes des horodatages d'audit.
