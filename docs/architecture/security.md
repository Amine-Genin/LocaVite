# Architecture de sécurité

## Modèle de confiance

```mermaid
flowchart TB
    Internet[Internet] --> Nginx[Nginx / TLS 1.3]
    Nginx --> Frontend[Frontend Angular]
    Nginx -->|/api| Backend[Spring Boot]
    Backend --> Auth[Spring Security + JWT]
    Auth --> RBAC[Contrôle RBAC]
    Backend --> AppDB[(Postgres)]
    Backend --> Cache[(Redis)]
    Backend --> Objects[(MinIO)]
    Backend --> CMI[CMI HMAC]
```

## Authentification et autorisations

- mots de passe hachés avec BCrypt ;
- JWT d'accès court et refresh tokens stockés/validés côté Redis ;
- rotation du refresh token et déconnexion avec révocation ;
- rôles `CLIENT`, `AGENCE`/`AGENT` et `ADMIN` ;
- contrôle des méthodes avec Spring Security ;
- limitation des tentatives d'authentification ;
- CSRF sur les opérations modificatrices et vérification d'origine ;
- CORS limité à une liste explicite d'origine.

## Protection API

- Bean Validation sur les DTO et paramètres ;
- limite d'upload HTTP à 8 Mo ;
- détection MIME/Tika des fichiers ;
- erreurs sans stacktrace ni exception exposée ;
- identifiant de corrélation pour les erreurs internes ;
- masquage des secrets, tokens, PII et données paiement dans les logs ;
- rate limiting applicatif avec Redis et repli mémoire ;
- HTTPS obligatoire configurable dans les profils staging/production.

## Secrets

Les secrets ne doivent pas être utilisés dans les commandes, fichiers versionnés ou captures. Les valeurs de développement sont isolées dans les fichiers `.env.example` et Compose. En production, utiliser HashiCorp Vault, les variables du gestionnaire CI ou les SealedSecrets Kubernetes.

Les catégories suivantes sont concernées :

- `JWT_SECRET`, secrets refresh ;
- mots de passe PostgreSQL, Redis et MinIO ;
- secrets CMI ;
- clés VAPID ;
- tokens Twilio ;
- clés GPG des sauvegardes.

## Paiement CMI

- initiation côté serveur ;
- signature HMAC-SHA512 ;
- validation des IP autorisées ;
- whitelist configurable ;
- HTTPS requis pour les webhooks ;
- filtrage par taux ;
- gestion des événements webhook avec idempotence ;
- aucune carte bancaire persistée dans PostgreSQL.

## Données et stockage

- PostgreSQL sur TLS avec rôle applicatif à privilèges minimum ;
- MinIO avec SSE activable et buckets séparés ;
- sauvegardes PostgreSQL, MinIO et Vault chiffrées ;
- exports chiffrés ou restreints aux administrateurs ;
- rétention et drill de restauration documentés.

## Infrastructure

- Nginx avec HSTS, CSP, X-Frame-Options et X-Content-Type-Options ;
- conteneurs exécutés avec utilisateurs non-root ;
- `no-new-privileges` dans staging ;
- ports réseau réduits, SSH par clé et UFW ;
- Fail2ban contre les attaques répétées ;
- Trivy, OWASP Dependency-Check, SonarCloud et ZAP dans la CI/CD.

## Surveillance sécurité

- `/actuator/health` public pour les sondes uniquement ;
- endpoints Actuator protégés pour l'administrateur ;
- alertes sur les signatures CMI invalides ;
- alertes sur IP non autorisée, rate limit et HTTP non chiffré ;
- alertes sur les backups échoués ou obsolètes.
