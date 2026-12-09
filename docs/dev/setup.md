# Installation de l'environnement de développement

## Prérequis

| Outil | Version de référence |
|---|---|
| Java / Maven | Java 21, Maven 3.9.9 |
| Node.js / npm | Node.js 20.18.0, npm fourni avec Node |
| Angular | Angular 20 (CLI locale) |
| Docker | Docker Engine Desktop récent |
| Docker Compose | v2 |
| Git | dernière version stable |

Les versions communes sont disponibles dans `.tool-versions`.

## Windows

```powershell
winget install EclipseAdoptium.Temurin.21.JDK
winget install Apache.Maven
winget install OpenJS.NodeJS.LTS
winget install Docker.DockerDesktop
```

## macOS

```bash
brew install openjdk@21 maven node
brew install --cask docker
```

## Linux

```bash
sudo apt update
sudo apt install openjdk-21-jdk maven nodejs npm docker.io docker-compose-v2
```

## Récupération du dépôt

```bash
git clone https://github.com/Amine-Genin/LocaVite.git
cd LocaVite
```

## Services locaux

Depuis la racine :

```powershell
docker compose -f infra/docker/docker-compose.yml up -d
docker compose -f infra/docker/docker-compose.yml ps
```

Cette commande démarre PostgreSQL, Redis, MinIO, MailHog, WireMock et le service ML.

| Service | Adresse locale |
|---|---|
| PostgreSQL | `localhost:5433` |
| Redis | `localhost:6379` |
| MinIO API | `http://localhost:9000` |
| Console MinIO | `http://localhost:9001` |
| MailHog | `http://localhost:8025` |
| WireMock CMI | `http://localhost:8085` |
| Service ML | `http://localhost:8000` |

Les identifiants locaux par défaut sont définis dans `infra/docker/.env.example` et dans `docker-compose.yml`. Ne jamais réutiliser ces valeurs en production.

## Backend

```powershell
cd backend
mvn clean verify
mvn spring-boot:run
```

Port de référence du profil par défaut : `8082`. Swagger :

- `http://localhost:8082/swagger-ui.html`
- `http://localhost:8082/v3/api-docs`

Pour lancer un JAR construit :

```powershell
mvn -DskipTests package
java -jar target/locavite-backend-0.1.0-SNAPSHOT.jar
```

## Frontend

```powershell
cd frontend
npm ci
npm start
```

Application : `http://localhost:4200`.

Le proxy Angular `/api` cible `http://localhost:8082`. Vérifier que le backend écoute sur ce port.

## Arrêt

```powershell
docker compose -f infra/docker/docker-compose.yml down
```

Pour supprimer les données locales :

```powershell
docker compose -f infra/docker/docker-compose.yml down -v
```

## Variables utiles

```text
DB_HOST=localhost
DB_PORT=5433
DB_NAME=locavite
DB_USER=locavite
DB_PASSWORD=<secret-local>
REDIS_HOST=localhost
REDIS_PORT=6379
MINIO_ENDPOINT=http://localhost:9000
JWT_SECRET=<secret-au-moins-long>
```
