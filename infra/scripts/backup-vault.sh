#!/usr/bin/env bash
# ==============================================================================
# Export hebdomadaire chiffré des secrets HashiCorp Vault (GPG AES-256 + S3/MinIO)
# Cron hebdomadaire : dimanche 04h00 (/etc/cron.d/locavite-backup)
# ==============================================================================
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=./lib/notify.sh
source "${SCRIPT_DIR}/lib/notify.sh"

LOG_FILE="${LOG_FILE:-/var/log/locavite/backup-vault.log}"
BACKUP_DIR="${BACKUP_DIR:-/var/backups/locavite/vault}"
VAULT_ADDR="${VAULT_ADDR:-https://127.0.0.1:8200}"
VAULT_KV_MOUNT="${VAULT_KV_MOUNT:-secret}"
VAULT_KV_PREFIX="${VAULT_KV_PREFIX:-locavite}"
VAULT_BACKUP_MODE="${VAULT_BACKUP_MODE:-kv}" # 'raft' ou 'kv'
PASSPHRASE_FILE="${BACKUP_PASSPHRASE_FILE:-/etc/locavite/backup.key}"
RETENTION_DAYS="${VAULT_RETENTION_DAYS:-90}"
MC_BIN="${MC_BIN:-mc}"
MC_REMOTE_ALIAS="${MC_REMOTE_ALIAS:-locavite-remote}"
S3_BACKUP_BUCKET="${S3_BACKUP_BUCKET:-locavite-backups}"
UPLOAD_REMOTE="${UPLOAD_REMOTE:-true}"

START_EPOCH="$(date +%s)"
TIMESTAMP="$(date -u +%Y%m%dT%H%M%SZ)"
WORK_DIR="$(mktemp -d)"
OUT_FILE="${BACKUP_DIR}/vault_${VAULT_BACKUP_MODE}_${TIMESTAMP}.tar.gz.gpg"

cleanup() {
  rm -rf "$WORK_DIR"
}
trap cleanup EXIT

on_error() {
  local exit_code="$1"
  local line_no="$2"
  local duration=$(( $(date +%s) - START_EPOCH ))
  rm -f "${OUT_FILE}" "${OUT_FILE}.sha256" 2>/dev/null || true
  log_backup "ERROR" "Échec backup Vault (code=${exit_code}, ligne=${line_no})."
  write_backup_metrics "vault" 0 "$duration"
  send_backup_notification "FAILURE" "vault" "Échec export chiffré Vault (mode=${VAULT_BACKUP_MODE}, exit=${exit_code}, ligne=${line_no})."
  exit "$exit_code"
}
trap 'on_error $? $LINENO' ERR

mkdir -p "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR" "$WORK_DIR"

if [ ! -f "$PASSPHRASE_FILE" ]; then
  log_backup "ERROR" "Clé de chiffrement absente : ${PASSPHRASE_FILE}."
  exit 1
fi

if ! command -v vault >/dev/null 2>&1; then
  log_backup "ERROR" "CLI vault introuvable."
  exit 1
fi

export VAULT_ADDR
log_backup "INFO" "Démarrage backup Vault [mode=${VAULT_BACKUP_MODE}, addr=${VAULT_ADDR}]"

if [ "$VAULT_BACKUP_MODE" = "raft" ]; then
  vault operator raft snapshot save "${WORK_DIR}/vault-raft.snap"
else
  KEYS_JSON="$(vault kv list -format=json "${VAULT_KV_MOUNT}/${VAULT_KV_PREFIX}")"
  while IFS= read -r key; do
    [ -z "$key" ] && continue
    clean_key="${key%/}"
    vault kv get -format=json "${VAULT_KV_MOUNT}/${VAULT_KV_PREFIX}/${clean_key}" > "${WORK_DIR}/${clean_key}.json"
  done < <(printf '%s' "$KEYS_JSON" | python3 -c "import json,sys; print('\n'.join(json.load(sys.stdin)))")
fi

tar -czf - -C "$WORK_DIR" . \
  | gpg --batch --yes --pinentry-mode loopback --passphrase-file "$PASSPHRASE_FILE" \
        --symmetric --cipher-algo AES256 --output "$OUT_FILE"

chmod 600 "$OUT_FILE"
sha256sum "$OUT_FILE" > "${OUT_FILE}.sha256"

if [ "$UPLOAD_REMOTE" = "true" ] && command -v "$MC_BIN" >/dev/null 2>&1; then
  REMOTE_TARGET="${MC_REMOTE_ALIAS}/${S3_BACKUP_BUCKET}/vault"
  "$MC_BIN" mb --ignore-existing "${MC_REMOTE_ALIAS}/${S3_BACKUP_BUCKET}" >/dev/null 2>&1 || true
  "$MC_BIN" cp "$OUT_FILE" "${REMOTE_TARGET}/"
  "$MC_BIN" cp "${OUT_FILE}.sha256" "${REMOTE_TARGET}/"
  "$MC_BIN" rm --recursive --force --older-than "${RETENTION_DAYS}d" "${REMOTE_TARGET}/" >/dev/null 2>&1 || true
fi

find "$BACKUP_DIR" -maxdepth 1 -type f \( -name "vault_*.tar.gz.gpg" -o -name "vault_*.sha256" \) -mtime "+${RETENTION_DAYS}" -delete

DURATION=$(( $(date +%s) - START_EPOCH ))
log_backup "INFO" "Sauvegarde chiffrée Vault terminée (${OUT_FILE##*/} en ${DURATION}s)."
write_backup_metrics "vault" 1 "$DURATION"
if [ "${NOTIFY_ON_SUCCESS:-false}" = "true" ]; then
  send_backup_notification "SUCCESS" "vault" "Export Vault ${OUT_FILE##*/} réussi en ${DURATION}s."
fi
