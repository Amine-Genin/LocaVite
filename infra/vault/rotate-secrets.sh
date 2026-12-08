#!/usr/bin/env bash
# ==============================================================================
# Rotation des secrets applicatifs dans HashiCorp Vault (KV v2) - LocaVite
# Usage : VAULT_ADDR=https://vault.internal:8200 VAULT_TOKEN=... ./rotate-secrets.sh
# ==============================================================================
set -euo pipefail

ENVIRONMENT="${1:-production}"
SECRET_PATH="secret/locavite/${ENVIRONMENT}"

echo "Rotation des secrets Vault pour '${SECRET_PATH}'..."

NEW_JWT_SECRET="$(openssl rand -hex 64)"
NEW_DB_PASSWORD="$(openssl rand -base64 32 | tr -d '/+=' | head -c 32)"
NEW_MINIO_SECRET="$(openssl rand -base64 32 | tr -d '/+=' | head -c 32)"
NEW_BACKUP_PASSPHRASE="$(openssl rand -base64 36 | tr -d '/+=' | head -c 40)"

# Préserve les clés CMI existantes si présentes tout en effectuant la rotation JWT/DB/MinIO
CURRENT_CMI_KEY="$(vault kv get -field=CMI_SECRET_KEY "${SECRET_PATH}" 2>/dev/null || echo 'rotate-via-cmi-portal')"

vault kv put "${SECRET_PATH}" \
  JWT_SECRET="${NEW_JWT_SECRET}" \
  DB_PASSWORD="${NEW_DB_PASSWORD}" \
  MINIO_SECRET_KEY="${NEW_MINIO_SECRET}" \
  BACKUP_PASSPHRASE="${NEW_BACKUP_PASSPHRASE}" \
  CMI_SECRET_KEY="${CURRENT_CMI_KEY}" \
  ROTATED_AT="$(date -u +%Y-%m-%dT%H:%M:%SZ)"

echo "✅ Secrets rotés dans ${SECRET_PATH}. Redémarrez/rechargez les pods avec chevauchement contrôlé."
