# 📚 Documentation

Ce dossier centralise la documentation fonctionnelle, technique et architecturale du projet LocaVite.

## 🗂️ Sommaire de la Documentation

| Document | Description | Lien |
|---|---|:---:|
| **Cahier des Charges (v1.0)** | Périmètre fonctionnel (location & vente), matrice des droits, exigences, architecture, planning et diagrammes | [Consulter le CdC](cahier-des-charges.md) |
| **Spécification OpenAPI (v3.0)** | Spécification standardisée de l'API REST générée automatiquement à chaque build | [Consulter le JSON](openapi.json) |
| **Architecture Decision Records (ADR)** | Registre des décisions d'architecture structurantes (Monolithe modulaire, gestion des dépendances) | [Consulter les ADRs](adr/) |
| **Environnement de développement** | Guide d'installation et de configuration des outils (Java, Node, Docker) | [Consulter le guide](environnement.md) |
| **Durcissement Sécurité (Hardening)** | Guide applicatif, infra (TLS 1.3, Vault, VPS, Trivy), PostgreSQL et checklist OWASP ASVS Niveau 2 | [Consulter le guide](security/hardening.md) |
| **Sauvegardes & Restauration (PRA/DRP)** | Automatisation backups (PostgreSQL, MinIO, Vault), rétention 30j, RTO 1h / RPO 24h et tests mensuels | [Consulter le guide](ops/restore.md) |
| **Runbooks d’incident** | Procédures de diagnostic et remédiation pour les incidents courants | [Consulter les runbooks](ops/runbooks/README.md) |
| **Maquettes UI/UX (Figma)** | Design haute fidélité des écrans web et mobile | [Consulter le PDF](../Design%20LocaVite.pdf) |

Toute décision ayant un impact significatif sur l'architecture doit être documentée dans un ADR.
