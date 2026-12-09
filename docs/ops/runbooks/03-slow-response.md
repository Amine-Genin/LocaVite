# 03 — Temps de réponse élevés

## Symptômes

- Latence API/UI élevée, timeouts client ou seuils P95 dépassés.
- Hausse de l’utilisation CPU/mémoire, saturation des pools ou attentes DB.
- Dégradation graduelle sans hausse immédiate des 5xx.

## Diagnostic

```bash
cd /opt/locavite/staging
docker compose -f docker-compose.staging.yml ps
docker stats --no-stream
docker compose -f docker-compose.staging.yml logs --since=15m backend
curl -sS -o /dev/null -w 'code=%{http_code} total=%{time_total}s connect=%{time_connect}s\n' http://localhost:80/healthz
```

Grafana Explore (`${GRAFANA_URL}/explore`) : examiner P50/P95/P99, débit, CPU, heap/GC, pool JDBC et métriques DB/cache autour de la période. Comparer les endpoints affectés et vérifier s’il y a un déploiement ou un pic de trafic.

## Actions correctives

1. Confirmer que la latence est côté frontend, backend ou dépendance en mesurant `/healthz`, `/actuator/health` et les endpoints concernés.
2. Si une dépendance est lente, suivre son runbook (DB, Redis, MinIO, CMI) plutôt que d’augmenter les timeouts sans diagnostic.
3. Si un déploiement a introduit la régression, appliquer [10-rollback.md](10-rollback.md).
4. En cas de saturation confirmée, réduire prudemment la charge d’entrée ou augmenter les ressources/réplicas selon la procédure d’exploitation approuvée; surveiller après chaque changement.
5. Ne pas purger les caches ni tuer des requêtes DB sans validation de l’équipe responsable. Vérifier ensuite les seuils de latence et erreurs pendant au moins 15 minutes.

## Escalade

Escalader à backend/DBA selon le composant identifié. L’incident commander décide d’un rollback, d’un mode dégradé ou d’une communication utilisateur si le P95 reste hors SLO.

## Post-mortem

- Incident / date UTC / environnement :
- Impact et SLO touchés :
- Période, P95/P99 avant/après :
- Cause racine :
- Atténuation appliquée et résultat :
- Détection manquante / signaux utiles :
- Actions de suivi, responsable, échéance :

