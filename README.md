# 🔐 SentinelPay – PayGuard AI
### AI-Powered Financial Transaction Fraud Detection, Prevention and Integrity Verification Platform

<p align="center">
  <strong>DETECT → ASSESS → PREVENT → PROCESS → VERIFY</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Java-21-orange?logo=openjdk" alt="Java 21">
  <img src="https://img.shields.io/badge/Spring%20Boot-4.1.0-6DB33F?logo=springboot" alt="Spring Boot">
  <img src="https://img.shields.io/badge/Spring%20AI-2.0.2%20(Gemini)-4285F4?logo=google" alt="Spring AI Gemini">
  <img src="https://img.shields.io/badge/FastAPI-Python%20ML-009688?logo=fastapi" alt="FastAPI">
  <img src="https://img.shields.io/badge/ML-XGBoost%20%2B%20Isolation%20Forest-blue" alt="ML">
  <img src="https://img.shields.io/badge/React-19%20%2B%20Vite-61DAFB?logo=react" alt="React">
  <img src="https://img.shields.io/badge/MySQL-8.0-4479A1?logo=mysql" alt="MySQL">
  <img src="https://img.shields.io/badge/Integrity-SHA--256-red" alt="SHA-256">
</p>

---

## 1. Combined Project Introduction

**SentinelPay – PayGuard AI** is a unified financial cybersecurity platform that protects digital payments across their entire lifecycle—before, during, and after database persistence.

It integrates two complementary security layers inside a single cohesive architecture:
- **PayGuard AI (Pre-Transaction Defense):** Behavioral feature engineering, a deterministic 6-rule Java fraud detection engine, a Python FastAPI microservice running supervised (**XGBoost**) and unsupervised (**Isolation Forest**) machine learning models, deterministic weighted risk aggregation, policy-driven decisioning (`ALLOW` / `VERIFY` / `HOLD` / `BLOCK`), fraud alerting, and **Spring AI + Google Gemini** explainability.
- **SentinelPay (Execution & Post-Transaction Integrity):** JWT-authenticated user access, idempotent payment processing, canonical **SHA-256** cryptographic fingerprinting, immutable snapshot reference storage, live tamper detection, and verification audit logging on top of **MySQL**.

---

## 2. Project Objectives

1. Prevent high-risk or anomalous transactions **before** payment completion rather than detecting issues only after funds move.
2. Combine deterministic domain rules with supervised (XGBoost) and unsupervised (Isolation Forest) ML signals in a reproducible backend risk aggregator.
3. Enforce strict backend authorization: neither the React frontend nor Gemini AI can bypass or override backend payment decisions.
4. Provide human-readable, PII-minimized AI risk explanations for every assessed transaction, with a deterministic structured fallback when Gemini is unavailable.
5. Apply safe fallback risk scoring whenever the Python ML microservice is unreachable (never silently approving unassessed transactions as zero risk).
6. Guarantee post-transaction database integrity for every committed `SUCCESS` payment using SentinelPay's SHA-256 fingerprint and snapshot verification.

---

## 3. Problem Statement

Conventional payment backends face two distinct vulnerabilities across the transaction lifecycle:
1. **Pre-Transaction Blindness:** Allowing requests straight into database persistence without velocity checks, beneficiary novelty analysis, behavioral deviation tracking, or ML anomaly detection exposes users to rapid burst attacks, mule transfers, and credential abuse.
2. **Post-Transaction Mutability:** Storing a completed payment in a relational database does not prove the record remained unaltered afterward. Direct SQL tampering to `amount`, `receiver`, `sender`, `status`, or `timestamp` goes undetected unless cryptographic integrity fingerprints are stored and verified against the committed state.

**SentinelPay – PayGuard AI** bridges both gaps in one end-to-end security pipeline: **DETECT → ASSESS → PREVENT → PROCESS → VERIFY**.

---

## 4. Proposed Solution

