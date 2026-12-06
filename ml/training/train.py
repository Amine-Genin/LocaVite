"""Training script comparing LinearRegression, RandomForest, and XGBoost."""

from __future__ import annotations

from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import joblib
import numpy as np
import pandas as pd
from sklearn.linear_model import LinearRegression
from sklearn.metrics import mean_absolute_error, mean_squared_error, r2_score
from sklearn.model_selection import train_test_split
from sklearn.pipeline import Pipeline
from sklearn.ensemble import GradientBoostingRegressor, RandomForestRegressor

from training.preprocess import (
    BASE_FEATURES,
    CATEGORICAL_FEATURES,
    NUMERIC_FEATURES,
    TARGET_COLUMN,
    build_preprocessor,
    engineer_features,
    generate_moroccan_used_cars_dataset,
)

try:
    from xgboost import XGBRegressor

    HAS_XGBOOST = True
except ImportError:  # pragma: no cover
    HAS_XGBOOST = False

ML_ROOT = Path(__file__).resolve().parent.parent
DEFAULT_DATA_PATH = ML_ROOT / "training" / "data" / "used_cars.csv"
DEFAULT_MODEL_PATH = ML_ROOT / "models" / "model.pkl"


def _candidate_estimators() -> dict[str, Any]:
    xgb_or_fallback = (
        XGBRegressor(
            n_estimators=250,
            learning_rate=0.06,
            max_depth=5,
            subsample=0.9,
            colsample_bytree=0.9,
            random_state=42,
            n_jobs=-1,
        )
        if HAS_XGBOOST
        else GradientBoostingRegressor(n_estimators=200, learning_rate=0.06, max_depth=4, random_state=42)
    )
    return {
        "LinearRegression": LinearRegression(),
        "RandomForest": RandomForestRegressor(n_estimators=200, max_depth=14, random_state=42, n_jobs=-1),
        "XGBoost": xgb_or_fallback,
    }


def _extract_feature_importance(pipeline: Pipeline) -> dict[str, float]:
    """Aggregate transformed feature importances/coefficients back to business feature names."""
    preprocessor = pipeline.named_steps["preprocessor"]
    regressor = pipeline.named_steps["regressor"]
    feature_names = preprocessor.get_feature_names_out()

    if hasattr(regressor, "feature_importances_"):
        raw_weights = np.abs(np.asarray(regressor.feature_importances_, dtype=float))
    elif hasattr(regressor, "coef_"):
        raw_weights = np.abs(np.asarray(regressor.coef_, dtype=float).ravel())
    else:
        raw_weights = np.ones(len(feature_names), dtype=float)

    grouped: dict[str, float] = {feat: 0.0 for feat in BASE_FEATURES}
    for name, weight in zip(feature_names, raw_weights):
        if name.startswith("num__"):
            raw_col = name.removeprefix("num__")
            target = "annee" if raw_col == "age_vehicule" else ("kilometrage" if raw_col == "km_par_an" else raw_col)
            if target in grouped:
                grouped[target] += float(weight)
        elif name.startswith("cat__"):
            rest = name.removeprefix("cat__")
            for cat in CATEGORICAL_FEATURES:
                if rest.startswith(f"{cat}_"):
                    grouped[cat] += float(weight)
                    break

    total = sum(grouped.values())
    if total <= 0:
        equal = round(1.0 / len(BASE_FEATURES), 4)
        return {feat: equal for feat in BASE_FEATURES}

    return {
        feat: round(val / total, 4)
        for feat, val in sorted(grouped.items(), key=lambda item: item[1], reverse=True)
    }


def train_and_evaluate(
    data_path: Path = DEFAULT_DATA_PATH,
    model_path: Path = DEFAULT_MODEL_PATH,
    n_synthetic_samples: int = 400,
    reference_year: int = 2026,
) -> dict[str, Any]:
    """Load/generate dataset, compare LinearRegression/RandomForest/XGBoost, and save best model.pkl."""
    if not data_path.exists():
        df_raw = generate_moroccan_used_cars_dataset(
            data_path, n_samples=n_synthetic_samples, reference_year=reference_year
        )
    else:
        df_raw = pd.read_csv(data_path)

    df = engineer_features(df_raw, reference_year=reference_year)
    feature_cols = NUMERIC_FEATURES + CATEGORICAL_FEATURES
    x = df[feature_cols]
    y = df[TARGET_COLUMN].astype(float)

    x_train, x_test, y_train, y_test = train_test_split(x, y, test_size=0.2, random_state=42)

    all_metrics: dict[str, dict[str, float]] = {}
    best_name = ""
    best_pipeline: Pipeline | None = None
    best_mae = float("inf")
    best_residual_pct = 0.08

    for name, estimator in _candidate_estimators().items():
        pipeline = Pipeline(
            steps=[
                ("preprocessor", build_preprocessor()),
                ("regressor", estimator),
            ]
        )
        pipeline.fit(x_train, y_train)
        preds = np.maximum(0.0, pipeline.predict(x_test))

        mae = float(mean_absolute_error(y_test, preds))
        mae_pct = float(np.mean(np.abs(y_test.to_numpy() - preds) / np.maximum(y_test.to_numpy(), 1.0)) * 100.0)
        rmse = float(np.sqrt(mean_squared_error(y_test, preds)))
        r2 = float(r2_score(y_test, preds))
        residual_pct = float(np.percentile(np.abs(y_test.to_numpy() - preds) / np.maximum(y_test.to_numpy(), 1.0), 80))

        all_metrics[name] = {
            "mae": round(mae, 2),
            "mae_pct": round(mae_pct, 2),
            "rmse": round(rmse, 2),
            "r2": round(r2, 4),
        }

        if mae < best_mae:
            best_mae = mae
            best_name = name
            best_pipeline = pipeline
            best_residual_pct = max(0.05, min(0.15, residual_pct))

    assert best_pipeline is not None
    feature_importance = _extract_feature_importance(best_pipeline)

    bundle = {
        "pipeline": best_pipeline,
        "model_name": best_name,
        "metrics": all_metrics[best_name],
        "all_models_metrics": all_metrics,
        "feature_importance": feature_importance,
        "dataset_size": int(len(df)),
        "residual_pct": round(best_residual_pct, 4),
        "reference_year": reference_year,
        "trained_at": datetime.now(timezone.utc).isoformat(),
    }

    model_path.parent.mkdir(parents=True, exist_ok=True)
    joblib.dump(bundle, model_path)
    return bundle


if __name__ == "__main__":
    result = train_and_evaluate()
    print(f"Best model: {result['model_name']} | Metrics: {result['metrics']}")
    print(f"All models comparison: {result['all_models_metrics']}")
