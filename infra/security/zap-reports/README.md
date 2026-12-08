<<<<<<< Updated upstream
# Rapports OWASP ZAP (`infra/security/zap-reports/`)

Ce répertoire archive les rapports HTML et JSON générés par le workflow GitHub Actions [`.github/workflows/owasp-zap.yml`](../../../.github/workflows/owasp-zap.yml) (ou via `docker run ghcr.io/zaproxy/zaproxy:stable`) :

- `zap-baseline-report.html` — Rapport Baseline Scan (exécuté à chaque Pull Request)
- `zap-full-report.html` — Rapport Full Scan (exécuté chaque semaine)
- `zap-report.json` — Export JSON utilisé par [`check-zap-report.py`](../check-zap-report.py) pour bloquer la CI en cas d'alerte `High` ou `Critical`

Consulter la documentation complète dans [`docs/security/owasp-zap.md`](../../../docs/security/owasp-zap.md).
=======
# 📊 Rapports OWASP ZAP (`infra/security/zap-reports/`)

Ce répertoire archive les rapports générés automatiquement par le workflow GitHub Actions [`.github/workflows/owasp-zap.yml`](../../.github/workflows/owasp-zap.yml) :

- `baseline-report.html` : rapport HTML du baseline scan exécuté sur chaque Pull Request et push sur `main` / `develop`
- `full-report.html` : rapport HTML du full scan hebdomadaire (chaque lundi à 03:00 UTC)
- `report_json.json` / `full_report_json.json` : sorties JSON validées par [`infra/security/check-zap-report.py`](../check-zap-report.py) pour bloquer la CI en cas de vulnérabilité **High** ou **Critical**

Les rapports complets générés en CI sont également téléchargeables en tant qu'artefacts GitHub Actions (`zap-baseline-report` et `zap-full-report`, rétention 30 jours).
>>>>>>> Stashed changes
