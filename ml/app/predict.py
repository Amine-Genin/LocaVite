"""Prediction logic computing estimated price, range, confidence, and feature importance."""

from __future__ import annotations

from typing import Any

import pandas as pd

from app.schemas import EstimateRequest, EstimateResponse
from training.preprocess import CATEGORICAL_FEATURES, MODEL_CATALOG, NUMERIC_FEATURES, engineer_features

KNOWN_BRANDS = {brand.lower() for brand, _, _, _ in MODEL_CATALOG}
KNOWN_MODELS = {model.lower() for _, model, _, _ in MODEL_CATALOG}


def predict_vehicle_price(request: EstimateRequest, bundle: dict[str, Any]) -> EstimateResponse:
    """Predict used vehicle market price (MAD) using the loaded pipeline bundle."""
    pipeline = bundle["pipeline"]
    reference_year = int(bundle.get("reference_year", 2026))
    residual_pct = float(bundle.get("residual_pct", 0.08))
    metrics = bundle.get("metrics", {})
    r2 = float(metrics.get("r2", 0.85))
    feature_importance = dict(bundle.get("feature_importance", {}))

    raw_df = pd.DataFrame(
        [
            {
                "marque": request.marque,
                "modele": request.modele,
                "annee": request.annee,
                "kilometrage": request.kilometrage,
                "carburant": request.carburant,
                "transmission": request.transmission,
                "categorie": request.categorie,
                "ville": request.ville,
            }
        ]
    )
    enriched = engineer_features(raw_df, reference_year=reference_year)
    feature_cols = NUMERIC_FEATURES + CATEGORICAL_FEATURES

    predicted_raw = float(pipeline.predict(enriched[feature_cols])[0])
    prix_estime = float(max(25000.0, round(predicted_raw / 500.0) * 500.0))

    spread = max(0.06, min(0.15, residual_pct))
    fourchette_min = float(max(20000.0, round((prix_estime * (1.0 - spread)) / 500.0) * 500.0))
    fourchette_max = float(round((prix_estime * (1.0 + spread)) / 500.0) * 500.0)

    is_known_brand = request.marque.strip().lower() in KNOWN_BRANDS
    is_known_model = request.modele.strip().lower() in KNOWN_MODELS
    confiance = max(0.45, min(0.98, r2 * 0.92))
    if not is_known_brand:
        confiance -= 0.15
    elif not is_known_model:
        confiance -= 0.08
    confiance = round(max(0.35, min(0.98, confiance)), 2)

    return EstimateResponse(
        prixEstime=prix_estime,
        fourchetteMin=fourchette_min,
        fourchetteMax=fourchette_max,
        confiance=confiance,
        featureImportance=feature_importance,
        modelName=str(bundle.get("model_name", "RandomForest")),
    )
