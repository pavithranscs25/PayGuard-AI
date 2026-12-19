import React, { useState } from "react";
import {
  ArrowLeft,
  ShieldCheck,
  Hash,
  CheckCircle2,
  XCircle,
  Loader2,
  Copy,
  Check,
  AlertTriangle,
} from "lucide-react";
import { useNavigate } from "react-router-dom";
import { getStoredToken } from "../services/authApi";
import {
  fetchTransactionLifecycle,
  verifyTransactionIntegrity,
} from "../services/payguardApi";
import { IntegrityBadge } from "../components/RiskBadges";
import "./IntegrityEngine.css";
import "../components/PayGuardShared.css";

function IntegrityEngine() {
  const navigate = useNavigate();

  const [transactionId, setTransactionId] = useState("");
  const [loading, setLoading] = useState(false);
  const [verifying, setVerifying] = useState(false);
  const [result, setResult] = useState(null);
  const [copied, setCopied] = useState(false);

  const handleInspectAndVerify = async () => {
    const id = transactionId.trim();
    if (!id) {
      setResult({
        success: false,
        message: "Please enter a transaction ID.",
      });
      return;
    }

    const token = getStoredToken();
    if (!token) {
      setResult({
        success: false,
        message: "Authentication token not found. Please login again.",
      });
      return;
    }

    setLoading(true);
    setResult(null);
    setCopied(false);

    try {
      const lifecycle = await fetchTransactionLifecycle(id);
      const tx = lifecycle.transaction;
      const integrity = lifecycle.integrity;

      let verificationOutcome = null;
      if (integrity?.integrityStatus && integrity.integrityStatus !== "NOT_APPLICABLE") {
        setVerifying(true);
        try {
          verificationOutcome = await verifyTransactionIntegrity(id);
        } catch {
          verificationOutcome = null;
        } finally {
          setVerifying(false);
        }
      }

      const originalRef = integrity?.snapshotHash || integrity?.storedHash || tx?.integrityHash;
      const currentHash = integrity?.currentComputedHash;
      const status = integrity?.integrityStatus || "NOT_APPLICABLE";

      setResult({
        success: true,
        message:
          status === "VALID"
            ? "SHA-256 fingerprint verified: transaction record matches its original integrity reference."
            : status === "TAMPERED"
            ? "Hash mismatch detected: transaction attributes differ from the original SHA-256 snapshot!"
            : "This transaction has not reached completed SUCCESS state, so no integrity snapshot exists yet.",
        transactionId: tx?.transactionId || id,
        hash: originalRef,
        currentHash: currentHash,
        integrityStatus: status,
        verificationOutcome,
        changedFields: integrity?.changedFields,
        sender: tx?.sender,
        receiver: tx?.receiver,
        amount: tx?.amount,
        status: tx?.status,
        timestamp: tx?.timestamp,
      });
    } catch (err) {
      const status = err?.response?.status;
      let msg = "Failed to verify transaction integrity.";
      if (status === 401) msg = "Authentication failed. Please login again.";
      else if (status === 403) msg = "You are not authorized to view this transaction.";
      else if (status === 404) msg = "Transaction not found.";
      else if (err?.response?.data?.message) msg = err.response.data.message;

      setResult({
        success: false,
        message: msg,
      });
    } finally {
      setLoading(false);
      setVerifying(false);
    }
  };

  const copyHash = async () => {
    if (!result?.hash) return;
    try {
      await navigator.clipboard.writeText(result.hash);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {
      // ignore clipboard errors
    }
  };

  const formatDate = (timestamp) => {
    if (!timestamp) return "N/A";
    try {
      return new Date(timestamp).toLocaleString("en-IN", {
        dateStyle: "medium",
        timeStyle: "short",
      });
    } catch {
      return timestamp;
    }
  };

  const isTampered = result?.integrityStatus === "TAMPERED";

  return (
    <div className="integrity-page">
      <div className="integrity-header">
        <div className="integrity-title-section">
          <button
            className="integrity-back-button"
            onClick={() => navigate("/dashboard")}
          >
            <ArrowLeft size={18} />
          </button>
          <div>
            <h1>SHA-256 Integrity Verification Engine</h1>
            <p>
              Verify post-transaction database integrity by comparing stored and regenerated SHA-256 fingerprints
            </p>
          </div>
        </div>
      </div>

      <div className="integrity-container">
        <div className="integrity-intro-card">
          <div className="integrity-main-icon">
            <ShieldCheck size={28} />
          </div>
          <div>
            <h2>Cryptographic Tamper Detection</h2>
            <p>
              When PayGuard AI approves a transaction and SentinelPay commits it as SUCCESS,
              a SHA-256 fingerprint is stored alongside an immutable integrity snapshot. Any subsequent
              modification to amount, sender, receiver, status, or timestamp triggers a TAMPERED mismatch.
            </p>
          </div>
        </div>

        <div className="integrity-card">
          <div className="integrity-card-header">
            <div className="integrity-card-icon">
              <Hash size={20} />
            </div>
            <div>
              <h3>Verify Transaction Fingerprint</h3>
              <p>
                Enter a transaction ID to retrieve its original SHA-256 reference and run live verification.
              </p>
            </div>
          </div>

          <div className="integrity-form">
            <label>Transaction ID</label>
            <input
              type="text"
              placeholder="Example: TX1EDD6E4D26"
              value={transactionId}
              onChange={(e) => setTransactionId(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === "Enter") {
                  handleInspectAndVerify();
                }
              }}
            />

            <button
              className="generate-hash-button"
              onClick={handleInspectAndVerify}
              disabled={loading || verifying}
            >
              {loading || verifying ? (
                <>
                  <Loader2 size={17} className="integrity-spinner" />
                  Verifying SHA-256 Integrity...
                </>
              ) : (
                <>
                  <ShieldCheck size={17} />
                  Verify Integrity &amp; Inspect Hash
                </>
              )}
            </button>
          </div>
        </div>

        {result && (
          <div
            className={
              result.success && !isTampered
                ? "integrity-result-card success"
                : "integrity-result-card failed"
            }
          >
            <div className="result-icon">
              {result.success && !isTampered ? (
                <CheckCircle2 size={23} />
              ) : isTampered ? (
                <AlertTriangle size={23} />
              ) : (
                <XCircle size={23} />
              )}
            </div>

            <div className="result-content">
              <div style={{ display: "flex", alignItems: "center", gap: "10px", flexWrap: "wrap", marginBottom: "6px" }}>
                <h3 style={{ margin: 0 }}>
                  {!result.success
                    ? "Verification Failed"
                    : isTampered
                    ? "TAMPERED — Hash Mismatch Detected"
                    : result.integrityStatus === "VALID"
                    ? "VALID — Integrity Confirmed"
                    : "Integrity Not Applicable"}
                </h3>
                {result.success && <IntegrityBadge status={result.integrityStatus} />}
              </div>

              <p>{result.message}</p>

              {result.success && (
                <>
                  <div className="hash-result">
                    <div>
                      <span>Transaction ID</span>
                      <strong>{result.transactionId}</strong>
                    </div>
                    <div>
                      <span>Sender → Receiver</span>
                      <strong>{result.sender} → {result.receiver}</strong>
                    </div>
                    <div>
                      <span>Amount</span>
                      <strong>₹{Number(result.amount || 0).toFixed(2)}</strong>
                    </div>
                    <div>
                      <span>Status</span>
                      <strong>{result.status}</strong>
                    </div>
                    <div>
                      <span>Created At</span>
                      <strong>{formatDate(result.timestamp)}</strong>
                    </div>
                    {result.verificationOutcome && (
                      <div>
                        <span>Verification Result</span>
                        <strong>{result.verificationOutcome}</strong>
                      </div>
                    )}
                  </div>

                  {result.hash && (
                    <div className="hash-display" style={{ marginTop: "14px", background: "#fff", border: "1px solid #e2e8f0", borderRadius: "8px", padding: "12px" }}>
                      <div className="hash-display-header" style={{ display: "flex", justifyContent: "space-between", marginBottom: "6px" }}>
                        <span style={{ fontSize: "11px", fontWeight: 700, color: "#475569" }}>
                          Original Integrity Reference (SHA-256)
                        </span>
                        <button
                          type="button"
                          onClick={copyHash}
                          style={{ border: "1px solid #cbd5e1", background: "#f8fafc", borderRadius: "6px", padding: "4px 8px", fontSize: "11px", display: "inline-flex", alignItems: "center", gap: "4px" }}
                        >
                          {copied ? <><Check size={13} /> Copied</> : <><Copy size={13} /> Copy</>}
                        </button>
                      </div>
                      <code className="hash-value" style={{ fontSize: "11px", color: "#0f172a" }}>
                        {result.hash}
                      </code>

                      {result.currentHash && (
                        <div style={{ marginTop: "10px", paddingTop: "10px", borderTop: "1px solid #f1f5f9" }}>
                          <span style={{ fontSize: "11px", fontWeight: 700, color: "#475569", display: "block", marginBottom: "4px" }}>
                            Current Regenerated SHA-256 Hash
                          </span>
                          <code className="hash-value" style={{ fontSize: "11px", color: isTampered ? "#dc2626" : "#15803d" }}>
                            {result.currentHash}
                          </code>
                        </div>
                      )}

                      {isTampered && result.changedFields && result.changedFields !== "None" && (
                        <div className="changed-fields" style={{ marginTop: "10px" }}>
                          <strong>Detected Field Modifications</strong>
                          <pre>{result.changedFields}</pre>
                        </div>
                      )}
                    </div>
                  )}

                  <button
                    className="verify-transaction-button"
                    style={{ marginTop: "14px", border: "none", borderRadius: "8px", background: "#2563eb", color: "#fff", padding: "10px 16px", fontSize: "12px", fontWeight: 600, display: "inline-flex", alignItems: "center", gap: "7px" }}
                    onClick={() =>
                      navigate(`/transaction/${encodeURIComponent(result.transactionId)}`)
                    }
                  >
                    <ShieldCheck size={16} />
                    Open Complete Transaction Lifecycle
                  </button>
                </>
              )}
            </div>
          </div>
        )}

        <div className="integrity-card">
          <div className="integrity-card-header">
            <div className="integrity-card-icon">
              <ShieldCheck size={20} />
            </div>
            <div>
              <h3>How Integrity Engine Works</h3>
              <p>Post-transaction verification layer complementing PayGuard AI fraud prevention.</p>
            </div>
          </div>

          <div className="integrity-steps">
            <div className="integrity-step">
              <div className="step-number">1</div>
              <div>
                <strong>PayGuard Screening</strong>
                <span>Rules + XGBoost + Isolation Forest evaluate risk before payment completion.</span>
              </div>
            </div>
            <div className="integrity-step">
              <div className="step-number">2</div>
              <div>
                <strong>Committed Payment</strong>
                <span>Only ALLOW or verified SUCCESS transactions receive an integrity snapshot.</span>
              </div>
            </div>
            <div className="integrity-step">
              <div className="step-number">3</div>
              <div>
                <strong>SHA-256 Fingerprint</strong>
                <span>Canonical transaction attributes are hashed and stored as reference.</span>
              </div>
            </div>
            <div className="integrity-step">
              <div className="step-number">4</div>
              <div>
                <strong>Live Re-Hashing</strong>
                <span>Verification recomputes SHA-256 from current MySQL fields.</span>
              </div>
            </div>
            <div className="integrity-step">
              <div className="step-number">5</div>
              <div>
                <strong>VALID / TAMPERED</strong>
                <span>Any hash discrepancy flags TAMPERED and logs the changed fields.</span>
              </div>
            </div>
          </div>
        </div>

        <button
          className="integrity-dashboard-button"
          onClick={() => navigate("/dashboard")}
        >
          <ArrowLeft size={16} />
          Back to Dashboard
        </button>
      </div>
    </div>
  );
}

export default IntegrityEngine;
