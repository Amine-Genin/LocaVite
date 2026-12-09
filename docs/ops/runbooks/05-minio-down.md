# 05 — MinIO inaccessible

## Symptômes

- Échecs de téléversement/téléchargement de documents, photos ou contrats.
- Backend signale des timeouts S3/MinIO; service unhealthy ou `/minio/health/live` échoue.
- Échec des jobs de sauvegarde/mirror MinIO.

## Diagnostic

```bash
cd /opt/locavite/staging
docker compose -f docker-compose.staging.yml ps minio backend
docker compose -f docker-compose.staging.yml logs --since=15m minio
curl -fsS http://localhost:9000/minio/health/live
df -h
docker inspect locavite-staging-minio --format '{{json .Mounts}}'
```

Grafana Explore (`${GRAFANA_URL}/explore`) : vérifier disponibilité, espace du volume, erreurs S3 et requêtes backend. Les alertes sauvegardes associées sont documentées dans [prometheus-backup-alerts.yml](../../../infra/monitoring/prometheus-backup-alerts.yml).

## Actions correctives

1. Contrôler l’espace disque et les logs avant de redémarrer; ne jamais supprimer le volume MinIO pour « réparer » le service.
2. Si le service est arrêté et le volume sain :

   ```bash
   docker compose -f docker-compose.staging.yml restart minio
   curl -fsS http://localhost:9000/minio/health/live
   docker compose -f docker-compose.staging.yml logs --since=5m minio
   ```

3. Confirmer les buckets et accès avec `mc` en utilisant l’alias déjà configuré; ne pas afficher les clés d’accès dans le terminal partagé.
4. Si objets manquants/corrompus, suspendre les opérations concernées et suivre la procédure de restauration MinIO dans [restore.md](../restore.md). Valider un objet de test avant réouverture des écritures.

## Escalade

Escalader à l’astreinte stockage pour volume/disque/corruption et à l’équipe backend pour erreurs S3 avec MinIO sain. Toute restauration de bucket nécessite l’approbation de l’incident commander.

## Post-mortem

- Incident / date UTC / environnement :
- Buckets/fonctionnalités et utilisateurs affectés :
- Détection et chronologie :
- Cause racine :
- Restauration/validation réalisée :
- Perte éventuelle et RPO constaté :
- Actions de suivi, responsable, échéance :