Every payment request passes through a 19-step backend-enforced pipeline:
1. Authenticate caller via existing SentinelPay JWT (`JwtAuthenticationFilter`).
2. Validate request fields (`@Valid PaymentRequest`) and check `Idempotency-Key` protection.
3. Extract 20+ behavioral, temporal, and velocity features (`FeatureExtractionService`).
4. Evaluate six configurable fraud rules (`RuleEngine` via `FraudDetectionService`).
5. Query the Python FastAPI microservice (`PayGuardMlClient`) for XGBoost fraud probability and Isolation Forest anomaly score.
6. Aggregate signals deterministically (`RiskAggregator`), applying an explicit safe fallback policy if the ML service is unreachable (`assessmentStatus = INCOMPLETE`).
7. Map the 0–100 risk score to `ALLOW`, `VERIFY`, `HOLD`, or `BLOCK` (`TransactionDecisionService`).
8. Generate a human-readable explanation (`AIExplanationService`) using Spring AI + Gemini (or structured fallback), without altering scores or decisions.
9. Persist `FraudAssessment` (and `FraudAlert` for `HOLD`/`BLOCK`), execute SentinelPay payment state (`SUCCESS`, `PENDING`, `HELD`, or `BLOCKED`), and **only upon `SUCCESS` completion**, compute the canonical SHA-256 hash and persist `IntegritySnapshot`.

---

## 5. SentinelPay Functionality

- **User Authentication & Account Security:** BCrypt password hashing, stateless JWT issuance/validation, profile lookup, and password updates (`/auth/register`, `/auth/login`, `/auth/me`, `/auth/change-password`).
- **Transaction Processing & Idempotency:** Payment creation (`/payment`, `/payment/send`), step-up confirmation (`/payment/{transactionId}/confirm`), transaction history (`/payment/history`), and single-record inspection (`/payment/{transactionId}`) with `Idempotency-Key` duplicate protection.
- **SHA-256 Fingerprinting:** Canonical pipe-delimited payload (`transactionId|sender|receiver|amount|status|timestamp`) hashed with SHA-256 (`HashUtil`) and stored in both `transactions.integrity_hash` and `integrity_snapshots`.
- **Tamper Detection & Audit Trail:** `GET /integrity/verify/{transactionId}` regenerates the current hash, compares against `IntegritySnapshot`, flags `NO TAMPER` or `TAMPER DETECTED` with exact changed field diffs, and appends an `IntegrityAuditLog` entry.

---

## 6. PayGuard AI Functionality

- **Feature Extraction (`FeatureExtractionService`):** Evaluates amount, 5m/1h/24h velocity counts, 5m/1h/24h cumulative volumes, new beneficiary status, transaction hour & unusual late-night hours, seconds since last transaction, 24h failed/blocked counts, historical average & max amount, and distinct 24h beneficiary dispersion.
- **Java Rule Engine (`RuleEngine`):** Six configurable rules (`RULE_A_HIGH_VALUE` through `RULE_F_ABNORMAL_BEHAVIOUR`), each returning rule ID, name, description, triggered status, severity, and score contribution.
- **Python ML Service (`payguard-ml/`):** FastAPI service executing **XGBoost** fraud classification and **Isolation Forest** anomaly detection, plus dataset adapters and training/evaluation scripts for PaySim and IEEE-CIS datasets.
- **Risk Aggregator & Decision Engine:** Deterministic weighted scoring (`0–30 ALLOW`, `31–70 VERIFY`, `71–100 HOLD/BLOCK`) with explicit `INCOMPLETE` safe fallback if ML is offline.
- **Explainable AI (`AIExplanationService`):** Spring AI + Gemini integration that summarizes risk factors, rules, ML metrics, score, and decision strictly as an explanation layer.
- **Fraud Alerts Console:** Persists `fraud_alerts` for high-risk `HOLD`/`BLOCK` events and supports analyst review workflows (`OPEN`, `UNDER_REVIEW`, `CONFIRMED_FRAUD`, `FALSE_POSITIVE`, `RESOLVED`).

---

## 7. Complete System Architecture

