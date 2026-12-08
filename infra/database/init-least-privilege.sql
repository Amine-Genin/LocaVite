-- ==============================================================================
-- Durcissement PostgreSQL : Privilèges minimaux (Least Privilege) - LocaVite
-- Sépare le rôle applicatif runtime (locavite_app) du rôle de migration (locavite_mig).
-- ==============================================================================

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'locavite_app') THEN
        CREATE ROLE locavite_app LOGIN PASSWORD 'CHANGE_ME_VIA_VAULT' NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOREPLICATION;
    END IF;
END
$$;

-- Suppression des droits par défaut sur le schéma public
REVOKE ALL ON SCHEMA public FROM PUBLIC;
REVOKE ALL ON DATABASE locavite FROM PUBLIC;

-- Octroi minimal au rôle applicatif (DML uniquement, aucun DDL)
GRANT CONNECT ON DATABASE locavite TO locavite_app;
GRANT USAGE ON SCHEMA public TO locavite_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO locavite_app;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO locavite_app;

-- Droits futurs pour les tables/séquences créées par le rôle de migration
ALTER DEFAULT PRIVILEGES FOR ROLE locavite_mig IN SCHEMA public
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO locavite_app;
ALTER DEFAULT PRIVILEGES FOR ROLE locavite_mig IN SCHEMA public
    GRANT USAGE, SELECT ON SEQUENCES TO locavite_app;
