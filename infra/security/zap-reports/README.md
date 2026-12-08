# Rapports OWASP ZAP (`infra/security/zap-reports/`)

Ce répertoire archive les rapports HTML et JSON générés par le workflow GitHub Actions [`.github/workflows/owasp-zap.yml`](../../../.github/workflows/owasp-zap.yml) (ou via `docker run ghcr.io/zaproxy/zaproxy:stable`) :

- `zap-baseline-report.html` — Rapport Baseline Scan (exécuté à chaque Pull Request)
- `zap-full-report.html` — Rapport Full Scan (exécuté chaque semaine)
- `zap-report.json` — Export JSON utilisé par [`check-zap-report.py`](../check-zap-report.py) pour bloquer la CI en cas d'alerte `High` ou `Critical`

Consulter la documentation complète dans [`docs/security/owasp-zap.md`](../../../docs/security/owasp-zap.md).
