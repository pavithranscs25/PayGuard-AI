"""Feature preprocessing and dataset adapters for PayGuard AI ML microservice."""

from __future__ import annotations

import math
from typing import Tuple

import numpy as np
import pandas as pd
from pydantic import BaseModel, ConfigDict, Field

FEATURE_COLUMNS = [
    "amount",
    "log_amount",
    "recent_count_5min",
    "recent_count_1h",
    "recent_count_24h",
    "recent_amount_5min",
    "recent_amount_1h",
    "recent_amount_24h",
    "is_new_beneficiary",
    "transaction_hour",
    "is_unusual_hour",
    "seconds_since_last_tx",
    "failed_tx_count_24h",
    "blocked_or_held_count_24h",
    "historical_tx_count",
    "historical_avg_amount",
    "historical_max_amount",
    "amount_to_avg_ratio",
    "distinct_receivers_24h",
    "is_first_transaction",
]


class PredictionRequest(BaseModel):
    """Validated transaction feature payload sent by Spring Boot backend."""

    model_config = ConfigDict(populate_by_name=True)

    amount: float = Field(..., gt=0, description="Current transaction amount")
    recent_count_5min: int = Field(0, ge=0, alias="recentCount5Min")
    recent_count_1h: int = Field(0, ge=0, alias="recentCount1Hour")
    recent_count_24h: int = Field(0, ge=0, alias="recentCount24Hours")
    recent_amount_5min: float = Field(0.0, ge=0.0, alias="recentAmount5Min")
    recent_amount_1h: float = Field(0.0, ge=0.0, alias="recentAmount1Hour")
    recent_amount_24h: float = Field(0.0, ge=0.0, alias="recentAmount24Hours")
    is_new_beneficiary: bool = Field(True, alias="newBeneficiary")
    transaction_hour: int = Field(12, ge=0, le=23, alias="transactionHour")
    is_unusual_hour: bool = Field(False, alias="unusualHour")
    seconds_since_last_tx: float = Field(-1.0, alias="secondsSinceLastTransaction")
    failed_tx_count_24h: int = Field(0, ge=0, alias="failedTransactionCount24Hours")
    blocked_or_held_count_24h: int = Field(0, ge=0, alias="blockedOrHeldCount24Hours")
    historical_tx_count: int = Field(0, ge=0, alias="historicalTransactionCount")
    historical_avg_amount: float = Field(0.0, ge=0.0, alias="historicalAverageAmount")
    historical_max_amount: float = Field(0.0, ge=0.0, alias="historicalMaxAmount")
    transactions_per_hour_24h: float = Field(0.0, ge=0.0, alias="transactionsPerHour24h")
    amount_to_avg_ratio: float = Field(1.0, ge=0.0, alias="amountToAverageRatio")
    distinct_receivers_24h: int = Field(0, ge=0, alias="distinctReceivers24Hours")
    is_first_transaction: bool = Field(False, alias="firstTransaction")
    payment_method: str = Field("UPI", alias="paymentMethod")


def build_feature_dataframe(request: PredictionRequest) -> pd.DataFrame:
    """Convert a validated PredictionRequest into the canonical model feature DataFrame."""
    seconds_capped = (
        86400.0
        if request.seconds_since_last_tx < 0
        else min(float(request.seconds_since_last_tx), 86400.0)
    )
    avg_ratio = float(request.amount_to_avg_ratio)
    if avg_ratio <= 0 and request.historical_avg_amount > 0:
        avg_ratio = request.amount / request.historical_avg_amount
    elif avg_ratio <= 0:
        avg_ratio = 1.0

    row = {
        "amount": float(request.amount),
        "log_amount": math.log1p(float(request.amount)),
        "recent_count_5min": int(request.recent_count_5min),
        "recent_count_1h": int(request.recent_count_1h),
        "recent_count_24h": int(request.recent_count_24h),
        "recent_amount_5min": float(request.recent_amount_5min),
        "recent_amount_1h": float(request.recent_amount_1h),
        "recent_amount_24h": float(request.recent_amount_24h),
        "is_new_beneficiary": 1.0 if request.is_new_beneficiary else 0.0,
        "transaction_hour": int(request.transaction_hour),
        "is_unusual_hour": 1.0 if request.is_unusual_hour else 0.0,
        "seconds_since_last_tx": seconds_capped,
        "failed_tx_count_24h": int(request.failed_tx_count_24h),
        "blocked_or_held_count_24h": int(request.blocked_or_held_count_24h),
        "historical_tx_count": int(request.historical_tx_count),
        "historical_avg_amount": float(request.historical_avg_amount),
        "historical_max_amount": float(request.historical_max_amount),
        "amount_to_avg_ratio": float(avg_ratio),
        "distinct_receivers_24h": int(request.distinct_receivers_24h),
        "is_first_transaction": 1.0 if request.is_first_transaction else 0.0,
    }
    return pd.DataFrame([row], columns=FEATURE_COLUMNS)


