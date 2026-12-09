# Monitoring, dashboards et alertes

## Cibles observées

- disponibilité backend/front ;
- santé PostgreSQL, Redis, MinIO et mail ;
- latence HTTP ;
- taux d'erreurs 4xx/5xx ;
- utilisation mémoire/CPU ;
- disponibilité du service ML ;
- paiements CMI ;
- sauvegardes PostgreSQL, MinIO et Vault ;
- événements sécurité CMI.

## Endpoints

```text
Backend : /actuator/health
Backend : /actuator/info
Backend : /actuator/metrics
Frontend : /healthz
Service ML : /health
```

En staging/production, les endpoints détaillés sont réservés aux administrateurs.

## Dashboards recommandés

### Application

- disponibilité backend et frontend ;
- débit HTTP par contrôleur ;
- percentile P95/P99 ;
- taux de 5xx ;
- erreurs CMI par motif ;
- temps de génération PDF/facture ;
- taille du pool Hikari ;
- erreurs Flyway au démarrage.

### Infrastructure

- CPU/mémoire/disque ;
- nombre de conteneurs actifs ;
- redémarrages ;
- latence PostgreSQL ;
- nombre de connexions ;
- hit/miss Redis ;
- capacité des buckets MinIO ;
- certificats et expiration.

### Métier

- réservations créées/confirmées/annulées ;
- paiements CMI espèces ;
- remboursements ;
- véhicules disponibles ;
- annonces publiées ;
- demandes de visite/contact.

## Alertes configurées

Les règles sont dans `infra/monitoring/`.

### Sauvegardes

- `LocaviteBackupFailed` : sauvegarde échouée ;
- `LocaviteDailyBackupStale` : PostgreSQL/MinIO sans sauvegarde depuis plus de 26 h ;
- `LocaviteVaultBackupStale` : Vault sans sauvegarde depuis plus de 8 jours.

### CMI

- signature invalide ;
- IP non whitelistée ;
- dépassement du rate limit ;
- appel webhook sans HTTPS.

## Alerting

Le canal opérationnel peut être Slack, Discord ou un webhook compatible. Les scripts de backup utilisent `BACKUP_ALERT_WEBHOOK`.

Lorsqu'une alerte arrive :

1. ouvrir le runbook correspondant ;
2. qualifier l'incident ;
3. vérifier l'état des composants ;
4. consigner les horodatages ;
5. appliquer la remédiation ;
6. confirmer le rétablissement ;
7. créer un compte rendu post-incident.

## Runbooks

Les procédures sont disponibles dans [runbooks/README.md](runbooks/README.md).

## Retention

Les logs opérationnels doivent avoir une rétention explicite et exclure les secrets et données personnelles. Les artefacts de test CI sont conservés selon les politiques des workflows GitHub Actions.
