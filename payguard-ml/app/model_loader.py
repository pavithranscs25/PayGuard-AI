"""Model loading, availability verification, and metadata tracking."""

from __future__ import annotations

import json
import os
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any, Dict, Optional

import joblib

BASE_DIR = Path(__file__).resolve().parent.parent
DEFAULT_MODELS_DIR = Path(os.getenv("PAYGUARD_MODELS_DIR", str(BASE_DIR / "models")))


@dataclass
class ModelBundle:
    """Loaded ML model artifacts and availability state."""

    xgboost_model: Optional[Any] = None
    isolation_forest_model: Optional[Any] = None
    feature_scaler: Optional[Any] = None
    metadata: Dict[str, Any] = field(default_factory=dict)
    xgboost_loaded: bool = False
    isolation_forest_loaded: bool = False
    scaler_loaded: bool = False
    load_error: Optional[str] = None

    @property
    def is_ready(self) -> bool:
        return self.xgboost_loaded and self.isolation_forest_loaded and self.scaler_loaded

    @property
    def model_version(self) -> str:
        if self.is_ready:
            return str(self.metadata.get("modelVersion", "1.0"))
        return "dev-fallback-0.1"

    @property
    def model_status(self) -> str:
        if self.is_ready:
            return str(self.metadata.get("status", "TRAINED"))
        return "DEVELOPMENT_FALLBACK"


class ModelRegistry:
    """Manages loading and refreshing trained XGBoost and Isolation Forest artifacts."""

    def __init__(self, models_dir: Path | str = DEFAULT_MODELS_DIR) -> None:
        self.models_dir = Path(models_dir)
        self.bundle = ModelBundle()
        self.reload()

    def reload(self) -> ModelBundle:
        xgb_path = self.models_dir / "xgboost_model.pkl"
        iso_path = self.models_dir / "isolation_forest.pkl"
        scaler_path = self.models_dir / "feature_scaler.pkl"
        meta_path = self.models_dir / "model_metadata.json"

        bundle = ModelBundle()
        errors = []

        if meta_path.exists():
            try:
                bundle.metadata = json.loads(meta_path.read_text(encoding="utf-8"))
            except Exception as exc:  # pragma: no cover - defensive
                errors.append(f"metadata load failed: {exc}")

        if xgb_path.exists():
            try:
                bundle.xgboost_model = joblib.load(xgb_path)
                bundle.xgboost_loaded = True
            except Exception as exc:
                errors.append(f"xgboost load failed: {exc}")

        if iso_path.exists():
            try:
                bundle.isolation_forest_model = joblib.load(iso_path)
                bundle.isolation_forest_loaded = True
            except Exception as exc:
                errors.append(f"isolation_forest load failed: {exc}")

        if scaler_path.exists():
            try:
                bundle.feature_scaler = joblib.load(scaler_path)
                bundle.scaler_loaded = True
            except Exception as exc:
                errors.append(f"scaler load failed: {exc}")

        if errors:
            bundle.load_error = "; ".join(errors)

        self.bundle = bundle
        return bundle