def adapt_paysim_dataframe(df: pd.DataFrame) -> Tuple[pd.DataFrame, pd.Series]:
    """
    Adapt PaySim mobile-money dataset columns into PayGuard canonical features.
    Required PaySim columns: step, type, amount, nameOrig, oldbalanceOrg, nameDest, isFraud.
    """
    required = {"step", "amount", "nameOrig", "nameDest", "isFraud"}
    missing = required - set(df.columns)
    if missing:
        raise ValueError(f"PaySim dataset missing required columns: {sorted(missing)}")

    work = df.copy().sort_values("step").reset_index(drop=True)
    amounts = work["amount"].astype(float).clip(lower=0.01)
    steps = work["step"].astype(int)

    # Compute deterministic per-sender behavioral features using causal history
    sender_counts = {}
    sender_totals = {}
    sender_max = {}
    sender_last_step = {}
    sender_dests = {}

    recent_5m = []
    recent_1h = []
    recent_24h = []
    recent_amt_1h = []
    recent_amt_24h = []
    new_beneficiary = []
    seconds_since = []
    hist_count = []
    hist_avg = []
    hist_max = []
    avg_ratio = []
    distinct_rec = []
    first_tx = []

    step_history = {}  # sender -> list of (step, amount)

    for idx, row in work.iterrows():
        orig = str(row["nameOrig"])
        dest = str(row["nameDest"])
        amt = float(amounts.iloc[idx])
        step = int(steps.iloc[idx])

        cnt = sender_counts.get(orig, 0)
        tot = sender_totals.get(orig, 0.0)
        mx = sender_max.get(orig, 0.0)
        dest_set = sender_dests.get(orig, set())
        hist_steps = step_history.get(orig, [])

        c_1h = sum(1 for s, _ in hist_steps if step - s <= 1)
        c_24h = sum(1 for s, _ in hist_steps if step - s <= 24)
        a_1h = sum(a for s, a in hist_steps if step - s <= 1)
        a_24h = sum(a for s, a in hist_steps if step - s <= 24)
        c_5m = sum(1 for s, _ in hist_steps if s == step)

        last_s = sender_last_step.get(orig)
        sec_gap = 86400.0 if last_s is None else float(max(0, (step - last_s) * 3600))
        h_avg = (tot / cnt) if cnt > 0 else 0.0
        ratio = (amt / h_avg) if h_avg > 0 else 1.0

        recent_5m.append(c_5m)
        recent_1h.append(c_1h)
        recent_24h.append(c_24h)
        recent_amt_1h.append(a_1h)
        recent_amt_24h.append(a_24h)
        new_beneficiary.append(0.0 if dest in dest_set else 1.0)
        seconds_since.append(min(sec_gap, 86400.0))
        hist_count.append(cnt)
        hist_avg.append(h_avg)
        hist_max.append(mx)
        avg_ratio.append(ratio)
        distinct_rec.append(len(dest_set))
        first_tx.append(1.0 if cnt == 0 else 0.0)

        sender_counts[orig] = cnt + 1
        sender_totals[orig] = tot + amt
        sender_max[orig] = max(mx, amt)
        sender_last_step[orig] = step
        dest_set.add(dest)
        sender_dests[orig] = dest_set
        hist_steps.append((step, amt))
        step_history[orig] = hist_steps[-50:]

    tx_hour = steps % 24
    unusual_hour = ((tx_hour >= 0) & (tx_hour <= 5)).astype(float)

    features = pd.DataFrame(
        {
            "amount": amounts,
            "log_amount": np.log1p(amounts),
            "recent_count_5min": recent_5m,
            "recent_count_1h": recent_1h,
            "recent_count_24h": recent_24h,
            "recent_amount_5min": recent_amt_1h,
            "recent_amount_1h": recent_amt_1h,
            "recent_amount_24h": recent_amt_24h,
            "is_new_beneficiary": new_beneficiary,
            "transaction_hour": tx_hour,
            "is_unusual_hour": unusual_hour,
            "seconds_since_last_tx": seconds_since,
            "failed_tx_count_24h": np.zeros(len(work), dtype=float),
            "blocked_or_held_count_24h": np.zeros(len(work), dtype=float),
            "historical_tx_count": hist_count,
            "historical_avg_amount": hist_avg,
            "historical_max_amount": hist_max,
            "amount_to_avg_ratio": avg_ratio,
            "distinct_receivers_24h": distinct_rec,
            "is_first_transaction": first_tx,
        },
        columns=FEATURE_COLUMNS,
    )
    labels = work["isFraud"].astype(int)
    return features, labels


