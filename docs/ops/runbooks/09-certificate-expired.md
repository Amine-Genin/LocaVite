# 09 — Certificat TLS expiré ou invalide

## Symptômes

- Navigateurs ou clients API signalent certificat expiré, nom incorrect ou chaîne invalide.
- Erreurs TLS sur `locavite.ma`, `www.locavite.ma` ou `staging.locavite.ma`.
- Renouvellement Certbot échoué ou Secret TLS Kubernetes absent/expiré.

## Diagnostic

Depuis une machine qui peut joindre le domaine :

```bash
for host in locavite.ma www.locavite.ma staging.locavite.ma; do
  echo "=== $host ==="
  echo | openssl s_client -servername "$host" -connect "$host:443" 2>/dev/null | openssl x509 -noout -subject -issuer -dates
done
```

Sur le VPS : `sudo certbot certificates`, `sudo systemctl status certbot.timer nginx`, `sudo nginx -t` et `sudo journalctl -u certbot --since '24 hours ago'`. Grafana Explore (`${GRAFANA_URL}/explore`) : vérifier le probe TLS/expiration si configuré. La configuration Nginx référence `/etc/letsencrypt/live/locavite.ma/`.

## Actions correctives

1. Vérifier DNS, ports 80/443, accès au challenge ACME et horloge système avant renouvellement.
2. Simuler un renouvellement :

   ```bash
   sudo certbot renew --dry-run
   ```

3. Après correction de la cause, renouveler puis valider la configuration :

   ```bash
   sudo certbot renew
   sudo nginx -t
   sudo systemctl reload nginx
   ```

4. Refaire `openssl s_client` sur les trois noms et tester le frontend/API HTTPS depuis l’extérieur.
5. Pour Kubernetes, vérifier `kubectl -n locavite get secret locavite-tls -o yaml` (ne pas afficher le contenu secret) et l’état du cert-manager/Ingress; renouveler le Secret via la méthode gérée, jamais en collant une clé privée dans un ticket.

## Escalade

Escalader à l’astreinte infra/DNS si ACME ne valide pas, DNS pointe ailleurs ou une clé privée est compromise. En cas de compromission, traiter comme incident sécurité et faire révoquer/réémettre le certificat.

## Post-mortem

- Incident / domaines / date UTC :
- Durée et clients affectés :
- Certificat/issuer/expiration observés :
- Cause racine du renouvellement manqué :
- Renouvellement et validation effectués :
- Exposition/compromission suspectée :
- Actions de suivi, responsable, échéance :

