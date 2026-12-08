<<<<<<< Updated upstream
# 🛡️ Sécurité Applicative & DAST — OWASP ZAP (LocaVite)

Ce document décrit l'intégration d'**OWASP ZAP (`ghcr.io/zaproxy/zaproxy:stable`)** dans la chaîne CI/CD de **LocaVite**, la couverture de l'**OWASP Top 10**, les corrections appliquées et la liste des alertes **Medium** documentées et acceptées.

---

## 🔄 Architecture CI/CD (GitHub Actions)

Le workflow [`.github/workflows/owasp-zap.yml`](../../.github/workflows/owasp-zap.yml) orchestre deux niveaux d'analyse DAST :

| Déclencheur | Action GitHub | Mode | Comportement CI |
|---|---|---|---|
| **Chaque Pull Request** (`main`, `develop`) | `zaproxy/action-baseline@v0.14.0` | **Baseline Scan** (spider + analyse passive) | **Bloque le merge** si une alerte `High` ou `Critical` est détectée (`fail_action: true` + [`check-zap-report.py`](../../infra/security/check-zap-report.py)) |
| **Hebdomadaire** (`cron: 0 3 * * 0`) & manuel | `zaproxy/action-full-scan@v0.12.0` | **Full Scan** (spider Ajax + active scan A01–A10) | **Échec du pipeline** si `High` / `Critical`, archivage complet des rapports |

Les rapports générés (HTML et JSON) sont archivés dans `infra/security/zap-reports/` et publiés en tant qu'artefacts GitHub Actions (`owasp-zap-reports`, rétention 30 jours).

---

## ⚙️ Configuration & Exclusions

- **Configuration Automation Framework** : [`infra/security/zap-config.yaml`](../../infra/security/zap-config.yaml)
- **Politique de règles** : [`infra/security/rules.tsv`](../../infra/security/rules.tsv)

### Endpoints exclus du scan actif
- `/actuator/health.*`, `/actuator/info.*`, `/healthz.*` (sondes de disponibilité)
- `/swagger-ui.*`, `/v3/api-docs.*` (documentation OpenAPI statique)
- `/assets/.*` et fichiers statiques (`*.css`, `*.js`, images, polices)

---

## ✅ Matrice de Couverture OWASP Top 10 (A01 – A10)

| Catégorie OWASP | Contrôles appliqués dans LocaVite | Vérification ZAP / Tests |
|---|---|---|
| **A01 — Broken Access Control** | JWT stateless, `@PreAuthorize`, restriction `HttpMethod.GET` uniquement en public sur `/api/vehicles/**`, contrôle propriétaire sur réservations/paiements, blocage `/actuator/env` | `OwaspSecurityHeadersAndAccessControlIT`, Active rules `6`, `40012` |
| **A02 — Cryptographic Failures** | BCrypt coût `12`, TLS 1.2/1.3 forcé en prod/staging (`SECURITY_REQUIRE_HTTPS=true`), HMAC-SHA512 sur CMI, chiffrement MinIO SSE-S3 | Contrôle headers & transport |
| **A03 — Injection (SQL / XSS)** | Requêtes JPA/JPQL paramétrées, validation Bean Validation (`@Valid`), échappement Angular par défaut, CSP restrictive | Active rules `40018–40024` (SQLi), `40012`/`40014` (XSS), `90020` (OS Cmd) |
| **A04 — Insecure Design** | Clé d'idempotence obligatoire (`IdempotencyFilter`), machine à états paiements/réservations, verrous pessimistes JPA | Tests de non-contournement CMI / réservations |
| **A05 — Security Misconfiguration** | `server_tokens off` Nginx, `X-Frame-Options: DENY/SAMEORIGIN`, `X-Content-Type-Options: nosniff`, `Referrer-Policy`, `Permissions-Policy`, CORS strict par origines autorisées (sans wildcard `*` avec credentials) | Baseline & Full scan headers HTTP + `10020`, `10021`, `10098` |
| **A06 — Vulnerable Components** | Trivy (`CRITICAL`) + OWASP Dependency-Check (`CVSS >= 9`) dans `backend-ci.yml`, `npm audit` / lockfiles | Pipeline `security-scans` |
| **A07 — Authentication Failures** | Rate limiting webhook, expiration JWT/Refresh token, `401` JSON uniforme sans fuite de stacktrace (`SecurityConfig`) | `AuthController` tests + `rules.tsv` (`90022`) |
| **A08 — Data Integrity Failures** | Vérification signature HMAC-SHA512 callbacks/webhooks CMI, Flyway checksum migrations SQL | Tests signature CMI |
| **A09 — Logging Failures** | `@Auditable` + `AuditAspect` (`audit_log`), masquage `CmiDataSanitizer` sur logs et payloads | Tests audit & PCI-DSS |
| **A10 — SSRF** | Liste blanche d'URLs/IPs pour CMI & ML Pricing, `NetworkPolicy` Kubernetes bloquant `169.254.169.254/32` et limitant l'egress | Active rule `40046` (SSRF) + `backend-networkpolicy.yaml` |

