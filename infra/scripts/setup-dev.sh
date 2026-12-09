#!/usr/bin/env bash
# Prepare a local LocaVite development environment.
# Usage: ./infra/scripts/setup-dev.sh

set -Eeuo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
COMPOSE_FILE="$ROOT_DIR/infra/docker/docker-compose.yml"
ENV_EXAMPLE="$ROOT_DIR/infra/docker/.env.example"
ENV_FILE="$ROOT_DIR/infra/docker/.env"

require_command() {
  if ! command -v "$1" >/dev/null 2>&1; then
    echo "Missing required command: $1" >&2
    exit 1
  fi
}

cd "$ROOT_DIR"

require_command docker
require_command node
require_command npm
require_command java
require_command mvn

echo "Checking Docker Compose..."
docker compose version

echo "Checking required versions..."
java -version
mvn --version
node --version
npm --version

if [[ ! -f "$ENV_FILE" ]]; then
  cp "$ENV_EXAMPLE" "$ENV_FILE"
  echo "Created $ENV_FILE from .env.example"
fi

echo "Starting local infrastructure..."
docker compose -f "$COMPOSE_FILE" up -d

echo "Waiting for PostgreSQL..."
for _ in $(seq 1 30); do
  if docker compose -f "$COMPOSE_FILE" exec -T postgres \
    pg_isready -U locavite -d locavite >/dev/null 2>&1; then
    echo "PostgreSQL is ready."
    break
  fi
  sleep 2
done

if ! docker compose -f "$COMPOSE_FILE" exec -T postgres \
  pg_isready -U locavite -d locavite >/dev/null 2>&1; then
  echo "PostgreSQL did not become ready. See docs/install/troubleshooting.md." >&2
  exit 1
fi

echo "Installing frontend dependencies..."
cd "$ROOT_DIR/frontend"
npm ci

echo "Backend and frontend dependencies are prepared."
echo "Start the backend:"
echo "  cd backend && mvn spring-boot:run"
echo "Start the frontend:"
echo "  cd frontend && npm start"
