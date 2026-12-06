"""Unit and FastAPI integration tests for LocaVite ML pricing microservice."""

from __future__ import annotations

from pathlib import Path

from fastapi.testclient import TestClient

from app.main import app
from training.train import train_and_evaluate

ML_ROOT = Path(__file__).resolve().parent.parent


def test_training_achieves_target_mae_below_15_percent(tmp_path: Path) -> None:
    data_file = tmp_path / "used_cars.csv"
    model_file = tmp_path / "model.pkl"
    bundle = train_and_evaluate(data_path=data_file, model_path=model_file, n_synthetic_samples=350)

    assert model_file.exists()
    assert set(bundle["all_models_metrics"].keys()) == {"LinearRegression", "RandomForest", "XGBoost"}
    assert bundle["metrics"]["mae_pct"] < 15.0
    assert bundle["metrics"]["r2"] > 0.80


def test_microservice_starts_and_estimates_known_moroccan_car() -> None:
    with TestClient(app) as client:
        health_resp = client.get("/health")
        assert health_resp.status_code == 200
        health_data = health_resp.json()
        assert health_data["status"] == "UP"
        assert health_data["modelLoaded"] is True
        assert health_data["metrics"]["mae_pct"] < 15.0

        estimate_resp = client.post(
            "/ml/estimate",
            json={
                "marque": "Dacia",
                "modele": "Duster",
                "annee": 2022,
                "kilometrage": 55000,
                "carburant": "DIESEL",
                "transmission": "MANUELLE",
                "categorie": "SUV",
                "ville": "Casablanca",
            },
        )
        assert estimate_resp.status_code == 200
        data = estimate_resp.json()
        assert 90000 <= data["prixEstime"] <= 260000
        assert data["fourchetteMin"] < data["prixEstime"] < data["fourchetteMax"]
        assert 0.5 <= data["confiance"] <= 1.0
        assert isinstance(data["featureImportance"], dict)
        assert len(data["featureImportance"]) > 0


def test_retrain_endpoint_updates_model() -> None:
    with TestClient(app) as client:
        resp = client.post("/ml/retrain", json={"regenerateSynthetic": False, "nSamples": 400})
        assert resp.status_code == 200
        body = resp.json()
        assert body["status"] == "RETRAINED"
        assert body["metrics"]["mae_pct"] < 15.0
        assert "XGBoost" in body["allModelsMetrics"]
