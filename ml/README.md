# LocaVite ML Pricing Microservice

Microservice Python indépendant (FastAPI + scikit-learn + XGBoost) d'estimation du prix de vente d'un véhicule d'occasion sur le marché marocain (en MAD).

## Structure

```
ml/
├── app/
│   ├── main.py         # Application FastAPI (/health, /ml/estimate, /ml/retrain)
│   ├── model.py        # Chargement et cache du modèle joblib
│   ├── schemas.py      # Modèles Pydantic
│   └── predict.py      # Calcul estimation, fourchette, confiance, feature importance
├── training/
│   ├── train.py        # Comparaison LinearRegression / RandomForest / XGBoost
│   ├── preprocess.py   # Génération dataset marocain & preprocessing
│   └── data/
│       └── used_cars.csv
├── models/
│   └── model.pkl       # Modèle sélectionné sauvegardé via joblib
├── tests/
│   └── test_ml_service.py
├── requirements.txt
└── Dockerfile
```

## Entraînement local

```bash
cd ml
pip install -r requirements.txt
python -m training.train
```

Le script compare `LinearRegression`, `RandomForest` et `XGBoost` via **MAE**, **MAE %**, **RMSE** et **R²**, sélectionne le modèle le plus précis (`MAE < 15%`) et sauvegarde `models/model.pkl`.

## Démarrage local & API

```bash
cd ml
uvicorn app.main:app --host 0.0.0.0 --port 8000
```

- `GET /health` : état du service et métriques du modèle chargé.
- `POST /ml/estimate` :
  ```json
  {
    "marque": "Dacia",
    "modele": "Duster",
    "annee": 2022,
    "kilometrage": 55000,
    "carburant": "DIESEL",
    "transmission": "MANUELLE",
    "categorie": "SUV",
    "ville": "Casablanca"
  }
  ```
  Retourne `{ prixEstime, fourchetteMin, fourchetteMax, confiance, featureImportance, modelName }`.
- `POST /ml/retrain` : réentraîne le modèle et recharge `model.pkl` à chaud.

## Docker

```bash
docker build -t locavite-ml ./ml
docker run -p 8000:8000 locavite-ml
```

Intégration backend Spring Boot : `RestClient` vers `ml.pricing.base-url` (`http://localhost:8000` par défaut, `http://ml-service:8000` sous Docker) protégé par Resilience4j `@CircuitBreaker(name = "mlPricing")` avec fallback heuristique automatique.
