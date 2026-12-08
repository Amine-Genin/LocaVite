# 📊 Rapports OWASP ZAP (`infra/security/zap-reports/`)

Ce répertoire archive les rapports générés automatiquement par le workflow GitHub Actions [`.github/workflows/owasp-zap.yml`](../../.github/workflows/owasp-zap.yml) :

- `baseline-report.html` : rapport HTML du baseline scan exécuté sur chaque Pull Request et push sur `main` / `develop`
- `full-report.html` : rapport HTML du full scan hebdomadaire (chaque lundi à 03:00 UTC)
- `report_json.json` / `full_report_json.json` : sorties JSON validées par [`infra/security/check-zap-report.py`](../check-zap-report.py) pour bloquer la CI en cas de vulnérabilité **High** ou **Critical**

Les rapports complets générés en CI sont également téléchargeables en tant qu'artefacts GitHub Actions (`zap-baseline-report` et `zap-full-report`, rétention 30 jours).
