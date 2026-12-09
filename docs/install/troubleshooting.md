# Dépannage — installation et déploiement

## Docker n'est pas accessible

Symptômes :

- `Cannot connect to the Docker daemon` ;
- `dockerDesktopLinuxEngine` introuvable ;
- Docker Compose indique une erreur de socket.

Solutions :

1. démarrer Docker Desktop ;
2. attendre que le moteur Linux soit démarré ;
3. vérifier `docker version` ;
4. redémarrer Docker Desktop ;
5. sur Linux, vérifier que l'utilisateur appartient au groupe `docker`.

```bash
docker version
docker info
docker compose version
```

## Port déjà utilisé

Ports utilisés par défaut :

- PostgreSQL : `5433` ;
- Redis : `6379` ;
- MinIO : `9000/9001` ;
- backend : `8082` ;
- frontend : `4200` ;
- MailHog : `1025/8025` ;
- WireMock : `8085`.

Solutions :

```bash
cp infra/docker/.env.example infra/docker/.env
```

Modifiez `POSTGRES_PORT`, `MINIO_PORT`, `MINIO_CONSOLE_PORT`, `REDIS_PORT`, `MAILHOG_*`, `WIREMOCK_PORT` ou `ML_SERVICE_PORT`.

Sur Windows, recherchez le processus :

```powershell
Get-NetTCPConnection -LocalPort 5433
```

## PostgreSQL ne devient pas sain

```bash
docker compose -f infra/docker/docker-compose.yml logs postgres
docker compose -f infra/docker/docker-compose.yml exec postgres \
  pg_isready -U locavite -d locavite
```

Vérifiez :

- `POSTGRES_PASSWORD` ;
- le port hôte ;
- l'existence du volume ;
- les anciennes données initialisées avec d'autres identifiants.

Pour recommencer avec les données locales :

```bash
docker compose -f infra/docker/docker-compose.yml down -v
docker compose -f infra/docker/docker-compose.yml up -d postgres
```

Cette commande supprime les données locales.

## Flyway échoue au démarrage

Messages fréquents :

- migration déjà appliquée mais différentes ;
- checksum invalide ;
- colonne ou table absente ;
- Hikari unable to obtain connection.

Vérifiez :

```sql
SELECT * FROM flyway_schema_history ORDER BY installed_rank;
```

Ne modifiez jamais une migration déjà appliquée. Corrigez avec une nouvelle migration `V41__...sql` ou restaurez une base cohérente.

Si le backend reste bloqué :

```bash
docker compose -f infra/docker/docker-compose.yml logs postgres
cd backend
mvn spring-boot:run
```

## `ddl-auto=validate` échoue

Vérifiez que Flyway est terminé avant Hibernate. Ne passez pas temporairement à `create-drop` sur les données de staging ou production.

## Backend inaccessible sur 8082

Vérifiez :

```bash
curl -i http://localhost:8082/actuator/health
curl -i http://localhost:8082/v3/api-docs
```

Contrôlez `PORT`, `DB_HOST`, `DB_PORT`, `REDIS_HOST` et `MINIO_ENDPOINT`. La valeur Docker peut être `8081` alors que le profil local utilise `8082`.

## Frontend inaccessible ou API 500

Vérifiez que `npm start` tourne dans `frontend/` et que le backend écoute sur `8082`.

```bash
cd frontend
npm ci
npm start
```

Examinez `frontend/proxy.conf.json`. L'API doit passer par `/api`.

## Erreur PowerShell `npm.ps1 cannot be loaded`

Utilisez `npm.cmd` ou Git Bash :

```powershell
npm.cmd start
npm.cmd ci
```

Ou autorisez temporairement les scripts pour l'utilisateur courant :

```powershell
Set-ExecutionPolicy -Scope CurrentUser RemoteSigned
```

## Problèmes Node ou Angular

Utilisez les versions recommandées :

```bash
node --version
npm --version
```

Reconstruisez les dépendances :

```bash
cd frontend
rm -rf node_modules dist
npm ci
npm run build
```

