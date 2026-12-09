# Procédure de Sauvegarde & Restauration (PRA / DRP) — LocaVite

Ce document décrit les procédures d'exploitation des sauvegardes automatisées, de restauration après sinistre et des tests mensuels de reprise d'activité pour la plateforme **LocaVite**.

---

## 1. Objectifs de Reprise (RTO / RPO)

| Indicateur | Cible | Garantie technique |
|---|---|---|
| **RPO (Recovery Point Objective)** | **≤ 24 heures** | Backups quotidiens automatisés à 03h00 (PostgreSQL) et 03h30 (MinIO) répliqués sur stockage S3/MinIO distant + alertes immédiates en cas d'échec. |
| **RTO (Recovery Time Objective)** | **≤ 1 heure** | Restauration automatisée via [`restore-db.sh`](../../infra/scripts/restore-db.sh) et `mc mirror` en ~10–25 minutes sur base neuve ou existante. |

### Budget temps indicatif pour tenir le RTO < 1h
1. Détection & qualification incident : **5 min**
2. Récupération de l'archive GPG + contrôle SHA-256 : **5 min**
3. Déchiffrement & réinjection PostgreSQL (`restore-db.sh`) : **10–20 min**
4. Resynchronisation MinIO (`mc mirror`) + redémarrage backend : **10 min**
5. Validation `/actuator/health`, migrations Flyway et tests smoke : **5–10 min**

---

## 2. Inventaire & Planification des Sauvegardes

Fichier cron : [`infra/cron/locavite-backup`](../../infra/cron/locavite-backup) déployé vers `/etc/cron.d/locavite-backup`.

| Composant | Fréquence | Horaire | Script | Stockage & Rétention |
|---|---|---|---|---|
| **PostgreSQL** | Quotidienne | `03h00` UTC | [`backup-db.sh`](../../infra/scripts/backup-db.sh) | `pg_dump` + `gzip` + `gpg` (`AES256`) + `.sha256` -> local + S3/MinIO distant (**30 jours**) |
| **MinIO (S3 objets)** | Quotidienne | `03h30` UTC | [`backup-minio.sh`](../../infra/scripts/backup-minio.sh) | `mc mirror` des buckets (`locavite-documents`, `locavite-vehicles`, `locavite-contracts`, `locavite-invoices`, `locavite-history-docs`, `locavite-exports`) vers bucket distant |
| **HashiCorp Vault** | Hebdomadaire | Dimanche `04h00` UTC | [`backup-vault.sh`](../../infra/scripts/backup-vault.sh) | Export KVv2 ou snapshot Raft chiffré `tar.gz.gpg` (`AES256`) + `.sha256` -> S3/MinIO distant (**90 jours**) |
| **Test de restauration** | Mensuelle | 1er du mois `05h00` UTC | [`test-backup-restore.sh`](../../infra/scripts/test-backup-restore.sh) | Drill automatisé (VPS + GitHub Actions [`backup-drill.yml`](../../.github/workflows/backup-drill.yml)) |

### Installation sur le VPS
```bash
sudo mkdir -p /etc/locavite /var/log/locavite /var/backups/locavite/{postgres,vault}
sudo chmod 700 /etc/locavite /var/backups/locavite
sudo cp infra/cron/locavite-backup /etc/cron.d/locavite-backup
sudo chmod 644 /etc/cron.d/locavite-backup
```
Placer la clé de chiffrement dans `/etc/locavite/backup.key` (`chmod 600`) et les variables d'environnement (`PGPASSWORD`, `BACKUP_ALERT_WEBHOOK`, `VAULT_TOKEN`) dans `/etc/locavite/backup.env` (`chmod 600`).

---

## 3. Procédure de Restauration PostgreSQL

### Option A : Restauration automatisée (recommandée)
```bash
# Arrêter temporairement l'écriture applicative
docker compose -f /opt/locavite/staging/docker-compose.staging.yml stop backend

# Restaurer la dernière archive chiffrée depuis S3/MinIO distant
set -a && source /etc/locavite/backup.env && set +a
TARGET_DB=locavite /opt/locavite/infra/scripts/restore-db.sh --latest-remote

# Redémarrer le backend et vérifier la santé
docker compose -f /opt/locavite/staging/docker-compose.staging.yml start backend
curl -fsS http://127.0.0.1:8081/actuator/health
```

