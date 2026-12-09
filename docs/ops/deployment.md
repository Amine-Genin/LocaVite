# Procédure de déploiement

## Environnements

| Environnement | Technologies | Déclencheur |
|---|---|---|
| Développement | Docker Compose / Spring Boot / Angular | manuel |
| Staging | Docker Compose sur VPS | push sur `main` |
| Production | Kubernetes/Helm ou Docker Compose | release approuvée |

## Déploiement local

```powershell
docker compose -f infra/docker/docker-compose.yml up -d
cd backend
mvn spring-boot:run
cd ../frontend
npm start
```

## Déploiement staging automatique

La branche `main` déclenche `.github/workflows/deploy-staging.yml`.

Étapes :

1. vérifier le succès des CI Backend et Frontend ;
2. déterminer le tag `staging-<sha court>` ;
3. construire les images backend et frontend ;
4. pousser les images dans GHCR ;
5. effectuer les scans Trivy ;
6. se connecter au VPS par SSH ;
7. déployer `docker-compose.staging.yml` ;
8. exécuter les health checks ;
9. conserver la version précédente pour rollback.

Exécution manuelle :

```text
GitHub Actions -> Deploy Staging -> Run workflow
```

## Images

```text
ghcr.io/amine-genin/locavite-backend:<tag>
ghcr.io/amine-genin/locavite-frontend:<tag>
```

## Déploiement staging Compose

Sur le serveur :

```bash
cd /opt/locavite/staging
docker compose -f docker-compose.staging.yml pull
docker compose -f docker-compose.staging.yml up -d --remove-orphans
docker compose -f docker-compose.staging.yml ps
curl -fsS http://127.0.0.1:8081/actuator/health
curl -fsS http://127.0.0.1/healthz
```

## Vérifications post-déploiement

- Swagger public désactivé en staging ;
- `/actuator/health` accessible aux sondes ;
- PostgreSQL migré par Flyway ;
- Redis et MinIO accessibles ;
- certificat TLS valide ;
- fronts et proxys servent la bonne image ;
- paiement CMI en mode test ;
- aucun secret dans les variables visibles ;
- logs sans PII ni tokens.

## Déploiement Kubernetes/Helm

Les manifests Helm sont dans `infra/helm/locavite/`.

```bash
helm upgrade --install locavite infra/helm/locavite \
  --namespace locavite \
  --create-namespace \
  --values infra/helm/locavite/values-staging.yaml

kubectl rollout status deployment/locavite-backend -n locavite
kubectl rollout status deployment/locavite-frontend -n locavite
kubectl get pods -n locavite
```

Les valeurs de production doivent être injectées par un gestionnaire externe de secrets.

## Rollback

### Docker Compose

```bash
TAG=<tag précédent>
export BACKEND_IMAGE="ghcr.io/amine-genin/locavite-backend:${TAG}"
export FRONTEND_IMAGE="ghcr.io/amine-genin/locavite-frontend:${TAG}"
docker compose -f docker-compose.staging.yml up -d
```

Le tag précédent est également conservé dans `current_tag.txt` par la workflow staging.

### Kubernetes

```bash
kubectl rollout undo deployment/locavite-backend -n locavite
kubectl rollout undo deployment/locavite-frontend -n locavite
kubectl rollout status deployment/locavite-backend -n locavite
kubectl rollout status deployment/locavite-frontend -n locavite
```

Les rollbacks d'image ne doivent pas être utilisés pour inverser une migration de base incompatible. Consulter le runbook de rollback et appliquer une procédure de restauration si nécessaire.
