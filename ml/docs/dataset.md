# Documentation du Dataset ML — Estimation de Prix (LocaVite)

## 1. Vue d'ensemble

- **Fichier** : `ml/training/data/used_cars.csv`
- **Nombre d'échantillons** : 400 véhicules d'occasion (split 80 % entraînement / 20 % test)
- **Marché ciblé** : Marché automobile marocain (prix exprimés en **MAD**)
- **Génération & Prétraitement** : `ml/training/preprocess.py` (`generate_moroccan_used_cars_dataset`, `engineer_features`, `build_preprocessor`)

---

## 2. Schéma des variables

### Variables d'entrée (Features brutes)

| Colonne | Type | Description | Exemples / Valeurs |
| :--- | :--- | :--- | :--- |
| `marque` | Catégorielle | Constructeur automobile | `Dacia`, `Renault`, `Peugeot`, `Volkswagen`, `Hyundai`, `Toyota`, `Opel`, `Kia`, `BMW`, `Mercedes-Benz` |
| `modele` | Catégorielle | Modèle du véhicule | `Sandero`, `Duster`, `Logan`, `Clio 5`, `Megane`, `208`, `3008`, `Golf 8`, `T-Roc`, `Tucson`, `i20`, `RAV4`, `Corolla`, `Corsa`, `Picanto`, `Série 3`, `Classe A` |
| `annee` | Numérique | Année de mise en circulation | `2015` à `2025` |
| `kilometrage` | Numérique | Kilométrage total (en km) | `10 000` à `205 000` km |
| `carburant` | Catégorielle | Type de motorisation | `DIESEL`, `ESSENCE`, `HYBRIDE`, `ELECTRIQUE` |
| `transmission` | Catégorielle | Boîte de vitesses | `MANUELLE`, `AUTOMATIQUE` |
| `categorie` | Catégorielle | Segment du véhicule | `Citadine`, `Économique`, `Berline`, `SUV`, `Luxe` |
| `ville` | Catégorielle | Ville de mise en vente | `Casablanca`, `Rabat`, `Marrakech`, `Tanger`, `Fès`, `Agadir`, `Oujda` |

### Variable cible (Target)

| Colonne | Type | Description |
| :--- | :--- | :--- |
| `prix` | Numérique | Prix de vente estimé sur le marché marocain (en **MAD**) |

---

## 3. Feature Engineering & Pipeline

Dans `ml/training/preprocess.py` (`engineer_features`) :
- **`age_vehicule`** : `reference_year - annee` (année de référence : `2026`).
- **`km_par_an`** : `kilometrage / max(age_vehicule, 1)` — capture l'intensité d'utilisation annuelle.

Le pipeline scikit-learn (`build_preprocessor`) applique :
1. **`StandardScaler`** sur les variables numériques (`annee`, `kilometrage`, `age_vehicule`, `km_par_an`).
2. **`OneHotEncoder(handle_unknown="ignore")`** sur les variables catégorielles (`marque`, `modele`, `carburant`, `transmission`, `categorie`, `ville`).

---

## 4. Entraînement, Évaluation et Réentraînement

Le script `ml/training/train.py` (`train_and_evaluate`) :
1. Charge `ml/training/data/used_cars.csv` (ou le génère s'il est absent).
2. Effectue un découpage `train_test_split(test_size=0.2, random_state=42)`.
3. Entraîne et compare `LinearRegression`, `RandomForestRegressor` et `XGBRegressor` (avec fallback `GradientBoostingRegressor`).
4. Évalue chaque modèle sur **MAE**, **MAE %**, **RMSE** et **R²**.
5. Sélectionne le meilleur modèle (objectif `MAE < 15 %`) et le sauvegarde dans `ml/models/model.pkl` via `joblib`.
6. L'endpoint `POST /ml/retrain` permet de déclencher un réentraînement à chaud dès que de nouvelles données réelles sont ajoutées.
