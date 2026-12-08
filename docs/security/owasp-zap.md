# 🛡️ Sécurité Applicative & DAST — OWASP ZAP (LocaVite)

Cette documentation décrit la stratégie de tests de sécurité dynamiques (**DAST**) avec **OWASP ZAP (`ghcr.io/zaproxy/zaproxy:stable`)** dans la chaîne CI/CD de **LocaVite**, la couverture de l'**OWASP Top 10**, les corrections appliquées et les vulnérabilités **Medium** documentées et acceptées.

---

## 🎯 Objectifs & Couverture OWASP Top 10 (A01 – A10)

Le workflow [`.github/workflows/owasp-zap.yml`](../../.github/workflows/owasp-zap.yml) vérifie automatiquement les risques de l'OWASP Top 10 :

| Catégorie OWASP | Risque couvert | Mesures LocaVite & Contrôles ZAP |
|---|---|---|
| **A01 — Broken Access Control** | Accès non autorisés aux mutations et endpoints privés | JWT stateless, `@PreAuthorize`, restriction `HttpMethod.GET` en public sur `/api/vehicles/**`, blocage `/actuator/env` |
| **A02 — Cryptographic Failures** | Exposition de secrets / PII | Suppression des séquences IBAN/RIB détectées comme cartes (`10062`), BCrypt coût `12`, TLS forcé hors CI (`security.require-https`), HMAC-SHA512 CMI |
| **A03 — Injection (SQL / XSS / LDAP)** | Injections applicatives | Requêtes JPA paramétrées, `@Valid`, échappement Angular, règles `40018–40027`, `40012–40017`, `90019–90024` |
| **A04 — Insecure Design** | Contournement métier / rejeu | Clés d'idempotence (`IdempotencyFilter`), machine à états réservations/paiements, séparation des rôles |
| **A05 — Security Misconfiguration** | En-têtes manquants, CORS laxiste, fuite de version | Suppression du CORS wildcard `*` avec credentials, `server_tokens off`, headers CSP / `X-Frame-Options: DENY` / `X-Content-Type-Options: nosniff` / `Referrer-Policy` / `Permissions-Policy` |
| **A06 — Vulnerable Components** | Librairies obsolètes | Mise à niveau Angular `20.3.36` & Material/CDK `20.2.14` corrigeant les alertes Retire.js (`10003` — CVE-2026-27970, CVE-2026-32635, CVE-2026-54267) + scan Trivy |
| **A07 — Authentication Failures** | Faiblesses de session / auth | JWT stateless, expiration refresh token, `401` JSON uniforme sans stacktrace |
| **A08 — Data Integrity Failures** | Altération de contenu / CI | Pinning SHA-40 des GitHub Actions, signatures CMI HMAC-SHA512, `object-src 'none'` & `frame-ancestors 'none'` |
| **A09 — Logging Failures** | Audit et supervision | `@Auditable` + `AuditAspect`, masquage des données sensibles (`CmiDataSanitizer`), exclusion propre des healthchecks |
| **A10 — SSRF** | Requêtes serveur arbitraires | Aucun fetch d'URL contrôlée par l'utilisateur ; règles Cloud Metadata (`90034`) / External Redirect (`20019`) / SSRF (`40046`) |

---

## ⚙️ Architecture d'exécution CI/CD (GitHub Actions)

### 1. Stack locale sur `ubuntu-latest`

Sur les runners Linux GitHub Actions, `host.docker.internal` n'est pas résolu par défaut et les actions ZAP utilisent `--network="host"`. Le job CI démarre donc la pile complète sur `127.0.0.1` :

