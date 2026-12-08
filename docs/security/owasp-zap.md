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
```
