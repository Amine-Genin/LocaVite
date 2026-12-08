# Guide de Durcissement Sécurité (Hardening) — LocaVite

Ce document décrit l'architecture et les mesures de durcissement appliquées à l'application **LocaVite** (Backend Spring Boot, Frontend Angular/Nginx, Base PostgreSQL, Conteneurs Docker, CI/CD et VPS/Kubernetes) conformément aux exigences **OWASP ASVS Niveau 2**.

---

## 1. Durcissement Applicatif (Spring Boot & Nginx)

### 1.1 En-têtes de sécurité HTTP
Configurés à la fois dans [`SecurityConfig.java`](../../backend/src/main/java/ma/locavite/auth/config/SecurityConfig.java), [`security-headers.conf`](../../frontend/nginx/security-headers.conf) et [`locavite-tls.conf`](../../infra/nginx/locavite-tls.conf) :

| En-tête | Valeur appliquée | Objectif |
|---|---|---|
| `Strict-Transport-Security` | `max-age=31536000; includeSubDomains; preload` | Impose HTTPS pendant 1 an (HSTS Preload) |
| `Content-Security-Policy` | API : `default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'`<br>SPA : `default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob: https:; font-src 'self' data:; connect-src 'self' https:; frame-ancestors 'none'; base-uri 'self'; form-action 'self'` | Prévient XSS, injection de scripts et clickjacking |
| `X-Frame-Options` | `DENY` | Bloque toute intégration en `<iframe>` |
| `X-Content-Type-Options` | `nosniff` | Empêche le MIME-sniffing |
| `Referrer-Policy` | `strict-origin-when-cross-origin` | Limite les fuites d'URL tierces |
| `Permissions-Policy` | `geolocation=(), microphone=(), camera=(), payment=(self)` | Restreint les API navigateur |

### 1.2 Rate limiting des endpoints sensibles
- **Application** : [`SensitiveEndpointRateLimitFilter`](../../backend/src/main/java/ma/locavite/common/security/SensitiveEndpointRateLimitFilter.java) + [`SensitiveEndpointRateLimiter`](../../backend/src/main/java/ma/locavite/common/security/SensitiveEndpointRateLimiter.java) (compteurs distribués Redis avec repli fenêtre glissante en mémoire) protègent `/api/auth/**` et `/api/payments/**` (en plus de `CmiWebhookFilter` à 10 req/min sur `/api/payments/cmi/webhook` et `ContactRateLimiter` à 5 req/min). Retourne `429 Too Many Requests` avec `Retry-After`.
- **Reverse Proxy Nginx** : zones `limit_req_zone` (`auth_limit` 20 r/m, `payment_limit` 20 r/m, `webhook_limit` 10 r/m).

### 1.3 Protection CSRF & CORS strict
- **CORS strict** : défini dans `SecurityConfig.corsConfigurationSource()` via `security.cors.allowed-origins` ([`SecurityHardeningProperties.java`](../../backend/src/main/java/ma/locavite/auth/config/SecurityHardeningProperties.java)). Aucun wildcard `*` avec `allowCredentials(true)`.
- **Protection CSRF en profondeur (y compris avec JWT en en-tête)** :
  - `CookieCsrfTokenRepository` émet le cookie `XSRF-TOKEN` (`SameSite=Strict`, `Secure=true` en HTTPS) via `GET /api/auth/csrf`.
  - Double-submit validé lorsqu'un cookie/en-tête `X-XSRF-TOKEN` est présent ou lorsque `security.csrf.strict-double-submit=true`.
  - [`CsrfOriginCheckFilter`](../../backend/src/main/java/ma/locavite/common/security/CsrfOriginCheckFilter.java) rejette (`403 Forbidden`) toute requête modificatrice (`POST`, `PUT`, `PATCH`, `DELETE`) provenant d'un `Origin`/`Referer` non autorisé (hors webhooks CMI signés HMAC-SHA512).

### 1.4 Validation stricte, gestion d'erreurs et logs sans fuite
- **Bean Validation** : `@Valid` appliqué sur tous les contrôleurs REST (dont `OcrController.analyzeByJson`) avec bornes `@NotBlank`, `@NotNull`, `@Email`, `@Pattern`, `@Positive`, `@Size`.
- **Erreurs sans fuite d'information** : [`GlobalExceptionHandler`](../../backend/src/main/java/ma/locavite/common/exception/GlobalExceptionHandler.java) et `server.error.include-*=never` retournent un message générique accompagné d'un identifiant de corrélation (`errorId`) pour les erreurs internes (`500`) et requêtes malformées (`400`), sans exposer de stacktrace, classe Java ni requête SQL.
- **Logs sans données sensibles** : [`SensitiveDataMaskingConverter`](../../backend/src/main/java/ma/locavite/common/logging/SensitiveDataMaskingConverter.java) configuré dans [`logback-spring.xml`](../../backend/src/main/resources/logback-spring.xml) masque automatiquement `Bearer <JWT>`, mots de passe, clés secrètes, `refreshToken`, `accessToken`, PAN, CVV et identifiants d'URL. `AuthService` masque également les adresses email dans ses logs applicatifs.
- **Actuator / Swagger** : en environnement staging/production (`application-staging.yml`), `/actuator/health` reste public pour les sondes tandis que `/actuator/**` exige le rôle `ADMIN` et Swagger UI est désactivé côté public (`SECURITY_SWAGGER_PUBLIC=false`, bloqué dans Nginx).

