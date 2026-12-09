# Runbooks d’incident LocaVite

Ces procédures visent d’abord le staging Docker Compose sur `staging.locavite.ma` (`/opt/locavite/staging`). Pour Kubernetes, les commandes spécifiques sont indiquées dans le runbook concerné. Exécuter les commandes de modification uniquement après avoir confirmé l’environnement et obtenu l’accord de l’incident commander.

## Index

1. [Base PostgreSQL inaccessible](01-database-down.md)
2. [Erreurs backend 5xx](02-backend-5xx.md)
3. [Temps de réponse élevés](03-slow-response.md)
4. [Redis inaccessible](04-redis-down.md)
5. [MinIO inaccessible](05-minio-down.md)
6. [Panne CMI](06-cmi-outage.md)
7. [Paiements bloqués](07-payment-stuck.md)
8. [Disque plein](08-disk-full.md)
9. [Certificat TLS expiré](09-certificate-expired.md)
10. [Rollback applicatif](10-rollback.md)

## Monitoring

Le dépôt contient des règles Prometheus pour les sauvegardes et la sécurité CMI, mais ne définit pas d’URL Grafana ni de dashboards provisionnés. Ouvrir Grafana Explore sur l’instance de l’environnement (`${GRAFANA_URL}/explore`) et choisir la datasource Prometheus. Si Grafana n’est pas déployé/configuré, consulter les health checks, métriques et logs indiqués dans chaque runbook et suivre le prérequis DGL-212.

- [Alertes de sauvegarde Prometheus](../../../infra/monitoring/prometheus-backup-alerts.yml)
- [Alertes de sécurité webhook CMI](../../../infra/monitoring/prometheus-cmi-alerts.yml)
- [Infrastructure et déploiement staging](../../../infra/README.md)

## Informations à relever pour tout incident

- Heure de début/fin et fuseau, environnement, impact utilisateur et périmètre.
- Dernier déploiement/tag connu, alertes et identifiant du workflow si applicable.
- Extraits de logs expurgés de secrets et identifiants sensibles.
- Actions exécutées, résultat observé, décision d’escalade et heure de rétablissement.

