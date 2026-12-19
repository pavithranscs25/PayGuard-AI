import React, { useEffect, useState } from "react";
import {
  ArrowLeft,
  CheckCircle2,
  ShieldCheck,
  ShieldAlert,
  User,
  CreditCard,
  CalendarDays,
  Clock3,
  FileText,
  Hash,
  WalletCards,
  History,
  AlertTriangle,
  Loader2,
  BrainCircuit,
  Sparkles,
} from "lucide-react";
import { useNavigate, useParams } from "react-router-dom";
import { clearStoredSession, getStoredToken } from "../services/authApi";
import {
  confirmPendingPayment,
  fetchTransactionLifecycle,
  verifyTransactionIntegrity,
} from "../services/payguardApi";
import {
  DecisionBadge,
  IntegrityBadge,
  PaymentStatusBadge,
  RiskScoreBadge,
  SeverityBadge,
} from "../components/RiskBadges";
import "./TransactionDetails.css";
import "../components/PayGuardShared.css";

function TransactionDetails() {
  const navigate = useNavigate();
  const { transactionId } = useParams();

  const [lifecycle, setLifecycle] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [verificationResult, setVerificationResult] = useState(null);
  const [verifying, setVerifying] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const [showAudit, setShowAudit] = useState(true);

  const loadLifecycle = async () => {
    if (!transactionId) {
      setError("Transaction ID is missing");
      setLoading(false);
      return;
    }

    const token = getStoredToken();
    if (!token) {
      setError("Authentication token not found. Please login again.");
      setLoading(false);
      return;
    }

    try {
      setLoading(true);
      setError("");
      const data = await fetchTransactionLifecycle(transactionId);
      setLifecycle(data);
      setVerificationResult(data?.integrity?.integrityStatus || null);
    } catch (err) {
      const status = err?.response?.status;
      if (status === 401) {
        clearStoredSession();
        setError("Authentication failed. Please login again.");
      } else if (status === 403) {
        setError("You are not authorized to view this transaction.");
      } else if (status === 404) {
        setError("Transaction not found.");
      } else {
        setError(err?.response?.data?.message || "Unable to load transaction lifecycle.");
      }
      setLifecycle(null);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadLifecycle();
  }, [transactionId]);

  const handleVerifyIntegrity = async () => {
    try {
      setVerifying(true);
      const res = await verifyTransactionIntegrity(transactionId);
      setVerificationResult(res);
      await loadLifecycle();
    } catch (err) {
      setError(err?.response?.data?.message || "Integrity verification failed.");
    } finally {
      setVerifying(false);
    }
  };

  const handlePendingConfirmation = async (approve) => {
    try {
      setConfirming(true);
      setError("");
      await confirmPendingPayment(transactionId, {
        approve,
        note: approve
          ? "Completed additional verification from Transaction Lifecycle page"
          : "Cancelled pending payment from Transaction Lifecycle page",
      });
      await loadLifecycle();
    } catch (err) {
      setError(err?.response?.data?.message || "Failed to update pending transaction.");
    } finally {
      setConfirming(false);
    }
  };

  if (loading) {
    return (
      <div className="transaction-details-page">
        <div className="transaction-not-found">
          <Loader2 size={35} className="loading-icon spin" />
          <h2>Loading Transaction Lifecycle...</h2>
          <p>Fetching payment, PayGuard AI assessment, and SHA-256 verification history</p>
        </div>
      </div>
    );
  }

  if (!lifecycle?.transaction) {
    return (
      <div className="transaction-details-page">
        <div className="transaction-not-found">
          <div className="not-found-icon"><AlertTriangle size={28} /></div>
          <h2>Transaction Not Found</h2>
          <p>{error || "The requested transaction could not be found."}</p>
          <p style={{ fontSize: "12px", opacity: 0.7 }}>
            Transaction ID: {transactionId || "Missing"}
          </p>
          <button className="back-history-button" onClick={() => navigate("/history")}>
            <ArrowLeft size={15} />
            Back to Transaction History
          </button>
        </div>
      </div>
    );
  }

  const tx = lifecycle.transaction;
  const fa = lifecycle.fraudAssessment;
  const integrity = lifecycle.integrity;
  const alerts = lifecycle.alerts || [];
  const auditLogs = lifecycle.verificationHistory || [];

  const transactionDate = tx.timestamp
    ? new Date(tx.timestamp).toLocaleDateString("en-IN", {
        day: "2-digit",
        month: "short",
        year: "numeric",
      })
    : "-";

  const transactionTime = tx.timestamp
    ? new Date(tx.timestamp).toLocaleTimeString("en-IN", {
        hour: "2-digit",
        minute: "2-digit",
      })
    : "-";

  const integrityStatus = String(
    verificationResult || integrity?.integrityStatus || "NOT_APPLICABLE"
  ).toUpperCase();
  const isVerified = integrityStatus === "VALID" || integrityStatus === "NO TAMPER";
  const isTampered = integrityStatus === "TAMPERED" || integrityStatus === "TAMPER DETECTED";
  const isPending = String(tx.status || "").toUpperCase() === "PENDING";
  const canVerifyHash = String(tx.status || "").toUpperCase() === "SUCCESS" || Boolean(tx.integrityHash);

  return (
    <div className="transaction-details-page">
      <div className="details-header">
        <button className="details-back-button" onClick={() => navigate("/history")}>
          <ArrowLeft size={19} />
        </button>
        <div>
          <h1>Complete Transaction Lifecycle</h1>
          <p>Request → Feature &amp; Rule Analysis → ML Scoring → Decision → Payment → SHA-256 Verification</p>
        </div>
      </div>

      <div className="details-container">
        {error && (
          <div className="pg-error-state" style={{ marginBottom: "16px", padding: "12px", textAlign: "left" }}>
            {error}
          </div>
        )}

        {/* STATUS CARD */}
        <div className="transaction-status-card">
          <div className="status-card-left">
            <div className="transaction-large-icon"><CreditCard size={22} /></div>
            <div>
              <span className="transaction-details-label">TRANSACTION ID</span>
              <h2>{tx.transactionId}</h2>
            </div>
          </div>

          <div style={{ display: "flex", gap: "8px", alignItems: "center", flexWrap: "wrap" }}>
            <PaymentStatusBadge status={tx.status} />
            {fa && <DecisionBadge decision={fa.decision} />}
            <IntegrityBadge status={integrityStatus} />
          </div>
        </div>

        {/* AMOUNT CARD */}
        <div className="amount-details-card">
          <span>PAYMENT AMOUNT</span>
          <h2>₹{Number(tx.amount || 0).toFixed(2)}</h2>
          <p>
            Method: {tx.paymentMethod} • Receiver: {tx.receiver} ({tx.receiverUpi || "-"})
          </p>
        </div>

        {/* STEP-UP VERIFICATION CARD FOR PENDING */}
        {isPending && (
          <div className="hash-verification-card" style={{ borderColor: "#fde68a", background: "#fffbeb" }}>
            <div className="hash-icon" style={{ background: "#fef3c7", color: "#b45309" }}>
              <Clock3 size={22} />
            </div>
            <div className="hash-content">
              <div className="hash-title-row">
                <h3>Additional Verification Required (VERIFY Decision)</h3>
              </div>
              <p>
                PayGuard AI held this transaction in PENDING status. Confirming completes payment and generates
                the SHA-256 integrity snapshot; cancelling marks it FAILED without an integrity record.
              </p>
              <div style={{ display: "flex", gap: "10px", flexWrap: "wrap" }}>
                <button
                  className="pg-btn-success"
                  disabled={confirming}
                  onClick={() => handlePendingConfirmation(true)}
                >
                  <CheckCircle2 size={15} />
                  {confirming ? "Processing..." : "Verify & Complete Payment"}
                </button>
                <button
                  className="pg-btn-danger"
                  disabled={confirming}
                  onClick={() => handlePendingConfirmation(false)}
                >
                  Cancel Transaction
                </button>
              </div>
            </div>
          </div>
        )}

        {/* ORIGINAL REQUEST & PAYMENT INFO */}
        <div className="details-grid">
          <div className="details-section-card">
            <div className="details-section-title">
              <div className="details-title-icon blue-icon"><WalletCards size={17} /></div>
              <h3>Original Transaction Request</h3>
            </div>
            <div className="details-list">
              <InfoRow icon={<User size={16} />} label="Sender" value={tx.sender} />
              <InfoRow icon={<User size={16} />} label="Receiver" value={tx.receiver} />
              <InfoRow icon={<WalletCards size={16} />} label="Amount" value={`₹${Number(tx.amount || 0).toFixed(2)}`} />
              <InfoRow icon={<CreditCard size={16} />} label="Payment Method" value={tx.paymentMethod} />
              <InfoRow icon={<FileText size={16} />} label="Remarks" value={tx.remarks || "—"} />
            </div>
          </div>

          <div className="details-section-card">
            <div className="details-section-title">
              <div className="details-title-icon purple-icon"><FileText size={17} /></div>
              <h3>Execution &amp; Timestamp</h3>
            </div>
            <div className="details-list">
              <InfoRow icon={<Hash size={16} />} label="Transaction ID" value={tx.transactionId} />
              <InfoRow icon={<CalendarDays size={16} />} label="Date" value={transactionDate} />
              <InfoRow icon={<Clock3 size={16} />} label="Time" value={transactionTime} />
              <InfoRow icon={<ShieldCheck size={16} />} label="Payment Result" value={tx.status} />
              <InfoRow
                icon={<ShieldCheck size={16} />}
                label="Integrity Status"
                value={integrityStatus}
                verified={isVerified}
                failed={isTampered}
              />
            </div>
          </div>
        </div>

        {/* PAYGUARD AI FRAUD ASSESSMENT */}
        {fa && (
          <div className="details-section-card" style={{ marginTop: "18px" }}>
            <div className="details-section-title" style={{ justifyContent: "space-between" }}>
              <div style={{ display: "flex", alignItems: "center", gap: "11px" }}>
                <div className="details-title-icon blue-icon"><BrainCircuit size={18} /></div>
                <h3>PayGuard AI Fraud Analysis &amp; ML Predictions</h3>
              </div>
              <div style={{ display: "flex", gap: "6px", alignItems: "center", flexWrap: "wrap" }}>
                <RiskScoreBadge score={fa.finalRiskScore} />
                <DecisionBadge decision={fa.decision} />
                <span className="pg-badge pg-badge-neutral">{fa.assessmentStatus}</span>
              </div>
            </div>

            <div className="pg-metrics-row" style={{ marginTop: "16px" }}>
              <div className="pg-metric-box">
                <span>Java Rule Score</span>
                <strong>{Number(fa.ruleScore || 0).toFixed(2)} / 100</strong>
              </div>
              <div className="pg-metric-box">
                <span>XGBoost Fraud Probability</span>
                <strong>
                  {fa.xgboostProbability !== null && fa.xgboostProbability !== undefined
                    ? `${(Number(fa.xgboostProbability) * 100).toFixed(2)}% (${fa.predictedClass})`
                    : "UNAVAILABLE"}
                </strong>
              </div>
              <div className="pg-metric-box">
                <span>Isolation Forest Anomaly</span>
                <strong>
                  {fa.anomalyScore !== null && fa.anomalyScore !== undefined
                    ? `${(Number(fa.anomalyScore) * 100).toFixed(2)}% (${fa.anomaly ? "ANOMALY" : "NORMAL"})`
                    : "UNAVAILABLE"}
                </strong>
              </div>
            </div>

            <div style={{ fontSize: "12px", color: "#475569", marginBottom: "12px" }}>
              <strong>Model Version:</strong> {fa.modelVersion || "N/A"} •{" "}
              <strong>Decision Rationale:</strong> {fa.decisionReason}
            </div>

            {fa.aiExplanation && (
              <div className="pg-explanation-box">
                <div className="pg-explanation-header">
                  <strong><Sparkles size={14} /> AI Risk Explanation</strong>
                  <span className="pg-badge pg-badge-info">
                    {fa.explanationSource === "GEMINI" ? "Gemini AI" : "Structured Fallback"}
                  </span>
                </div>
                <p>{fa.aiExplanation}</p>
              </div>
            )}

            <div style={{ marginTop: "12px" }}>
              <strong style={{ fontSize: "12px", color: "#0f172a", display: "block", marginBottom: "8px" }}>
                Triggered Fraud Rules ({(fa.rules || []).length})
              </strong>
              {(fa.rules || []).length === 0 ? (
                <div style={{ fontSize: "12px", color: "#64748b" }}>
                  No fraud rules were triggered for this transaction.
                </div>
              ) : (
                <div className="pg-rule-list">
                  {fa.rules.map((r) => (
                    <div key={r.ruleId} className="pg-rule-item triggered">
                      <div>
                        <h4>{r.ruleName} ({r.ruleId})</h4>
                        <p>{r.description}</p>
                      </div>
                      <div style={{ display: "flex", gap: "6px" }}>
                        <SeverityBadge severity={r.severity} />
                        <span className="pg-badge pg-badge-neutral">+{r.scoreContribution}</span>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        )}

        {/* ASSOCIATED FRAUD ALERTS */}
        {alerts.length > 0 && (
          <div className="details-section-card" style={{ marginTop: "18px", borderColor: "#fecaca" }}>
            <div className="details-section-title">
              <div className="details-title-icon" style={{ background: "#fef2f2", color: "#dc2626" }}>
                <ShieldAlert size={17} />
              </div>
              <h3>Fraud Alerts Generated ({alerts.length})</h3>
            </div>
            <div style={{ marginTop: "12px" }}>
              {alerts.map((a) => (
                <div key={a.id} className="pg-alert-card" style={{ marginBottom: "8px" }}>
                  <div className="pg-alert-card-top">
                    <div style={{ display: "flex", gap: "8px", alignItems: "center" }}>
                      <SeverityBadge severity={a.severity} />
                      <span className="pg-badge pg-badge-neutral">{a.reviewStatus}</span>
                    </div>
                    <span style={{ fontSize: "11px", color: "#64748b" }}>
                      {a.createdAt ? new Date(a.createdAt).toLocaleString("en-IN") : "-"}
                    </span>
                  </div>
                  <div style={{ fontSize: "12px", color: "#334155" }}>{a.detectionReason}</div>
                </div>
              ))}
            </div>
          </div>
        )}

        {/* SHA-256 VERIFICATION CARD */}
        <div className="hash-verification-card">
          <div className="hash-icon">
            {isTampered ? <AlertTriangle size={23} /> : <ShieldCheck size={23} />}
          </div>
          <div className="hash-content">
            <div className="hash-title-row">
              <h3>SHA-256 Integrity Fingerprint</h3>
              <IntegrityBadge status={integrityStatus} />
            </div>
            <p>
              SentinelPay hashes committed SUCCESS transaction attributes with SHA-256 and detects
              any unauthorized post-storage database tampering.
            </p>

            {integrity?.snapshotHash && (
              <div className="audit-hash" style={{ marginBottom: "8px" }}>
                <span>Original:</span>
                <code>{integrity.snapshotHash}</code>
              </div>
            )}
            {integrity?.currentComputedHash && (
              <div className="audit-hash" style={{ marginBottom: "12px" }}>
                <span>Current:</span>
                <code>{integrity.currentComputedHash}</code>
              </div>
            )}
            {isTampered && integrity?.changedFields && integrity.changedFields !== "None" && (
              <div className="changed-fields" style={{ marginBottom: "12px" }}>
                <strong>Changed Fields Detected</strong>
                <pre>{integrity.changedFields}</pre>
              </div>
            )}

            <button
              className="verify-integrity-button"
              onClick={handleVerifyIntegrity}
              disabled={verifying || !canVerifyHash}
              title={!canVerifyHash ? "Integrity verification applies after payment reaches SUCCESS" : "Run live SHA-256 verification"}
            >
              {verifying ? (
                <>
                  <Loader2 size={15} className="spin" />
                  Verifying...
                </>
              ) : (
                <>
                  <ShieldCheck size={15} />
                  {canVerifyHash ? "Verify Integrity Now" : "Awaiting Payment Completion"}
                </>
              )}
            </button>
          </div>
        </div>

        {/* VERIFICATION HISTORY */}
        <button
          className="details-history-button"
          onClick={() => setShowAudit(!showAudit)}
        >
          <History size={16} />
          {showAudit ? "Hide Verification History" : "View Verification History"} ({auditLogs.length})
        </button>

        {showAudit && (
          <div className="audit-log-card">
            <div className="audit-header">
              <div>
                <h3>Integrity Audit Log</h3>
                <p>Complete SHA-256 verification history for this transaction</p>
              </div>
              <ShieldCheck size={22} />
            </div>

            {auditLogs.length === 0 ? (
              <div className="audit-empty">
                <FileText size={25} />
                <p>No explicit verification runs recorded yet.</p>
              </div>
            ) : (
              <div className="audit-list">
                {auditLogs.map((audit, index) => {
                  const tampered = String(audit.result || "").toUpperCase() === "TAMPER DETECTED";
                  return (
                    <div className="audit-item" key={audit.id || index}>
                      <div className={tampered ? "audit-icon audit-danger" : "audit-icon audit-success"}>
                        {tampered ? <AlertTriangle size={17} /> : <CheckCircle2 size={17} />}
                      </div>
                      <div className="audit-content">
                        <div className="audit-top">
                          <strong className={tampered ? "audit-danger-text" : "audit-success-text"}>
                            {audit.result}
                          </strong>
                          <span>
                            {audit.verificationTime
                              ? new Date(audit.verificationTime).toLocaleString("en-IN")
                              : "-"}
                          </span>
                        </div>
                        <div className="audit-hash">
                          <span>Original:</span>
                          <code>{audit.originalHash}</code>
                        </div>
                        <div className="audit-hash">
                          <span>Current:</span>
                          <code>{audit.currentHash}</code>
                        </div>
                        {audit.changedFields && audit.changedFields !== "None" && (
                          <div className="changed-fields">
                            <strong>Changed Fields</strong>
                            <pre>{audit.changedFields}</pre>
                          </div>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
}

function InfoRow({ icon, label, value, verified, failed }) {
  return (
    <div className="details-row">
      <div className="details-row-label">
        {icon}
        <span>{label}</span>
      </div>
      <strong
        className={
          verified ? "verification-success" : failed ? "verification-failed" : ""
        }
      >
        {value}
      </strong>
    </div>
  );
}

export default TransactionDetails;