```mermaid
flowchart TD
    USER[Authenticated User / React Frontend] --> JWT[SentinelPay JWT Authentication]
    JWT --> PAYCTRL[Spring Boot PaymentController / API]
    PAYCTRL --> IDEM{Idempotency Check}
    IDEM -->|Replay| RETURN_EXISTING[Return Existing Transaction]
    IDEM -->|New Request| FEAT[FeatureExtractionService]

    FEAT --> RULES[Java RuleEngine - Rules A to F]
    FEAT --> MLCLIENT[PayGuardMlClient REST/JSON]
    MLCLIENT -->|POST /predict| FASTAPI[FastAPI payguard-ml]
    FASTAPI --> XGB[XGBoost Classifier]
    FASTAPI --> ISO[Isolation Forest Detector]
    XGB --> AGG[RiskAggregator]
    ISO --> AGG
    RULES --> AGG
    MLCLIENT -.->|Unavailable -> Safe Fallback Floor| AGG

    AGG --> DECIDE[TransactionDecisionService]
    DECIDE --> GEMINI[AIExplanationService - Spring AI / Gemini]
    DECIDE --> FA_DB[(MySQL: fraud_assessments)]

    DECIDE -->|0-30 ALLOW| PAYEXEC[SentinelPay Payment Execution -> SUCCESS]
    DECIDE -->|31-70 VERIFY| PENDING_TX[Keep PENDING -> Require Verification]
    DECIDE -->|71-100 HOLD / BLOCK| BLOCK_TX[Prevent Completion -> HELD / BLOCKED]

    BLOCK_TX --> ALERT_DB[(MySQL: fraud_alerts)]
    PENDING_TX -->|Confirmed| PAYEXEC
    PAYEXEC --> SHA[SHA-256 HashUtil]
    SHA --> SNAP[(MySQL: transactions + integrity_snapshots)]
    SNAP --> VERIFY[Post-Transaction Verification & Audit Log]
    VERIFY --> DASH[Unified SentinelPay - PayGuard AI Dashboard]
```

---

## 8. Transaction Workflow

| Decision | Risk Score Band | Payment Status | SHA-256 Snapshot Created? | Fraud Alert Created? | Follow-Up Flow |
|---|---|---|---|---|---|
| `ALLOW` | `0.00 – 30.00` (with ML available) | `SUCCESS` | Yes | No | Eligible immediately for post-transaction integrity verification. |
| `VERIFY` | `30.01 – 70.00` (or ML unavailable safe floor) | `PENDING` | No (until confirmed) | No | User completes step-up confirmation via `POST /payment/{id}/confirm`. On approval, transitions to `SUCCESS` and creates `IntegritySnapshot`. |
| `HOLD` | `70.01 – 85.00` | `HELD` | No | Yes (`OPEN`) | Completion prevented; analyst reviews alert in Fraud Alerts console. |
| `BLOCK` | `> 85.00` | `BLOCKED` | No | Yes (`OPEN`) | Rejected immediately; analyst reviews alert in Fraud Alerts console. |

---

## 9. Fraud Detection Methodology

### Extracted Features
1. **Transaction Amount:** Normalized payment amount and `log1p(amount)`.
2. **Recent Transaction Count:** Counts in 5-minute, 1-hour, and 24-hour sliding windows.
3. **Recent Window Volume:** Cumulative INR transferred in 5-minute, 1-hour, and 24-hour windows.
4. **New Beneficiary Indicator:** True if the user has zero prior `SUCCESS` transactions to the receiver.
5. **Transaction Time:** Local hour of day, unusual late-night window (`00:00–05:00`), and `secondsSinceLastTransaction`.
6. **Failed Transaction Count:** Prior `FAILED`, `BLOCKED`, or `HELD` attempts in the past 24 hours.
7. **Historical Amount Baseline:** Count, total, average, and maximum of prior `SUCCESS` transactions.
8. **Transaction Frequency:** 24-hour average hourly rate and rapid short-window burst count.
9. **Sender Behavioural Signals:** `amountToAverageRatio`, `distinctReceivers24Hours`, `paymentMethod`, and `firstTransaction`.

### Configurable Java Fraud Rules (`FraudDetectionProperties`)
- **Rule A (`RULE_A_HIGH_VALUE`):** Flags single transfers `>= ₹25,000` (`HIGH`), `>= ₹75,000` (`CRITICAL`), or 24h cumulative volume `>= ₹100,000`.
- **Rule B (`RULE_B_RAPID_REPEAT`):** Flags `>= 3` transactions within `5` minutes or ultra-short intervals (`<= 20s`).
- **Rule C (`RULE_C_NEW_BENEFICIARY`):** Flags first-time beneficiary transfers `>= ₹10,000` or `>= 3x` sender historical average.
- **Rule D (`RULE_D_MULTIPLE_FAILURES`):** Flags `>= 2` `FAILED`/`BLOCKED`/`HELD` attempts in the last 24 hours.
- **Rule E (`RULE_E_UNUSUAL_FREQUENCY`):** Flags `>= 6` transactions in 1 hour or `>= 15` in 24 hours.
- **Rule F (`RULE_F_ABNORMAL_BEHAVIOUR`):** Flags `>= 3x` historical amount spike, late-night transfers `>= ₹5,000`, or `>= 4` distinct receivers in 24h.

