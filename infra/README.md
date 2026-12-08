# ⚙️ Infrastructure LocaVite

Le dossier `infra/` regroupe l'ensemble des ressources nécessaires au développement, au déploiement et à l'exploitation de la plateforme **LocaVite**.

## 🏗️ Composants

| Dossier | Contenu |
|---|---|
| `docker/` | Configurations Docker Compose pour le développement local (`docker-compose.yml`), SonarQube (`docker-compose.sonar.yml`) et le staging (`docker-compose.staging.yml`) |
| `helm/locavite/` | Chart Helm 3 complet (`Chart.yaml`, `values-*.yaml`, `templates/`, SealedSecrets) pour déploiement `dev`, `staging` et `prod` |
| `kubernetes/` | Manifests Kubernetes bruts (`backend/`, `frontend/`) : Namespace, Deployments, Services, HPA, PDB, NetworkPolicy et Ingress |
| `load-tests/` | Suite de tests de charge **k6** (`scripts/`, rapports HTML/JSON dans `results/` et analyse dans [`load-tests/README.md`](load-tests/README.md)) |
| `security/` | Configuration **OWASP ZAP** (`zap-config.yaml`, `rules.tsv`, gate CI [`check-zap-report.py`](security/check-zap-report.py)) et rapports dans `zap-reports/` ([`docs/security/owasp-zap.md`](../docs/security/owasp-zap.md)) |
| `scripts/` | Scripts d'automatisation et de test du health check / rollback (`test-staging-rollback.sh`) |
| `security/` | Configuration OWASP ZAP (`zap-config.yaml`, `rules.tsv`), validation CI (`check-zap-report.py`) et rapports archivés (`zap-reports/`) |

---

## 🐳 Environnement local (Docker Compose)

Le fichier `infra/docker/docker-compose.yml` permet de démarrer l'ensemble des dépendances d'infrastructure nécessaires au backend en local.

### 📦 Services inclus

| Service | Image | Port hôte | Rôle | Healthcheck |
|---|---|---|---|---|
| **PostgreSQL** | `postgres:16-alpine` | `5433` (ou `5432`) | Base de données relationnelle | `pg_isready` |
| **Redis** | `redis:7-alpine` | `6379` | Cache et sessions applicatives | `redis-cli ping` |
| **MinIO** | `minio/minio` | `9000` (API) / `9001` (Console) | Stockage objet compatible S3 (documents, CIN, permis, véhicules) | `mc ready local` |
| **MailHog** | `mailhog/mailhog:v1.0.1` | `1025` (SMTP) / `8025` (UI Web) | Serveur SMTP de test pour les e-mails | Port HTTP |

Tous les services communiquent au sein d'un réseau bridge dédié : `locavite-network`.

### 🚀 Démarrage rapide en local

Depuis la racine du projet :

```bash
# 1. Démarrer tous les services en arrière-plan
docker compose -f infra/docker/docker-compose.yml up -d

# 2. Vérifier l'état et les healthchecks des conteneurs
docker compose -f infra/docker/docker-compose.yml ps
```

---

## 🚀 Pipeline de Déploiement Continu Staging (CD)

Le workflow [`.github/workflows/deploy-staging.yml`](../.github/workflows/deploy-staging.yml) orchestre le déploiement automatique sur l'environnement de staging après chaque merge/push sur `main` une fois la CI verte.

### 🔄 Schéma du Cycle de Déploiement

