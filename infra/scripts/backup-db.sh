#!/usr/bin/env bash
# ==============================================================================
# Sauvegarde automatique PostgreSQL (pg_dump + gzip + GPG) vers S3/MinIO distant
# Rétention : 30 jours | Cron quotidien : 03h00 (/etc/cron.d/locavite-backup)
# RPO : 24h | RTO : 1h
# ==============================================================================
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=./lib/notify.sh
source "${SCRIPT_DIR}/lib/notify.sh"

LOG_FILE="${LOG_FILE:-/var/log/locavite/backup-db.log}"
BACKUP_DIR="${BACKUP_DIR:-/var/backups/locavite/postgres}"
DB_HOST="${DB_HOST:-127.0.0.1}"
DB_PORT="${DB_PORT:-5432}"
DB_NAME="${DB_NAME:-locavite}"
DB_USER="${DB_USER:-locavite}"
RETENTION_DAYS="${RETENTION_DAYS:-30}"
PASSPHRASE_FILE="${BACKUP_PASSPHRASE_FILE:-/etc/locavite/backup.key}"
GPG_RECIPIENT="${GPG_RECIPIENT:-}"
MC_BIN="${MC_BIN:-mc}"
MC_REMOTE_ALIAS="${MC_REMOTE_ALIAS:-locavite-remote}"
S3_BACKUP_BUCKET="${S3_BACKUP_BUCKET:-locavite-backups}"
REMOTE_PREFIX="${REMOTE_PREFIX:-postgres}"
UPLOAD_REMOTE="${UPLOAD_REMOTE:-true}"

START_EPOCH="$(date +%s)"
TIMESTAMP="$(date -u +%Y%m%dT%H%M%SZ)"
OUT_FILE="${BACKUP_DIR}/${DB_NAME}_${TIMESTAMP}.sql.gz.gpg"

on_error() {
  local exit_code="$1"
  local line_no="$2"
  local duration=$(( $(date +%s) - START_EPOCH ))
  rm -f "${OUT_FILE}" "${OUT_FILE}.sha256" 2>/dev/null || true
  log_backup "ERROR" "Échec backup PostgreSQL (code=${exit_code}, ligne=${line_no})."
  write_backup_metrics "postgres" 0 "$duration"
  send_backup_notification "FAILURE" "postgresql" "Échec pg_dump/gpg/upload sur ${DB_NAME} (exit=${exit_code}, ligne=${line_no})."
  exit "$exit_code"
}
trap 'on_error $? $LINENO' ERR

mkdir -p "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"

log_backup "INFO" "Démarrage sauvegarde PostgreSQL [db=${DB_NAME}, host=${DB_HOST}:${DB_PORT}, rétention=${RETENTION_DAYS}j]"

if [ -z "$GPG_RECIPIENT" ] && [ ! -f "$PASSPHRASE_FILE" ]; then
  log_backup "ERROR" "Clé de chiffrement absente : ${PASSPHRASE_FILE} et GPG_RECIPIENT vide."
  exit 1
fi

gpg_encrypt() {
  if [ -n "$GPG_RECIPIENT" ]; then
    gpg --batch --yes --trust-model always --encrypt --recipient "$GPG_RECIPIENT" --output "$OUT_FILE"
  else
    gpg --batch --yes --pinentry-mode loopback --passphrase-file "$PASSPHRASE_FILE" \
        --symmetric --cipher-algo AES256 --output "$OUT_FILE"
  fi
}

PGSSLMODE="${PGSSLMODE:-prefer}" pg_dump \
  -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$DB_NAME" \
  --format=plain --no-owner --no-privileges --clean --if-exists \
  | gzip -9 \
  | gpg_encrypt

if [ ! -s "$OUT_FILE" ]; then
  log_backup "ERROR" "Fichier de sauvegarde vide ou absent : ${OUT_FILE}"
  exit 1
fi

chmod 600 "$OUT_FILE"
sha256sum "$OUT_FILE" > "${OUT_FILE}.sha256"

# Transfert vers S3 / MinIO distant et purge distante > RETENTION_DAYS
if [ "$UPLOAD_REMOTE" = "true" ] && command -v "$MC_BIN" >/dev/null 2>&1; then
  REMOTE_TARGET="${MC_REMOTE_ALIAS}/${S3_BACKUP_BUCKET}/${REMOTE_PREFIX}"
  log_backup "INFO" "Envoi vers stockage distant : ${REMOTE_TARGET}/"
  "$MC_BIN" mb --ignore-existing "${MC_REMOTE_ALIAS}/${S3_BACKUP_BUCKET}" >/dev/null 2>&1 || true
  "$MC_BIN" cp "$OUT_FILE" "${REMOTE_TARGET}/"
  "$MC_BIN" cp "${OUT_FILE}.sha256" "${REMOTE_TARGET}/"
  "$MC_BIN" rm --recursive --force --older-than "${RETENTION_DAYS}d" "${REMOTE_TARGET}/" >/dev/null 2>&1 || true
elif [ "$UPLOAD_REMOTE" = "true" ]; then
  log_backup "ERROR" "Client MinIO '${MC_BIN}' introuvable alors que UPLOAD_REMOTE=true."
  exit 1
fi

# Purge locale des sauvegardes de plus de RETENTION_DAYS jours
log_backup "INFO" "Application rétention locale (${RETENTION_DAYS} jours) dans ${BACKUP_DIR}"
find "$BACKUP_DIR" -maxdepth 1 -type f \( -name "*.sql.gz.gpg" -o -name "*.sha256" \) -mtime "+${RETENTION_DAYS}" -delete

DURATION=$(( $(date +%s) - START_EPOCH ))
SIZE_HUMAN="$(du -h "$OUT_FILE" | cut -f1)"
log_backup "INFO" "Sauvegarde PostgreSQL terminée avec succès (${OUT_FILE}, taille=${SIZE_HUMAN}, durée=${DURATION}s)."
write_backup_metrics "postgres" 1 "$DURATION"
if [ "${NOTIFY_ON_SUCCESS:-false}" = "true" ]; then
  send_backup_notification "SUCCESS" "postgresql" "Backup ${OUT_FILE##*/} (${SIZE_HUMAN}) réussi en ${DURATION}s."
fi