---

## 10. XGBoost Explanation

**XGBoost** (`xgboost.XGBClassifier`) performs supervised binary fraud classification (`LEGITIMATE` vs `FRAUD`) over the 20-feature vector produced by `payguard-ml/app/feature_processor.py`.
- Trained with `scale_pos_weight` class-imbalance compensation for skewed fraud ratios.
- Outputs a calibrated probability `xgboostProbability` in `[0.0, 1.0]` and `predictedClass` (`"FRAUD"` when `>= 0.50`).

---

## 11. Isolation Forest Explanation

**Isolation Forest** (`sklearn.ensemble.IsolationForest`) performs unsupervised anomaly detection fitted on scaled **legitimate** transaction patterns (`StandardScaler` + `IsolationForest`).
- Isolates out-of-distribution combinations of amount spikes, burst timing, late-night hours, and beneficiary dispersion without requiring labeled examples of novel attack patterns.
- Maps `decision_function` monotonically via sigmoid into `anomalyScore` (`0.0–1.0`) and boolean `isAnomaly`.

---

## 12. Risk Scoring Methodology

In `RiskAggregator`:
- **When ML service is available:**
  $$\text{FinalRiskScore} = \text{clamp}_{0..100}\left(\frac{w_r \cdot \text{RuleScore} + w_x \cdot (100 \cdot P_{\text{XGB}}) + w_i \cdot (100 \cdot S_{\text{ISO}})}{w_r + w_x + w_i}\right)$$
  Default configurable weights: $w_r = 0.40$, $w_x = 0.35$, $w_i = 0.25$.
- **When ML service is unavailable (`assessmentStatus = INCOMPLETE`):**
  $$\text{FinalRiskScore} = \text{clamp}_{0..100}\left(\max\left(35.0,\; 35.0 + 0.65 \cdot \text{RuleScore}\right)\right)$$
  Missing ML predictions are **never** treated as zero risk; unassessed payments default at least to `VERIFY` (`PENDING`) rather than silent `ALLOW`.

---

## 13. AI Explanation Workflow

`AIExplanationService` uses Spring AI's `ChatClient` (`spring-ai-starter-model-google-genai`) with `GEMINI_API_KEY`:
- **PII Minimization:** Only anonymized numerical metrics, rule names/severities, ML scores, risk score, and backend decision are sent to Gemini—never emails, names, receiver handles, passwords, or JWT tokens.
- **Explanation-Only Boundary:** Gemini returns explanatory prose only; it cannot modify scores, alter decisions, authorize transactions, or write database records.
- **Graceful Fallback:** If `GEMINI_API_KEY` is unconfigured or the Gemini API fails/times out, `buildStructuredFallbackExplanation` deterministically generates a full structured explanation covering all triggered rules, ML signals, risk score, and decision rationale.

---

## 14. SHA-256 Integrity Verification

1. Upon reaching committed `SUCCESS` state, `HashUtil.computeTransactionHash(...)` constructs:
   `transactionId|sender|receiver|amount(scale=2)|status|timestamp(yyyy-MM-ddTHH:mm:ss)`
2. The resulting 64-character hex SHA-256 digest is saved to `transactions.integrity_hash` and `integrity_snapshots.original_hash`.
3. Verification (`GET /integrity/verify/{transactionId}` or `GET /api/transactions/{id}`) recomputes the digest from live MySQL fields and compares against the snapshot:
   - Match → `NO TAMPER` (`VALID`)
   - Mismatch → `TAMPER DETECTED` (`TAMPERED`) with exact field-level diffs persisted in `integrity_audit_logs`.

---

## 15. Technology Stack

