# 02 — Erreurs HTTP 500 en masse

## Symptômes

- Hausse soudaine de réponses HTTP 500/502/503 sur l’API ou le frontend.
- `/actuator/health` non-200, backend unhealthy ou redémarrages répétés.
- Alertes d’erreur, retours clients ou échec du health check après déploiement.

## Diagnostic

```bash
cd /opt/locavite/staging
docker compose -f docker-compose.staging.yml ps
docker compose -f docker-compose.staging.yml logs --since=15m backend
docker compose -f docker-compose.staging.yml logs --since=15m frontend
curl -sS -i http://localhost:8081/actuator/health
curl -sS -i http://localhost/healthz
```

Grafana Explore (`${GRAFANA_URL}/explore`) : comparer taux 5xx, latence, mémoire/CPU et disponibilité DB/Redis/MinIO. Vérifier l’heure du dernier tag déployé dans Actions et `current_tag.txt` sur le VPS.

## Actions correctives

1. Identifier une dépendance en panne avec les runbooks DB, Redis et MinIO avant de traiter le backend comme cause racine.
2. Repérer dans les logs l’exception initiale et le premier endpoint affecté; conserver un extrait expurgé.
3. Si l’incident suit un déploiement, exécuter [10-rollback.md](10-rollback.md).
4. Si le backend seul est bloqué et ses dépendances sont saines, redémarrer le service puis observer les logs :

   ```bash
   docker compose -f docker-compose.staging.yml restart backend
   docker compose -f docker-compose.staging.yml logs --since=5m -f backend
   ```

5. Valider `/actuator/health`, `/healthz` et un parcours API non destructif. Si le taux 5xx persiste, ne pas redémarrer en boucle : préserver les logs et escalader.

## Escalade

Escalader à l’équipe backend si l’exception vient du code, d’une migration ou d’une configuration; DBA/astreinte infra si une dépendance est en cause. Escalader à l’incident commander pour impact large ou données incohérentes.

## Post-mortem

- Incident / date UTC / environnement :
- Impact utilisateurs et endpoints :
- Détection et chronologie :
- Cause racine :
- Actions et résultat :
- Durée et volume des erreurs :
- Actions de suivi, responsable, échéance :

