import React, { useState } from "react";
import {
  Send,
  User,
  IndianRupee,
  FileText,
  X,
  ShieldCheck,
  ShieldAlert,
  Clock3,
  Home,
  CheckCircle,
  AlertCircle,
  Loader2,
  Sparkles,
  ExternalLink,
} from "lucide-react";
import { useNavigate } from "react-router-dom";
import { clearStoredSession, getStoredToken } from "../services/authApi";
import { confirmPendingPayment, sendPayment } from "../services/payguardApi";
import { DecisionBadge, RiskScoreBadge, SeverityBadge } from "../components/RiskBadges";
import "./Payment.css";
import "../components/PayGuardShared.css";

const generateKey = () =>
  typeof crypto !== "undefined" && crypto.randomUUID
    ? crypto.randomUUID()
    : `idem-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;

function Payment() {
  const navigate = useNavigate();

  const [formData, setFormData] = useState({
    receiver: "",
    amount: "",
    remarks: "",
    paymentMethod: "UPI",
  });
  const [idempotencyKey, setIdempotencyKey] = useState(generateKey);
  const [loading, setLoading] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const [error, setError] = useState("");
  const [paymentResult, setPaymentResult] = useState(null);

  const handleChange = (e) => {
    const { name, value } = e.target;
    setFormData((prev) => ({
      ...prev,
      [name]: value,
    }));
    if (error) setError("");
  };

  const handlePayment = async (e) => {
    e.preventDefault();
    setError("");

    if (!formData.receiver.trim()) {
      setError("Please enter receiver name.");
      return;
    }

    if (!formData.amount || Number(formData.amount) <= 0) {
      setError("Please enter a valid amount.");
      return;
    }

    const token = getStoredToken();
    if (!token) {
      setError("Your session has expired. Please login again.");
      setTimeout(() => navigate("/login"), 1200);
      return;
    }

    setLoading(true);
    try {
      const data = await sendPayment(
        {
          receiver: formData.receiver.trim(),
          amount: Number(formData.amount),
          remarks: formData.remarks.trim(),
          paymentMethod: formData.paymentMethod,
        },
        idempotencyKey
      );
      setPaymentResult(data);
    } catch (err) {
      if (err?.response?.status === 401 || err?.response?.status === 403) {
        clearStoredSession();
        setError("Your session has expired. Please login again.");
        setTimeout(() => navigate("/login"), 1200);
        return;
      }
      setError(
        err?.response?.data?.message ||
          err?.message ||
          "Unable to process payment. Please try again."
      );
    } finally {
      setLoading(false);
    }
  };

  const handleVerifyConfirm = async (approve) => {
    if (!paymentResult?.transactionId) return;
    try {
      setConfirming(true);
      setError("");
      const updated = await confirmPendingPayment(paymentResult.transactionId, {
        approve,
        note: approve ? "User confirmed step-up verification" : "User cancelled verification",
      });
      setPaymentResult(updated);
    } catch (err) {
      setError(
        err?.response?.data?.message || "Unable to complete verification action."
      );
    } finally {
      setConfirming(false);
    }
  };

  const resetForm = () => {
    setPaymentResult(null);
    setError("");
    setIdempotencyKey(generateKey());
    setFormData({
      receiver: "",
      amount: "",
      remarks: "",
      paymentMethod: "UPI",
    });
  };

  const amount = Number(formData.amount) || 0;

  if (paymentResult) {
    const status = String(paymentResult.status || "").toUpperCase();
    const isSuccess = status === "SUCCESS";
    const isPending = status === "PENDING";
    const isBlockedOrHeld = status === "HELD" || status === "BLOCKED";

    const headerStyle = isSuccess
      ? {}
      : isPending
      ? { background: "linear-gradient(90deg, #b45309, #d97706)" }
      : { background: "linear-gradient(90deg, #b91c1c, #dc2626)" };

    const headerTitle = isSuccess
      ? "Payment Successful"
      : isPending
      ? "Additional Verification Required"
      : `Transaction ${status}`;

    const headerSub = isSuccess
      ? "Approved by PayGuard AI & sealed with SHA-256 integrity fingerprint"
      : isPending
      ? "Held in PENDING state by PayGuard AI until verification is completed"
      : "Prevented by PayGuard AI decision engine; fraud alert generated";

    return (
      <div className="payment-page">
        <nav className="payment-navbar">
          <div className="payment-brand">
            <div className="brand-icon"><ShieldCheck size={18} /></div>
            <span>Sentinel<span className="brand-blue">Pay</span></span>
          </div>
          <button className="nav-dashboard-btn" onClick={() => navigate("/dashboard")}>
            <Home size={14} />
            Dashboard
          </button>
        </nav>

        <main className="payment-container">
          <div className="payment-card">
            <div className="payment-header" style={headerStyle}>
              <div className="payment-header-left">
                <div className="send-icon">
                  {isSuccess ? (
                    <CheckCircle size={22} color="#16a34a" />
                  ) : isPending ? (
                    <Clock3 size={22} color="#d97706" />
                  ) : (
                    <ShieldAlert size={22} color="#dc2626" />
                  )}
                </div>
                <div>
                  <h1>{headerTitle}</h1>
                  <p>{headerSub}</p>
                </div>
              </div>
              <div className="secure-badge">
                <ShieldCheck size={13} />
                <span>PayGuard Decision: {paymentResult.decision || status}</span>
              </div>
            </div>

            <div style={{ padding: "18px 20px" }}>
              {error && (
                <div className="pg-error-state" style={{ marginBottom: "14px", padding: "10px", textAlign: "left" }}>
                  {error}
                </div>
              )}

              <div className="summary-section" style={{ marginBottom: "14px" }}>
                <h2>Transaction &amp; Risk Summary</h2>
                <div className="summary-row">
                  <span>Transaction ID</span>
                  <strong>{paymentResult.transactionId}</strong>
                </div>
                <div className="summary-row">
                  <span>Sender → Receiver</span>
                  <strong>{paymentResult.sender} → {paymentResult.receiver}</strong>
                </div>
                <div className="summary-row">
                  <span>Amount</span>
                  <strong>₹{Number(paymentResult.amount || 0).toFixed(2)}</strong>
                </div>
                <div className="summary-row">
                  <span>Payment Status</span>
                  <strong>{paymentResult.status}</strong>
                </div>
                <div className="summary-row">
                  <span>PayGuard Risk Score / Decision</span>
                  <span style={{ display: "inline-flex", gap: "6px", alignItems: "center" }}>
                    <RiskScoreBadge score={paymentResult.riskScore} />
                    <DecisionBadge decision={paymentResult.decision} />
                  </span>
                </div>
                <div className="summary-row">
                  <span>ML Signals (XGBoost / Isolation Forest)</span>
                  <strong>
                    {paymentResult.xgboostProbability !== null && paymentResult.xgboostProbability !== undefined
                      ? `${(paymentResult.xgboostProbability * 100).toFixed(1)}% / ${(paymentResult.anomalyScore * 100).toFixed(1)}%`
                      : "ML Unavailable (Safe Fallback)"}
                  </strong>
                </div>
                {paymentResult.integrityHash && (
                  <div className="summary-row">
                    <span>SHA-256 Fingerprint</span>
                    <strong style={{ fontFamily: "monospace", fontSize: "9px" }}>
                      {paymentResult.integrityHash.slice(0, 24)}...
                    </strong>
                  </div>
                )}
              </div>

              {paymentResult.aiExplanation && (
                <div className="pg-explanation-box">
                  <div className="pg-explanation-header">
                    <strong><Sparkles size={13} /> PayGuard AI Explanation</strong>
                    <span className="pg-badge pg-badge-info">
                      {paymentResult.explanationFromAi ? "Gemini AI" : "Structured Fallback"}
                    </span>
                  </div>
                  <p>{paymentResult.aiExplanation}</p>
                </div>
              )}

              {Array.isArray(paymentResult.triggeredRules) && paymentResult.triggeredRules.length > 0 && (
                <div style={{ marginBottom: "14px" }}>
                  <div style={{ fontSize: "11px", fontWeight: 700, marginBottom: "6px", color: "#334155" }}>
                    Triggered Fraud Rules
                  </div>
                  <div className="pg-rule-list">
                    {paymentResult.triggeredRules.map((r) => (
                      <div key={r.ruleId} className="pg-rule-item triggered">
                        <div>
                          <h4>{r.ruleName}</h4>
                          <p>{r.description}</p>
                        </div>
                        <SeverityBadge severity={r.severity} />
                      </div>
                    ))}
                  </div>
                </div>
              )}

              {isPending && (
                <div style={{ display: "flex", gap: "10px", marginBottom: "14px", flexWrap: "wrap" }}>
                  <button
                    type="button"
                    className="pg-btn-success"
                    style={{ flex: 1 }}
                    disabled={confirming}
                    onClick={() => handleVerifyConfirm(true)}
                  >
                    <CheckCircle size={15} />
                    {confirming ? "Verifying..." : "Verify & Complete Payment"}
                  </button>
                  <button
                    type="button"
                    className="pg-btn-danger"
                    disabled={confirming}
                    onClick={() => handleVerifyConfirm(false)}
                  >
                    Cancel Transaction
                  </button>
                </div>
              )}

              <div className="payment-actions" style={{ marginTop: "8px" }}>
                <button
                  type="button"
                  className="cancel-btn"
                  onClick={() => navigate(`/transaction/${encodeURIComponent(paymentResult.transactionId)}`)}
                >
                  <ExternalLink size={14} />
                  Lifecycle
                </button>
                {isBlockedOrHeld && (
                  <button
                    type="button"
                    className="cancel-btn"
                    onClick={() => navigate("/alerts")}
                  >
                    <ShieldAlert size={14} />
                    Alerts
                  </button>
                )}
                <button
                  type="button"
                  className="send-payment-btn"
                  onClick={resetForm}
                >
                  <Send size={14} />
                  New Payment
                </button>
              </div>
            </div>
          </div>
        </main>
      </div>
    );
  }

  return (
    <div className="payment-page">
      <nav className="payment-navbar">
        <div className="payment-brand">
          <div className="brand-icon"><ShieldCheck size={18} /></div>
          <span>Sentinel<span className="brand-blue">Pay</span></span>
        </div>
        <button className="nav-dashboard-btn" onClick={() => navigate("/dashboard")}>
          <Home size={14} />
          Dashboard
        </button>
      </nav>

      <main className="payment-container">
        <div className="payment-card">
          <div className="payment-header">
            <div className="payment-header-left">
              <div className="send-icon"><Send size={22} /></div>
              <div>
                <h1>Send Secure Payment</h1>
                <p>Pre-transaction PayGuard AI fraud screening + SHA-256 verification</p>
              </div>
            </div>
            <div className="secure-badge">
              <ShieldCheck size={13} />
              <span>PayGuard Protected</span>
            </div>
          </div>

          <form onSubmit={handlePayment}>
            {error && (
              <div className="payment-error" style={{ display: "flex", alignItems: "center", gap: "8px", padding: "10px", marginBottom: "12px", borderRadius: "8px", background: "#fef2f2", color: "#dc2626", fontSize: "11px" }}>
                <AlertCircle size={16} />
                <span>{error}</span>
              </div>
            )}

            <div className="form-group">
              <label htmlFor="receiver">Receiver Name</label>
              <div className="input-wrapper">
                <User size={15} />
                <input
                  id="receiver"
                  type="text"
                  name="receiver"
                  placeholder="Enter receiver name or UPI handle"
                  value={formData.receiver}
                  onChange={handleChange}
                  disabled={loading}
                />
              </div>
            </div>

            <div className="form-group">
              <label htmlFor="amount">Amount</label>
              <div className="input-wrapper">
                <IndianRupee size={15} />
                <input
                  id="amount"
                  type="number"
                  name="amount"
                  min="1"
                  step="0.01"
                  placeholder="Enter amount"
                  value={formData.amount}
                  onChange={handleChange}
                  disabled={loading}
                />
              </div>
            </div>

            <div className="form-group">
              <label htmlFor="remarks">Remarks (Optional)</label>
              <div className="input-wrapper textarea-wrapper">
                <FileText size={15} />
                <textarea
                  id="remarks"
                  name="remarks"
                  placeholder="Add a note or remarks"
                  value={formData.remarks}
                  onChange={handleChange}
                  rows="3"
                  disabled={loading}
                />
              </div>
            </div>

            <div className="form-group payment-method-group">
              <label>Payment Method</label>
              <div className="payment-methods">
                <label className="method-option selected">
                  <input
                    type="radio"
                    name="paymentMethod"
                    value="UPI"
                    checked={formData.paymentMethod === "UPI"}
                    onChange={handleChange}
                    disabled={loading}
                  />
                  <div className="upi-logo-circle">
                    <span className="upi-logo-text">UPI</span>
                    <span className="upi-logo-arrow">›</span>
                  </div>
                  <span className="upi-label">UPI</span>
                </label>
              </div>
            </div>

            <div className="section-divider"></div>

            <div className="summary-section">
              <h2>Transaction Summary</h2>
              <div className="summary-row">
                <span>Receiver</span>
                <strong>{formData.receiver || "—"}</strong>
              </div>
              <div className="summary-row">
                <span>Amount</span>
                <strong>₹{amount.toFixed(2)}</strong>
              </div>
              <div className="summary-row">
                <span>Idempotency Protection</span>
                <strong style={{ fontFamily: "monospace", fontSize: "9px" }}>
                  {idempotencyKey.slice(0, 14)}...
                </strong>
              </div>
              <div className="summary-row">
                <span>Total</span>
                <strong>₹{amount.toFixed(2)}</strong>
              </div>
            </div>

            <div className="payment-actions">
              <button
                type="button"
                className="cancel-btn"
                onClick={() => navigate("/dashboard")}
                disabled={loading}
              >
                <X size={15} />
                Cancel
              </button>
              <button type="submit" className="send-payment-btn" disabled={loading}>
                {loading ? (
                  <>
                    <Loader2 size={15} className="spin" />
                    Assessing &amp; Processing...
                  </>
                ) : (
                  <>
                    <ShieldCheck size={15} />
                    Send Payment
                  </>
                )}
              </button>
            </div>
          </form>
        </div>

        <div className="payment-security-note">
          <ShieldCheck size={15} />
          <span>
            Evaluated by PayGuard AI (6 Rules + XGBoost + Isolation Forest) before completion and sealed with SHA-256.
          </span>
        </div>
      </main>
    </div>
  );
}

export default Payment;
