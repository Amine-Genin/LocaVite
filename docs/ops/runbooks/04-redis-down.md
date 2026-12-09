# 04 — Redis inaccessible

## Symptômes

- Health check backend dégradé ou erreurs de connexion Redis dans les logs.
- Cache indisponible, timeouts ou hausse de charge PostgreSQL.
- `redis-cli ping` échoue ou le service Compose est unhealthy.

## Diagnostic

```bash
cd /opt/locavite/staging
docker compose -f docker-compose.staging.yml ps redis backend
docker compose -f docker-compose.staging.yml logs --since=15m redis
docker compose -f docker-compose.staging.yml exec -T redis redis-cli ping
docker stats --no-stream locavite-staging-redis
```

Grafana Explore (`${GRAFANA_URL}/explore`) : consulter disponibilité Redis, mémoire, connexions, évictions et erreurs backend; comparer la charge DB avant/après la panne.

## Actions correctives

1. Vérifier disque et mémoire de l’hôte, puis lire les logs avant redémarrage.
2. Si Redis est arrêté ou unhealthy sans erreur de persistance, redémarrer uniquement le service :

   ```bash
   docker compose -f docker-compose.staging.yml restart redis
   docker compose -f docker-compose.staging.yml exec -T redis redis-cli ping
   docker compose -f docker-compose.staging.yml logs --since=5m redis
   ```

3. Vérifier le backend et surveiller la charge PostgreSQL, car les caches peuvent être froids.
4. Ne pas supprimer `staging_redis_data` ni exécuter `FLUSHALL` en production. Si la persistance est corrompue, demander l’avis de l’astreinte avant toute suppression/recréation.

## Escalade

Escalader à l’astreinte infra si Redis redémarre en boucle, si le volume est plein/corrompu ou si la base est saturée par le cache manquant. Backend intervient si des erreurs applicatives persistent Redis sain.

## Post-mortem

- Incident / date UTC / environnement :
- Impact utilisateur et DB :
- Détection et chronologie :
- Cause racine :
- Actions et résultat :
- Données Redis perdues ou conservées :
- Actions de suivi, responsable, échéance :

