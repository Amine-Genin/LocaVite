# 07 — Paiements bloqués

## Symptômes

- Paiement restant en état pending/processing au-delà du délai attendu.
- Client débité mais réservation non confirmée, callback CMI absent ou traitement webhook en erreur.
- Incohérence entre l’état paiement, réservation et portail marchand CMI.

## Diagnostic

```bash
cd /opt/locavite/staging
docker compose -f docker-compose.staging.yml logs --since=30m backend | grep -Ei 'payment|cmi|callback|webhook|reservation'
```

Consulter Grafana Explore (`${GRAFANA_URL}/explore`) et les alertes CMI (`../../../infra/monitoring/prometheus-cmi-alerts.yml`). Vérifier l’état de la référence dans le portail marchand CMI et dans la base en lecture seule. Le schéma des paiements est défini dans [`V16__create_payments.sql`](../../../backend/src/main/resources/db/migration/V16__create_payments.sql); ne pas supposer de correspondance sans vérifier les colonnes.

```bash
psql "$DATABASE_URL" -v ON_ERROR_STOP=1 -c '\d+ payments'
```

## Actions correctives

1. Collecter l’ID paiement, réservation, référence CMI et horodatages; vérifier d’abord la transaction chez CMI.
2. Si CMI indique « réussi », vérifier les logs callback/webhook et l’état interne avant de rejouer une notification selon la procédure applicative approuvée.
3. Si CMI indique « échoué » ou « non trouvé », informer le support paiement; ne relancer qu’après confirmation et en conservant la même stratégie d’idempotence.
4. Ne jamais éditer directement `payments` ou les réservations pour simuler un succès. Un changement manuel d’état nécessite validation explicite Finance + incident commander et une trace d’audit.
5. Réconcilier ensuite toutes les transactions impactées et confirmer le résultat avec le client/support.

## Escalade

Escalader à l’astreinte paiement/Finance pour tout débit possible, double débit, montant incohérent ou état incertain. Contacter CMI avec des références non sensibles; ne pas transmettre PAN/CVV ni secrets.

## Post-mortem

- Incident / date UTC / environnement :
- Références concernées et impact financier :
- Chronologie initiation, CMI, callback et état interne :
- Cause racine :
- Réconciliation/remboursement et approbateurs :
- État final communiqué au client :
- Actions de suivi, responsable, échéance :

