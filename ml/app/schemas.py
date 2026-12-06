"""Pydantic schemas for the LocaVite ML Pricing FastAPI service."""

from __future__ import annotations

from typing import Dict, Optional

from pydantic import BaseModel, Field


class EstimateRequest(BaseModel):
    marque: str = Field(..., min_length=1, examples=["Dacia"])
    modele: str = Field(..., min_length=1, examples=["Duster"])
    annee: int = Field(..., ge=1985, le=2030, examples=[2022])
    kilometrage: float = Field(..., ge=0, le=1_500_000, examples=[65000])
    carburant: str = Field(default="DIESEL", examples=["DIESEL"])
    transmission: str = Field(default="MANUELLE", examples=["MANUELLE"])
    categorie: str = Field(default="SUV", examples=["SUV"])
    ville: str = Field(default="Casablanca", examples=["Casablanca"])


class EstimateResponse(BaseModel):
    prixEstime: float
    fourchetteMin: float
    fourchetteMax: float
    confiance: float = Field(..., ge=0.0, le=1.0)
    featureImportance: Dict[str, float]
    modelName: Optional[str] = None


class RetrainRequest(BaseModel):
    regenerateSynthetic: bool = False
    nSamples: int = Field(default=400, ge=100, le=5000)


class RetrainResponse(BaseModel):
    status: str
    modelName: str
    datasetSize: int
    metrics: Dict[str, float]
    allModelsMetrics: Dict[str, Dict[str, float]]
    trainedAt: str
