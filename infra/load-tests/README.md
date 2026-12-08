# ⚡ Tests de Charge & Performance LocaVite (`k6`)

Ce dossier contient la suite complète de tests de charge **k6** destinée à valider la tenue en charge des endpoints critiques de **LocaVite**, détecter les goulots d'étranglement et vérifier les SLA avant mise en production.

---

## 🎯 Objectifs & Seuils (SLA)

| Critère | Seuil cible | Métrique k6 |
|---|---|---|
| **Endpoints de lecture** (`GET /api/vehicles/search`, `/api/vehicles/{id}`) | **P95 < 500 ms** | `http_req_duration{type:read}` |
| **Endpoints d'écriture** (`POST /api/reservations`, `/api/payments/cmi/initiate`, `/quote`) | **P95 < 1000 ms (1 s)** | `http_req_duration{type:write}` |
| **Taux d'erreur HTTP** | **< 1 %** | `http_req_failed` |
| **Débit global (Throughput)** | **> 100 req/s** | `http_reqs` |

---

## 📂 Scénarios implémentés (`scripts/`)

| Scénario | Script | Profil de charge | Endpoint(s) ciblé(s) |
|---|---|---|---|
| **1 — Recherche véhicules** | [`scenario-1-vehicle-search.js`](scripts/scenario-1-vehicle-search.js) | 100 VUs simultanés (`30s` ramp-up, `1m` plateau, `30s` ramp-down) | `GET /api/vehicles/search` |
| **2 — Réservations concurrentes** | [`scenario-2-reservations.js`](scripts/scenario-2-reservations.js) | 50 VUs simultanés (authentification JWT + dates futures tournantes) | `POST /api/reservations` |
| **3 — Paiement CMI** | [`scenario-3-cmi-payment.js`](scripts/scenario-3-cmi-payment.js) | 20 VUs simultanés (avec `Idempotency-Key` unique par requête) | `POST /api/payments/cmi/initiate` |
| **4 — Spike Test** | [`scenario-4-spike.js`](scripts/scenario-4-spike.js) | Montée brutale de 20 à **500 VUs** en 10 s | `GET /api/vehicles/search` + `POST /api/reservations/quote` |
| **5 — Endurance (Soak)** | [`scenario-5-endurance.js`](scripts/scenario-5-endurance.js) | **200 VUs pendant 1h** (`SOAK_DURATION=1h`, mix 70% search / 20% detail / 10% quote) | Mix catalogue & devis |

---

## 🚀 Exécution

### 1. Lancer un scénario ciblé sur Staging

```bash
k6 run \
  -e BASE_URL=https://staging.locavite.ma \
  infra/load-tests/scripts/scenario-1-vehicle-search.js
```

Pour les scénarios authentifiés (`scenario-2` et `scenario-3`), fournissez un compte client valide (documents CIN + Permis validés en base) ou un JWT pré-généré :

```bash
k6 run \
  -e BASE_URL=https://staging.locavite.ma \
  -e AUTH_EMAIL="$LOADTEST_EMAIL" \
  -e AUTH_PASSWORD="$LOADTEST_PASSWORD" \
  infra/load-tests/scripts/scenario-2-reservations.js
```

### 2. Lancer toute la suite

```bash
BASE_URL=https://staging.locavite.ma bash infra/load-tests/run-all.sh
```

### 3. Variables d'ajustement rapides (CI / Smoke)

Tous les scripts acceptent des variables d'environnement pour adapter la durée sans modifier le code :
- `RAMP_UP`, `PLATEAU`, `RAMP_DOWN`, `TARGET_VUS`, `MIN_RPS`
- `SPIKE_VUS`, `SPIKE_HOLD` (scénario 4)
- `SOAK_VUS`, `SOAK_DURATION` (scénario 5 — `1h` par défaut)
- `RESULTS_DIR` (défaut : `infra/load-tests/results`)

---

## 📊 Rapports HTML & Monitoring Prometheus / Grafana

Chaque scénario génère automatiquement via `handleSummary` dans `infra/load-tests/results/` :
- Un rapport **HTML autonome** (`<scenario>-report.html`) incluant KPIs, graphique SVG des latences (`Avg`, `P50`, `P90`, `P95`, `Max`) et statut des seuils.
- Un export **JSON** (`<scenario>-summary.json`) exploitable en pipeline CI.

Pour exporter les métriques temps réel vers **Prometheus + Grafana** pendant les tirs :

```bash
K6_PROMETHEUS_RW_SERVER_URL=http://localhost:9090/api/v1/write \
k6 run -o experimental-prometheus-rw \
  -e BASE_URL=https://staging.locavite.ma \
  infra/load-tests/scripts/scenario-4-spike.js
```

---

## 🔍 Analyse des Goulots d'Étranglement & Optimisations Appliquées

L'audit du backend Spring Boot avant/pendant la campagne de charge a permis d'identifier et de corriger les goulots suivants :

1. **Requêtes N+1 sur la recherche & fiche véhicule (`VehicleRepository`)**
   - *Symptôme* : `Vehicle.brand` et `Vehicle.category` étaient configurés en `FetchType.LAZY` alors que `VehicleMapper.toResponse(...)` lit systématiquement `brand.getId()`, `brand.getName()`, `category.getId()` et `category.getName()`. Une page de 20 véhicules générait jusqu'à **41 requêtes SQL** (1 + 20 + 20) lors d'un cache miss Redis.
   - *Correction* : Ajout d'`@EntityGraph(attributePaths = {"brand", "category"})` sur `VehicleRepository.findAll(Specification, Pageable)` et `findById(Long)` (`backend/src/main/java/ma/locavite/vehicle/repository/VehicleRepository.java`), réduisant l'extraction à **1 seule requête SQL JOIN**.

2. **Index composites manquants sur les requêtes critiques (`V40__add_performance_indexes.sql`)**
   - *Symptôme* : Les index unitaires existants (`V4`, `V7`, `V16`, `V3`) nécessitaient un filtrage résiduel en mémoire / table scan sous forte concurrence.
   - *Correction* : Migration [`V40__add_performance_indexes.sql`](../../backend/src/main/resources/db/migration/V40__add_performance_indexes.sql) ajoutant 4 index composites :
     - `idx_vehicles_statut_ville_prix` sur `vehicles (statut, ville, prix_jour)`
     - `idx_reservations_vehicle_statut_dates` sur `reservations (vehicle_id, statut, date_debut, date_fin)`
     - `idx_payments_reservation_statut` sur `payments (reservation_id, statut)`
     - `idx_documents_user_type_status` sur `documents (user_id, type, status)`

3. **Dimensionnement du pool HikariCP & Batching Hibernate (`application.yml`)**
   - *Symptôme* : Le pool HikariCP par défaut (10 connexions) sature lors des pics à 50–500 VUs sur les écritures transactionnelles (`@Lock(PESSIMISTIC_WRITE)` sur véhicule/réservation).
   - *Correction* : Configuration dans [`application.yml`](../../backend/src/main/resources/application.yml) de `maximum-pool-size: ${DB_POOL_MAX:30}`, `minimum-idle: ${DB_POOL_MIN:10}`, `connection-timeout: 5000`, et activation de `hibernate.jdbc.batch_size: 25` (`order_inserts` / `order_updates`).

4. **Cache distribué Redis (`RedisConfig.java`)**
   - Le cache `vehicleSearch` (TTL 5 min), `vehicles` (TTL 10 min) et `seasons` (TTL 24h) absorbe l'essentiel du trafic de lecture lors des pics à 100–500 VUs, avec invalidation ciblée sur mutation (`@CacheEvict`).
