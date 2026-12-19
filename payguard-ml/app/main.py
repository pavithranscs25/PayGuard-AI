"""FastAPI microservice exposing PayGuard AI XGBoost & Isolation Forest inference."""

from __future__ import annotations

import logging
import os
from contextlib import asynccontextmanager
from pathlib import Path
from typing import Optional

from fastapi import FastAPI, Header, HTTPException, Request, status
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field

from app.feature_processor import PredictionRequest
from app.model_loader import DEFAULT_MODELS_DIR, ModelRegistry
from app.predict import FraudPredictor, PredictionResponse
from training.train import train_pipeline

logger = logging.getLogger("payguard_ml")
logging.basicConfig(level=logging.INFO, format="%(asctime)s [%(levelname)s] %(name)s: %(message)s")


class TrainRequest(BaseModel):
    dataset_path: Optional[str] = Field(default=None, description="Relative filename inside data/ directory")
    dataset_type: str = Field(default="paysim", pattern="^(paysim|ieee-cis)$")
    use_synthetic_demo: bool = Field(
        default=False,
        description="Explicit opt-in to generate synthetic PaySim-schema prototype data when no CSV is supplied",
    )
    model_version: str = Field(default="1.0", min_length=1, max_length=32)


def create_app(models_dir: Path | str = DEFAULT_MODELS_DIR) -> FastAPI:
    registry = ModelRegistry(models_dir=models_dir)
    predictor = FraudPredictor()

    @asynccontextmanager
    async def lifespan(app: FastAPI):
        app.state.registry = registry
        app.state.predictor = predictor
        registry.reload()
        logger.info(
            "PayGuard ML service started (modelsLoaded=%s, status=%s)",
            registry.bundle.is_ready,
            registry.bundle.model_status,
        )
        yield

    app = FastAPI(
        title="PayGuard AI ML Microservice",
        description="Pre-transaction fraud classification (XGBoost) and anomaly detection (Isolation Forest).",
        version="1.0.0",
        lifespan=lifespan,
    )

    app.add_middleware(
        CORSMiddleware,
        allow_origins=os.getenv("PAYGUARD_ML_CORS_ORIGINS", "http://localhost:8080,http://localhost:5173").split(","),
        allow_methods=["GET", "POST", "OPTIONS"],
        allow_headers=["*"],
    )

    app.state.registry = registry
    app.state.predictor = predictor

    @app.exception_handler(Exception)
    async def unhandled_exception_handler(_request: Request, exc: Exception) -> JSONResponse:
        logger.exception("Unhandled error in ML service: %s", exc)
        return JSONResponse(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            content={"detail": "Internal ML inference error", "error": str(exc)},
        )

    @app.get("/health")
    def health() -> dict:
        bundle = app.state.registry.bundle
        return {
            "status": "UP",
            "service": "payguard-ml",
            "modelsLoaded": bundle.is_ready,
            "xgboostLoaded": bundle.xgboost_loaded,
            "isolationForestLoaded": bundle.isolation_forest_loaded,
            "scalerLoaded": bundle.scaler_loaded,
            "isFallback": not bundle.is_ready,
            "modelVersion": bundle.model_version,
            "modelStatus": bundle.model_status,
            "trainedAt": bundle.metadata.get("trainedAt"),
            "trainingDataset": bundle.metadata.get("trainingDataset"),
            "loadError": bundle.load_error,
        }

    @app.post("/predict", response_model=PredictionResponse)
    def predict(payload: PredictionRequest) -> PredictionResponse:
        try:
            bundle = app.state.registry.bundle
            return app.state.predictor.predict(payload, bundle)
        except ValueError as exc:
            raise HTTPException(status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail=str(exc)) from exc
        except Exception as exc:
            logger.exception("Prediction failure: %s", exc)
            raise HTTPException(
                status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
                detail=f"Prediction execution failed: {exc}",
            ) from exc

    @app.post("/train")
    def train(
        payload: TrainRequest,
        x_admin_token: Optional[str] = Header(default=None, alias="X-Admin-Token"),
    ) -> dict:
        allow_train = os.getenv("PAYGUARD_ML_ALLOW_TRAIN", "true").lower() == "true"
        if not allow_train:
            raise HTTPException(
                status_code=status.HTTP_403_FORBIDDEN,
                detail="Training endpoint is disabled in this environment.",
            )

        expected_token = os.getenv("PAYGUARD_ML_ADMIN_TOKEN", "").strip()
        if expected_token and x_admin_token != expected_token:
            raise HTTPException(
                status_code=status.HTTP_401_UNAUTHORIZED,
                detail="Invalid or missing admin training token.",
            )

        resolved_dataset: Optional[Path] = None
        if payload.dataset_path:
            data_dir = (Path(__file__).resolve().parent.parent / "data").resolve()
            candidate = (data_dir / payload.dataset_path).resolve()
            if not str(candidate).startswith(str(data_dir)):
                raise HTTPException(
                    status_code=status.HTTP_400_BAD_REQUEST,
                    detail="dataset_path must reside inside payguard-ml/data/",
                )
            resolved_dataset = candidate

        try:
            metadata = train_pipeline(
                dataset_path=resolved_dataset,
                dataset_type=payload.dataset_type,
                synthetic_demo=payload.use_synthetic_demo,
                output_dir=app.state.registry.models_dir,
                model_version=payload.model_version,
            )
            app.state.registry.reload()
            return {"message": "Models trained and reloaded successfully.", "metadata": metadata}
        except FileNotFoundError as exc:
            raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail=str(exc)) from exc
        except ValueError as exc:
            raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail=str(exc)) from exc

    return app


app = create_app()
