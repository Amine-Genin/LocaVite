#!/usr/bin/env bash
# ==============================================================================
# Test automatisé complet (Drill mensuel / CI) :
# 1. Backup quotidien PostgreSQL (pg_dump + gzip + gpg + S3/MinIO + sha256)
# 2. Restauration vers une base vierge + contrôle d'intégrité des données
# 3. Alerte Slack/Discord en cas d'échec de backup
# 4. Politique de rétention (purge > 30 jours)
# ==============================================================================
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
WORK_DIR="$(mktemp -d)"
MOCK_PID=""

cleanup() {
  if [ -n "$MOCK_PID" ] && kill -0 "$MOCK_PID" 2>/dev/null; then
    kill "$MOCK_PID" 2>/dev/null || true
  fi
  rm -rf "$WORK_DIR"
}
trap cleanup EXIT

export BACKUP_DIR="${WORK_DIR}/backups"
export LOG_FILE="${WORK_DIR}/backup-drill.log"
export BACKUP_PASSPHRASE_FILE="${WORK_DIR}/backup.key"
export PROMETHEUS_TEXTFILE_DIR="${WORK_DIR}/metrics"
export DB_HOST="${DB_HOST:-127.0.0.1}"
export DB_PORT="${DB_PORT:-5432}"
export DB_USER="${DB_USER:-postgres}"
export DB_NAME="${DB_NAME:-locavite}"
export RESTORE_TARGET_DB="${RESTORE_TARGET_DB:-locavite_restore_drill}"
export RETENTION_DAYS="${RETENTION_DAYS:-30}"
export UPLOAD_REMOTE="${UPLOAD_REMOTE:-false}"

mkdir -p "$BACKUP_DIR" "$PROMETHEUS_TEXTFILE_DIR"
printf 'LocaViteDrillSecretKey2026!@#\n' > "$BACKUP_PASSPHRASE_FILE"
chmod 600 "$BACKUP_PASSPHRASE_FILE"

echo "=== [1/4] Test Backup PostgreSQL chiffré (pg_dump + gzip + gpg) ==="
# Prépare un fichier expiré (> 30 jours) pour vérifier la rétention dans la même passe
EXPIRED_BACKUP="${BACKUP_DIR}/${DB_NAME}_19990101T030000Z.sql.gz.gpg"
touch -d "35 days ago" "$EXPIRED_BACKUP"
touch -d "35 days ago" "${EXPIRED_BACKUP}.sha256"

"${SCRIPT_DIR}/backup-db.sh"

LATEST_ARCHIVE="$(find "$BACKUP_DIR" -maxdepth 1 -name "${DB_NAME}_*.sql.gz.gpg" | sort | tail -n 1)"
if [ -z "$LATEST_ARCHIVE" ] || [ ! -s "${LATEST_ARCHIVE}.sha256" ]; then
  echo "❌ Échec : archive GPG ou empreinte SHA-256 manquante."
  exit 1
fi
echo "✅ Backup chiffré créé : ${LATEST_ARCHIVE##*/}"

echo "=== [2/4] Test Rétention (${RETENTION_DAYS} jours) ==="
if [ -e "$EXPIRED_BACKUP" ] || [ -e "${EXPIRED_BACKUP}.sha256" ]; then
  echo "❌ Échec : la sauvegarde expirée (> ${RETENTION_DAYS}j) n'a pas été purgée."
  exit 1
fi
echo "✅ Rétention respectée : l'archive de +35 jours a été purgée et l'archive du jour conservée."

echo "=== [3/4] Test Restauration PostgreSQL vers ${RESTORE_TARGET_DB} ==="
PGSSLMODE="${PGSSLMODE:-prefer}" psql -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d postgres -v ON_ERROR_STOP=1 \
  -c "DROP DATABASE IF EXISTS \"${RESTORE_TARGET_DB}\";" >/dev/null
PGSSLMODE="${PGSSLMODE:-prefer}" psql -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d postgres -v ON_ERROR_STOP=1 \
  -c "CREATE DATABASE \"${RESTORE_TARGET_DB}\";" >/dev/null

TARGET_DB="$RESTORE_TARGET_DB" "${SCRIPT_DIR}/restore-db.sh" "$LATEST_ARCHIVE"

TABLE_COUNT="$(PGSSLMODE="${PGSSLMODE:-prefer}" psql -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$RESTORE_TARGET_DB" -tAc "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public';")"
if [ "${TABLE_COUNT:-0}" -lt 1 ]; then
  echo "❌ Échec : aucune table restaurée dans ${RESTORE_TARGET_DB}."
  exit 1
fi
echo "✅ Restauration validée (${TABLE_COUNT} table(s) vérifiées dans ${RESTORE_TARGET_DB})."

echo "=== [4/4] Test Alerte Webhook en cas d'échec de backup ==="
WEBHOOK_CAPTURE="${WORK_DIR}/webhook_alert.json"
python3 - << 'PY' "$WEBHOOK_CAPTURE" &
import http.server, sys
out = sys.argv[1]
class H(http.server.BaseHTTPRequestHandler):
    def do_POST(self):
        length = int(self.headers.get("Content-Length", "0"))
        body = self.rfile.read(length).decode("utf-8")
        with open(out, "w", encoding="utf-8") as f:
            f.write(body)
        self.send_response(200)
        self.end_headers()
    def log_message(self, *args): pass
http.server.HTTPServer(("127.0.0.1", 18999), H).serve_forever()
PY
MOCK_PID=$!
sleep 1

set +e
BACKUP_ALERT_WEBHOOK="http://127.0.0.1:18999/webhook" DB_NAME="nonexistent_db_9999" "${SCRIPT_DIR}/backup-db.sh" >/dev/null 2>&1
FAIL_EXIT=$?
set -e

if [ "$FAIL_EXIT" -eq 0 ]; then
  echo "❌ Échec : le backup sur une base inexistante aurait dû échouer."
  exit 1
fi
if [ ! -s "$WEBHOOK_CAPTURE" ] || ! grep -q "ALERTE ÉCHEC BACKUP LocaVite" "$WEBHOOK_CAPTURE"; then
  echo "❌ Échec : aucune alerte webhook reçue lors de l'échec simulé."
  exit 1
fi
echo "✅ Alerte d'échec webhook déclenchée et vérifiée."
echo "✅ Drill complet Backup / Restauration / Rétention / Alerte RÉUSSI."
