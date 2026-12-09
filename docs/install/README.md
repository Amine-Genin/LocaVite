# Manuel d'installation et de déploiement

Ce manuel permet d'installer LocaVite en développement, staging ou production.

## 1. Prérequis

| Composant | Version recommandée |
|---|---|
| Git | 2.x |
| Java | 21 |
| Maven | 3.9.9 |
| Node.js | 20.18.0 |
| npm | fourni avec Node.js |
| Docker Engine | récent, avec Compose v2 |
| PostgreSQL | 16 |
| Redis | 7 |
| MinIO | image épinglée dans Compose |
| Kubernetes | 1.26+ |
| Helm | 3 |
| kubeseal | pour les SealedSecrets |

Les versions communes Java/Maven/Node sont listées dans `.tool-versions`.

## 2. Récupérer le dépôt

```bash
git clone https://github.com/Amine-Genin/LocaVite.git
cd LocaVite
```

Sur Windows PowerShell, les scripts Bash doivent être lancés depuis Git Bash ou WSL.

## 3. Installation locale avec Docker Compose

### 3.1 Configuration locale

```bash
cp infra/docker/.env.example infra/docker/.env
```

Modifiez les mots de passe locaux si nécessaire. Le fichier `.env` ne doit pas être ajouté à Git.

### 3.2 Installation automatisée

```bash
./infra/scripts/setup-dev.sh
```

Le script vérifie les outils, installe les dépendances frontend, démarre les services Compose et attend leur santé.

### 3.3 Installation manuelle

```bash
docker compose -f infra/docker/docker-compose.yml up -d
docker compose -f infra/docker/docker-compose.yml ps
```

Services locaux :

| Service | Adresse |
|---|---|
| Frontend | `http://localhost:4200` |
| Backend | `http://localhost:8082` |
| Swagger | `http://localhost:8082/swagger-ui.html` |
| PostgreSQL | `localhost:5433` |
| Redis | `localhost:6379` |
| MinIO API | `http://localhost:9000` |
| MinIO Console | `http://localhost:9001` |
| MailHog | `http://localhost:8025` |
| WireMock | `http://localhost:8085` |
| ML | `http://localhost:8000` |

### 3.4 Backend

```bash
cd backend
mvn clean verify
mvn spring-boot:run
```

Variables alternatives via l'environnement :

```bash
export DB_HOST=localhost
export DB_PORT=5433
export DB_NAME=locavite
export DB_USER=locavite
export DB_PASSWORD=locavite_dev_password
export REDIS_HOST=localhost
export REDIS_PORT=6379
export ML_PRICING_URL=http://localhost:8000
```

### 3.5 Frontend

```bash
cd frontend
npm ci
npm start
```

Le proxy Angular cible `http://localhost:8082/api`.

## 4. Configuration des secrets

Ne jamais inscrire de secret réel dans les fichiers Helm versionnés.

Variables sensibles courantes :

```text
JWT_SECRET
DB_PASSWORD
REDIS_PASSWORD
MINIO_SECRET_KEY
CMI_MERCHANT_ID
CMI_TERMINAL_ID
CMI_SECRET_KEY
CMI_STORE_KEY
TWILIO_ACCOUNT_SID
TWILIO_AUTH_TOKEN
VAPID_PRIVATE_KEY
MAIL_PASSWORD
```

### Développement

Copiez `.env.example` vers `.env`. Utilisez uniquement des identifiants locaux.

### Kubernetes

Utilisez un `Secret` géré par SealedSecrets, External Secrets ou Vault.

Le chart accepte un Secret existant :

```yaml
secrets:
  existingSecret: locavite-backend-secrets
  sealedSecrets:
    enabled: false
  fallbackSecret:
    enabled: false
```

Créer un Secret temporaire hors manifeste :

```bash
kubectl create secret generic locavite-backend-secrets \
  --namespace locavite-staging \
  --from-literal=JWT_SECRET='<valeur>' \
  --from-literal=DB_PASSWORD='<valeur>' \
  --from-literal=REDIS_PASSWORD='<valeur>' \
  --from-literal=CMI_STORE_KEY='<valeur>' \
  --dry-run=client -o yaml > /tmp/locavite-secret.yaml
```

Générer un SealedSecret en production :

```bash
kubeseal \
  --format yaml \
  --namespace locavite \
  < /tmp/locavite-secret.yaml \
  > infra/helm/locavite/sealed-secret-generated.yaml
```

N'appliquez pas `/tmp/locavite-secret.yaml` en production si vous pouvez utiliser directement le Secret du contrôleur SealedSecrets ou un coffre.

## 5. Initialisation PostgreSQL et Flyway

Les migrations sont applicables automatiquement au démarrage du backend :

```text
backend/src/main/resources/db/migration/V1__*.sql
...
V40__*.sql
```

La propriété `spring.jpa.hibernate.ddl-auto=validate` exige que Flyway ait appliqué toutes les migrations.

Initialiser une base Docker vierge :

```bash
docker compose -f infra/docker/docker-compose.yml up -d postgres
docker compose -f infra/docker/docker-compose.yml exec postgres \
  pg_isready -U locavite -d locavite
```

