import React, { useEffect, useState } from "react";
import { Search, ArrowLeft, XCircle, ChevronRight } from "lucide-react";
import { useNavigate } from "react-router-dom";
import { clearStoredSession, getStoredToken } from "../services/authApi";
import { fetchPaymentHistory } from "../services/payguardApi";
import {
  DecisionBadge,
  IntegrityBadge,
  PaymentStatusBadge,
  RiskScoreBadge,
} from "../components/RiskBadges";
import "./History.css";
import "../components/PayGuardShared.css";

function History() {
  const navigate = useNavigate();

  const [transactions, setTransactions] = useState([]);
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("ALL");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const loadHistory = async () => {
    const token = getStoredToken();
    if (!token) {
      setError("You are not logged in. Please login again.");
      setLoading(false);
      return;
    }

    try {
      setLoading(true);
      setError("");
      const data = await fetchPaymentHistory();
      setTransactions(Array.isArray(data) ? data : []);
    } catch (err) {
      if (err?.response?.status === 401 || err?.response?.status === 403) {
        clearStoredSession();
        setError("Authentication failed. Please login again.");
      } else {
        setError(
          err?.response?.data?.message ||
            "Unable to load transactions. Please check whether the backend is running."
        );
      }
      setTransactions([]);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadHistory();
  }, []);

  const filteredTransactions = transactions.filter((tx) => {
    const txStatus = String(tx.status || "").toUpperCase();
    if (statusFilter !== "ALL" && txStatus !== statusFilter) {
      return false;
    }
    const q = search.toLowerCase().trim();
    if (!q) return true;
    return (
      String(tx.transactionId || "").toLowerCase().includes(q) ||
      String(tx.receiver || "").toLowerCase().includes(q) ||
      String(tx.amount || "").toLowerCase().includes(q) ||
      String(tx.status || "").toLowerCase().includes(q) ||
      String(tx.decision || "").toLowerCase().includes(q) ||
      String(tx.integrityStatus || "").toLowerCase().includes(q)
    );
  });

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

  if (loading) {
    return (
      <div className="history-page">
        <div className="history-loading">
          <div className="history-loader"></div>
          <p>Loading transactions...</p>
        </div>
      </div>
    );
  }

  if (error) {
    return (
      <div className="history-page">
        <div className="history-error">
          <XCircle size={35} />
          <h2>Unable to Load Transactions</h2>
          <p>{error}</p>
          <button className="retry-button" onClick={loadHistory}>Try Again</button>
          <button className="back-history-button" onClick={() => navigate("/dashboard")}>
            <ArrowLeft size={16} />
            Back to Dashboard
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="history-page">
      <div className="history-header">
        <div className="history-title-section">
          <button className="history-back-button" onClick={() => navigate("/dashboard")}>
            <ArrowLeft size={18} />
          </button>
          <div>
            <h1>Transaction History</h1>
            <p>Fraud assessments, risk scores, payment outcomes, and SHA-256 integrity status</p>
          </div>
        </div>
      </div>

      <div className="history-card">
        <div className="history-search-section" style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: "12px", flexWrap: "wrap" }}>
          <div className="history-search-box">
            <Search size={18} />
            <input
              type="text"
              placeholder="Search transaction ID, receiver, decision, or status..."
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>

          <div className="pg-filter-pills">
            {["ALL", "SUCCESS", "PENDING", "HELD", "BLOCKED", "FAILED"].map((st) => (
              <button
                key={st}
                type="button"
                className={`pg-filter-pill ${statusFilter === st ? "active" : ""}`}
                onClick={() => setStatusFilter(st)}
              >
                {st}
              </button>
            ))}
          </div>
        </div>

        <div className="history-divider"></div>

        <div className="history-table-wrapper">
          <table className="history-table">
            <thead>
              <tr>
                <th>TRANSACTION ID</th>
                <th>RECEIVER</th>
                <th>AMOUNT</th>
                <th>ASSESSMENT / RISK</th>
                <th>PAYMENT STATUS</th>
                <th>INTEGRITY</th>
                <th>DATE</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              {filteredTransactions.length > 0 ? (
                filteredTransactions.map((tx) => (
                  <tr
                    key={tx.transactionId}
                    className="transaction-row"
                    onClick={() =>
                      navigate(`/transaction/${encodeURIComponent(tx.transactionId)}`)
                    }
                    style={{ cursor: "pointer" }}
                  >
                    <td>
                      <span className="history-transaction-id">{tx.transactionId}</span>
                    </td>
                    <td>
                      <span className="history-receiver">{tx.receiver}</span>
                    </td>
                    <td>
                      <span className="history-amount">
                        ₹{Number(tx.amount || 0).toFixed(2)}
                      </span>
                    </td>
                    <td>
                      <div style={{ display: "flex", gap: "5px", alignItems: "center", flexWrap: "wrap" }}>
                        <RiskScoreBadge score={tx.riskScore} />
                        <DecisionBadge decision={tx.decision} />
                        {tx.assessmentStatus && (
                          <span className="pg-badge pg-badge-neutral">{tx.assessmentStatus}</span>
                        )}
                      </div>
                    </td>
                    <td><PaymentStatusBadge status={tx.status} /></td>
                    <td><IntegrityBadge status={tx.integrityStatus} /></td>
                    <td>
                      <span className="history-date">{formatDate(tx.timestamp)}</span>
                    </td>
                    <td>
                      <ChevronRight size={17} className="transaction-arrow" />
                    </td>
                  </tr>
                ))
              ) : (
                <tr>
                  <td colSpan="8">
                    <div className="history-no-results">No transactions found</div>
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>

        {/* Mobile */}
        <div className="history-mobile-list">
          {filteredTransactions.length > 0 ? (
            filteredTransactions.map((tx) => (
              <div
                className="history-mobile-card"
                key={tx.transactionId}
                onClick={() =>
                  navigate(`/transaction/${encodeURIComponent(tx.transactionId)}`)
                }
              >
                <div className="mobile-history-top">
                  <span className="history-transaction-id">{tx.transactionId}</span>
                  <ChevronRight size={17} className="transaction-arrow" />
                </div>
                <div className="mobile-history-details">
                  <div>
                    <span className="mobile-label">Receiver</span>
                    <span className="history-receiver">{tx.receiver}</span>
                  </div>
                  <div>
                    <span className="mobile-label">Amount</span>
                    <span className="history-amount">₹{Number(tx.amount || 0).toFixed(2)}</span>
                  </div>
                  <div>
                    <span className="mobile-label">Risk Score</span>
                    <RiskScoreBadge score={tx.riskScore} />
                  </div>
                  <div>
                    <span className="mobile-label">Status</span>
                    <PaymentStatusBadge status={tx.status} />
                  </div>
                  <div>
                    <span className="mobile-label">Integrity</span>
                    <IntegrityBadge status={tx.integrityStatus} />
                  </div>
                </div>
              </div>
            ))
          ) : (
            <div className="history-mobile-no-results">No transactions found</div>
          )}
        </div>
      </div>
    </div>
  );
}

export default History;
