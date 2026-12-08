#!/usr/bin/env bash
# ==============================================================================
# Synchronisation quotidienne MinIO (mc mirror) vers bucket S3/MinIO distant
# Cron quotidien : 03h30 (/etc/cron.d/locavite-backup)
# ==============================================================================
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=./lib/notify.sh
source "${SCRIPT_DIR}/lib/notify.sh"

LOG_FILE="${LOG_FILE:-/var/log/locavite/backup-minio.log}"
MC_BIN="${MC_BIN:-mc}"
MC_LOCAL_ALIAS="${MC_LOCAL_ALIAS:-locavite-local}"
MC_REMOTE_ALIAS="${MC_REMOTE_ALIAS:-locavite-remote}"
S3_BACKUP_BUCKET="${S3_BACKUP_BUCKET:-locavite-backups}"
MINIO_BUCKETS="${MINIO_BUCKETS:-locavite-documents locavite-vehicles locavite-contracts locavite-invoices locavite-history-docs locavite-exports}"
MIRROR_REMOVE="${MIRROR_REMOVE:-false}"

START_EPOCH="$(date +%s)"

on_error() {
  local exit_code="$1"
  local line_no="$2"
  local duration=$(( $(date +%s) - START_EPOCH ))
  log_backup "ERROR" "Échec synchronisation MinIO (code=${exit_code}, ligne=${line_no})."
  write_backup_metrics "minio" 0 "$duration"
  send_backup_notification "FAILURE" "minio" "Échec mc mirror vers ${MC_REMOTE_ALIAS}/${S3_BACKUP_BUCKET} (exit=${exit_code}, ligne=${line_no})."
  exit "$exit_code"
}
trap 'on_error $? $LINENO' ERR

if ! command -v "$MC_BIN" >/dev/null 2>&1; then
  log_backup "ERROR" "Binaire mc (MinIO Client) introuvable."
  exit 1
fi

"$MC_BIN" mb --ignore-existing "${MC_REMOTE_ALIAS}/${S3_BACKUP_BUCKET}" >/dev/null 2>&1 || true

MIRROR_FLAGS=(--overwrite)
if [ "$MIRROR_REMOVE" = "true" ]; then
  MIRROR_FLAGS+=(--remove)
fi

synced_count=0
for bucket in $MINIO_BUCKETS; do
  if "$MC_BIN" stat "${MC_LOCAL_ALIAS}/${bucket}" >/dev/null 2>&1; then
    target="${MC_REMOTE_ALIAS}/${S3_BACKUP_BUCKET}/minio/${bucket}"
    log_backup "INFO" "Synchronisation mc mirror : ${MC_LOCAL_ALIAS}/${bucket} -> ${target}"
    "$MC_BIN" mirror "${MIRROR_FLAGS[@]}" "${MC_LOCAL_ALIAS}/${bucket}" "${target}"
    synced_count=$((synced_count + 1))
  else
    log_backup "INFO" "Bucket source absent ou vide ignoré : ${MC_LOCAL_ALIAS}/${bucket}"
  fi
done

DURATION=$(( $(date +%s) - START_EPOCH ))
log_backup "INFO" "Backup MinIO terminé (${synced_count} bucket(s) synchronisés en ${DURATION}s)."
write_backup_metrics "minio" 1 "$DURATION"
if [ "${NOTIFY_ON_SUCCESS:-false}" = "true" ]; then
  send_backup_notification "SUCCESS" "minio" "${synced_count} bucket(s) MinIO synchronisés en ${DURATION}s."
fi