```text
[Push sur main / Merge PR]
           │
           ▼
[Job 1 : verify-ci (Wait & Verify CI Green)]
  - Vérifie que Backend CI & Frontend CI sont au vert sur le commit
           │
           ▼
[Job 2 : build-and-push (Build Docker Backend & Frontend)]
  - Tag: staging-{sha} (court + complet) & staging-latest
  - Multi-stage builds optimisés avec cache GitHub Actions
           │
           ▼
[Push vers GitHub Container Registry (ghcr.io)]
  - ghcr.io/amine-genin/locavite-backend:staging-{sha}
  - ghcr.io/amine-genin/locavite-frontend:staging-{sha}
           │
           ▼
[Job 3 : deploy-staging (Déploiement SSH sur Serveur Staging)]
  - SCP infra/docker/docker-compose.staging.yml -> /opt/locavite/staging/
  - Sauvegarde du tag actif (current_tag.txt) & candidat (candidate_tag.txt)
  - docker pull & docker compose up -d --remove-orphans
           │
           ▼
[Health Check Post-Déploiement]
  - Boucle de vérification curl http://localhost:8081/actuator/health (12 essais x 5s)
  - Vérification Frontend curl http://localhost:80/healthz (6 essais x 3s)
           │
     ┌─────┴─────┐
     ▼           ▼
[Succès]      [Échec du Health Check]
  - Valider tag   - ROLLBACK AUTOMATIQUE
  - Prune images    vers le tag précédent (current_tag.txt)
  - Notify Slack  - Rétablissement conteneurs stables
                  - Alerte Slack / Discord (Erreur)
```

### 🔐 Secrets GitHub Actions Requis

Pour activer le déploiement sur le serveur staging, configurez les secrets suivants dans votre dépôt GitHub (`Settings > Secrets and variables > Actions`) :

| Nom du Secret | Description | Exemple |
|---|---|---|
| `STAGING_HOST` | IP ou nom de domaine FQDN du serveur staging | `staging.locavite.ma` ou `198.51.100.42` |
| `STAGING_USER` | Utilisateur Linux disposant des droits Docker (optionnel, défaut `deploy`) | `deploy` ou `ubuntu` |
| `STAGING_SSH_KEY` | Clé privée SSH (OpenSSH Ed25519 ou RSA) | `-----BEGIN OPENSSH PRIVATE KEY-----...` |
| `STAGING_PORT` | Port SSH du serveur distant (optionnel, défaut `22`) | `22` |
| `SLACK_WEBHOOK` | Webhook Slack ou Discord pour les notifications | `https://hooks.slack.com/services/...` |
| `GITHUB_TOKEN` | Fourni automatiquement par GitHub Actions | Utilisé pour l'API CI et `ghcr.io` |

---

### 📦 Option A : Déploiement sur VPS via SSH & Docker Compose

Si vous devez intervenir directement sur le serveur staging VPS :

```bash
# 1. Se connecter au serveur
ssh deploy@staging.locavite.ma

# 2. Se positionner dans le répertoire applicatif
cd /opt/locavite/staging

# 3. Authentifier Docker auprès de GHCR
echo $CR_PAT | docker login ghcr.io -u <votre-github-user> --password-stdin

# 4. Télécharger les dernières images
docker pull ghcr.io/amine-genin/locavite-backend:staging-latest
docker pull ghcr.io/amine-genin/locavite-frontend:staging-latest

# 5. Démarrer ou mettre à jour la stack
docker compose -f docker-compose.staging.yml up -d

# 6. Vérifier la santé du backend et du frontend
curl -f http://localhost:8081/actuator/health
curl -f http://localhost:80/healthz
```

### ☸️ Option B : Déploiement sur K3s / Kubernetes managé

Les manifests Kubernetes pour un cluster K3s ou Kubernetes managé sont disponibles dans [`infra/kubernetes/staging-deployment.yaml`](kubernetes/staging-deployment.yaml) :

```bash
# 1. Appliquer le namespace, les déploiements, services et ingress
kubectl apply -f infra/kubernetes/staging-deployment.yaml

# 2. Mettre à jour l'image vers un tag spécifique staging-{sha}
kubectl -n locavite-staging set image deployment/locavite-backend \
  backend=ghcr.io/amine-genin/locavite-backend:staging-${SHA}
kubectl -n locavite-staging set image deployment/locavite-frontend \
  frontend=ghcr.io/amine-genin/locavite-frontend:staging-${SHA}

# 3. Vérifier le rollout (Health check via readinessProbe /actuator/health/readiness)
kubectl -n locavite-staging rollout status deployment/locavite-backend --timeout=90s

# 4. En cas d'échec, rollback Kubernetes instantané
kubectl -n locavite-staging rollout undo deployment/locavite-backend
kubectl -n locavite-staging rollout undo deployment/locavite-frontend
```

---

### 🛡️ Procédure de Rollback & Tests de Validation

