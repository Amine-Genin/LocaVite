# 08 — Disque plein

## Symptômes

- Alertes espace disque/inodes, erreurs `no space left on device`, DB ou MinIO unhealthy.
- Logs/containers qui ne peuvent plus écrire, sauvegardes ou déploiements échoués.
- Croissance importante de Docker, journaux ou volumes persistants.

## Diagnostic

```bash
df -h
df -i
sudo du -xhd1 /var 2>/dev/null | sort -h
docker system df
docker ps --size
```

Grafana Explore (`${GRAFANA_URL}/explore`) : consulter espace libre/inodes et taux de croissance. Identifier le point de montage concerné avant suppression.

## Actions correctives

1. Si DB ou MinIO data-volume est concerné, arrêter les opérations risquant d’écrire davantage et escalader immédiatement au DBA/stockage.
2. Inspecter les logs système et applicatifs; rechercher archives temporaires, journaux anciens et images Docker inutilisées.
3. Libérer seulement les données explicitement identifiées comme jetables. Docker prune n’efface pas les volumes avec la commande ci-dessous, mais peut retirer des images de rollback : vérifier l’inventaire et conserver les tags actifs/précédents.

   ```bash
   docker image ls
   docker system df
   # Après validation humaine, retirer uniquement une image identifiée par son ID:
   # docker image rm <IMAGE_ID>
   ```

4. Ne jamais exécuter `docker system prune --volumes`, `docker compose down -v` ou supprimer des fichiers directement dans les volumes Postgres/MinIO.
5. Après récupération, vérifier `df -h`, health checks, sauvegarde récente, écritures DB/objets et configurer une capacité/rotation adaptée.

## Escalade

Escalader immédiatement à l’astreinte infra si l’espace libre est inférieur à 10%, si un volume de données est concerné ou si DB/MinIO ne peut plus écrire. Faire approuver toute suppression ou extension de volume.

## Post-mortem

- Incident / date UTC / hôte et montage :
- Capacité/inodes avant et après :
- Services et données affectés :
- Cause de croissance :
- Fichiers/images supprimés ou volume étendu :
- Sauvegarde et intégrité vérifiées :
- Actions de suivi, responsable, échéance :

