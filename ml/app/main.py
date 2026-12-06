"""FastAPI entrypoint for the LocaVite used car ML price estimation microservice."""

from __future__ import annotations

from contextlib import asynccontextmanager
from typing import Any

from fastapi import FastAPI

from app.model import registry
from app.predict import predict_vehicle_price
from app.schemas import EstimateRequest, EstimateResponse, RetrainRequest, RetrainResponse


@asynccontextmanager
async def lifespan(_app: FastAPI):
    registry.get_bundle()
    yield


app = FastAPI(
    title="LocaVite ML Used-Car Price Estimator",
    version="1.0.0",
    description="Microservice FastAPI d'estimation ML du prix d'une voiture d'occasion sur le marché marocain.",
    lifespan=lifespan,
)


@app.get("/health")
def health() -> dict[str, Any]:
    bundle = registry.get_bundle()
    return {
        "status": "UP",
        "modelLoaded": True,
        "modelName": bundle.get("model_name"),
        "datasetSize": bundle.get("dataset_size"),
        "metrics": bundle.get("metrics"),
    }


@app.post("/ml/estimate", response_model=EstimateResponse)
def estimate_price(request: EstimateRequest) -> EstimateResponse:
    bundle = registry.get_bundle()
    return predict_vehicle_price(request, bundle)


@app.post("/ml/retrain", response_model=RetrainResponse)
def retrain_model(request: RetrainRequest | None = None) -> RetrainResponse:
    req = request or RetrainRequest()
    bundle = registry.reload(
        regenerate_synthetic=req.regenerateSynthetic,
        n_samples=req.nSamples,
    )
    return RetrainResponse(
        status="RETRAINED",
        modelName=str(bundle["model_name"]),
        datasetSize=int(bundle["dataset_size"]),
        metrics=dict(bundle["metrics"]),
        allModelsMetrics=dict(bundle["all_models_metrics"]),
        trainedAt=str(bundle["trained_at"]),
    )
