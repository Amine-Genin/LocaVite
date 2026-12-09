#!/usr/bin/env bash
# ==============================================================================
# Bibliothèque partagée : logging structuré et notifications Slack/Discord
# ==============================================================================

log_backup() {
  local level="$1"
  local message="$2"
  local ts
  ts="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  local line="[${ts}] [${level}] ${message}"
  echo "$line"
  if [ -n "${LOG_FILE:-}" ]; then
    mkdir -p "$(dirname "$LOG_FILE")" 2>/dev/null || true
    echo "$line" >> "$LOG_FILE" 2>/dev/null || true
  fi
}

send_backup_notification() {
  local status="$1"
  local component="$2"
  local details="$3"
  local webhook_url="${BACKUP_ALERT_WEBHOOK:-}"

  if [ -z "$webhook_url" ]; then
    log_backup "WARN" "BACKUP_ALERT_WEBHOOK non configuré ; notification ignorée (${status} - ${component})."
    return 0
  fi

  if echo "$webhook_url" | grep -Eq 'discord(app)?\.com/api/webhooks/' && ! echo "$webhook_url" | grep -q '/slack$'; then
    webhook_url="${webhook_url}/slack"
  fi

  local color="#2EB67D"
  local title="Backup LocaVite RÉUSSI : ${component}"
  if [ "$status" != "SUCCESS" ]; then
    color="#E01E5A"
    title="ALERTE ÉCHEC BACKUP LocaVite : ${component}"
  fi

  local host_name
  host_name="$(hostname 2>/dev/null || echo 'unknown-host')"
  local safe_details
  safe_details="$(printf '%s' "$details" | tr '\n' ' ' | sed 's/"/\\"/g')"

  local payload
  payload=$(cat <<EOF
{
  "text": "${title} — ${safe_details}",
  "attachments": [
    {
      "color": "${color}",
      "title": "${title}",
      "text": "${safe_details}",
      "fields": [
        { "title": "Composant", "value": "${component}", "short": true },
        { "title": "Statut", "value": "${status}", "short": true },
        { "title": "Hôte", "value": "${host_name}", "short": true },
        { "title": "Horodatage UTC", "value": "$(date -u +%Y-%m-%dT%H:%M:%SZ)", "short": true }
      ]
    }
  ]
}
EOF
)

  curl -fsS -m 10 -X POST -H "Content-Type: application/json" --data "$payload" "$webhook_url" >/dev/null 2>&1 || \
    log_backup "WARN" "Impossible de délivrer la notification webhook pour ${component}."
}

write_backup_metrics() {
  local component="$1"
  local success="$2"
  local duration_seconds="$3"
  local metrics_dir="${PROMETHEUS_TEXTFILE_DIR:-}"
  if [ -z "$metrics_dir" ] || [ ! -d "$metrics_dir" ]; then
    return 0
  fi

  local metrics_file="${metrics_dir}/locavite_backup_${component}.prom"
  local tmp_file="${metrics_file}.tmp.$$"
  local now_epoch
  now_epoch="$(date +%s)"

  cat <<EOF > "$tmp_file"
# HELP locavite_backup_last_status Statut du dernier backup (1=succès, 0=échec)
# TYPE locavite_backup_last_status gauge
locavite_backup_last_status{component="${component}"} ${success}
# HELP locavite_backup_last_run_timestamp_seconds Horodatage Unix de la dernière exécution
# TYPE locavite_backup_last_run_timestamp_seconds gauge
locavite_backup_last_run_timestamp_seconds{component="${component}"} ${now_epoch}
# HELP locavite_backup_duration_seconds Durée de la dernière sauvegarde en secondes
# TYPE locavite_backup_duration_seconds gauge
locavite_backup_duration_seconds{component="${component}"} ${duration_seconds}
EOF
  mv "$tmp_file" "$metrics_file"
}
