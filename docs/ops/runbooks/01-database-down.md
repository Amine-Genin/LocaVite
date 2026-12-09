# 01 — PostgreSQL inaccessible

## Symptômes

- `/actuator/health` retourne `503` ou indique `db: DOWN`.
- Backend en redémarrage, erreurs JDBC/Hikari dans les logs, timeouts ou échecs de connexion.
- Alertes de disponibilité DB ou hausse des erreurs 5xx.

## Diagnostic

Sur le VPS staging :

```bash
cd /opt/locavite/staging
docker compose -f docker-compose.staging.yml ps postgres backend
docker compose -f docker-compose.staging.yml logs --since=15m postgres
docker compose -f docker-compose.staging.yml exec -T postgres pg_isready
df -h
```

Grafana Explore (`${GRAFANA_URL}/explore`) : comparer les alertes PostgreSQL, connexions, disque et erreurs backend autour de l’heure de début. Ne pas publier de mot de passe ni d’URL contenant des identifiants.

## Actions correctives

1. Vérifier si l’incident est un démarrage lent, un manque de disque, une saturation mémoire ou une erreur de configuration avant de redémarrer.
2. Si le conteneur est arrêté et que les logs ne montrent pas de corruption, redémarrer uniquement PostgreSQL :

   ```bash
   docker compose -f docker-compose.staging.yml restart postgres
   docker compose -f docker-compose.staging.yml ps postgres
   docker compose -f docker-compose.staging.yml logs --since=5m postgres
   ```

3. Vérifier `pg_isready`, puis le health check backend. Ne jamais supprimer le volume `staging_postgres_data` ni lancer `docker compose down -v` en production.
4. En cas de corruption suspectée ou de perte de données, arrêter les écritures applicatives et suivre [restore.md](../restore.md) après validation de l’incident commander. Ne pas restaurer par-dessus la base active sans fenêtre de maintenance et sauvegarde préalable.
5. Pour Kubernetes : `kubectl -n locavite-staging get pods,pvc`; consulter les logs du pod PostgreSQL et l’état du PVC avant toute action.

## Escalade

Escalader immédiatement au DBA/astreinte plateforme si la base ne redémarre pas, si un volume est plein/corrompu, si des transactions sont perdues ou si la restauration paraît nécessaire. Prévenir l’incident commander avant toute opération destructive.

## Post-mortem

- Incident / date UTC / environnement :
- Impact utilisateurs et données :
- Détection et chronologie :
- Cause racine (confirmée ou hypothèse) :
- Actions et résultat :
- RPO/RTO constatés et sauvegarde utilisée :
- Actions de suivi, responsable, échéance :

