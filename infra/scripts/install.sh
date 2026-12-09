#!/usr/bin/env bash
# Install or update LocaVite on Kubernetes or Docker local infrastructure.
# Usage:
#   ./infra/scripts/install.sh staging locavite-staging staging-latest
#   ./infra/scripts/install.sh production locavite 1.0.0
#   ./infra/scripts/install.sh local

set -Eeuo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
MODE="${1:-}"
NAMESPACE="${2:-}"
IMAGE_TAG="${3:-}"

usage() {
  cat <<'EOF'
Usage:
  install.sh local
  install.sh staging <namespace> <image-tag>
  install.sh production <namespace> <image-tag>
EOF
}

require_command() {
  if ! command -v "$1" >/dev/null 2>&1; then
    echo "Missing required command: $1" >&2
    exit 1
  fi
}

case "$MODE" in
  local)
    require_command docker
    cd "$ROOT_DIR"
    cp -n "$ROOT_DIR/infra/docker/.env.example" "$ROOT_DIR/infra/docker/.env"
    docker compose -f "$ROOT_DIR/infra/docker/docker-compose.yml" up -d
    docker compose -f "$ROOT_DIR/infra/docker/docker-compose.yml" ps
    ;;

  staging|production)
    require_command kubectl
    require_command helm

    if [[ -z "$NAMESPACE" || -z "$IMAGE_TAG" ]]; then
      usage
      exit 2
    fi

    if [[ "$MODE" == "staging" ]]; then
      VALUES_FILE="$ROOT_DIR/infra/helm/locavite/values-staging.yaml"
      TIMEOUT="10m"
    else
      VALUES_FILE="$ROOT_DIR/infra/helm/locavite/values-prod.yaml"
      TIMEOUT="15m"
    fi

    echo "Checking Kubernetes context..."
    kubectl config current-context

    kubectl create namespace "$NAMESPACE" --dry-run=client -o yaml | kubectl apply -f -

    echo "Linting Helm chart..."
    helm lint "$ROOT_DIR/infra/helm/locavite" --values "$VALUES_FILE"

    echo "Installing/upgrading LocaVite..."
    if [[ "$MODE" == "staging" ]]; then
      helm upgrade --install locavite "$ROOT_DIR/infra/helm/locavite" \
        --namespace "$NAMESPACE" \
        --values "$VALUES_FILE" \
        --set backend.image.tag="$IMAGE_TAG" \
        --set frontend.image.tag="$IMAGE_TAG" \
        --atomic \
        --timeout "$TIMEOUT"
    else
      helm upgrade --install locavite "$ROOT_DIR/infra/helm/locavite" \
        --namespace "$NAMESPACE" \
        --values "$VALUES_FILE" \
        --set backend.image.tag="$IMAGE_TAG" \
        --set frontend.image.tag="$IMAGE_TAG" \
        --atomic \
        --timeout "$TIMEOUT"
    fi

    kubectl rollout status "deployment/locavite-backend" --namespace "$NAMESPACE" --timeout=10m
    kubectl rollout status "deployment/locavite-frontend" --namespace "$NAMESPACE" --timeout=10m
    kubectl get pods,svc,ingress --namespace "$NAMESPACE"
    ;;

  *)
    usage
    exit 2
    ;;
esac
