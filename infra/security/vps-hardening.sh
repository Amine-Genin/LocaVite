#!/usr/bin/env bash
# ==============================================================================
# Script de durcissement VPS Ubuntu/Debian - LocaVite
# Exécuter en tant que root (ou sudo) sur l'hôte cible avant mise en production.
# ==============================================================================
set -euo pipefail

DOMAIN="${1:-locavite.ma}"
CERTBOT_EMAIL="${2:-security@locavite.ma}"

echo "[1/6] Mise à jour des paquets de sécurité..."
apt-get update && DEBIAN_FRONTEND=noninteractive apt-get upgrade -y
apt-get install -y ufw fail2ban unattended-upgrades certbot python3-certbot-nginx curl gnupg2

echo "[2/6] Durcissement SSH (authentification par clé uniquement, pas de root login)..."
cat << 'EOF' > /etc/ssh/sshd_config.d/99-locavite-hardening.conf
PermitRootLogin no
PasswordAuthentication no
KbdInteractiveAuthentication no
ChallengeResponseAuthentication no
PubkeyAuthentication yes
AuthenticationMethods publickey
PermitEmptyPasswords no
X11Forwarding no
AllowTcpForwarding no
MaxAuthTries 3
ClientAliveInterval 300
ClientAliveCountMax 2
EOF
sshd -t
systemctl reload ssh || systemctl reload sshd

echo "[3/6] Configuration du firewall UFW (ports 22, 80, 443 uniquement)..."
ufw default deny incoming
ufw default allow outgoing
ufw limit 22/tcp comment 'SSH rate-limited'
ufw allow 80/tcp comment 'HTTP (ACME + redirect TLS)'
ufw allow 443/tcp comment 'HTTPS TLS 1.3'
ufw --force enable
ufw status verbose

echo "[4/6] Déploiement Fail2ban & intégration CrowdSec..."
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cp "$SCRIPT_DIR/fail2ban/locavite-auth.conf" /etc/fail2ban/filter.d/locavite-auth.conf
cp "$SCRIPT_DIR/fail2ban/locavite-jail.local" /etc/fail2ban/jail.d/locavite-jail.local
systemctl enable fail2ban
systemctl restart fail2ban

if ! command -v crowdsec >/dev/null 2>&1; then
  echo "Installation optionnelle CrowdSec (bouncer Nginx + collections sshd/nginx)..."
  curl -s https://install.crowdsec.net | sh || true
  apt-get install -y crowdsec crowdsec-firewall-bouncer-iptables || true
fi

echo "[5/6] Déploiement de la configuration Nginx TLS 1.3 et obtention certificat Let's Encrypt..."
mkdir -p /var/www/certbot
cp "$SCRIPT_DIR/../nginx/locavite-tls.conf" /etc/nginx/sites-available/locavite.conf
ln -sf /etc/nginx/sites-available/locavite.conf /etc/nginx/sites-enabled/locavite.conf
rm -f /etc/nginx/sites-enabled/default

if [ ! -f "/etc/letsencrypt/live/$DOMAIN/fullchain.pem" ]; then
  certbot certonly --webroot -w /var/www/certbot \
    --non-interactive --agree-tos --email "$CERTBOT_EMAIL" \
    -d "$DOMAIN" -d "www.$DOMAIN" || echo "Vérifiez le DNS avant l'émission Certbot."
fi

nginx -t && systemctl reload nginx

echo "[6/6] Activation du renouvellement automatique Certbot (timer systemd + reload Nginx)..."
mkdir -p /etc/letsencrypt/renewal-hooks/deploy
cat << 'EOF' > /etc/letsencrypt/renewal-hooks/deploy/reload-nginx.sh
#!/usr/bin/env bash
nginx -t && systemctl reload nginx
EOF
chmod +x /etc/letsencrypt/renewal-hooks/deploy/reload-nginx.sh
systemctl enable certbot.timer || true
systemctl start certbot.timer || true
certbot renew --dry-run || true

echo "✅ Durcissement VPS LocaVite terminé."