- **Frontend:** React 19, Vite 6, React Router 7, Axios, Lucide React, CSS
- **Backend:** Java 21, Spring Boot 4.1.0, Spring Web, Spring Data JPA / Hibernate 7, Spring Security, JJWT 0.12.5, Lombok, Jakarta Validation, Spring AI 2.0.2 (`spring-ai-starter-model-google-genai`)
- **ML Microservice:** Python 3.12+ / 3.14, FastAPI, Uvicorn, Pydantic, pandas, NumPy, scikit-learn (Isolation Forest), XGBoost, joblib
- **Database:** MySQL 8.0 (`H2` in MySQL compatibility mode for automated Maven integration tests)
- **Containerization:** Docker & Docker Compose

---

## 16. Database Schema

### Existing SentinelPay Tables (Preserved)
- `users` (`id`, `name`, `email`, `password`, `role`)
- `transactions` (`id`, `transaction_id`, `user_email`, `sender`, `receiver`, `receiver_upi`, `amount`, `remarks`, `payment_method`, `status`, `timestamp`, `integrity_hash` [nullable for incomplete states], `idempotency_key`)
- `integrity_snapshots` (`id`, `transaction_id`, `sender`, `receiver`, `amount`, `status`, `timestamp`, `original_hash`)
- `integrity_audit_logs` (`id`, `transaction_id`, `result`, `original_hash`, `current_hash`, `changed_fields`, `verification_time`)

### PayGuard AI Tables (Added)
- `fraud_assessments` (`id`, `transaction_id`, `transaction_fk`, `user_email`, `rule_score`, `xgboost_probability`, `anomaly_score`, `predicted_class`, `is_anomaly`, `final_risk_score`, `decision`, `assessment_status`, `model_version`, `decision_reason`, `triggered_rules_json`, `ai_explanation`, `explanation_source`, `created_at`)
- `fraud_alerts` (`id`, `transaction_id`, `transaction_fk`, `user_email`, `amount`, `risk_score`, `severity`, `detection_reason`, `explanation`, `review_status`, `created_at`, `reviewed_at`)
- `model_metadata` (`id`, `model_name`, `model_version`, `trained_at`, `status`, `training_dataset`, `last_checked_at`)

---

## 17. Backend Structure

```text
backend/src/main/java/com/securepay/backend/
├── config/          CorsConfig, SecurityConfig, FraudDetectionProperties, PayGuardMlProperties, PayGuardRiskProperties, SchemaCompatibilityInitializer
├── controller/      AuthController, DashboardController, IntegrityController, PaymentController, PayGuardApiController
├── dto/             Login/Register/Profile/Password DTOs, PaymentRequest, PaymentVerificationRequest, TransactionResponse, DashboardSummaryResponse, FraudAlertResponse, TransactionAnalysisRequest, TransactionDetailsResponse
├── entity/          User, Transaction, IntegritySnapshot, IntegrityAuditLog, FraudAssessment, FraudAlert, ModelMetadata
├── exception/       GlobalExceptionHandler
├── fraud/           AssessmentStatus, DecisionOutcome, FraudSeverity, MlHealthStatus, MlPredictionResult, RiskAssessmentResult, RuleEngineReport, RuleEvaluationResult, TransactionDecision, TransactionFeatures, AggregatedRiskResult
├── repository/      UserRepository, TransactionRepository, IntegritySnapshotRepository, IntegrityAuditLogRepository, FraudAssessmentRepository, FraudAlertRepository, ModelMetadataRepository
├── security/        CustomUserDetailsService, HashUtil, JwtAuthenticationFilter, JwtUtil
└── service/         AuthService, PaymentService, IntegrityService, FeatureExtractionService, RuleEngine, FraudDetectionService, PayGuardMlClient, RiskAggregator, TransactionDecisionService, AIExplanationService, RiskAssessmentService, PayGuardDashboardService
```

---

## 18. ML Service Structure