1. **PostgreSQL 16** (`127.0.0.1:5432`) et **Redis 7** (`127.0.0.1:6379`)
2. **Backend Spring Boot** sur `http://127.0.0.1:8081` (`SECURITY_REQUIRE_HTTPS=false`)
3. **Frontend Nginx (`nginx:1.27-alpine`)** sur `http://127.0.0.1:8080`, servant le bundle Angular production et relayant `/api/`, `/actuator/`, `/swagger-ui/`, `/v3/api-docs/` vers `127.0.0.1:8081`
4. **OWASP ZAP** ciblant `http://127.0.0.1:8080`

### 2. Fréquence des scans & Blocage CI

- **Baseline Scan** (`zaproxy/action-baseline@v0.14.0`) : à chaque `pull_request` et `push` sur `main` / `develop`.
- **Full Scan** (`zaproxy/action-full-scan@v0.12.0`) : chaque semaine (`cron: '0 3 * * 1'`) ou manuellement via `workflow_dispatch`.
- **Gate High/Critical** : [`infra/security/check-zap-report.py`](../../infra/security/check-zap-report.py) valide le JSON généré (en ignorant uniquement les alertes `Informational` et les faux positifs `10062` strictement bornés aux empreintes SHA-1 de `/ngsw.json`) et fait échouer la CI (`exit 1`) dès qu'une alerte **High** (`riskcode >= 3`) ou **Critical** subsiste.

### 3. Configuration & Exclusions

- [`infra/security/zap-config.yaml`](../../infra/security/zap-config.yaml) : contexte `LocaVite`, exclusion des healthchecks (`/healthz`, `/actuator/health`), des ressources statiques (`/assets/**`, images/polices) et de `/ngsw.json`.
- [`infra/security/rules.tsv`](../../infra/security/rules.tsv) : `90005 IGNORE` (`Sec-Fetch-*`), `10062 OUTOFSCOPE .*/ngsw\.json(\?.*)?$` combiné à `10062 FAIL`, `10003 FAIL`.

---

## 📋 Vulnérabilités Medium documentées et acceptées

| ID ZAP | Intitulé | Sévérité | Justification & Contrôle compensatoire | Statut |
|---|---|---|---|---|
| **10038 / 10055** | CSP (`style-src 'unsafe-inline'` / `script-src 'unsafe-inline'`) | Medium | Requis par le runtime Angular et Angular Material ; `object-src 'none'`, `frame-ancestors 'none'` et `base-uri 'self'` restent strictement appliqués via Nginx et Spring Security. | **Acceptée (Medium)** |
| **10035** | Strict-Transport-Security Header Not Set (HTTP CI) | Low / Medium | Le scanner CI interroge `http://127.0.0.1:8080` en HTTP clair ; HSTS est imposé en HTTPS en staging/prod (`security.require-https=true` et Ingress TLS). | **Acceptée en CI HTTP** |
| **10202** | Absence of Anti-CSRF Tokens | Low / Medium | L'authentification utilise exclusivement des jetons **Bearer JWT** (`SessionCreationPolicy.STATELESS`) transmis via l'en-tête `Authorization`. | **Acceptée (Stateless JWT)** |
| **10049** | Non-Storable Content | Info / Low | Attendu sur les routes API/SPA avec `Cache-Control: no-cache, no-store, must-revalidate`. | **Acceptée** |

---

## 🧪 Archivage & Validation locale

- **Rapports archivés** : [`infra/security/zap-reports/`](../../infra/security/zap-reports/README.md) et artefacts CI (`zap-baseline-report`, `zap-full-report`, rétention 30 jours).
- **Validation locale du rapport JSON** :

```bash
python infra/security/check-zap-report.py --scan-type baseline
```

- **Exécution locale via Docker (`ghcr.io/zaproxy/zaproxy:stable`)** :

```bash
docker run --rm --network="host" \
  -v "$(pwd):/zap/wrk/:rw" \
  ghcr.io/zaproxy/zaproxy:stable \
  zap-baseline.py -t http://127.0.0.1:8080 \
  -c infra/security/rules.tsv \
  -r infra/security/zap-reports/baseline-report.html \
  -J report_json.json
```