Le rollback est **automatique** dans le pipeline CI/CD si le Health Check (`/actuator/health` ou `/healthz`) échoue.

Pour déclencher un rollback **manuellement** sur le serveur VPS :

```bash
cd /opt/locavite/staging

# Consulter le tag précédent enregistré
PREVIOUS_TAG=$(cat current_tag.txt)

# Rétablir la version précédente
BACKEND_IMAGE="ghcr.io/amine-genin/locavite-backend:${PREVIOUS_TAG}" \
FRONTEND_IMAGE="ghcr.io/amine-genin/locavite-frontend:${PREVIOUS_TAG}" \
docker compose -f docker-compose.staging.yml up -d --remove-orphans
```

Pour tester le mécanisme de Health Check et de Rollback automatique localement :

```bash
bash infra/scripts/test-staging-rollback.sh
```

---

### 🛑 Arrêt et maintenance locale

```bash
# Arrêter les conteneurs (données conservées dans les volumes)
docker compose -f infra/docker/docker-compose.yml down

# Arrêter les conteneurs ET supprimer les volumes (réinitialisation complète)
docker compose -f infra/docker/docker-compose.yml down -v

# Consulter les logs d'un service spécifique
docker compose -f infra/docker/docker-compose.yml logs -f postgres
docker compose -f infra/docker/docker-compose.yml logs -f minio
```


---

## 🌐 Déploiement Kubernetes (Frontend Angular + Nginx)

Les manifests du frontend se trouvent dans `infra/kubernetes/frontend/` :

| Fichier | Ressource | Rôle |
|---|---|---|
| `deployment.yaml` | `Deployment` | 2 réplicas de `ghcr.io/amine-genin/locavite-frontend:1.0.0`, probes HTTP sur `/` |
| `service.yaml` | `Service` | `ClusterIP` sur le port `80` |
| `ingress.yaml` | `Ingress` | Routage unifié sur `locavite.ma` (`/` → frontend, `/api` → backend) avec TLS partagé (`locavite-tls`) |
| `hpa.yaml` | `HorizontalPodAutoscaler` | Autoscaling `2` → `6` réplicas à `70 %` CPU |

```bash
kubectl apply -f infra/kubernetes/frontend/
kubectl get pods,svc,hpa,ingress -n locavite
```

---

## ☸️ Déploiement Kubernetes (Backend — Production / Staging)

Les manifests Kubernetes complets du backend Spring Boot se trouvent dans `infra/kubernetes/backend/` :

| Fichier | Ressource | Rôle |
|---|---|---|
| `namespace.yaml` | `Namespace` | Isole les ressources dans le namespace `locavite` |
| `serviceaccount.yaml` | `ServiceAccount` | Identité dédiée `locavite-backend-sa` (`automountServiceAccountToken: false`) |
| `configmap.yaml` | `ConfigMap` | Configuration non sensible (`PORT=8080`, `SPRING_PROFILES_ACTIVE=prod`, DB/Redis hosts, IoT) |
| `secret.yaml` | `Secret` | Modèle pour `JWT_SECRET`, `DB_PASSWORD`, clés CMI (à chiffrer via **SealedSecrets** ou **External Secrets**) |
| `deployment.yaml` | `Deployment` | 3 réplicas, `RollingUpdate` (`maxSurge: 1`, `maxUnavailable: 0`), probes `/actuator/health*`, limites `512Mi–1Gi` / `250m–1` CPU |
| `service.yaml` | `Service` | `ClusterIP` exposant le port `80` → `8080` |
| `ingress.yaml` | `Ingress` | Nginx Ingress + TLS automatique via **cert-manager** (`letsencrypt-prod`) |
| `hpa.yaml` | `HorizontalPodAutoscaler` | Autoscaling `3` → `10` réplicas à `70 %` CPU |
| `pdb.yaml` | `PodDisruptionBudget` | Garantit `minAvailable: 2` lors des maintenances |
| `networkpolicy.yaml` | `NetworkPolicy` | Restreint le trafic entrant (Ingress Nginx + namespace) et sortant (DNS, PostgreSQL 5432, Redis 6379, HTTPS 443, ML 8000) |