---

## 🛠️ Corrections de Sécurité Appliquées

1. **[`SecurityConfig.java`](../../backend/src/main/java/ma/locavite/auth/config/SecurityConfig.java)** :
   - Suppression du wildcard CORS `*` couplé à `allowCredentials(true)` : liste explicite configurable via `security.cors.allowed-origins`.
   - Restriction des routes publiques `/api/vehicles/**` à `HttpMethod.GET` uniquement.
   - Restriction des endpoints `/actuator/**` publics aux seuls `/actuator/health/**`, `/actuator/info` et `/actuator/metrics/**` (bloquant `/actuator/env`, `/actuator/beans`, etc.).
   - Émission explicite des headers `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: strict-origin-when-cross-origin`, `Content-Security-Policy` et `Permissions-Policy`.
2. **[`frontend/nginx.conf`](../../frontend/nginx.conf)** :
   - Activation de `server_tokens off;` pour éviter la fuite de version Nginx.
   - Ré-application explicite des headers de sécurité HTTP dans les blocs `location /` et assets statiques (Nginx écrasant les `add_header` parents lorsqu'un bloc enfant définit `Cache-Control`).

---

## 📋 Vulnérabilités Medium Documentées et Acceptées

| Plugin ID ZAP | Alerte | Justification & Contrôle compensatoire |
|---|---|---|
| `10055` | *CSP: style-src unsafe-inline* | Requis pour le rendu dynamique des thèmes Angular Material (CDK/Ripple) et polices Google Fonts ; `script-src` et `object-src 'none'` limitent les vecteurs XSS. |
| `10035` | *Strict-Transport-Security Header Not Set* | En environnement HTTP local/CI sans terminaison TLS, HSTS n'est pas émis ; en staging et production, Nginx Ingress TLS impose `HSTS` et la redirection HTTPS (`ssl-redirect: "true"`). |
| `10049` | *Non-Storable Content* | Attendu sur les endpoints API authentifiés (`Cache-Control: no-store` pour prévenir la mise en cache de données sensibles). |
| `10096` | *Timestamp Disclosure* | Horodatages ISO-8601 standards retournés dans les DTOs JSON de l'API (non sensibles). |

---

## 🚀 Exécution Locale via Docker (`ghcr.io/zaproxy/zaproxy:stable`)

```bash
# Baseline scan contre l'environnement local ou staging (Linux --network host)
docker run --rm --network host -v "$(pwd):/zap/wrk/:rw" -t ghcr.io/zaproxy/zaproxy:stable \
  zap-baseline.py \
  -t http://127.0.0.1:8080 \
  -c infra/security/rules.tsv \
  -r infra/security/zap-reports/zap-baseline-report.html \
  -J infra/security/zap-reports/zap-report.json

# Vérifier le seuil Zéro High / Critical
python3 infra/security/check-zap-report.py zap-report.json

# Full scan via Automation Framework
docker run --rm -v "$(pwd):/zap/wrk/:rw" -t ghcr.io/zaproxy/zaproxy:stable \
  zap.sh -cmd -autorun /zap/wrk/infra/security/zap-config.yaml
=======
# 🛡️ Sécurité applicative — OWASP ZAP (DAST)

Cette documentation décrit la stratégie de tests de sécurité dynamiques (**DAST**) avec **OWASP ZAP** (`ghcr.io/zaproxy/zaproxy:stable`), intégrée au pipeline CI/CD GitHub Actions pour **LocaVite**.

---

## 🎯 Objectifs & Couverture OWASP Top 10

Le workflow [`.github/workflows/owasp-zap.yml`](../../.github/workflows/owasp-zap.yml) vérifie automatiquement les risques de l'OWASP Top 10 :

| Catégorie | Risque couvert | Mesures LocaVite & Contrôles ZAP |
|---|---|---|
| **A01** | Broken Access Control | Seuls `GET /api/vehicles/**`, `/api/auth/**`, `/actuator/health|info|metrics`, Swagger et assets publics sont ouverts ; toute mutation (`POST`/`PUT`/`DELETE`) et les endpoints sensibles requièrent un JWT valide |
| **A02** | Cryptographic Failures | Suppression des valeurs factices de type carte/IBAN détectables comme PII (`10062`), JWT HS256/RSA avec secrets injectés via environnement, HTTPS forcé hors profils CI (`security.require-https`) |
| **A03** | Injection (SQL, NoSQL, LDAP) | Requêtes paramétrées JPA/Hibernate ; règles actives `40018–40027`, `90019–90024` en `FAIL` |
| **A04** | Insecure Design | Validation DTO (`@Valid`), webhooks signés CMI, séparation stricte rôles Client / Agence / Admin |
| **A05** | Security Misconfiguration | Suppression du CORS wildcard (`*` + credentials), restrictions `/actuator/**`, `server_tokens off` Nginx, en-têtes CSP / `X-Frame-Options: DENY` / `X-Content-Type-Options: nosniff` / `Referrer-Policy` / `Permissions-Policy` propagés sur toutes les `location` Nginx et Spring Security |
| **A06** | Vulnerable Components | Mise à niveau Angular `20.3.x` / CDK & Material `20.2.x` corrigeant les alertes Retire.js (`10003` — CVE-2026-27970, CVE-2026-32635, CVE-2026-54267) + scan Trivy |
| **A07** | Authentication Failures | JWT stateless, expiration refresh token, limitation CORS sur origines autorisées |
| **A08** | Software & Data Integrity Failures | Vérification d'intégrité, pinning complet par commit SHA 40 caractères des GitHub Actions, CSP restrictive (`object-src 'none'`, `frame-ancestors 'none'`) |
| **A09** | Security Logging & Monitoring Failures | Audit logs d'authentification et de paiement (`AuditLogIT`), exclusion propre des healthchecks sans masquer les erreurs applicatives |
| **A10** | SSRF | Aucun fetch d'URL contrôlée par l'utilisateur ; règles actives Cloud Metadata (`90034`) et External Redirect (`20019`) en `FAIL` |

---

## ⚙️ Fonctionnement du pipeline CI/CD

### 1. Architecture d'exécution sur GitHub Actions (`ubuntu-latest`)

Sur les runners Linux GitHub Actions, `host.docker.internal` n'est pas résolu par défaut et les actions `zaproxy/action-baseline` et `zaproxy/action-full-scan` utilisent `--network="host"`.
Le job CI démarre donc la pile complète localement sur la boucle locale :

1. **PostgreSQL 16** (`127.0.0.1:5432`) et **Redis 7** (`127.0.0.1:6379`)
2. **Backend Spring Boot** sur `http://127.0.0.1:8081` (`SECURITY_REQUIRE_HTTPS=false`)
3. **Frontend Nginx (`nginx:1.27-alpine`)** sur `http://127.0.0.1:8080`, servant le bundle Angular production et relayant `/api/`, `/actuator/`, `/swagger-ui/`, `/v3/api-docs/` vers `127.0.0.1:8081`
4. **OWASP ZAP** ciblant `http://127.0.0.1:8080`

### 2. Fréquence des scans

- **Baseline Scan** (`zaproxy/action-baseline`, passif + spider) : à chaque `pull_request` et `push` sur `main` et `develop`.
- **Full Scan** (`zaproxy/action-full-scan`, actif + passif) : chaque semaine (`cron: '0 3 * * 1'`) ou manuellement via `workflow_dispatch`.

### 3. Configuration & Exclusions

- [`infra/security/zap-config.yaml`](../../infra/security/zap-config.yaml) : contexte `LocaVite`, exclusion des healthchecks (`/healthz`, `/actuator/health`), des ressources statiques (`/assets/**`, images/polices) et du manifeste PWA `/ngsw.json`.
- [`infra/security/rules.tsv`](../../infra/security/rules.tsv) :
  - `90005 IGNORE` : en-têtes de requête navigateur `Sec-Fetch-*` (informatifs).
  - `10062 IGNORE .*/ngsw\.json(\?.*)?$` : exclut uniquement les empreintes SHA-1 statiques du manifeste PWA `/ngsw.json` tout en gardant la détection **PII Disclosure** active et bloquante (`FAIL`) sur tout le reste du site et de l'API.
  - `10003 FAIL` : toute librairie JS vulnérable échoue immédiatement le build.
- [`infra/security/check-zap-report.py`](../../infra/security/check-zap-report.py) : script de garde CI qui lit le rapport JSON via une table blanche stricte (`baseline` / `full`, sans argument de chemin libre conformément à SonarCloud `S2083`) et fait échouer le workflow (`exit 1`) dès qu'une alerte **High** (`riskcode >= 3`) ou **Critical** est détectée, sans confondre le niveau de confiance `(High)` des alertes `Informational` avec leur sévérité.

---

## 📋 Vulnérabilités Medium documentées et acceptées

| ID ZAP | Intitulé | Sévérité | Justification & Mitigation en place | Statut |
|---|---|---|---|---|
| **10038 / 10055** | CSP (`style-src 'unsafe-inline'` / `script-src 'unsafe-inline'`) | Medium | Angular Material et le runtime Angular injectent des styles inline en production ; `object-src 'none'`, `frame-ancestors 'none'` et `base-uri 'self'` restent strictement appliqués via Nginx et Spring Security | **Acceptée (Medium)** |
| **10035** | Strict-Transport-Security Header Not Set (HTTP CI) | Low / Medium | Le scanner CI interroge `http://127.0.0.1:8080` en HTTP clair ; HSTS est activé en HTTPS côté Ingress Kubernetes / Spring Boot (`security.require-https=true`) | **Acceptée en CI HTTP** |
| **10202** | Absence of Anti-CSRF Tokens | Low / Medium | L'authentification repose sur des jetons **Bearer JWT** transmis dans l'en-tête `Authorization` (`SessionCreationPolicy.STATELESS`), non soumis au CSRF classique basé sur cookies de session | **Acceptée (Stateless JWT)** |
| **10098** | Cross-Domain Misconfiguration | Medium | L'API CORS autorise explicitement les origines configurées dans `app.cors.allowed-origins` sans wildcard `*` | **Corrigée / Vérifiée** |

---

## 🧪 Exécution locale & Archivage

- **Rapports archivés** : [`infra/security/zap-reports/`](../../infra/security/zap-reports/README.md) et artefacts CI (`zap-baseline-report`, `zap-full-report`).
- **Validation du rapport JSON en local** :

```bash
python infra/security/check-zap-report.py --scan-type baseline
```

- **Exécution locale manuelle avec Docker (`ghcr.io/zaproxy/zaproxy:stable`)** :

```bash
docker run --rm --network="host" \
  -v "$(pwd):/zap/wrk/:rw" \
  ghcr.io/zaproxy/zaproxy:stable \
  zap-baseline.py -t http://127.0.0.1:8080 \
  -c infra/security/rules.tsv \
  -r infra/security/zap-reports/baseline-report.html \
  -J report_json.json
>>>>>>> Stashed changes
```