def adapt_ieee_cis_dataframe(df: pd.DataFrame) -> Tuple[pd.DataFrame, pd.Series]:
    """
    Adapt IEEE-CIS Fraud Detection dataset columns into PayGuard canonical features.
    Required IEEE-CIS columns: TransactionAmt, TransactionDT, isFraud.
    """
    required = {"TransactionAmt", "TransactionDT", "isFraud"}
    missing = required - set(df.columns)
    if missing:
        raise ValueError(f"IEEE-CIS dataset missing required columns: {sorted(missing)}")

    work = df.copy().sort_values("TransactionDT").reset_index(drop=True)
    amounts = work["TransactionAmt"].astype(float).clip(lower=0.01)
    dt = work["TransactionDT"].astype(float)
    tx_hour = ((dt // 3600) % 24).astype(int)

    card_key = work["card1"].fillna(-1).astype(str) if "card1" in work.columns else pd.Series(["global"] * len(work))
    dest_key = (
        work["R_emaildomain"].fillna("unknown").astype(str)
        if "R_emaildomain" in work.columns
        else pd.Series(["merchant"] * len(work))
    )

    counts = {}
    totals = {}
    maxes = {}
    last_dt = {}
    seen_dests = {}

    hist_cnt = []
    hist_avg = []
    hist_max = []
    avg_ratio = []
    sec_since = []
    new_bene = []
    dist_rec = []
    first_tx = []
    recent_1h = []
    recent_24h = []
    dt_hist = {}

    for idx in range(len(work)):
        c = card_key.iloc[idx]
        d = dest_key.iloc[idx]
        amt = float(amounts.iloc[idx])
        cur_dt = float(dt.iloc[idx])

        cnt = counts.get(c, 0)
        tot = totals.get(c, 0.0)
        mx = maxes.get(c, 0.0)
        prev_dt = last_dt.get(c)
        dests = seen_dests.get(c, set())
        prev_dts = dt_hist.get(c, [])

        c_1h = sum(1 for t, _ in prev_dts if cur_dt - t <= 3600)
        c_24h = sum(1 for t, _ in prev_dts if cur_dt - t <= 86400)
        h_avg = (tot / cnt) if cnt > 0 else 0.0

        hist_cnt.append(cnt)
        hist_avg.append(h_avg)
        hist_max.append(mx)
        avg_ratio.append((amt / h_avg) if h_avg > 0 else 1.0)
        sec_since.append(min(86400.0, max(0.0, cur_dt - prev_dt)) if prev_dt is not None else 86400.0)
        new_bene.append(0.0 if d in dests else 1.0)
        dist_rec.append(len(dests))
        first_tx.append(1.0 if cnt == 0 else 0.0)
        recent_1h.append(c_1h)
        recent_24h.append(c_24h)

        counts[c] = cnt + 1
        totals[c] = tot + amt
        maxes[c] = max(mx, amt)
        last_dt[c] = cur_dt
        dests.add(d)
        seen_dests[c] = dests
        prev_dts.append((cur_dt, amt))
        dt_hist[c] = prev_dts[-50:]

    features = pd.DataFrame(
        {
            "amount": amounts,
            "log_amount": np.log1p(amounts),
            "recent_count_5min": np.zeros(len(work), dtype=float),
            "recent_count_1h": recent_1h,
            "recent_count_24h": recent_24h,
            "recent_amount_5min": np.zeros(len(work), dtype=float),
            "recent_amount_1h": np.zeros(len(work), dtype=float),
            "recent_amount_24h": np.zeros(len(work), dtype=float),
            "is_new_beneficiary": new_bene,
            "transaction_hour": tx_hour,
            "is_unusual_hour": ((tx_hour >= 0) & (tx_hour <= 5)).astype(float),
            "seconds_since_last_tx": sec_since,
            "failed_tx_count_24h": np.zeros(len(work), dtype=float),
            "blocked_or_held_count_24h": np.zeros(len(work), dtype=float),
            "historical_tx_count": hist_cnt,
            "historical_avg_amount": hist_avg,
            "historical_max_amount": hist_max,
            "amount_to_avg_ratio": avg_ratio,
            "distinct_receivers_24h": dist_rec,
            "is_first_transaction": first_tx,
        },
        columns=FEATURE_COLUMNS,
    )
    labels = work["isFraud"].astype(int)
    return features, labels
