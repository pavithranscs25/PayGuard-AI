# PayGuard AI — ML Fraud Detection Microservice

FastAPI service providing pre-transaction fraud classification (**XGBoost**) and unsupervised anomaly detection (**Isolation Forest**) for the **SentinelPay – PayGuard AI** platform.

## Architecture

- `app/main.py`: FastAPI REST endpoints (`/health`, `/predict`, `/train`)
- `app/feature_processor.py`: Canonical 20-feature extractor + PaySim & IEEE-CIS dataset adapters
- `app/model_loader.py`: Safe model loading, availability verification, and metadata tracking
- `app/predict.py`: Real model inference (`TRAINED`) and clearly labelled development fallback (`DEVELOPMENT_FALLBACK`) when `.pkl` artifacts have not been trained yet
- `training/train.py`: Training pipeline for PaySim CSV, IEEE-CIS CSV, or explicit synthetic PaySim prototype generation (`--synthetic-demo`)
- `training/evaluate.py`: Computes Accuracy, Precision, Recall, F1, ROC-AUC, and confusion matrix

## Local Setup

```bash
cd payguard-ml
python -m venv .venv
# Windows: .venv\Scripts\activate
# Linux/macOS: source .venv/bin/activate
pip install -r requirements.txt
uvicorn app.main:app --host 0.0.0.0 --port 8000
```

## Training Models

### Option 1: Train with a Real Dataset (PaySim or IEEE-CIS)
Place the CSV inside `payguard-ml/data/` and run:

```bash
python training/train.py --dataset data/paysim.csv --dataset-type paysim --version 1.0
# Or IEEE-CIS:
python training/train.py --dataset data/train_transaction.csv --dataset-type ieee-cis --version 1.0
```

### Option 2: Train Prototype Models on Synthetic PaySim-Schema Data
For local development and verification when external Kaggle datasets are unavailable:

```bash
python training/train.py --synthetic-demo --version 1.0-proto
```

> **Note:** Models trained with `--synthetic-demo` are explicitly tagged `SYNTHETIC_PAYSIM_PROTOTYPE` (`TRAINED_SYNTHETIC_PROTOTYPE`) and are NOT production banking models.
> If no `.pkl` files exist in `models/`, `/predict` runs a deterministic `DEVELOPMENT_FALLBACK` (`isFallback: true`) rather than fabricating trained ML predictions.
