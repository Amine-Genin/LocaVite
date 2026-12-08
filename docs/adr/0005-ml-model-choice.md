# ADR 0005 — Choix du modèle ML pour l'estimation de prix

- **Statut :** Accepté
- **Date :** 2026

## 📋 Contexte

LocaVite propose un module de vente de véhicules d'occasion au Maroc. Les vendeurs (particuliers ou agences) ont besoin d'une estimation fiable du prix de marché (en MAD) ainsi que d'une fourchette et d'une explication des facteurs influençant le prix. Le système doit être résilient même si le service ML est temporairement indisponible.

## ✅ Décision

Nous déployons un **microservice Python FastAPI indépendant (`ml/`)** qui entraîne et compare trois algorithmes sur le dataset marocain (`LinearRegression`, `RandomForestRegressor` et `XGBoost` avec fallback `GradientBoostingRegressor`), sélectionne automatiquement le modèle ayant la plus faible erreur relative (`MAE < 15 %`) et l'expose via `POST /ml/estimate`. Côté Spring Boot, l'appel est protégé par un **Circuit Breaker Resilience4j** (`mlPricing`) avec un **fallback heuristique**.

## ⚖️ Conséquences

### Conséquences positives

- **Précision adaptée aux données tabulaires** : les méthodes par arbres (*RandomForest* / *XGBoost*) capturent efficacement les relations non linéaires (décote selon l'âge, kilométrage annuel, marque, ville).
- **Explicabilité** : extraction de l'importance des variables (`featureImportance`) affichée à l'utilisateur.
- **Découplage technologique** : Python/scikit-learn reste isolé dans `ml/` sans alourdir le backend Java.
- **Haute disponibilité** : le fallback heuristique garantit qu'une estimation reste toujours disponible même en cas de panne du conteneur ML.

### Conséquences négatives

- **Conteneur supplémentaire** à construire et superviser dans `docker-compose.yml`.
- **Dataset initial synthétique** (400 véhicules) nécessitant un réentraînement progressif (`/ml/retrain`) sur les données réelles de production.

## 🔎 Alternatives considérées

### Régression linéaire seule en Java

Simple à intégrer directement dans Spring Boot, mais incapable de modéliser correctement les interactions non linéaires entre marque, modèle, carburant et âge du véhicule.

### Deep Learning (réseau de neurones / PyTorch)

Surdimensionné pour un dataset tabulaire de quelques centaines à quelques milliers de lignes, plus lent à entraîner et moins interprétable que XGBoost/RandomForest.
