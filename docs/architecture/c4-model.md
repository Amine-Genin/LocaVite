# Modèle C4

## Niveau 1 — Contexte

```mermaid
C4Context
title LocaVite - Diagramme de contexte

Person(client, "Client", "Recherche, réserve, paie et achète un véhicule")
Person(agent, "Agence / Agent", "Gère la flotte, les réservations et les paiements")
Person(admin, "Administrateur", "Gère utilisateurs, statistiques et configuration")

System(locavite, "LocaVite", "Plateforme de location et vente de voitures")

System_Ext(cmi, "CMI", "Passerelle de paiement marocaine")
System_Ext(twilio, "Twilio", "SMS et WhatsApp")
System_Ext(mail, "Serveur SMTP", "Courriels transactionnels")

Rel(client, locavite, "Utilise", "HTTPS")
Rel(agent, locavite, "Utilise", "HTTPS")
Rel(admin, locavite, "Administre", "HTTPS")
Rel(locavite, cmi, "Initiation et confirmation de paiement", "HTTPS/HMAC")
Rel(locavite, twilio, "Envoie notifications", "HTTPS")
Rel(locavite, mail, "Envoie courriels", "SMTP")
```

## Niveau 2 — Conteneurs

```mermaid
C4Container
title LocaVite - Diagramme des conteneurs

Person(user, "Utilisateur")

System_Boundary(locavite, "LocaVite") {
    Container(spa, "Application web", "Angular 20 / PWA", "Interface utilisateur, catalogue, réservation, paiement et administration")
    Container(api, "API backend", "Java 21 / Spring Boot", "Authentification, règles métier, API REST et intégrations")
    Container(ml, "Service de pricing", "Python / FastAPI", "Estimation du prix de véhicules d'occasion")
    ContainerDb(postgres, "Base relationnelle", "PostgreSQL 16", "Utilisateurs, véhicules, réservations, paiements et ventes")
    ContainerDb(redis, "Cache et sessions", "Redis 7", "Refresh tokens, cache, compteurs et rate limiting")
    ContainerDb(minio, "Stockage objet", "MinIO", "Photos, documents, contrats, factures et exports")
}

System_Ext(cmi, "CMI")
System_Ext(twilio, "Twilio")

Rel(user, spa, "Navigue", "HTTPS")
Rel(spa, api, "Appelle", "JSON/HTTPS")
Rel(api, postgres, "Lit et écrit", "JDBC")
Rel(api, redis, "Lit et écrit", "RESP")
Rel(api, minio, "Stocke et récupère", "S3")
Rel(api, ml, "Estime un prix", "JSON/HTTP")
Rel(api, cmi, "Initie paiements / reçoit webhooks", "HTTPS")
Rel(api, twilio, "Envoie notifications", "HTTPS")
```

## Niveau 3 — Composants backend

```mermaid
C4Component
title LocaVite API - Composants principaux

Container_Boundary(api, "Backend Spring Boot") {
    Component(auth, "Module Auth", "Spring Security / JWT", "Inscription, login, refresh, RBAC et CSRF")
    Component(fleet, "Module Catalogue & Flotte", "JPA / Services", "Marques, véhicules, photos et disponibilité")
    Component(reservation, "Module Réservation", "JPA / Services", "Devis, réservations, extensions, cautions et contrats")
    Component(payment, "Module Paiement", "Services / CMI", "Paiements, factures, avoirs et remboursements")
    Component(sale, "Module Vente", "JPA / Services", "Annonces, contacts, visites et historique")
    Component(admin, "Module Administration", "Services / exports", "Utilisateurs, statistiques, maintenance et audit")
    Component(innovation, "Modules Innovation", "OCR / ML / Chatbot / IoT", "Analyse documentaire, FAQ, recommandations et suivi")
    Component(infra, "Services transverses", "Redis / MinIO / Mail / Actuator", "Cache, stockage, notifications et santé")
}

Rel(auth, fleet, "Identifie et autorise")
Rel(reservation, fleet, "Vérifie disponibilité")
Rel(reservation, payment, "Déclenche paiement")
Rel(payment, infra, "Stocke factures et envoie notifications")
Rel(sale, innovation, "Utilise l'estimation ML")
Rel(admin, infra, "Exporte rapports et journalise")
```