### 🚀 Déploiement sur cluster (K3s local ou cluster managé)

```bash
# 1. Appliquer tous les manifests dans l'ordre (namespace en premier)
kubectl apply -f infra/kubernetes/backend/namespace.yaml
kubectl apply -f infra/kubernetes/backend/

# 2. Vérifier l'état des pods, du HPA et de l'Ingress
kubectl get pods,svc,hpa,pdb,ingress -n locavite
```

### 🧪 Tests de résilience & scalabilité

- **Rolling update sans downtime** :
  ```bash
  kubectl set image deployment/locavite-backend locavite-backend=ghcr.io/amine-genin/locavite-backend:1.0.1 -n locavite
  kubectl rollout status deployment/locavite-backend -n locavite
  ```
- **Test de charge HPA** :
  ```bash
  kubectl run -i --tty load-generator --rm --image=busybox:1.36 --restart=Never -n locavite -- /bin/sh -c "while sleep 0.01; do wget -q -O- http://locavite-backend/actuator/health; done"
  kubectl get hpa -n locavite -w
  ```

---

## ⛵ Déploiement Multi-Environnements avec Helm 3 (`infra/helm/locavite/`)

Le chart Helm **`locavite`** package l'ensemble de la stack applicative (Backend Spring Boot + Frontend Angular/Nginx, ConfigMap, ServiceAccount, HPA, PDB, NetworkPolicy, Ingress et **SealedSecrets**) pour déployer de façon reproductible sur **dev**, **staging** et **production**.

### 📂 Structure du Chart

```text
infra/helm/locavite/
├── Chart.yaml                      # Métadonnées du chart (apiVersion v2, Helm 3+)
├── .helmignore
├── values.yaml                     # Valeurs par défaut
├── values-dev.yaml                 # Surcharges environnement Développement
├── values-staging.yaml             # Surcharges environnement Staging
├── values-prod.yaml                # Surcharges environnement Production
└── templates/
    ├── _helpers.tpl                # Helpers de nommage, labels et sélecteurs
    ├── NOTES.txt                   # Résumé post-déploiement
    ├── serviceaccount.yaml         # ServiceAccount backend
    ├── configmap.yaml              # Variables d'environnement non sensibles
    ├── sealedsecret.yaml           # Bitnami SealedSecret (secrets chiffrés)
    ├── secret.yaml                 # Secret Kubernetes optionnel (si SealedSecrets désactivé)
    ├── backend-deployment.yaml     # Deployment backend + checksum ConfigMap + probes
    ├── backend-service.yaml        # Service ClusterIP backend
    ├── backend-hpa.yaml            # HorizontalPodAutoscaler backend
    ├── backend-pdb.yaml            # PodDisruptionBudget backend
    ├── backend-networkpolicy.yaml  # NetworkPolicy d'isolation backend
    ├── backend-ingress.yaml        # Ingress API (`api.locavite.ma`)
    ├── frontend-deployment.yaml    # Deployment frontend Nginx
    ├── frontend-service.yaml       # Service ClusterIP frontend
    ├── frontend-hpa.yaml           # HorizontalPodAutoscaler frontend
    ├── frontend-pdb.yaml           # PodDisruptionBudget frontend
    └── frontend-ingress.yaml       # Ingress unifié (`/` → frontend, `/api` → backend)
```

### 🌍 Comparatif des Environnements

| Paramètre | `values-dev.yaml` | `values-staging.yaml` | `values-prod.yaml` |
|---|---|---|---|
| **Namespace suggéré** | `locavite-dev` | `locavite-staging` | `locavite` |
| **Tag images** | `dev` | `staging-latest` | `1.0.0` |
| **Réplicas Backend** | `1` | `2` (HPA `2` → `5`) | `3` (HPA `3` → `10`) |
| **Réplicas Frontend** | `1` | `2` (HPA `2` → `4`) | `2` (HPA `2` → `6`) |
| **PDB / NetworkPolicy** | Désactivés | Activés (`minAvailable: 1`) | Activés (`minAvailable: 2` / `1`) |
| **TLS Cert-Manager** | Désactivé (HTTP local) | `letsencrypt-staging` | `letsencrypt-prod` |
| **Domaines Ingress** | `dev.locavite.local` / `api.dev.locavite.local` | `staging.locavite.ma` / `api.staging.locavite.ma` | `locavite.ma` / `api.locavite.ma` |

