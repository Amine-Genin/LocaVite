# Politique HashiCorp Vault (moindre privilège) pour l'application LocaVite
path "secret/data/locavite/*" {
  capabilities = ["read"]
}

path "secret/metadata/locavite/*" {
  capabilities = ["list", "read"]
}

path "database/creds/locavite-app" {
  capabilities = ["read"]
}

path "transit/encrypt/locavite-backups" {
  capabilities = ["update"]
}

path "transit/decrypt/locavite-backups" {
  capabilities = ["update"]
}
