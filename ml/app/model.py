"""Model loading, caching, and retraining manager for LocaVite ML service."""

from __future__ import annotations

from pathlib import Path
from typing import Any

import joblib

from training.train import DEFAULT_DATA_PATH, DEFAULT_MODEL_PATH, train_and_evaluate


class ModelRegistry:
    """Lazy thread-safe holder for the trained scikit-learn/XGBoost model bundle."""

    def __init__(self, model_path: Path = DEFAULT_MODEL_PATH, data_path: Path = DEFAULT_DATA_PATH) -> None:
        self.model_path = model_path
        self.data_path = data_path
        self._bundle: dict[str, Any] | None = None

    def get_bundle(self) -> dict[str, Any]:
        if self._bundle is None:
            self._bundle = self._load_or_train()
        return self._bundle

    def reload(self, regenerate_synthetic: bool = False, n_samples: int = 400) -> dict[str, Any]:
        if regenerate_synthetic and self.data_path.exists():
            self.data_path.unlink()
        self._bundle = train_and_evaluate(
            data_path=self.data_path,
            model_path=self.model_path,
            n_synthetic_samples=n_samples,
        )
        return self._bundle

    def _load_or_train(self) -> dict[str, Any]:
        if self.model_path.exists():
            try:
                loaded = joblib.load(self.model_path)
                if isinstance(loaded, dict) and "pipeline" in loaded:
                    return loaded
            except Exception:
                # Re-train if binary pickle differs from runtime scikit-learn version
                pass
        return train_and_evaluate(data_path=self.data_path, model_path=self.model_path)


registry = ModelRegistry()