### Option B : Restauration manuelle pas-à-pas
```bash
# 1. Lister et télécharger la sauvegarde + son empreinte
mc ls locavite-remote/locavite-backups/postgres/
mc cp locavite-remote/locavite-backups/postgres/locavite_YYYYMMDDTHHMMSSZ.sql.gz.gpg /tmp/
mc cp locavite-remote/locavite-backups/postgres/locavite_YYYYMMDDTHHMMSSZ.sql.gz.gpg.sha256 /tmp/

# 2. Vérifier l'intégrité SHA-256
(cd /tmp && sha256sum -c locavite_YYYYMMDDTHHMMSSZ.sql.gz.gpg.sha256)

# 3. Déchiffrer, décompresser et restaurer
gpg --batch --yes --pinentry-mode loopback --passphrase-file /etc/locavite/backup.key \
    --decrypt /tmp/locavite_YYYYMMDDTHHMMSSZ.sql.gz.gpg \
  | gunzip -c \
  | psql -h 127.0.0.1 -p 5432 -U locavite -d locavite -v ON_ERROR_STOP=1

# 4. Nettoyer les artefacts temporaires
rm -f /tmp/locavite_*.sql.gz.gpg*
```

---

## 4. Procédure de Restauration MinIO (Buckets & Documents)

```bash
for bucket in locavite-documents locavite-vehicles locavite-contracts locavite-invoices locavite-history-docs locavite-exports; do
  mc mb --ignore-existing "locavite-local/${bucket}"
  mc mirror --overwrite "locavite-remote/locavite-backups/minio/${bucket}" "locavite-local/${bucket}"
done
```

---

## 5. Procédure de Restauration HashiCorp Vault

```bash
# 1. Télécharger et vérifier la dernière archive hebdomadaire
mc ls locavite-remote/locavite-backups/vault/
mc cp locavite-remote/locavite-backups/vault/vault_kv_YYYYMMDDTHHMMSSZ.tar.gz.gpg /tmp/

# 2. Déchiffrer dans un répertoire isolé (droits 700)
mkdir -p /tmp/vault-restore && chmod 700 /tmp/vault-restore
gpg --batch --yes --pinentry-mode loopback --passphrase-file /etc/locavite/backup.key \
    --decrypt /tmp/vault_kv_YYYYMMDDTHHMMSSZ.tar.gz.gpg \
  | tar -xzf - -C /tmp/vault-restore

# 3a. Mode Raft :
# vault operator raft snapshot restore -force /tmp/vault-restore/vault-raft.snap

# 3b. Mode KVv2 : réinjection de chaque environnement
for f in /tmp/vault-restore/*.json; do
  env_name="$(basename "$f" .json)"
  python3 -c "import json,sys; print(json.dumps(json.load(sys.stdin)['data']['data']))" < "$f" \
    | vault kv put "secret/locavite/${env_name}" -
done

shred -u /tmp/vault-restore/*.json /tmp/vault_kv_*.tar.gz.gpg && rm -rf /tmp/vault-restore
```

---

## 6. Alertes & Supervision

- **Webhook Slack / Discord** : [`lib/notify.sh`](../../infra/scripts/lib/notify.sh) intercepte toute erreur (`trap ERR`) dans `backup-db.sh`, `backup-minio.sh`, `backup-vault.sh` et `restore-db.sh`, puis envoie une alerte critique vers `BACKUP_ALERT_WEBHOOK`.
- **Métriques Prometheus** : [`prometheus-backup-alerts.yml`](../../infra/monitoring/prometheus-backup-alerts.yml) surveille `locavite_backup_last_status == 0` et toute sauvegarde dépassant `26h` (`LocaviteDailyBackupStale`, RPO 24h) ou `8 jours` pour Vault (`LocaviteVaultBackupStale`).

---

## 7. Test Mensuel de Restauration

Un exercice complet automatisé est exécuté :
1. Sur le VPS le **1er de chaque mois à 05h00 UTC** via `/etc/cron.d/locavite-backup` ;
2. Dans GitHub Actions via [`backup-drill.yml`](../../.github/workflows/backup-drill.yml).

```bash
./infra/scripts/test-backup-restore.sh
```

Contrôles vérifiés à chaque drill :
- Génération d'un dump PostgreSQL chiffré GPG + empreinte SHA-256 + envoi distant S3/MinIO ;
- Purge effective des sauvegardes de plus de `30 jours` (conservation des archives récentes) ;
- Restauration dans une base vierge (`locavite_restore_drill`) avec contrôle du nombre de tables ;
- Déclenchement effectif d'une alerte webhook sur échec simulé.