Puis démarrer le backend avec `spring.flyway.enabled=true`, par défaut.

Exemple manuel Docker :

```bash
docker compose -f infra/docker/docker-compose.yml exec -T postgres \
  psql -U locavite -d locavite -v ON_ERROR_STOP=1 \
  -c 'SELECT count(*) FROM flyway_schema_history;'
```

Pour Kubernetes, créez d'abord PostgreSQL géré ou déployez votre base externe, puis configurez `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER` et `DB_PASSWORD`.

## 6. Installation staging Kubernetes

Pré-requis du cluster :

- NGINX Ingress Controller ;
- cert-manager ;
- issuers `letsencrypt-staging` et éventuellement SealedSecrets ;
- accès au registre GHCR ;
- PostgreSQL, Redis et stockage accessibles depuis le cluster.

Créer les namespaces et l'espace :

```bash
kubectl create namespace locavite-staging --dry-run=client -o yaml | kubectl apply -f -
kubectl config set-context --current --namespace=locavite-staging
```

Vérifier le chart :

```bash
helm lint infra/helm/locavite -f infra/helm/locavite/values-staging.yaml
helm template locavite infra/helm/locavite \
  --namespace locavite-staging \
  -f infra/helm/locavite/values-staging.yaml > /tmp/locavite-staging.yaml
kubectl apply --dry-run=server -f /tmp/locavite-staging.yaml
```

Remplacer les placeholders SealedSecrets ou définir `secrets.existingSecret` avant installation.

Installation :

```bash
helm upgrade --install locavite infra/helm/locavite \
  --namespace locavite-staging \
  --create-namespace \
  --values infra/helm/locavite/values-staging.yaml \
  --atomic \
  --timeout 10m
```

Commande automatisée :

```bash
./infra/scripts/install.sh staging locavite-staging staging-latest
```

## 7. Installation production Kubernetes

Procéder uniquement après une recette staging validée.

Avant installation :

1. sauvegarder PostgreSQL ;
2. préparer les secrets réels hors Git ;
3. définir les tags d'image approuvés ;
4. configurer les DNS ;
5. préparer cert-manager ;
6. vérifier les bases PostgreSQL et Redis ;
7. vérifier les buckets MinIO ;
8. préparer le rollback.

Créer le namespace :

```bash
kubectl create namespace locavite --dry-run=client -o yaml | kubectl apply -f -
```

Appliquer les valeurs de production :

```bash
helm lint infra/helm/locavite -f infra/helm/locavite/values-prod.yaml
helm upgrade --install locavite infra/helm/locavite \
  --namespace locavite \
  --create-namespace \
  --values infra/helm/locavite/values-prod.yaml \
  --set backend.image.tag=1.0.0 \
  --set frontend.image.tag=1.0.0 \
  --atomic \
  --timeout 15m
```

Commande automatisée :

```bash
./infra/scripts/install.sh production locavite 1.0.0
```

Ne laissez pas les placeholders `AgProdEncrypted...` dans les valeurs de production.

## 8. Vérifications post-installation

### Docker Compose

```bash
docker compose -f infra/docker/docker-compose.yml ps
curl -fsS http://localhost:8082/actuator/health
curl -fsS http://localhost:4200/
docker compose -f infra/docker/docker-compose.yml logs --tail=100 backend
```

Le service backend n'est pas inclus dans le Compose de base : démarrez-le depuis `backend/`.

### Kubernetes

```bash
kubectl get all,pvc,ingress -n locavite-staging
kubectl rollout status deployment/locavite-backend -n locavite-staging
kubectl rollout status deployment/locavite-frontend -n locavite-staging
kubectl get pods -n locavite-staging
```

Smoke tests :

```bash
curl -fsS https://staging.locavite.ma/healthz
curl -fsS https://api.staging.locavite.ma/actuator/health
curl -fsS https://staging.locavite.ma/api/brands
```

Contrôles obligatoires :

- Flyway passe au démarrage ;
- PostgreSQL accepte les connexions TLS ;
- Redis est accessible ;
- les buckets MinIO existent ;
- `/actuator/health` est sain ;
- frontend et API répondent ;
- login et catalogue fonctionnent ;
- création d'une réservation en recette ;
- paiement CMI en environnement test ;
- certificat TLS valide ;
- pods sans redémarrage ;
- logs sans secret ni PII.

## 9. Mise à jour

```bash
helm upgrade locavite infra/helm/locavite \
  --namespace locavite \
  --values infra/helm/locavite/values-prod.yaml \
  --set backend.image.tag=<tag> \
  --set frontend.image.tag=<tag> \
  --atomic \
  --timeout 15m
```

## 10. Rollback

```bash
helm history locavite -n locavite
helm rollback locavite <revision> -n locavite
kubectl rollout status deployment/locavite-backend -n locavite
kubectl rollout status deployment/locavite-frontend -n locavite
```

Si une migration Flyway incompatible a été appliquée, le rollback d'image peut être insuffisant. Suivre `docs/ops/restore.md` et le runbook de rollback.
