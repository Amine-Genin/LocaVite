# 10 — Rollback applicatif

## Symptômes

- Échec health check après déploiement, hausse de 5xx ou régression directement corrélée à un nouveau tag.
- Workflow `deploy-staging.yml` indique rollback automatique ou `candidate_tag.txt` reste présent.
- Backend/frontend incompatibles ou migration applicative problématique.

## Diagnostic

```bash
cd /opt/locavite/staging
cat current_tag.txt 2>/dev/null || true
cat candidate_tag.txt 2>/dev/null || true
docker compose -f docker-compose.staging.yml ps
docker compose -f docker-compose.staging.yml logs --since=20m backend frontend
curl -sS -i http://localhost:8081/actuator/health
curl -sS -i http://localhost/healthz
```

Consulter les logs Actions du workflow, l’image/tag précédent, les migrations appliquées et Grafana Explore (`${GRAFANA_URL}/explore`) pour erreurs et latence.

## Actions correctives

1. Confirmer que la cause est le déploiement et récupérer le tag stable noté dans `current_tag.txt` ou les métadonnées Actions. Ne pas choisir `staging-latest` si son contenu est incertain.
2. Vérifier que les deux images précédentes existent et que le compose actif utilise les mêmes dépendances/configuration.
3. Sur le VPS staging, remplacer `PREVIOUS_TAG` par le tag confirmé, puis rétablir backend et frontend :

   ```bash
   cd /opt/locavite/staging
   PREVIOUS_TAG="$(cat current_tag.txt)"
   test -n "$PREVIOUS_TAG"
   BACKEND_IMAGE="ghcr.io/amine-genin/locavite-backend:${PREVIOUS_TAG}" \
   FRONTEND_IMAGE="ghcr.io/amine-genin/locavite-frontend:${PREVIOUS_TAG}" \
   docker compose -f docker-compose.staging.yml up -d --remove-orphans
   ```

4. Attendre et vérifier `curl -fsS http://localhost:8081/actuator/health` et `curl -fsS http://localhost/healthz`, puis vérifier les logs et parcours utilisateur.
5. Ne pas restaurer la base automatiquement lors d’un rollback d’image. Une migration de schéma peut être irréversible; évaluer séparément avec DBA, sauvegarde et plan de compatibilité.
6. Pour Kubernetes : `kubectl -n locavite-staging rollout undo deployment/locavite-backend` puis frontend si nécessaire; vérifier `rollout status` pour chaque.
7. Documenter le tag rétabli et geler le nouveau déploiement jusqu’au correctif et à une validation.

## Escalade

L’incident commander approuve le rollback en production et la communication. Escalader à backend/DBA si une migration a changé le schéma ou si les versions d’application ne sont pas rétrocompatibles.

## Post-mortem

- Incident / environnement / date UTC :
- Tag candidat et tag rétabli :
- Impact et durée :
- Détection / cause racine :
- Résultat health checks et validation métier :
- Migration/compatibilité de données impliquée :
- Actions de suivi, responsable, échéance :

