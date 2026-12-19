"""Prediction logic for XGBoost classification and Isolation Forest anomaly detection."""

from __future__ import annotations

import math
from typing import Optional

import numpy as np
from pydantic import BaseModel

from app.feature_processor import PredictionRequest, build_feature_dataframe
from app.model_loader import ModelBundle


class PredictionResponse(BaseModel):
    """Structured ML prediction payload consumed by Spring Boot RiskAggregator."""

    xgboostProbability: float
    predictedClass: str
    anomalyScore: float
    isAnomaly: bool
    modelVersion: str
    modelStatus: str
    isFallback: bool
    note: Optional[str] = None


class FraudPredictor:
    """Runs trained ML inference or a clearly labelled deterministic development fallback."""

    def __init__(self, fraud_threshold: float = 0.5) -> None:
        self.fraud_threshold = fraud_threshold

    def predict(self, request: PredictionRequest, bundle: ModelBundle) -> PredictionResponse:
        feature_df = build_feature_dataframe(request)

        if bundle.is_ready:
            return self._predict_with_models(feature_df, bundle)

        return self._development_fallback_predict(request, bundle)

    def _predict_with_models(self, feature_df, bundle: ModelBundle) -> PredictionResponse:
        # Model 1: Supervised XGBoost fraud classifier
        proba = float(bundle.xgboost_model.predict_proba(feature_df)[0][1])
        proba = round(min(max(proba, 0.0), 1.0), 4)
        predicted_class = "FRAUD" if proba >= self.fraud_threshold else "LEGITIMATE"

        # Model 2: Unsupervised Isolation Forest anomaly detector
        scaled = bundle.feature_scaler.transform(feature_df)
        raw_pred = int(bundle.isolation_forest_model.predict(scaled)[0])
        decision_val = float(bundle.isolation_forest_model.decision_function(scaled)[0])

        # Positive decision_function => inlier (normal); negative => outlier (anomaly)
        # Sigmoid transforms decision_function smoothly into [0, 1] risk scale
        anomaly_score = 1.0 / (1.0 + math.exp(6.0 * decision_val))
        anomaly_score = round(min(max(anomaly_score, 0.0), 1.0), 4)
        is_anomaly = raw_pred == -1 or anomaly_score >= 0.55

        training_source = bundle.metadata.get("trainingDataset", "UNKNOWN")
        return PredictionResponse(
            xgboostProbability=proba,
            predictedClass=predicted_class,
            anomalyScore=anomaly_score,
            isAnomaly=is_anomaly,
            modelVersion=bundle.model_version,
            modelStatus=bundle.model_status,
            isFallback=False,
            note=f"Predictions computed by trained XGBoost & Isolation Forest ({training_source}).",
        )

    def _development_fallback_predict(
        self, request: PredictionRequest, bundle: ModelBundle
    ) -> PredictionResponse:
        """
        Deterministic development fallback used ONLY when trained .pkl artifacts are not present.
        Explicitly sets isFallback=True and modelStatus='DEVELOPMENT_FALLBACK' so callers never
        mistake heuristic fallback signals for trained ML predictions.
        """
        score = 0.05

        if request.amount >= 75000:
            score += 0.35
        elif request.amount >= 25000:
            score += 0.22
        elif request.amount >= 10000:
            score += 0.10

        if request.is_new_beneficiary and request.amount >= 10000:
            score += 0.20

        if request.recent_count_5min >= 3:
            score += 0.22
        elif request.recent_count_1h >= 6:
            score += 0.15

        if request.failed_tx_count_24h >= 2:
            score += 0.18

        if request.historical_tx_count >= 2 and request.amount_to_avg_ratio >= 3.0:
            score += 0.16

        if request.is_unusual_hour and request.amount >= 5000:
            score += 0.12

        proba = round(min(max(score, 0.0), 0.99), 4)
        anomaly_score = round(
            min(
                max(
                    0.08
                    + (0.28 if request.amount >= 50000 else 0.0)
                    + (0.25 if request.recent_count_5min >= 3 else 0.0)
                    + (0.20 if request.amount_to_avg_ratio >= 3.0 and request.historical_tx_count >= 2 else 0.0)
                    + (0.15 if request.is_unusual_hour and request.amount >= 5000 else 0.0),
                    0.0,
                ),
                0.99,
            ),
            4,
        )

        return PredictionResponse(
            xgboostProbability=proba,
            predictedClass="FRAUD" if proba >= 0.5 else "LEGITIMATE",
            anomalyScore=anomaly_score,
            isAnomaly=anomaly_score >= 0.55,
            modelVersion=bundle.model_version,
            modelStatus="DEVELOPMENT_FALLBACK",
            isFallback=True,
            note=(
                "Trained model artifacts (.pkl) not found in models/. Returning deterministic "
                "development fallback; run training/train.py to generate trained model artifacts."
            ),
        )
