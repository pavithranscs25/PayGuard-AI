"""Tests for PayGuard AI FastAPI ML service and training pipeline."""

from __future__ import annotations

import pandas as pd
from fastapi.testclient import TestClient

from app.feature_processor import adapt_ieee_cis_dataframe, adapt_paysim_dataframe
from app.main import create_app


def test_health_reports_development_fallback_when_untrained(tmp_path):
    app = create_app(models_dir=tmp_path)
    with TestClient(app) as client:
        resp = client.get("/health")
        assert resp.status_code == 200
        data = resp.json()
        assert data["status"] == "UP"
        assert data["modelsLoaded"] is False
        assert data["isFallback"] is True
        assert data["modelStatus"] == "DEVELOPMENT_FALLBACK"


def test_predict_development_fallback_is_explicitly_labelled(tmp_path):
    app = create_app(models_dir=tmp_path)
    with TestClient(app) as client:
        resp = client.post(
            "/predict",
            json={
                "amount": 500.0,
                "recentCount5Min": 0,
                "recentCount1Hour": 1,
                "recentCount24Hours": 2,
                "newBeneficiary": False,
                "transactionHour": 14,
                "unusualHour": False,
                "secondsSinceLastTransaction": 7200,
                "failedTransactionCount24Hours": 0,
                "historicalTransactionCount": 4,
                "historicalAverageAmount": 550.0,
                "amountToAverageRatio": 0.91,
            },
        )
        assert resp.status_code == 200
        data = resp.json()
        assert data["isFallback"] is True
        assert data["modelStatus"] == "DEVELOPMENT_FALLBACK"
        assert 0.0 <= data["xgboostProbability"] <= 1.0
        assert 0.0 <= data["anomalyScore"] <= 1.0


def test_predict_rejects_invalid_amount(tmp_path):
    app = create_app(models_dir=tmp_path)
    with TestClient(app) as client:
        resp = client.post("/predict", json={"amount": -10})
        assert resp.status_code == 422


def test_train_synthetic_demo_and_real_model_inference(tmp_path, monkeypatch):
    monkeypatch.setenv("PAYGUARD_ML_ALLOW_TRAIN", "true")
    monkeypatch.delenv("PAYGUARD_ML_ADMIN_TOKEN", raising=False)

    app = create_app(models_dir=tmp_path)
    with TestClient(app) as client:
        train_resp = client.post(
            "/train",
            json={"use_synthetic_demo": True, "model_version": "1.0-test"},
        )
        assert train_resp.status_code == 200
        meta = train_resp.json()["metadata"]
        assert meta["status"] == "TRAINED_SYNTHETIC_PROTOTYPE"
        assert meta["metrics"]["xgboost"]["rocAuc"] >= 0.85

        health = client.get("/health").json()
        assert health["modelsLoaded"] is True
        assert health["isFallback"] is False
        assert health["modelVersion"] == "1.0-test"

        # Normal low-risk transaction
        normal = client.post(
            "/predict",
            json={
                "amount": 500.0,
                "recentCount5Min": 0,
                "recentCount1Hour": 0,
                "recentCount24Hours": 1,
                "newBeneficiary": False,
                "transactionHour": 14,
                "unusualHour": False,
                "secondsSinceLastTransaction": 40000,
                "historicalTransactionCount": 5,
                "historicalAverageAmount": 520.0,
                "historicalMaxAmount": 900.0,
                "amountToAverageRatio": 0.96,
            },
        )
        assert normal.status_code == 200
        normal_json = normal.json()
        assert normal_json["isFallback"] is False
        assert normal_json["predictedClass"] == "LEGITIMATE"
        assert normal_json["xgboostProbability"] < 0.5

        # High-value fraudulent pattern
        fraud = client.post(
            "/predict",
            json={
                "amount": 120000.0,
                "recentCount5Min": 4,
                "recentCount1Hour": 6,
                "recentCount24Hours": 8,
                "recentAmount1Hour": 180000.0,
                "recentAmount24Hours": 220000.0,
                "newBeneficiary": True,
                "transactionHour": 2,
                "unusualHour": True,
                "secondsSinceLastTransaction": 15,
                "failedTransactionCount24Hours": 2,
                "historicalTransactionCount": 5,
                "historicalAverageAmount": 600.0,
                "historicalMaxAmount": 1200.0,
                "amountToAverageRatio": 200.0,
                "distinctReceivers24Hours": 5,
            },
        )
        assert fraud.status_code == 200
        fraud_json = fraud.json()
        assert fraud_json["isFallback"] is False
        assert fraud_json["xgboostProbability"] >= 0.7
        assert fraud_json["predictedClass"] == "FRAUD"
        assert fraud_json["isAnomaly"] is True


def test_paysim_and_ieee_cis_adapters():
    paysim_df = pd.DataFrame(
        [
            {"step": 10, "type": "PAYMENT", "amount": 400.0, "nameOrig": "C1", "nameDest": "M1", "isFraud": 0},
            {"step": 11, "type": "TRANSFER", "amount": 90000.0, "nameOrig": "C1", "nameDest": "M2", "isFraud": 1},
        ]
    )
    X_p, y_p = adapt_paysim_dataframe(paysim_df)
    assert len(X_p) == 2
    assert list(y_p) == [0, 1]
    assert X_p.iloc[1]["is_new_beneficiary"] == 1.0

    ieee_df = pd.DataFrame(
        [
            {"TransactionAmt": 120.0, "TransactionDT": 36000, "card1": 1001, "R_emaildomain": "shop.com", "isFraud": 0},
            {"TransactionAmt": 5500.0, "TransactionDT": 36120, "card1": 1001, "R_emaildomain": "evil.org", "isFraud": 1},
        ]
    )
    X_i, y_i = adapt_ieee_cis_dataframe(ieee_df)
    assert len(X_i) == 2
    assert list(y_i) == [0, 1]
    assert X_i.iloc[1]["recent_count_1h"] == 1
