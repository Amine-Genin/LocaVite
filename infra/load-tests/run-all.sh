#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-https://staging.locavite.ma}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/scripts"
export RESULTS_DIR="${RESULTS_DIR:-$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/results}"
mkdir -p "$RESULTS_DIR"

echo "=== Exécution des tests de charge LocaVite (cible: $BASE_URL) ==="

for script in \
  "$SCRIPT_DIR/scenario-1-vehicle-search.js" \
  "$SCRIPT_DIR/scenario-2-reservations.js" \
  "$SCRIPT_DIR/scenario-3-cmi-payment.js" \
  "$SCRIPT_DIR/scenario-4-spike.js" \
  "$SCRIPT_DIR/scenario-5-endurance.js"
do
  echo "--> Lancement de $(basename "$script")..."
  k6 run -e "BASE_URL=$BASE_URL" -e "RESULTS_DIR=$RESULTS_DIR" "$script"
done

echo "✅ Tous les rapports HTML et JSON ont été générés dans $RESULTS_DIR"
