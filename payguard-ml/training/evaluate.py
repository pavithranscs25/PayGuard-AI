"""Model evaluation metrics for XGBoost classifier and Isolation Forest detector."""

from __future__ import annotations

from typing import Any, Dict

import numpy as np
from sklearn.metrics import (
    accuracy_score,
    confusion_matrix,
    f1_score,
    precision_score,
    recall_score,
    roc_auc_score,
)


def evaluate_models(
    xgb_model: Any,
    iso_model: Any,
    scaler: Any,
    X_test,
    y_test,
) -> Dict[str, Any]:
    """Evaluate trained XGBoost and Isolation Forest models on a held-out test set."""
    xgb_probs = xgb_model.predict_proba(X_test)[:, 1]
    xgb_preds = (xgb_probs >= 0.5).astype(int)

    metrics: Dict[str, Any] = {
        "samples": int(len(y_test)),
        "fraudSamples": int(np.sum(y_test == 1)),
        "legitimateSamples": int(np.sum(y_test == 0)),
        "xgboost": {
            "accuracy": round(float(accuracy_score(y_test, xgb_preds)), 4),
            "precision": round(float(precision_score(y_test, xgb_preds, zero_division=0)), 4),
            "recall": round(float(recall_score(y_test, xgb_preds, zero_division=0)), 4),
            "f1": round(float(f1_score(y_test, xgb_preds, zero_division=0)), 4),
            "rocAuc": (
                round(float(roc_auc_score(y_test, xgb_probs)), 4)
                if len(np.unique(y_test)) > 1
                else None
            ),
            "confusionMatrix": confusion_matrix(y_test, xgb_preds).tolist(),
        },
    }

    scaled_test = scaler.transform(X_test)
    iso_raw = iso_model.predict(scaled_test)
    iso_preds = (iso_raw == -1).astype(int)
    metrics["isolationForest"] = {
        "anomalyRate": round(float(np.mean(iso_preds)), 4),
        "fraudRecall": round(float(recall_score(y_test, iso_preds, zero_division=0)), 4),
        "fraudPrecision": round(float(precision_score(y_test, iso_preds, zero_division=0)), 4),
        "f1": round(float(f1_score(y_test, iso_preds, zero_division=0)), 4),
    }
    return metrics