### 🔐 Gestion des Secrets via SealedSecrets (Bitnami)

Le chart utilise par défaut un manifest `SealedSecret` (`bitnami.com/v1alpha1`) pour ne jamais stocker de secrets en clair dans Git :

```bash
# 1. Générer un Secret Kubernetes en local (dry-run) puis le chiffrer avec kubeseal
kubectl create secret generic locavite-backend-secrets \
  --namespace locavite \
  --from-literal=JWT_SECRET="..." \
  --from-literal=DB_PASSWORD="..." \
  --from-literal=REDIS_PASSWORD="..." \
  --from-literal=CMI_CLIENT_ID="..." \
  --from-literal=CMI_STORE_KEY="..." \
  --from-literal=MAIL_PASSWORD="..." \
  --dry-run=client -o yaml | \
  kubeseal --controller-namespace kube-system --format yaml > sealed-backend.yaml

# 2. Copier les entrées de spec.encryptedData dans values-<env>.yaml (secrets.sealedSecrets.encryptedData)
```

> **Cluster local sans contrôleur SealedSecrets** : passez `--set secrets.sealedSecrets.enabled=false --set secrets.fallbackSecret.enabled=true` (ou renseignez `secrets.existingSecret`).

### ✅ Validation locale (Lint & Template)

```bash
# Vérifier la syntaxe et les bonnes pratiques du chart
helm lint ./infra/helm/locavite
helm lint ./infra/helm/locavite -f ./infra/helm/locavite/values-dev.yaml
helm lint ./infra/helm/locavite -f ./infra/helm/locavite/values-staging.yaml
helm lint ./infra/helm/locavite -f ./infra/helm/locavite/values-prod.yaml

# Générer et inspecter les manifests Kubernetes par environnement
helm template locavite ./infra/helm/locavite -n locavite-dev -f ./infra/helm/locavite/values-dev.yaml
helm template locavite ./infra/helm/locavite -n locavite-staging -f ./infra/helm/locavite/values-staging.yaml
helm template locavite ./infra/helm/locavite -n locavite -f ./infra/helm/locavite/values-prod.yaml
```

### 🚀 Déploiement, Mise à jour et Rollback

```bash
# Déploiement en Développement
helm upgrade --install locavite ./infra/helm/locavite \
  --namespace locavite-dev --create-namespace \
  -f ./infra/helm/locavite/values-dev.yaml

# Déploiement en Staging
helm upgrade --install locavite ./infra/helm/locavite \
  --namespace locavite-staging --create-namespace \
  -f ./infra/helm/locavite/values-staging.yaml \
  --set backend.image.tag=staging-${SHA} \
  --set frontend.image.tag=staging-${SHA}

# Déploiement en Production
helm install locavite ./infra/helm/locavite \
  --namespace locavite --create-namespace \
  -f ./infra/helm/locavite/values-prod.yaml

# Vérifier le statut et l'historique des révisions
helm status locavite -n locavite
helm history locavite -n locavite

# Rollback vers une révision précédente (ex: révision 1)
helm rollback locavite 1 -n locavite
```

---

## 🛡️ Sécurité applicative (OWASP ZAP)

Le workflow [`.github/workflows/owasp-zap.yml`](../.github/workflows/owasp-zap.yml) exécute automatiquement un **baseline scan** à chaque Pull Request et un **full scan** hebdomadaire avec `ghcr.io/zaproxy/zaproxy:stable`.

- Configuration ZAP : [`infra/security/zap-config.yaml`](security/zap-config.yaml) & [`infra/security/rules.tsv`](security/rules.tsv)
- Script d'enforcement CI : [`infra/security/check-zap-report.py`](security/check-zap-report.py) (bloque la CI si `High` ou `Critical`)
- Rapports archivés : [`infra/security/zap-reports/`](security/zap-reports/README.md)
- Documentation complète : [`docs/security/owasp-zap.md`](../docs/security/owasp-zap.md)


