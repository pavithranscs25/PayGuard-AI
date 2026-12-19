"""Training pipeline for PayGuard AI XGBoost and Isolation Forest models.

Supports:
1. PaySim mobile-money CSV datasets (step, type, amount, nameOrig, oldbalanceOrg, nameDest, isFraud)
2. IEEE-CIS Fraud Detection CSV datasets (TransactionAmt, TransactionDT, isFraud, ...)
3. Explicit synthetic PaySim-schema prototype generation (--synthetic-demo) for local testing
"""

from __future__ import annotations

import argparse
import json
import sys
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Dict, Optional

import joblib
import numpy as np
import pandas as pd
from sklearn.ensemble import IsolationForest
from sklearn.model_selection import train_test_split
from sklearn.preprocessing import StandardScaler
from xgboost import XGBClassifier

ROOT_DIR = Path(__file__).resolve().parent.parent
if str(ROOT_DIR) not in sys.path:
    sys.path.insert(0, str(ROOT_DIR))

from app.feature_processor import (
    FEATURE_COLUMNS,
    adapt_ieee_cis_dataframe,
    adapt_paysim_dataframe,
)
from training.evaluate import evaluate_models


def generate_synthetic_paysim_dataset(
    n_samples: int = 5000, random_state: int = 42
) -> pd.DataFrame:
    """
    Generate a synthetic PaySim-schema dataset solely for prototype training & verification.
    Models trained on this synthetic data are explicitly tagged SYNTHETIC_PAYSIM_PROTOTYPE
    and must NOT be represented as production banking models.
    """
    rng = np.random.default_rng(random_state)
    n_users = max(40, n_samples // 25)
    users = [f"C{100000 + i}" for i in range(n_users)]
    known_merchants = [f"M{200000 + i}" for i in range(40)]

    records = []
    user_regular_dests = {u: rng.choice(known_merchants, size=3, replace=False).tolist() for u in users}

    n_fraud = int(n_samples * 0.14)
    n_legit = n_samples - n_fraud

    # Legitimate transactions
    for i in range(n_legit):
        orig = users[i % n_users]
        dest = rng.choice(user_regular_dests[orig])
        step = int(rng.integers(1, 200))
        # Ensure daytime bias for normal activity
        step = (step // 24) * 24 + int(rng.integers(8, 22))
        amount = float(np.round(rng.lognormal(mean=6.4, sigma=0.75), 2))
        amount = float(np.clip(amount, 50.0, 14000.0))
        old_bal = amount + float(rng.uniform(5000.0, 80000.0))
        records.append(
            {
                "step": step,
                "type": "TRANSFER" if rng.random() < 0.35 else "PAYMENT",
                "amount": amount,
                "nameOrig": orig,
                "oldbalanceOrg": old_bal,
                "newbalanceOrig": old_bal - amount,
                "nameDest": dest,
                "oldbalanceDest": 10000.0,
                "newbalanceDest": 10000.0 + amount,
                "isFraud": 0,
            }
        )

    # Fraudulent attack patterns (high value new beneficiary, rapid velocity bursts, late-night drains)
    for j in range(n_fraud):
        orig = users[int(rng.integers(0, n_users))]
        pattern = j % 3
        if pattern == 0:
            # High-value transfer to brand new mule account
            step = int(rng.integers(20, 220))
            amount = float(np.round(rng.uniform(28000.0, 180000.0), 2))
            dest = f"M_MULE_{j}"
        elif pattern == 1:
            # Rapid burst of transfers within the same step
            base_step = int(rng.integers(10, 210))
            step = base_step
            amount = float(np.round(rng.uniform(12000.0, 65000.0), 2))
            dest = f"M_BURST_{j % 25}"
        else:
            # Late-night unusual hour drain
            step = int(rng.integers(1, 9)) * 24 + int(rng.integers(0, 5))
            amount = float(np.round(rng.uniform(15000.0, 95000.0), 2))
            dest = f"M_NIGHT_{j}"

        old_bal = amount + float(rng.uniform(0.0, 2000.0))
        records.append(
            {
                "step": step,
                "type": "TRANSFER" if j % 2 == 0 else "CASH_OUT",
                "amount": amount,
                "nameOrig": orig,
                "oldbalanceOrg": old_bal,
                "newbalanceOrig": max(0.0, old_bal - amount),
                "nameDest": dest,
                "oldbalanceDest": 0.0,
                "newbalanceDest": amount,
                "isFraud": 1,
            }
        )

    df = pd.DataFrame(records).sample(frac=1.0, random_state=random_state).reset_index(drop=True)
    return df


def train_pipeline(
    dataset_path: Optional[str | Path] = None,
    dataset_type: str = "paysim",
    synthetic_demo: bool = False,
    output_dir: str | Path = ROOT_DIR / "models",
    model_version: str = "1.0",
) -> Dict[str, Any]:
    """Train XGBoost + Isolation Forest models and persist artifacts + metadata."""
    output_path = Path(output_dir)
    output_path.mkdir(parents=True, exist_ok=True)

    if dataset_path is not None:
        csv_path = Path(dataset_path)
        if not csv_path.exists():
            raise FileNotFoundError(f"Dataset file not found: {csv_path}")
        raw_df = pd.read_csv(csv_path)
        source_label = f"{dataset_type.upper()}:{csv_path.name}"
        status_label = "TRAINED"
    elif synthetic_demo:
        raw_df = generate_synthetic_paysim_dataset()
        dataset_type = "paysim"
        source_label = "SYNTHETIC_PAYSIM_PROTOTYPE"
        status_label = "TRAINED_SYNTHETIC_PROTOTYPE"
    else:
        raise ValueError(
            "Provide dataset_path to a PaySim/IEEE-CIS CSV or pass synthetic_demo=True explicitly."
        )

    if dataset_type.lower() == "ieee-cis":
        X, y = adapt_ieee_cis_dataframe(raw_df)
    else:
        X, y = adapt_paysim_dataframe(raw_df)

    if len(np.unique(y)) < 2:
        raise ValueError("Training dataset must contain both legitimate (0) and fraud (1) labels.")

    X_train, X_test, y_train, y_test = train_test_split(
        X, y, test_size=0.2, random_state=42, stratify=y
    )

    pos_count = max(1, int(np.sum(y_train == 1)))
    neg_count = max(1, int(np.sum(y_train == 0)))
    scale_pos_weight = neg_count / pos_count

    xgb_model = XGBClassifier(
        n_estimators=140,
        max_depth=5,
        learning_rate=0.08,
        subsample=0.85,
        colsample_bytree=0.85,
        scale_pos_weight=scale_pos_weight,
        eval_metric="logloss",
        random_state=42,
    )
    xgb_model.fit(X_train, y_train)

    scaler = StandardScaler()
    X_train_scaled = scaler.fit_transform(X_train)
    legit_mask = (y_train == 0).to_numpy()
    X_legit_scaled = X_train_scaled[legit_mask] if np.any(legit_mask) else X_train_scaled

    fraud_rate = float(np.mean(y_train))
    contamination = min(0.25, max(0.02, fraud_rate))
    iso_model = IsolationForest(
        n_estimators=150,
        contamination=contamination,
        random_state=42,
    )
    iso_model.fit(X_legit_scaled)

    metrics = evaluate_models(xgb_model, iso_model, scaler, X_test, y_test)
    trained_at = datetime.now(timezone.utc).isoformat()

    joblib.dump(xgb_model, output_path / "xgboost_model.pkl")
    joblib.dump(iso_model, output_path / "isolation_forest.pkl")
    joblib.dump(scaler, output_path / "feature_scaler.pkl")

    metadata = {
        "modelVersion": model_version,
        "status": status_label,
        "trainingDataset": source_label,
        "datasetType": dataset_type.lower(),
        "trainedAt": trained_at,
        "featureCount": len(FEATURE_COLUMNS),
        "featureColumns": FEATURE_COLUMNS,
        "metrics": metrics,
    }
    (output_path / "model_metadata.json").write_text(
        json.dumps(metadata, indent=2), encoding="utf-8"
    )
    return metadata


def main() -> None:
    parser = argparse.ArgumentParser(description="Train PayGuard AI ML models.")
    parser.add_argument("--dataset", type=str, default=None, help="Path to PaySim or IEEE-CIS CSV")
    parser.add_argument(
        "--dataset-type",
        type=str,
        default="paysim",
        choices=["paysim", "ieee-cis"],
        help="Input CSV schema type",
    )
    parser.add_argument(
        "--synthetic-demo",
        action="store_true",
        help="Generate synthetic PaySim-schema data for prototype training & testing",
    )
    parser.add_argument(
        "--output-dir",
        type=str,
        default=str(ROOT_DIR / "models"),
        help="Directory to write model artifacts",
    )
    parser.add_argument("--version", type=str, default="1.0", help="Model version tag")
    args = parser.parse_args()

    result = train_pipeline(
        dataset_path=args.dataset,
        dataset_type=args.dataset_type,
        synthetic_demo=args.synthetic_demo,
        output_dir=args.output_dir,
        model_version=args.version,
    )
    print(json.dumps(result, indent=2))


if __name__ == "__main__":
    main()