---

## 2. Durcissement Infrastructure & Conteneurs

### 2.1 TLS 1.3 obligatoire & Let's Encrypt auto-renouvelé
- [`infra/nginx/locavite-tls.conf`](../../infra/nginx/locavite-tls.conf) force `ssl_protocols TLSv1.3;`, désactive `ssl_session_tickets`, active l'OCSP Stapling et redirige HTTP (`80`) vers HTTPS (`443`) en conservant `/.well-known/acme-challenge/` pour Certbot.
- [`infra/security/vps-hardening.sh`](../../infra/security/vps-hardening.sh) installe Certbot avec hook de rechargement Nginx et active `certbot.timer` (`certbot renew --dry-run`).

### 2.2 Pare-feu, SSH & Détection d'intrusion (VPS)
Exécuté via [`infra/security/vps-hardening.sh`](../../infra/security/vps-hardening.sh) :
- **SSH par clé uniquement** : `/etc/ssh/sshd_config.d/99-locavite-hardening.conf` (`PasswordAuthentication no`, `PermitRootLogin no`, `AuthenticationMethods publickey`, `MaxAuthTries 3`).
- **Firewall UFW** : politique `default deny incoming`, uniquement ports `22/tcp` (rate-limité), `80/tcp` et `443/tcp`.
- **Fail2ban / CrowdSec** : prisons `sshd`, `nginx-http-auth`, `nginx-limit-req` et `locavite-auth` ([`locavite-jail.local`](../../infra/security/fail2ban/locavite-jail.local), [`locavite-auth.conf`](../../infra/security/fail2ban/locavite-auth.conf)) + bouncer CrowdSec.

### 2.3 Images Docker Alpine & Scan Trivy (0 Critical)
- Backend : `eclipse-temurin:21-jre-alpine` avec utilisateur non-root `locavite` ([`backend/Dockerfile`](../../backend/Dockerfile)).
- Frontend : `nginx:stable-alpine3.24` avec utilisateur non-root `nginx` ([`frontend/Dockerfile`](../../frontend/Dockerfile)).
- Staging Compose : `security_opt: ["no-new-privileges:true"]` ([`docker-compose.staging.yml`](../../infra/docker/docker-compose.staging.yml)).
- CI/CD : [`security-scan.yml`](../../.github/workflows/security-scan.yml), [`backend-ci.yml`](../../.github/workflows/backend-ci.yml) et [`deploy-staging.yml`](../../.github/workflows/deploy-staging.yml) exécutent `trivy image --severity HIGH,CRITICAL` et bloquent le build sur toute vulnérabilité `CRITICAL` (`exit-code: '1'`), complétés par un scan DAST OWASP ZAP (`zaproxy/action-baseline`).

### 2.4 Gestion des secrets (HashiCorp Vault & SealedSecrets)
- **Vault** : politique moindre privilège [`infra/vault/locavite-policy.hcl`](../../infra/vault/locavite-policy.hcl) et script de rotation [`infra/vault/rotate-secrets.sh`](../../infra/vault/rotate-secrets.sh) (rotation `JWT_SECRET`, `DB_PASSWORD`, `MINIO_SECRET_KEY`, `BACKUP_PASSPHRASE` avec période de chevauchement contrôlée).
- **Kubernetes** : modèle Bitnami `SealedSecret` + `Ingress` TLS 1.3 cert-manager dans [`infra/kubernetes/security/sealed-secrets-template.yaml`](../../infra/kubernetes/security/sealed-secrets-template.yaml).

---

## 3. Durcissement Base de Données (PostgreSQL 16)