Sous Windows PowerShell, utilisez `Remove-Item -Recurse -Force node_modules,dist` si nécessaire.

## Maven échoue sur Windows

Évitez les chemins contenant des caractères incompatibles ou espace si possible. Reconstruisez avec :

```bash
cd backend
mvn clean verify
java -jar target/locavite-backend-0.1.0-SNAPSHOT.jar
```

## Helm : chart invalid ou CRD absent

```bash
helm lint infra/helm/locavite -f infra/helm/locavite/values-staging.yaml
kubectl apply --dry-run=server -f /tmp/locavite-staging.yaml
```

Installez les CRD nécessaires pour cert-manager et SealedSecrets avant le chart.

## SealedSecrets placeholders

Les valeurs commençant par `AgStagingEncrypted` ou `AgProdEncrypted` ne sont pas utilisables en déploiement réel.

Solutions :

- remplacer par de vraies valeurs `kubeseal` ;
- utiliser `secrets.existingSecret` ;
- désactiver les SealedSecrets sur une machine locale ;
- activer le fallback uniquement dans un environnement jetable.

## Secret Kubernetes introuvable

```bash
kubectl get secret -n locavite-staging
kubectl describe pod -n locavite-staging
kubectl logs deployment/locavite-backend -n locavite-staging
```

Vérifiez que le Secret existe dans le même namespace que le pod.

## Ingress ou certificat TLS absent

```bash
kubectl get ingress -n locavite-staging
kubectl describe ingress -n locavite-staging
kubectl get certificate -n locavite-staging
kubectl describe certificate -n locavite-staging
```

Contrôlez :

- DNS vers l'adresse LoadBalancer ;
- NGINX Ingress ;
- cert-manager ;
- nom de domaine ;
- issuer staging/production ;
- Secret TLS.

## Pods Pending ou CrashLoopBackOff

```bash
kubectl get pods -n locavite-staging
kubectl describe pod <pod> -n locavite-staging
kubectl logs <pod> -n locavite-staging --previous
kubectl rollout status deployment/locavite-backend -n locavite-staging
```

Causes courantes :

- ressources insuffisantes ;
- pull GHCR refusé ;
- Secret absent ;
- DB ou Redis inaccessible ;
- probe démarrant trop tôt ;
- variables `DB_HOST` incorrectes.

## Webhook CMI rejeté

Vérifiez :

- `CMI_STORE_KEY` ;
- signature HMAC-SHA512 ;
- HTTPS ;
- adresse IP whitelistée ;
- le rate limit ;
- `CMI_WEBHOOK_REQUIRE_HTTPS`.

Les logs ne doivent pas afficher les clés réelles.

## ML indisponible

Le backend possède un fallback. Vérifiez :

```bash
curl -fsS http://localhost:8000/health
docker compose -f infra/docker/docker-compose.yml logs ml-service
```

Sous Kubernetes, `ML_PRICING_BASE_URL` doit pointer vers le service interne réel.

## MinIO inaccessible

```bash
docker compose -f infra/docker/docker-compose.yml logs minio
curl -i http://localhost:9000/minio/health/live
```

Vérifiez les clés root, le bucket, l'endpoint interne Docker et le volume.

## Redis inaccessible

```bash
docker compose -f infra/docker/docker-compose.yml exec redis redis-cli ping
docker compose -f infra/docker/docker-compose.yml logs redis
```

## Health check Kubernetes échoue

Le chart utilise :

- startup `/actuator/health` ;
- readiness `/actuator/health/readiness` ;
- liveness `/actuator/health/liveness`.

Le backend doit démarrer avec PostgreSQL, Redis et MinIO disponibles. Vérifiez les logs et augmentez `startup.failureThreshold` uniquement si le démarrage réel dépasse le délai.

## Rollback échoue

```bash
helm history locavite -n locavite
helm rollback locavite <revision> -n locavite
kubectl get pods -n locavite
```

Si Flyway a modifié le schéma de manière incompatible, restaurez PostgreSQL selon `docs/ops/restore.md` avant de relancer l'ancien binaire.
