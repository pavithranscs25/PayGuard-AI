import React, { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  ShieldAlert,
  ShieldCheck,
  Search,
  ExternalLink,
  RefreshCw,
} from "lucide-react";
import AppSidebar from "../components/AppSidebar";
import { RiskScoreBadge, SeverityBadge } from "../components/RiskBadges";
import { getStoredToken, clearStoredSession } from "../services/authApi";
import { fetchAlerts, reviewAlert } from "../services/payguardApi";
import "./Dashboard.css";
import "../components/PayGuardShared.css";

function FraudAlerts() {
  const navigate = useNavigate();

  const [alerts, setAlerts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [statusFilter, setStatusFilter] = useState("ALL");
  const [search, setSearch] = useState("");
  const [updatingId, setUpdatingId] = useState(null);

  const loadAlerts = async () => {
    const token = getStoredToken();
    if (!token) {
      navigate("/");
      return;
    }

    try {
      setLoading(true);
      setError("");
      const data = await fetchAlerts();
      setAlerts(Array.isArray(data) ? data : []);
    } catch (err) {
      if (err?.response?.status === 401 || err?.response?.status === 403) {
        clearStoredSession();
        navigate("/");
        return;
      }
      setError(err?.response?.data?.message || "Unable to load fraud alerts.");
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadAlerts();
  }, []);

  const handleReview = async (alertId, newStatus) => {
    try {
      setUpdatingId(alertId);
      const updated = await reviewAlert(alertId, newStatus);
      setAlerts((prev) => prev.map((a) => (a.id === alertId ? updated : a)));
    } catch (err) {
      setError(err?.response?.data?.message || "Failed to update alert status.");
    } finally {
      setUpdatingId(null);
    }
  };

  const openAlertsCount = alerts.filter(
    (a) => a.reviewStatus === "OPEN" || a.reviewStatus === "UNDER_REVIEW"
  ).length;

  const filtered = alerts.filter((a) => {
    if (statusFilter !== "ALL" && String(a.reviewStatus).toUpperCase() !== statusFilter) {
      return false;
    }
    const q = search.trim().toLowerCase();
    if (!q) return true;
    return (
      String(a.transactionId || "").toLowerCase().includes(q) ||
      String(a.severity || "").toLowerCase().includes(q) ||
      String(a.detectionReason || "").toLowerCase().includes(q) ||
      String(a.explanation || "").toLowerCase().includes(q)
    );
  });

  const formatDate = (ts) => {
    if (!ts) return "-";
    try {
      return new Date(ts).toLocaleString("en-IN", {
        dateStyle: "medium",
        timeStyle: "short",
      });
    } catch {
      return ts;
    }
  };

  return (
    <div className="dashboard-container">
      <AppSidebar openAlertsCount={openAlertsCount} />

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
            <button className="pg-btn-secondary" onClick={loadAlerts} disabled={loading}>
              <RefreshCw size={14} />
              Refresh Alerts
            </button>
          </div>
        </header>

        <div className="pg-shell-content">
          <div className="pg-page-header">
            <div>
              <h1>Fraud Alerts Console</h1>
              <p>
                Review transactions held or blocked by PayGuard AI and manage investigation outcomes
              </p>
            </div>
            <span className="pg-badge pg-badge-danger">
              <ShieldAlert size={13} />
              {openAlertsCount} Open Alerts / {alerts.length} Total
            </span>
          </div>

          <div className="pg-card">
            <div className="pg-filter-bar">
              <div className="search-box" style={{ maxWidth: "360px" }}>
                <Search size={16} />
                <input
                  type="text"
                  placeholder="Search by transaction ID, severity, or reason..."
                  value={search}
                  onChange={(e) => setSearch(e.target.value)}
                />
              </div>

              <div className="pg-filter-pills">
                {["ALL", "OPEN", "UNDER_REVIEW", "CONFIRMED_FRAUD", "FALSE_POSITIVE", "RESOLVED"].map((st) => (
                  <button
                    key={st}
                    type="button"
                    className={`pg-filter-pill ${statusFilter === st ? "active" : ""}`}
                    onClick={() => setStatusFilter(st)}
                  >
                    {st.replace("_", " ")}
                  </button>
                ))}
              </div>
            </div>

            {loading ? (
              <div className="pg-empty-state">Loading fraud alerts...</div>
            ) : error ? (
              <div className="pg-error-state">{error}</div>
            ) : filtered.length === 0 ? (
              <div className="pg-empty-state">
                No fraud alerts match your filter. High-risk HOLD or BLOCK transactions appear here automatically.
              </div>
            ) : (
              filtered.map((alert) => (
                <div className="pg-alert-card" key={alert.id}>
                  <div className="pg-alert-card-top">
                    <div style={{ display: "flex", alignItems: "center", gap: "10px", flexWrap: "wrap" }}>
                      <strong style={{ fontSize: "14px", color: "#0f172a" }}>
                        {alert.transactionId}
                      </strong>
                      <SeverityBadge severity={alert.severity} />
                      <RiskScoreBadge score={alert.riskScore} />
                      <span className="pg-badge pg-badge-info">
                        ₹{Number(alert.amount || 0).toFixed(2)}
                      </span>
                    </div>

                    <div style={{ display: "flex", alignItems: "center", gap: "8px" }}>
                      <span className="pg-badge pg-badge-neutral">{alert.reviewStatus}</span>
                      <span style={{ fontSize: "11px", color: "#64748b" }}>
                        {formatDate(alert.createdAt)}
                      </span>
                    </div>
                  </div>

                  <div style={{ fontSize: "12px", color: "#334155", marginBottom: "8px" }}>
                    <strong>Detection Reason:</strong> {alert.detectionReason}
                  </div>
                  <div style={{ fontSize: "12px", color: "#475569", background: "#f8fafc", padding: "10px 12px", borderRadius: "8px", border: "1px solid #e2e8f0" }}>
                    <strong>AI Explanation:</strong> {alert.explanation}
                  </div>

                  <div className="pg-alert-actions">
                    <button
                      type="button"
                      className="pg-btn-secondary"
                      onClick={() => navigate(`/transaction/${encodeURIComponent(alert.transactionId)}`)}
                    >
                      <ExternalLink size={13} />
                      View Transaction Lifecycle
                    </button>

                    <button
                      type="button"
                      className="pg-btn-secondary"
                      disabled={updatingId === alert.id}
                      onClick={() => handleReview(alert.id, "UNDER_REVIEW")}
                    >
                      Mark Under Review
                    </button>
                    <button
                      type="button"
                      className="pg-btn-danger"
                      disabled={updatingId === alert.id}
                      onClick={() => handleReview(alert.id, "CONFIRMED_FRAUD")}
                    >
                      Confirm Fraud
                    </button>
                    <button
                      type="button"
                      className="pg-btn-success"
                      disabled={updatingId === alert.id}
                      onClick={() => handleReview(alert.id, "RESOLVED")}
                    >
                      Resolve Alert
                    </button>
                  </div>
                </div>
              ))
            )}
          </div>
        </div>
      </main>
    </div>
  );
}

export default FraudAlerts;
