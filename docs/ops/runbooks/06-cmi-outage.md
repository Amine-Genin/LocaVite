# 06 — Indisponibilité CMI

## Symptômes

- Initiations carte en erreur, délais d’attente ou réponses CMI indisponibles.
- Hausse des erreurs du circuit breaker/retries CMI; paiements nouveaux bloqués ou en attente.
- Alertes webhook CMI (signature/IP/HTTPS) pouvant aussi signaler une configuration locale, pas une panne CMI.

## Diagnostic

```bash
cd /opt/locavite/staging
docker compose -f docker-compose.staging.yml logs --since=20m backend | grep -Ei 'cmi|payment|circuit|timeout|unavailable'
curl -sS -o /dev/null -w 'gateway_http=%{http_code} total=%{time_total}s\n' --max-time 10 https://testpayment.cmi.co.ma/fim/est3Dgate || true
```

Ne pas appeler l’endpoint de paiement pour tester sans transaction de test autorisée. Grafana Explore (`${GRAFANA_URL}/explore`) : consulter erreurs, latence et état circuit breaker CMI; voir aussi [alertes sécurité CMI](../../../infra/monitoring/prometheus-cmi-alerts.yml).

## Actions correctives

1. Vérifier si l’incident concerne l’environnement CMI utilisé (test/prod), la connectivité sortante, DNS/TLS, credentials ou une panne fournisseur.
2. Si CMI confirme une panne, activer uniquement le mode dégradé déjà approuvé par le produit; ne pas marquer des paiements comme réussis manuellement.
3. Limiter les retries manuels. Pour chaque transaction, conserver le code/référence et vérifier son état auprès de CMI avant une nouvelle initiation afin d’éviter les doubles débits.
4. Une fois le fournisseur rétabli, reprendre progressivement les paiements et réconcilier les références en attente avec les callbacks/webhooks.

## Escalade

Contacter l’astreinte paiement et le support marchand CMI avec horodatages UTC, références de transaction et codes d’erreur expurgés. Escalader à sécurité si erreurs de signature, IP ou TLS webhook apparaissent.

## Post-mortem

- Incident / date UTC / environnement CMI :
- Nombre de paiements affectés et impact client :
- Détection et chronologie fournisseur :
- Cause racine confirmée par CMI :
- Mesures d’atténuation et réconciliation :
- Doublons/remboursements éventuels :
- Actions de suivi, responsable, échéance :