```text
payguard-ml/
├── app/
│   ├── __init__.py
│   ├── main.py                # FastAPI endpoints (/health, /predict, /train)
│   ├── feature_processor.py   # Validation, 20-feature extractor, PaySim & IEEE-CIS adapters
│   ├── model_loader.py        # Safe artifact loader & availability checks
│   └── predict.py             # Trained model inference & explicit development fallback
├── training/
│   ├── __init__.py
│   ├── train.py               # PaySim / IEEE-CIS / --synthetic-demo training pipeline
│   └── evaluate.py            # Accuracy, Precision, Recall, F1, ROC-AUC, confusion matrix
├── models/                    # Trained .pkl artifacts & model_metadata.json (generated via train.py)
├── data/                      # Place PaySim or IEEE-CIS CSV datasets here
├── tests/test_ml_service.py   # Pytest suite for endpoints, adapters, training & fallback
├── requirements.txt
├── Dockerfile
└── README.md
```

---

## 19. API Documentation

### Preserved SentinelPay APIs
| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `POST` | `/auth/register` | Public | Register user account |
| `POST` | `/auth/login` | Public | Authenticate & issue JWT |
| `GET` | `/auth/me` | JWT | Retrieve authenticated user profile |
| `PUT` | `/auth/change-password` | JWT | Update password |
| `POST` | `/payment` & `/payment/send` | JWT | Execute PayGuard-protected payment (supports `Idempotency-Key` header/body) |
| `POST` | `/payment/{transactionId}/confirm` | JWT | Confirm or cancel a `PENDING` (`VERIFY`) transaction |
| `GET` | `/payment/history` | JWT | Retrieve transaction history with risk & integrity statuses |
| `GET` | `/payment/{transactionId}` | JWT | Retrieve single transaction |
| `GET` | `/integrity/verify/{transactionId}` | JWT | Verify SHA-256 hash (`NO TAMPER` / `TAMPER DETECTED`) |
| `GET` | `/integrity/audit/{transactionId}` | JWT | Retrieve SHA-256 verification audit logs |

### New PayGuard AI APIs
| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `POST` | `/api/transactions/analyze` | JWT | Dry-run feature extraction, rule evaluation, ML prediction, risk score & AI explanation |
| `GET` | `/api/alerts` | JWT | List user fraud alerts |
| `PUT` | `/api/alerts/{alertId}/review` | JWT | Update alert `reviewStatus` (`OPEN`, `UNDER_REVIEW`, `CONFIRMED_FRAUD`, `FALSE_POSITIVE`, `RESOLVED`) |
| `GET` | `/api/dashboard/summary` | JWT | Unified counts for transactions, alerts, integrity records, and ML health |
| `GET` | `/api/transactions/{id}` | JWT | Full lifecycle view (request, assessment, rules, ML, explanation, integrity, alerts, audit logs) |
| `GET` | `/api/fraud/health` | JWT | Rule engine, ML microservice health, weights, thresholds, and model metadata |

### Python ML Microservice APIs (`payguard-ml`)
| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/health` | Service status, loaded model availability, fallback state, version, training dataset |
| `POST` | `/predict` | Returns `xgboostProbability`, `predictedClass`, `anomalyScore`, `isAnomaly`, `modelVersion`, `modelStatus`, `isFallback` |
| `POST` | `/train` | Admin/dev-restricted model training endpoint (`X-Admin-Token` when `PAYGUARD_ML_ADMIN_TOKEN` is set) |

---

## 20. Installation Instructions

### Prerequisites
- Java 21 JDK
- Maven (or included `backend/mvnw.cmd`)
- Node.js 20+ and npm
- Python 3.11+ (tested with Python 3.14.5)
- MySQL 8.0

### Clone Repository
```bash
git clone https://github.com/pranesh2006-doc/PayGuard-AI.git
cd PayGuard-AI
```

---

## 21. Environment Configuration

Copy `.env.example` to `.env` (never commit `.env`) and populate your values:
```bash
cp .env.example .env
```
Key variables:
- `DB_USERNAME`, `DB_PASSWORD`, `DB_URL`
- `JWT_SECRET` (32+ chars)
- `GEMINI_API_KEY` (optional; falls back cleanly to structured explanations when omitted)
- `PAYGUARD_ML_URL` (default `http://localhost:8000`)
- `PAYGUARD_ML_CONNECT_TIMEOUT_MS`, `PAYGUARD_ML_READ_TIMEOUT_MS`
- `VITE_API_BASE_URL` (default `http://localhost:8080`)

---

## 22. Backend Startup

