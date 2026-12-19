import React, { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  BrainCircuit,
  ShieldCheck,
  ShieldAlert,
  Activity,
  Sparkles,
  CheckCircle2,
  AlertTriangle,
  Loader2,
  RefreshCw,
} from "lucide-react";
import AppSidebar from "../components/AppSidebar";
import { DecisionBadge, RiskScoreBadge, SeverityBadge } from "../components/RiskBadges";
import { getStoredToken, clearStoredSession } from "../services/authApi";
import {
  analyzeTransaction,
  fetchFraudHealth,
  fetchPaymentHistory,
} from "../services/payguardApi";
import "./Dashboard.css";
import "../components/PayGuardShared.css";

function FraudDetection() {
  const navigate = useNavigate();

  const [form, setForm] = useState({
    receiver: "",
    amount: "",
    paymentMethod: "UPI",
  });
  const [analyzing, setAnalyzing] = useState(false);
  const [analysis, setAnalysis] = useState(null);
  const [analysisError, setAnalysisError] = useState("");

  const [health, setHealth] = useState(null);
  const [recentAssessments, setRecentAssessments] = useState([]);
  const [loadingInit, setLoadingInit] = useState(true);

  const loadContext = async () => {
    const token = getStoredToken();
    if (!token) {
      navigate("/");
      return;
    }
    try {
      setLoadingInit(true);
      const [healthRes, historyRes] = await Promise.all([
        fetchFraudHealth().catch(() => null),
        fetchPaymentHistory().catch((err) => {
          if (err?.response?.status === 401 || err?.response?.status === 403) {
            clearStoredSession();
            navigate("/");
          }
          return [];
        }),
      ]);
      setHealth(healthRes);
      setRecentAssessments(Array.isArray(historyRes) ? historyRes.slice(0, 6) : []);
    } finally {
      setLoadingInit(false);
    }
  };

  useEffect(() => {
    loadContext();
  }, []);

  const handleAnalyze = async (e) => {
    e.preventDefault();
    setAnalysisError("");

    if (!form.receiver.trim()) {
      setAnalysisError("Please enter a receiver name or UPI ID.");
      return;
    }
    if (!form.amount || Number(form.amount) <= 0) {
      setAnalysisError("Please enter a valid positive amount.");
      return;
    }

    try {
      setAnalyzing(true);
      const res = await analyzeTransaction({
        receiver: form.receiver.trim(),
        amount: Number(form.amount),
        paymentMethod: form.paymentMethod,
      });
      setAnalysis(res);
    } catch (err) {
      if (err?.response?.status === 401 || err?.response?.status === 403) {
        clearStoredSession();
        navigate("/");
        return;
      }
      setAnalysisError(
        err?.response?.data?.message || "Unable to analyze transaction."
      );
    } finally {
      setAnalyzing(false);
    }
  };

  const agg = analysis?.aggregatedRisk;
  const ml = analysis?.mlPrediction;
  const decision = analysis?.decisionOutcome;
  const rules = analysis?.ruleReport?.allRules || [];
  const scoreVal = agg?.finalRiskScore ?? 0;
  const scoreColor =
    scoreVal <= 30 ? "#16a34a" : scoreVal <= 70 ? "#d97706" : "#dc2626";

  return (
    <div className="dashboard-container">
      <AppSidebar />

      <main className="main-content">
        <header className="top-header">
          <div className="mobile-logo">
            <div className="logo-icon">
              <ShieldCheck size={20} />
            </div>
            <div className="logo-text">
              <span className="logo-name">Sentinel</span>
              <span className="logo-pay">Pay</span>
            </div>
          </div>
          <div className="header-right">
            <button
              className="pg-btn-secondary"
              onClick={loadContext}
              disabled={loadingInit}
            >
              <RefreshCw size={14} />
              Refresh Status
            </button>
          </div>
        </header>

        <div className="pg-shell-content">
          <div className="pg-page-header">
            <div>
              <h1>PayGuard AI Fraud Detection</h1>
              <p>
                Pre-transaction simulation, rule inspection, XGBoost &amp; Isolation Forest scoring, and Gemini AI explanations
              </p>
            </div>
            <button
              className="pg-btn-primary"
              onClick={() => navigate("/payment")}
            >
              Go to Send Payment
            </button>
          </div>

          <div className="pg-grid-2">
            {/* LEFT: Analyzer + ML Health */}
            <div style={{ display: "flex", flexDirection: "column", gap: "18px" }}>
              <div className="pg-card">
                <div className="pg-card-title">
                  <h2>
                    <BrainCircuit size={18} color="#2563eb" />
                    Pre-Transaction Risk Analyzer
                  </h2>
                </div>

                <form className="pg-form-grid" onSubmit={handleAnalyze}>
                  {analysisError && (
                    <div className="pg-error-state" style={{ padding: "10px 12px", textAlign: "left" }}>
                      {analysisError}
                    </div>
                  )}

                  <div className="pg-field">
                    <label htmlFor="analyze-receiver">Receiver / Beneficiary</label>
                    <input
                      id="analyze-receiver"
                      type="text"
                      placeholder="e.g. Bob or merchant@upi"
                      value={form.receiver}
                      onChange={(e) => setForm({ ...form, receiver: e.target.value })}
                      disabled={analyzing}
                    />
                  </div>

                  <div className="pg-field">
                    <label htmlFor="analyze-amount">Amount (INR)</label>
                    <input
                      id="analyze-amount"
                      type="number"
                      min="1"
                      step="0.01"
                      placeholder="e.g. 500 or 80000"
                      value={form.amount}
                      onChange={(e) => setForm({ ...form, amount: e.target.value })}
                      disabled={analyzing}
                    />
                  </div>

                  <div className="pg-field">
                    <label htmlFor="analyze-method">Payment Method</label>
                    <select
                      id="analyze-method"
                      value={form.paymentMethod}
                      onChange={(e) => setForm({ ...form, paymentMethod: e.target.value })}
                      disabled={analyzing}
                    >
                      <option value="UPI">UPI</option>
                      <option value="IMPS">IMPS</option>
                      <option value="NEFT">NEFT</option>
                      <option value="CARD">CARD</option>
                    </select>
                  </div>

                  <button
                    type="submit"
                    className="pg-btn-primary"
                    disabled={analyzing}
                  >
                    {analyzing ? (
                      <>
                        <Loader2 size={15} className="spin" />
                        Running Rules &amp; ML Models...
                      </>
                    ) : (
                      <>
                        <BrainCircuit size={15} />
                        Run Fraud Assessment
                      </>
                    )}
                  </button>
                </form>
              </div>

              {/* Engine & ML Health Card */}
              <div className="pg-card">
                <div className="pg-card-title">
                  <h3>
                    <Activity size={17} color="#2563eb" />
                    PayGuard Engine Health
                  </h3>
                  {health?.mlService?.reachable ? (
                    <span className="pg-badge pg-badge-success">ML ONLINE</span>
                  ) : (
                    <span className="pg-badge pg-badge-warning">ML OFFLINE (SAFE FALLBACK)</span>
                  )}
                </div>

                {loadingInit ? (
                  <p style={{ fontSize: "12px", color: "#64748b" }}>Loading engine telemetry...</p>
                ) : (
                  <div style={{ display: "flex", flexDirection: "column", gap: "10px", fontSize: "12px" }}>
                    <div style={{ display: "flex", justifyContent: "space-between" }}>
                      <span style={{ color: "#64748b" }}>Java Rule Engine</span>
                      <strong>{health?.ruleEngineStatus || "ACTIVE"} (6 Rules)</strong>
                    </div>
                    <div style={{ display: "flex", justifyContent: "space-between" }}>
                      <span style={{ color: "#64748b" }}>Python ML Microservice</span>
                      <strong>{health?.mlService?.status || "DOWN"}</strong>
                    </div>
                    <div style={{ display: "flex", justifyContent: "space-between" }}>
                      <span style={{ color: "#64748b" }}>Model Version / Mode</span>
                      <strong>
                        {health?.mlService?.modelVersion || "Unavailable"}{" "}
                        {health?.mlService?.fallbackActive ? "(Dev Fallback)" : ""}
                      </strong>
                    </div>
                    <div style={{ display: "flex", justifyContent: "space-between" }}>
                      <span style={{ color: "#64748b" }}>Aggregation Weights</span>
                      <strong>
                        Rules {Math.round((health?.weights?.ruleWeight ?? 0.4) * 100)}% / XGB{" "}
                        {Math.round((health?.weights?.xgboostWeight ?? 0.35) * 100)}% / ISO{" "}
                        {Math.round((health?.weights?.isolationForestWeight ?? 0.25) * 100)}%
                      </strong>
                    </div>
                    <div style={{ display: "flex", justifyContent: "space-between" }}>
                      <span style={{ color: "#64748b" }}>Decision Thresholds</span>
                      <strong>
                        0–{health?.thresholds?.allowMax ?? 30} ALLOW | –{health?.thresholds?.verifyMax ?? 70} VERIFY | 71+ HOLD/BLOCK
                      </strong>
                    </div>
                  </div>
                )}
              </div>
            </div>

            {/* RIGHT: Assessment Output */}
            <div className="pg-card">
              <div className="pg-card-title">
                <h2>
                  <ShieldAlert size={18} color="#2563eb" />
                  Fraud Assessment Result
                </h2>
                {decision && <DecisionBadge decision={decision.decision} />}
              </div>

              {!analysis ? (
                <div className="pg-empty-state">
                  <BrainCircuit size={32} color="#94a3b8" style={{ marginBottom: "10px" }} />
                  <p>
                    Run a pre-transaction simulation on the left, or inspect a completed transaction from History.
                  </p>
                </div>
              ) : (
                <div>
                  <div className="pg-score-banner">
                    <div>
                      <span style={{ fontSize: "11px", fontWeight: 700, color: "#64748b", textTransform: "uppercase" }}>
                        Final Risk Score
                      </span>
                      <div className="pg-score-number">{scoreVal.toFixed(2)} / 100</div>
                      <span style={{ fontSize: "11px", color: "#64748b" }}>
                        Assessment Status: <strong>{agg?.assessmentStatus}</strong> • Model:{" "}
                        <strong>{agg?.modelVersion}</strong>
                      </span>
                    </div>
                    <div style={{ textAlign: "right" }}>
                      <DecisionBadge decision={decision?.decision} />
                      <div style={{ fontSize: "11px", color: "#64748b", marginTop: "6px" }}>
                        Resulting Status: <strong>{decision?.transactionStatus}</strong>
                      </div>
                    </div>
                  </div>

                  <div className="pg-progress-track">
                    <div
                      className="pg-progress-fill"
                      style={{
                        width: `${Math.min(100, Math.max(2, scoreVal))}%`,
                        background: scoreColor,
                      }}
                    />
                  </div>

                  <div className="pg-metrics-row">
                    <div className="pg-metric-box">
                      <span>Rule Engine Score</span>
                      <strong>{(agg?.ruleScore ?? 0).toFixed(2)} / 100</strong>
                    </div>
                    <div className="pg-metric-box">
                      <span>XGBoost Probability</span>
                      <strong>
                        {ml?.available && agg?.xgboostProbability !== null
                          ? `${(agg.xgboostProbability * 100).toFixed(1)}% (${ml.predictedClass})`
                          : "UNAVAILABLE"}
                      </strong>
                    </div>
                    <div className="pg-metric-box">
                      <span>Isolation Forest Anomaly</span>
                      <strong>
                        {ml?.available && agg?.anomalyScore !== null
                          ? `${(agg.anomalyScore * 100).toFixed(1)}% (${ml.anomaly ? "ANOMALY" : "NORMAL"})`
                          : "UNAVAILABLE"}
                      </strong>
                    </div>
                  </div>

                  <div className="pg-explanation-box">
                    <div className="pg-explanation-header">
                      <strong>
                        <Sparkles size={14} />
                        AI Risk Explanation
                      </strong>
                      <span className="pg-badge pg-badge-info">
                        {analysis.explanationFromAi ? "Gemini AI" : "Structured Fallback"}
                      </span>
                    </div>
                    <p>{analysis.aiExplanation}</p>
                  </div>

                  <h3 style={{ fontSize: "13px", fontWeight: 700, marginBottom: "10px", color: "#0f172a" }}>
                    Evaluated Fraud Rules ({rules.filter((r) => r.triggered).length} Triggered / {rules.length} Total)
                  </h3>
                  <div className="pg-rule-list">
                    {rules.map((rule) => (
                      <div
                        key={rule.ruleId}
                        className={`pg-rule-item ${rule.triggered ? "triggered" : ""}`}
                      >
                        <div>
                          <h4>
                            {rule.triggered ? (
                              <AlertTriangle size={13} color="#dc2626" style={{ verticalAlign: "middle", marginRight: "5px" }} />
                            ) : (
                              <CheckCircle2 size={13} color="#16a34a" style={{ verticalAlign: "middle", marginRight: "5px" }} />
                            )}
                            {rule.ruleName} ({rule.ruleId})
                          </h4>
                          <p>{rule.description}</p>
                        </div>
                        <div style={{ display: "flex", gap: "6px", alignItems: "center", flexShrink: 0 }}>
                          <SeverityBadge severity={rule.severity} />
                          <span className="pg-badge pg-badge-neutral">+{rule.scoreContribution}</span>
                        </div>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </div>
          </div>

          {/* Recent Assessed Transactions */}
          <div className="pg-card" style={{ marginTop: "20px" }}>
            <div className="pg-card-title">
              <h3>Recent Transaction Risk Assessments</h3>
              <button className="pg-btn-secondary" onClick={() => navigate("/history")}>
                View All History
              </button>
            </div>
            {recentAssessments.length === 0 ? (
              <div className="pg-empty-state">No assessed transactions recorded yet.</div>
            ) : (
              <div className="table-wrapper">
                <table className="transactions-table">
                  <thead>
                    <tr>
                      <th>TX ID</th>
                      <th>RECEIVER</th>
                      <th>AMOUNT</th>
                      <th>RISK SCORE</th>
                      <th>XGBOOST</th>
                      <th>ANOMALY</th>
                      <th>DECISION</th>
                      <th>STATUS</th>
                    </tr>
                  </thead>
                  <tbody>
                    {recentAssessments.map((tx) => (
                      <tr
                        key={tx.transactionId}
                        onClick={() => navigate(`/transaction/${encodeURIComponent(tx.transactionId)}`)}
                        style={{ cursor: "pointer" }}
                      >
                        <td><span className="transaction-id">{tx.transactionId}</span></td>
                        <td><strong>{tx.receiver}</strong></td>
                        <td>₹{Number(tx.amount || 0).toFixed(2)}</td>
                        <td><RiskScoreBadge score={tx.riskScore} /></td>
                        <td>
                          {tx.xgboostProbability !== null && tx.xgboostProbability !== undefined
                            ? `${(tx.xgboostProbability * 100).toFixed(1)}%`
                            : "N/A"}
                        </td>
                        <td>
                          {tx.anomalyScore !== null && tx.anomalyScore !== undefined
                            ? `${(tx.anomalyScore * 100).toFixed(1)}%`
                            : "N/A"}
                        </td>
                        <td><DecisionBadge decision={tx.decision} /></td>
                        <td><strong>{tx.status}</strong></td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </div>
      </main>
    </div>
  );
}

export default FraudDetection;
