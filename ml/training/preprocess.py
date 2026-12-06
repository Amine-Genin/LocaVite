"""Preprocessing utilities and synthetic dataset generator for Moroccan used cars."""

from __future__ import annotations

from datetime import datetime
from pathlib import Path
from typing import Any

import numpy as np
import pandas as pd
from sklearn.compose import ColumnTransformer
from sklearn.impute import SimpleImputer
from sklearn.pipeline import Pipeline
from sklearn.preprocessing import OneHotEncoder, StandardScaler

CATEGORICAL_FEATURES = [
    "marque",
    "modele",
    "carburant",
    "transmission",
    "categorie",
    "ville",
]

NUMERIC_FEATURES = [
    "annee",
    "kilometrage",
    "age_vehicule",
    "km_par_an",
]

BASE_FEATURES = [
    "marque",
    "modele",
    "annee",
    "kilometrage",
    "carburant",
    "transmission",
    "categorie",
    "ville",
]

TARGET_COLUMN = "prix"

# Moroccan market catalog rules (base MSRP price in MAD for year-0 equivalent)
MODEL_CATALOG: list[tuple[str, str, str, int]] = [
    ("Dacia", "Logan", "Citadine", 135000),
    ("Dacia", "Sandero", "Citadine", 150000),
    ("Dacia", "Duster", "SUV", 225000),
    ("Renault", "Clio 5", "Citadine", 190000),
    ("Renault", "Megane", "Berline", 265000),
    ("Peugeot", "208", "Citadine", 195000),
    ("Peugeot", "3008", "SUV", 335000),
    ("Hyundai", "i20", "Citadine", 185000),
    ("Hyundai", "Tucson", "SUV", 345000),
    ("Volkswagen", "Golf 8", "Berline", 320000),
    ("Volkswagen", "T-Roc", "SUV", 340000),
    ("Toyota", "Corolla", "Berline", 295000),
    ("Toyota", "RAV4", "SUV", 420000),
    ("Mercedes-Benz", "Classe A", "Luxe", 430000),
    ("BMW", "Série 3", "Luxe", 510000),
    ("Kia", "Picanto", "Économique", 145000),
    ("Opel", "Corsa", "Économique", 180000),
]

FUEL_MULTIPLIER = {
    "ESSENCE": 0.94,
    "DIESEL": 1.06,
    "HYBRIDE": 1.14,
    "ELECTRIQUE": 1.18,
}

TRANSMISSION_MULTIPLIER = {
    "MANUELLE": 1.00,
    "AUTOMATIQUE": 1.09,
}

CITY_MULTIPLIER = {
    "Casablanca": 1.03,
    "Rabat": 1.02,
    "Marrakech": 1.01,
    "Tanger": 1.00,
    "Agadir": 0.99,
    "Fès": 0.98,
    "Oujda": 0.97,
}


def engineer_features(df: pd.DataFrame, reference_year: int | None = None) -> pd.DataFrame:
    """Clean categorical strings and add age/mileage rate features."""
    ref_year = reference_year or datetime.now().year
    enriched = df.copy()

    defaults = {
        "marque": "Dacia",
        "modele": "Logan",
        "carburant": "DIESEL",
        "transmission": "MANUELLE",
        "categorie": "Citadine",
        "ville": "Casablanca",
    }
    for col, default in defaults.items():
        if col not in enriched.columns:
            enriched[col] = default
        enriched[col] = enriched[col].fillna(default).astype(str).str.strip()

    enriched["carburant"] = enriched["carburant"].str.upper()
    enriched["transmission"] = enriched["transmission"].str.upper()

    enriched["annee"] = pd.to_numeric(enriched.get("annee", 2021), errors="coerce").fillna(2021).astype(int)
    enriched["kilometrage"] = (
        pd.to_numeric(enriched.get("kilometrage", 65000), errors="coerce")
        .fillna(65000)
        .clip(lower=0)
        .astype(float)
    )

    age = (ref_year - enriched["annee"]).clip(lower=0)
    enriched["age_vehicule"] = age
    enriched["km_par_an"] = enriched["kilometrage"] / age.clip(lower=1)
    return enriched


def build_preprocessor() -> ColumnTransformer:
    """Create scikit-learn ColumnTransformer for numeric and categorical features."""
    numeric_transformer = Pipeline(
        steps=[
            ("imputer", SimpleImputer(strategy="median")),
            ("scaler", StandardScaler()),
        ]
    )
    categorical_transformer = Pipeline(
        steps=[
            ("imputer", SimpleImputer(strategy="most_frequent")),
            ("onehot", OneHotEncoder(handle_unknown="ignore", sparse_output=False)),
        ]
    )

    return ColumnTransformer(
        transformers=[
            ("num", numeric_transformer, NUMERIC_FEATURES),
            ("cat", categorical_transformer, CATEGORICAL_FEATURES),
        ]
    )


def generate_moroccan_used_cars_dataset(
    output_path: Path,
    n_samples: int = 400,
    seed: int = 42,
    reference_year: int = 2026,
) -> pd.DataFrame:
    """Generate synthetic Moroccan used-car market dataset based on depreciation & market rules."""
    rng = np.random.default_rng(seed)
    fuels = list(FUEL_MULTIPLIER.keys())
    fuel_probs = [0.30, 0.56, 0.10, 0.04]
    transmissions = list(TRANSMISSION_MULTIPLIER.keys())
    cities = list(CITY_MULTIPLIER.keys())

    rows: list[dict[str, Any]] = []
    for _ in range(n_samples):
        marque, modele, categorie, base_price = MODEL_CATALOG[int(rng.integers(0, len(MODEL_CATALOG)))]
        annee = int(rng.integers(2015, 2026))
        age = max(0, reference_year - annee)

        km_per_year = float(rng.uniform(9000, 24000))
        kilometrage = int(max(3000, round(age * km_per_year + rng.normal(0, 4000), -2))) if age > 0 else int(
            rng.integers(1000, 12000)
        )

        carburant = str(rng.choice(fuels, p=fuel_probs))
        transmission = str(
            rng.choice(
                transmissions,
                p=[0.35, 0.65] if categorie in ("Luxe", "SUV") else [0.72, 0.28],
            )
        )
        ville = str(rng.choice(cities))

        # Depreciation: ~8.5% per year compounding + mileage penalty above/below 15k/yr
        depreciation = (0.915 ** age)
        mileage_factor = max(0.58, 1.0 - (kilometrage / 480000.0))
        market_noise = float(rng.normal(1.0, 0.03))

        estimated = (
            base_price
            * depreciation
            * mileage_factor
            * FUEL_MULTIPLIER[carburant]
            * TRANSMISSION_MULTIPLIER[transmission]
            * CITY_MULTIPLIER[ville]
            * market_noise
        )
        prix = int(max(38000, round(estimated / 500.0) * 500))

        rows.append(
            {
                "marque": marque,
                "modele": modele,
                "annee": annee,
                "kilometrage": kilometrage,
                "carburant": carburant,
                "transmission": transmission,
                "categorie": categorie,
                "ville": ville,
                "prix": prix,
            }
        )

    df = pd.DataFrame(rows)
    output_path.parent.mkdir(parents=True, exist_ok=True)
    df.to_csv(output_path, index=False, encoding="utf-8")
    return df