```bash
cd backend
# Ensure DB_USERNAME and DB_PASSWORD (and optional GEMINI_API_KEY, JWT_SECRET) are exported
./mvnw spring-boot:run
# On Windows PowerShell:
# $env:DB_USERNAME="root"; $env:DB_PASSWORD="your_password"; .\mvnw.cmd spring-boot:run
```
Backend listens on `http://localhost:8080`.

---

## 23. Frontend Startup

```bash
cd securepay-frontend
npm install
npm run dev
```
Frontend runs on `http://localhost:5173`.

---

## 24. ML Service Startup

```bash
cd payguard-ml
python -m venv .venv
# Windows: .venv\Scripts\activate
# Linux/macOS: source .venv/bin/activate
pip install -r requirements.txt

# Optional: Train with real PaySim or IEEE-CIS CSV in payguard-ml/data/
# python training/train.py --dataset data/paysim.csv --dataset-type paysim --version 1.0
# Or train prototype artifacts on synthetic PaySim-schema data:
# python training/train.py --synthetic-demo --version 1.0-proto

uvicorn app.main:app --host 0.0.0.0 --port 8000
```
If no `.pkl` files exist in `payguard-ml/models/`, the service starts cleanly in a clearly labelled `DEVELOPMENT_FALLBACK` (`isFallback: true`) mode and never fabricates trained model outputs.

### Optional Docker Compose Startup
```bash
docker compose --env-file .env up --build
```

---

## 25. Testing Instructions

### Backend Tests (18 tests covering Rules, Risk Aggregation, AI Fallback, Integrity & E2E Scenarios 1–8)
```bash
cd backend
./mvnw test
```

### Python ML Service Tests (5 tests covering Health, Fallback, Training, XGBoost/Isolation Forest Inference & Dataset Adapters)
```bash
cd payguard-ml
.venv/Scripts/python -m pytest -v
```

### Frontend Production Build Verification
```bash
cd securepay-frontend
npm run build
```

---

## 26. Security Considerations

- Passwords hashed with BCrypt; JWT signed via HMAC-SHA with configurable secret.
- Fraud scoring and transaction authorization are strictly backend-enforced (`PaymentService` + `TransactionDecisionService`); frontend and Gemini cannot override decisions.
- Gemini prompts contain zero PII, zero JWT tokens, and zero secrets (`AIExplanationService.buildMinimizedPromptPayload`).
- Missing ML service responses trigger a conservative `INCOMPLETE` fallback risk floor rather than silent approval.
- Idempotency keys prevent duplicate transaction execution on retries.
- `.env` secrets and generated `.pkl` files are excluded via `.gitignore`.

---

## 27. Current Prototype Limitations

- **ML Training Data:** No live banking or UPI transaction feed is included. Unless a real PaySim or IEEE-CIS CSV dataset is supplied to `training/train.py`, the repository does not bundle pre-trained banking models (`--synthetic-demo` produces prototype models tagged `TRAINED_SYNTHETIC_PROTOTYPE`, and without `.pkl` artifacts `/predict` uses a clearly labelled `DEVELOPMENT_FALLBACK`).
- **Network Claim Boundary:** Does not connect to live NPCI/UPI switches, core banking rails, or card networks.
- **Database Integrity:** SHA-256 hashes detect post-write row modification when `integrity_snapshots` remain trusted; an attacker with full DBA write privileges over both `transactions` and `integrity_snapshots` could rewrite both without external anchoring/HMAC.

---

## 28. Future Enhancements

- External HSM-backed HMAC or append-only cryptographic ledger / blockchain anchoring for `integrity_snapshots`.
- Streaming Kafka / Redis sliding-window velocity store for distributed multi-instance deployments.
- Admin RBAC role separation between standard payers and fraud operations analysts.
- Real-time WebSocket alert streaming and email/SMS step-up OTP delivery for `VERIFY` flows.
- Continuous ML model drift monitoring and automated retraining pipelines on verified analyst feedback (`CONFIRMED_FRAUD` / `FALSE_POSITIVE`).

---

## 29. Team Information

Built with ❤️ by:

| Team Member |
|---|
| Pranesh |
| Yamuna Rani |
| Elakkeya |
| Deva Prasanna |

---

<p align="center">
  <strong>🔐 SentinelPay – PayGuard AI</strong><br>
  DETECT → ASSESS → PREVENT → PROCESS → VERIFY
</p>