- **Chiffrement au repos (TDE / volume chiffré)** : volumes PostgreSQL hébergés sur partition LUKS2/dm-crypt (AES-256-XTS) ou disque KMS managé avec clés stockées dans Vault/KMS (ou extension TDE PGEE / Percona TDE en environnement dédié).
- **Chiffrement en transit (TLS 1.3)** : [`infra/database/postgresql-tls.conf`](../../infra/database/postgresql-tls.conf) impose `ssl = on` et `ssl_min_protocol_version = 'TLSv1.3'` ; [`infra/database/pg_hba.conf`](../../infra/database/pg_hba.conf) refuse toute connexion non-TLS (`hostssl ... scram-sha-256`).
- **Privilèges minimaux** : [`infra/database/init-least-privilege.sql`](../../infra/database/init-least-privilege.sql) isole le rôle applicatif `locavite_app` (`NOSUPERUSER NOCREATEDB NOCREATEROLE`, uniquement `SELECT, INSERT, UPDATE, DELETE` et `USAGE` sur séquences) du rôle de migration `locavite_mig`.
- **Backups chiffrés** : [`infra/database/backup-encrypted.sh`](../../infra/database/backup-encrypted.sh) exécute `pg_dump` via TLS (`PGSSLMODE=verify-full`), compresse et chiffre en AES-256 (`gpg --cipher-algo AES256`), calcule l'empreinte SHA-256 et applique la rétention (30 jours).

---

## 4. Commandes de vérification & Validation CI

```bash
# Scan Trivy des images Docker
trivy image --severity HIGH,CRITICAL --ignore-unfixed locavite-backend:scan
trivy image --severity HIGH,CRITICAL --ignore-unfixed locavite-frontend:scan

# Vérification TLS 1.3 et Security Headers
nmap --script ssl-enum-ciphers -p 443 locavite.ma
curl -sI https://locavite.ma | grep -iE "strict-transport|content-security|x-frame|x-content-type|referrer-policy"

# Scan DAST OWASP ZAP (cible staging/prod)
docker run --rm -t ghcr.io/zaproxy/zaproxy:stable zap-baseline.py -t https://staging.locavite.ma -l WARN
```

---

## 5. Checklist OWASP ASVS v4.0 — Niveau 2

| Domaine ASVS | Exigence clé | Implémentation LocaVite | Statut |
|---|---|---|---|
| **V1 Architecture** | Séparation rôles DB/App, surface exposée minimale | `locavite_app` minimal, `/actuator` protégé, ports UFW `22/80/443` | ✅ Implémenté |
| **V2 Authentification** | Hachage fort, protection brute-force, politique mot de passe | BCrypt cost 12, `@Pattern` complexité, `SensitiveEndpointRateLimitFilter` + Fail2ban | ✅ Implémenté |
| **V3 Gestion de session** | Expiration JWT, révocation refresh token Redis | `JwtService` + `RefreshTokenService` Redis (rotation + logout) | ✅ Implémenté |
| **V4 Contrôle d'accès** | RBAC strict, CSRF protection même avec JWT header | `@EnableMethodSecurity`, `CookieCsrfTokenRepository` (`SameSite=Strict`) + `CsrfOriginCheckFilter` | ✅ Implémenté |
| **V5 Validation & Encodage** | Validation stricte entrées, limites upload | Bean Validation `@Valid` sur DTOs + bornes `@Size`, upload max 8 Mo | ✅ Implémenté |
| **V6 Cryptographie** | TLS 1.3, chiffrement au repos/backups, HMAC-SHA512 | Nginx/PG `TLSv1.3`, AES-256 backups, LUKS/KMS TDE, CMI HMAC-SHA512 | ✅ Implémenté |
| **V7 Erreurs & Journalisation** | Pas de fuite stacktrace ni secrets/PII dans logs | `GlobalExceptionHandler` avec `errorId`, `SensitiveDataMaskingConverter` Logback | ✅ Implémenté |
| **V8 Protection des données** | Sanitisation paiement/PII, stockage objet chiffré | `CmiDataSanitizer`, MinIO SSE-S3, masquage email logs | ✅ Implémenté |
| **V9 Communications** | HSTS preload, certificats auto-renouvelés, PG SSL | `locavite-tls.conf` (A+), Certbot timer, `pg_hba.conf` `hostssl` | ✅ Implémenté |
| **V13 API & Web Service** | CORS strict sans wildcard avec credentials, rate limits | `SecurityHardeningProperties` liste blanche explicite, 429 `Retry-After` | ✅ Implémenté |
| **V14 Configuration** | Images Alpine non-root, scan dépendances & conteneurs | Alpine JRE/Nginx non-root, Trivy 0 Critical, OWASP Dependency-Check, ZAP baseline | ✅ Implémenté |

> **Validation externe pré-production** : SSL Labs (`A+`), SecurityHeaders.com (`A`/`A+`) et OWASP ZAP (`0 High`) sont à exécuter sur l'URL publique staging/production une fois déployée sur le VPS avec DNS et Certbot actifs.
