#!/usr/bin/env bash
# ==============================================================================
# Restauration PostgreSQL depuis une sauvegarde chiffrée (.sql.gz.gpg)
# Supporte un fichier local OU la dernière archive distante S3/MinIO (--latest-remote)
# ==============================================================================
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=./lib/notify.sh
source "${SCRIPT_DIR}/lib/notify.sh"

LOG_FILE="${LOG_FILE:-/var/log/locavite/restore-db.log}"
DB_HOST="${DB_HOST:-127.0.0.1}"
DB_PORT="${DB_PORT:-5432}"
DB_USER="${DB_USER:-locavite}"
TARGET_DB="${TARGET_DB:-${DB_NAME:-locavite}}"
PASSPHRASE_FILE="${BACKUP_PASSPHRASE_FILE:-/etc/locavite/backup.key}"
MC_BIN="${MC_BIN:-mc}"
MC_REMOTE_ALIAS="${MC_REMOTE_ALIAS:-locavite-remote}"
S3_BACKUP_BUCKET="${S3_BACKUP_BUCKET:-locavite-backups}"
REMOTE_PREFIX="${REMOTE_PREFIX:-postgres}"

SOURCE_FILE="${1:-}"
WORK_DIR="$(mktemp -d)"
START_EPOCH="$(date +%s)"

cleanup() {
  rm -rf "$WORK_DIR"
}
trap cleanup EXIT

on_error() {
  local exit_code="$1"
  local line_no="$2"
  log_backup "ERROR" "Échec restauration PostgreSQL vers ${TARGET_DB} (code=${exit_code}, ligne=${line_no})."
  send_backup_notification "FAILURE" "restore-postgresql" "Échec restauration sur ${TARGET_DB} (exit=${exit_code}, ligne=${line_no})."
  exit "$exit_code"
}
trap 'on_error $? $LINENO' ERR

if [ "$SOURCE_FILE" = "--latest-remote" ] || [ -z "$SOURCE_FILE" ]; then
  REMOTE_PATH="${MC_REMOTE_ALIAS}/${S3_BACKUP_BUCKET}/${REMOTE_PREFIX}"
  LATEST_OBJ="$("$MC_BIN" ls "${REMOTE_PATH}/" --json | python3 -c "import json,sys; items=[json.loads(l) for l in sys.stdin if l.strip()]; objs=[i['key'] for i in items if i.get('key','').endswith('.sql.gz.gpg')]; print(sorted(objs)[-1] if objs else '')")"
  if [ -z "$LATEST_OBJ" ]; then
    log_backup "ERROR" "Aucune archive .sql.gz.gpg trouvée sur ${REMOTE_PATH}/"
    exit 1
  fi
  "$MC_BIN" cp "${REMOTE_PATH}/${LATEST_OBJ}" "${WORK_DIR}/${LATEST_OBJ}"
  "$MC_BIN" cp "${REMOTE_PATH}/${LATEST_OBJ}.sha256" "${WORK_DIR}/${LATEST_OBJ}.sha256" >/dev/null 2>&1 || true
  SOURCE_FILE="${WORK_DIR}/${LATEST_OBJ}"
fi

if [ ! -f "$SOURCE_FILE" ]; then
  log_backup "ERROR" "Fichier de sauvegarde introuvable : ${SOURCE_FILE}"
  exit 1
fi

if [ -f "${SOURCE_FILE}.sha256" ]; then
  log_backup "INFO" "Vérification empreinte SHA-256 pour ${SOURCE_FILE##*/}"
  EXPECTED_HASH="$(awk '{print $1}' "${SOURCE_FILE}.sha256")"
  ACTUAL_HASH="$(sha256sum "$SOURCE_FILE" | awk '{print $1}')"
  if [ "$EXPECTED_HASH" != "$ACTUAL_HASH" ]; then
    log_backup "ERROR" "Empreinte SHA-256 invalide (attendu=${EXPECTED_HASH}, obtenu=${ACTUAL_HASH})."
    exit 1
  fi
fi

log_backup "INFO" "Restauration de ${SOURCE_FILE##*/} vers PostgreSQL [db=${TARGET_DB}, host=${DB_HOST}:${DB_PORT}]"

# PostgreSQL 17+ pg_dump includes this harmless reset in plain SQL dumps.
# Older restore servers (for example PostgreSQL 16) do not know the setting;
# drop only the zero/reset form so those servers can still restore the archive.
gpg --batch --yes --pinentry-mode loopback --passphrase-file "$PASSPHRASE_FILE" --decrypt "$SOURCE_FILE" \
  | gunzip -c \
  | awk 'tolower($0) !~ /^[[:space:]]*set[[:space:]]+transaction_timeout[[:space:]]*=[[:space:]]*0;[[:space:]]*$/' \
  | PGSSLMODE="${PGSSLMODE:-prefer}" psql -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$TARGET_DB" -v ON_ERROR_STOP=1 >/dev/null

TABLE_COUNT="$(PGSSLMODE="${PGSSLMODE:-prefer}" psql -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$TARGET_DB" -tAc "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public';")"
DURATION=$(( $(date +%s) - START_EPOCH ))
log_backup "INFO" "Restauration réussie sur ${TARGET_DB} (${TABLE_COUNT} tables en ${DURATION}s, objectif RTO <= 3600s)."
