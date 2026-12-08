#!/usr/bin/env bash
# ==============================================================================
# Sauvegarde PostgreSQL chiffrée (AES-256) avec empreinte SHA-256 et rétention
# ==============================================================================
set -euo pipefail

BACKUP_DIR="${BACKUP_DIR:-/var/backups/locavite/postgres}"
DB_HOST="${DB_HOST:-127.0.0.1}"
DB_PORT="${DB_PORT:-5432}"
DB_NAME="${DB_NAME:-locavite}"
DB_USER="${DB_USER:-locavite_backup}"
RETENTION_DAYS="${RETENTION_DAYS:-30}"
PASSPHRASE_FILE="${BACKUP_PASSPHRASE_FILE:-/etc/locavite/backup.key}"

mkdir -p "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"

TIMESTAMP="$(date -u +%Y%m%dT%H%M%SZ)"
OUT_FILE="${BACKUP_DIR}/${DB_NAME}_${TIMESTAMP}.sql.gz.gpg"

if [ ! -f "$PASSPHRASE_FILE" ]; then
  echo "❌ Clé de chiffrement absente : $PASSPHRASE_FILE (injecter depuis Vault)." >&2
  exit 1
fi

PGSSLMODE="${PGSSLMODE:-verify-full}" pg_dump -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$DB_NAME" --no-owner --no-privileges \
  | gzip -9 \
  | gpg --batch --yes --pinentry-mode loopback --passphrase-file "$PASSPHRASE_FILE" \
        --symmetric --cipher-algo AES256 --output "$OUT_FILE"

chmod 600 "$OUT_FILE"
sha256sum "$OUT_FILE" > "${OUT_FILE}.sha256"

# Suppression des sauvegardes au-delà de RETENTION_DAYS
find "$BACKUP_DIR" -type f \( -name "*.gpg" -o -name "*.sha256" \) -mtime "+${RETENTION_DAYS}" -delete

echo "✅ Sauvegarde chiffrée générée : ${OUT_FILE}"
