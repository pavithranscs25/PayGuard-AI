import React, { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Bell,
  ChevronDown,
  Send,
  Search,
  Filter,
  MoreVertical,
  CheckCircle2,
  Clock3,
  Shield,
  ShieldCheck,
  ShieldAlert,
  Wallet,
  Activity,
  BrainCircuit,
  AlertTriangle,
  ArrowLeftRight,
} from "lucide-react";
import AppSidebar from "../components/AppSidebar";
import {
  DecisionBadge,
  IntegrityBadge,
  PaymentStatusBadge,
  RiskScoreBadge,
} from "../components/RiskBadges";
import {
  clearStoredSession,
  getProfile,
  getStoredToken,
} from "../services/authApi";
import {
  fetchDashboardSummary,
  fetchPaymentHistory,
} from "../services/payguardApi";
import "./Dashboard.css";
import "../components/PayGuardShared.css";

function Dashboard() {
  const navigate = useNavigate();

  const [summary, setSummary] = useState(null);
  const [transactions, setTransactions] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [searchTerm, setSearchTerm] = useState("");
  const [statusFilter, setStatusFilter] = useState("ALL");
  const [userName, setUserName] = useState(
    localStorage.getItem("username") || "User"
  );

  const loadDashboard = async () => {
    const token = getStoredToken();
    if (!token) {
      navigate("/");
      return;
    }

    try {
      setLoading(true);
      setError("");

      const [summaryData, historyData, profileRes] = await Promise.all([
        fetchDashboardSummary(),
        fetchPaymentHistory(),
        localStorage.getItem("username")
          ? Promise.resolve(null)
          : getProfile(token).catch(() => null),
      ]);

      setSummary(summaryData);
      setTransactions(Array.isArray(historyData) ? historyData : []);

      if (profileRes?.data?.name) {
        localStorage.setItem("username", profileRes.data.name);
        setUserName(profileRes.data.name);
      }
    } catch (err) {
      if (err?.response?.status === 401 || err?.response?.status === 403) {
        clearStoredSession();
        navigate("/");
        return;
      }
      setError(
        err?.response?.data?.message ||
          err.message ||
          "Unable to load dashboard security data."
      );
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadDashboard();
  }, []);

  const formatAmount = (amount) => {
    const number = Number(amount);
    if (Number.isNaN(number)) return "₹0.00";
    return `₹${number.toLocaleString("en-IN", {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    })}`;
  };

  const formatDate = (date) => {
    if (!date) return "-";
    try {
      const parsedDate = new Date(date);
      if (Number.isNaN(parsedDate.getTime())) return date;
      return parsedDate.toLocaleString("en-IN", {
        dateStyle: "medium",
        timeStyle: "short",
      });
    } catch {
      return date;
    }
  };

  const filteredTransactions = transactions.filter((tx) => {
    const txStatus = String(tx.status || "").toUpperCase();
    if (statusFilter !== "ALL" && txStatus !== statusFilter) {
      return false;
    }
    const q = searchTerm.toLowerCase().trim();
    if (!q) return true;
    return (
      String(tx.transactionId || "").toLowerCase().includes(q) ||
      String(tx.receiver || "").toLowerCase().includes(q) ||
      String(tx.amount || "").toLowerCase().includes(q) ||
      String(tx.status || "").toLowerCase().includes(q) ||
      String(tx.decision || "").toLowerCase().includes(q)
    );
  });

  const cycleStatusFilter = () => {
    const order = ["ALL", "SUCCESS", "PENDING", "HELD", "BLOCKED", "FAILED"];
    const nextIndex = (order.indexOf(statusFilter) + 1) % order.length;
    setStatusFilter(order[nextIndex]);
  };

  const totalTx = summary?.totalTransactions ?? transactions.length;
  const successTx = summary?.successfulTransactions ?? 0;
  const pendingTx = summary?.pendingTransactions ?? 0;
  const blockedAndHeldTx =
    (summary?.blockedTransactions ?? 0) + (summary?.heldTransactions ?? 0);
  const suspiciousTx = summary?.suspiciousTransactions ?? 0;
  const totalAlerts = summary?.totalFraudAlerts ?? 0;
  const openAlerts = summary?.openFraudAlerts ?? 0;
  const validIntegrity = summary?.validIntegrityRecords ?? 0;
  const tamperedRecords = summary?.tamperedTransactionRecords ?? 0;

  return (
    <div className="dashboard-container">
      <AppSidebar openAlertsCount={openAlerts} />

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
              className="notification-button"
              onClick={() => navigate("/alerts")}
              title="View Fraud Alerts"
            >
              <Bell size={19} />
              {openAlerts > 0 && <span className="notification-dot"></span>}
            </button>

            <div
              className="header-user"
              onClick={() => navigate("/profile")}
              style={{ cursor: "pointer" }}
              title="Open profile"
            >
              <div className="user-avatar">
                {userName.charAt(0).toUpperCase()}
              </div>
              <div className="header-user-info">
                <span className="header-user-name">{userName}</span>
                <span className="header-user-role">SentinelPay – PayGuard AI</span>
              </div>
              <ChevronDown size={16} className="user-chevron" />
            </div>
          </div>
        </header>

        <div className="page-content">
          {/* WELCOME */}
          <section className="welcome-section">
            <div>
              <h1>SentinelPay – PayGuard AI</h1>
              <p>Welcome back, {userName} • End-to-end Fraud Prevention &amp; SHA-256 Integrity Verification</p>
              <div className="security-message">
                <ShieldCheck size={16} />
                <span>
                  DETECT → ASSESS → PREVENT → PROCESS → VERIFY active across all payments.
                </span>
              </div>
            </div>

            <div className="verification-badge">
              <span className="verified-dot"></span>
              {summary?.mlServiceReachable ? "ML + SHA-256 ACTIVE" : "SHA-256 + FALLBACK GUARD"}
            </div>
          </section>

          {/* 8 REQUIRED UNIFIED SECURITY METRICS */}
          <section className="pg-kpi-grid">
            <div className="pg-kpi-card">
              <div className="pg-kpi-top">
                <span className="pg-kpi-label">Total Transactions</span>
                <div className="pg-kpi-icon pg-icon-blue"><Activity size={17} /></div>
              </div>
              <div className="pg-kpi-value">{totalTx}</div>
              <div className="pg-kpi-sub">Sent volume: {formatAmount(summary?.totalAmountSent ?? 0)}</div>
            </div>

            <div className="pg-kpi-card">
              <div className="pg-kpi-top">
                <span className="pg-kpi-label">Successful Transactions</span>
                <div className="pg-kpi-icon pg-icon-green"><CheckCircle2 size={17} /></div>
              </div>
              <div className="pg-kpi-value">{successTx}</div>
              <div className="pg-kpi-sub">Cleared by PayGuard &amp; hashed</div>
            </div>

            <div className="pg-kpi-card">
              <div className="pg-kpi-top">
                <span className="pg-kpi-label">Pending Transactions</span>
                <div className="pg-kpi-icon pg-icon-amber"><Clock3 size={17} /></div>
              </div>
              <div className="pg-kpi-value">{pendingTx}</div>
              <div className="pg-kpi-sub">Awaiting VERIFY step-up confirmation</div>
            </div>

            <div className="pg-kpi-card">
              <div className="pg-kpi-top">
                <span className="pg-kpi-label">Blocked / Held</span>
                <div className="pg-kpi-icon pg-icon-red"><ShieldAlert size={17} /></div>
              </div>
              <div className="pg-kpi-value">{blockedAndHeldTx}</div>
              <div className="pg-kpi-sub">
                {summary?.blockedTransactions ?? 0} blocked • {summary?.heldTransactions ?? 0} held
              </div>
            </div>

            <div className="pg-kpi-card">
              <div className="pg-kpi-top">
                <span className="pg-kpi-label">Suspicious Transactions</span>
                <div className="pg-kpi-icon pg-icon-amber"><BrainCircuit size={17} /></div>
              </div>
              <div className="pg-kpi-value">{suspiciousTx}</div>
              <div className="pg-kpi-sub">Flagged non-ALLOW assessments</div>
            </div>

            <div className="pg-kpi-card" onClick={() => navigate("/alerts")} style={{ cursor: "pointer" }}>
              <div className="pg-kpi-top">
                <span className="pg-kpi-label">Total Fraud Alerts</span>
                <div className="pg-kpi-icon pg-icon-red"><AlertTriangle size={17} /></div>
              </div>
              <div className="pg-kpi-value">{totalAlerts}</div>
              <div className="pg-kpi-sub">{openAlerts} open requiring review</div>
            </div>

            <div className="pg-kpi-card">
              <div className="pg-kpi-top">
                <span className="pg-kpi-label">Valid Integrity Records</span>
                <div className="pg-kpi-icon pg-icon-green"><ShieldCheck size={17} /></div>
              </div>
              <div className="pg-kpi-value">{validIntegrity}</div>
              <div className="pg-kpi-sub">SHA-256 fingerprint verified</div>
            </div>

            <div className="pg-kpi-card">
              <div className="pg-kpi-top">
                <span className="pg-kpi-label">Tampered Records</span>
                <div className="pg-kpi-icon pg-icon-red"><Wallet size={17} /></div>
              </div>
              <div className="pg-kpi-value" style={{ color: tamperedRecords > 0 ? "#dc2626" : "#0f172a" }}>
                {tamperedRecords}
              </div>
              <div className="pg-kpi-sub">Hash mismatch detected</div>
            </div>
          </section>

          {/* QUICK ACTIONS */}
          <section className="section-block">
            <div className="section-heading">
              <h2>Quick Security Actions</h2>
              <p>Initiate payments, simulate fraud risk, inspect alerts, or verify hashes</p>
            </div>

            <div className="quick-actions" style={{ gridTemplateColumns: "repeat(4, minmax(0, 1fr))" }}>
              <button className="quick-action-card" onClick={() => navigate("/payment")}>
                <div className="quick-action-icon blue-action"><Send size={20} /></div>
                <div className="quick-action-content">
                  <h3>Send Payment</h3>
                  <p>AI-guarded transaction</p>
                </div>
                <span className="action-arrow">→</span>
              </button>

              <button className="quick-action-card" onClick={() => navigate("/fraud-detection")}>
                <div className="quick-action-icon purple-action"><BrainCircuit size={20} /></div>
                <div className="quick-action-content">
                  <h3>Fraud Analyzer</h3>
                  <p>Rules + XGBoost + ISO</p>
                </div>
                <span className="action-arrow">→</span>
              </button>

              <button className="quick-action-card" onClick={() => navigate("/alerts")}>
                <div className="quick-action-icon" style={{ background: "#fef2f2", color: "#dc2626" }}>
                  <ShieldAlert size={20} />
                </div>
                <div className="quick-action-content">
                  <h3>Fraud Alerts</h3>
                  <p>{openAlerts} open alerts</p>
                </div>
                <span className="action-arrow">→</span>
              </button>

              <button className="quick-action-card" onClick={() => navigate("/integrity")}>
                <div className="quick-action-icon green-action"><ShieldCheck size={20} /></div>
                <div className="quick-action-content">
                  <h3>Integrity Engine</h3>
                  <p>Verify SHA-256 hash</p>
                </div>
                <span className="action-arrow">→</span>
              </button>
            </div>
          </section>

          {/* LOWER GRID */}
          <div className="dashboard-lower-grid">
            <section className="transactions-section">
              <div className="transactions-header">
                <div>
                  <h2>Recent Transactions</h2>
                  <p>Risk assessment, decision policy, payment &amp; SHA-256 status</p>
                </div>
                <button className="view-all-button" onClick={() => navigate("/history")}>
                  View All →
                </button>
              </div>

              <div className="transaction-tools">
                <div className="search-box">
                  <Search size={17} />
                  <input
                    type="text"
                    placeholder="Search transactions..."
                    value={searchTerm}
                    onChange={(e) => setSearchTerm(e.target.value)}
                  />
                </div>
                <button type="button" className="filter-button" onClick={cycleStatusFilter}>
                  <Filter size={16} />
                  {statusFilter === "ALL" ? "Filter: All" : `Filter: ${statusFilter}`}
                  <ChevronDown size={14} />
                </button>
              </div>

              <div className="table-wrapper">
                {loading ? (
                  <div style={{ padding: "30px", textAlign: "center" }}>Loading transactions...</div>
                ) : error ? (
                  <div style={{ padding: "30px", textAlign: "center", color: "#dc2626" }}>{error}</div>
                ) : filteredTransactions.length === 0 ? (
                  <div style={{ padding: "30px", textAlign: "center", color: "#64748b" }}>
                    No transactions found.
                  </div>
                ) : (
                  <table className="transactions-table">
                    <thead>
                      <tr>
                        <th>TRANSACTION</th>
                        <th>RECEIVER</th>
                        <th>AMOUNT</th>
                        <th>RISK / DECISION</th>
                        <th>STATUS</th>
                        <th>INTEGRITY</th>
                        <th>ACTION</th>
                      </tr>
                    </thead>
                    <tbody>
                      {filteredTransactions.slice(0, 6).map((tx) => (
                        <tr key={tx.transactionId}>
                          <td>
                            <span className="transaction-id">{tx.transactionId}</span>
                            <div className="transaction-date">{formatDate(tx.timestamp)}</div>
                          </td>
                          <td>
                            <div className="receiver-cell">
                              <div className="receiver-avatar">
                                {(tx.receiver || "U").charAt(0).toUpperCase()}
                              </div>
                              <div>
                                <span className="receiver-name">{tx.receiver}</span>
                                <span className="receiver-upi">{tx.receiverUpi || "-"}</span>
                              </div>
                            </div>
                          </td>
                          <td><span className="amount">{formatAmount(tx.amount)}</span></td>
                          <td>
                            <div style={{ display: "flex", gap: "5px", alignItems: "center", flexWrap: "wrap" }}>
                              <RiskScoreBadge score={tx.riskScore} />
                              <DecisionBadge decision={tx.decision} />
                            </div>
                          </td>
                          <td><PaymentStatusBadge status={tx.status} /></td>
                          <td><IntegrityBadge status={tx.integrityStatus} /></td>
                          <td>
                            <button
                              className="more-button"
                              onClick={() => navigate(`/transaction/${encodeURIComponent(tx.transactionId)}`)}
                              title="View full lifecycle"
                            >
                              <MoreVertical size={17} />
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                )}
              </div>
            </section>

            {/* SECURITY STATUS CARD */}
            <aside className="security-card">
              <div className="security-card-header">
                <div className="security-main-icon">
                  <Shield size={23} />
                </div>
                <div>
                  <h2>Security Posture</h2>
                  <p>Live SentinelPay + PayGuard AI</p>
                </div>
              </div>

              <div className="security-status-main">
                <div
                  className="security-check"
                  style={{
                    background: tamperedRecords > 0 ? "#fef2f2" : "#f0fdf4",
                    color: tamperedRecords > 0 ? "#dc2626" : "#16a34a",
                  }}
                >
                  {tamperedRecords > 0 ? <AlertTriangle size={17} /> : <CheckCircle2 size={17} />}
                </div>
                <div>
                  <strong style={{ color: tamperedRecords > 0 ? "#dc2626" : "#15803d" }}>
                    {tamperedRecords > 0
                      ? `${tamperedRecords} Tampered Record(s)`
                      : "All Integrity Hashes Valid"}
                  </strong>
                  <span>
                    {openAlerts > 0
                      ? `${openAlerts} open fraud alert(s) pending review`
                      : "No unresolved fraud alerts"}
                  </span>
                </div>
              </div>

              <div className="security-details">
                <div className="security-row">
                  <span>ML Inference Service</span>
                  <span
                    className="secure-value"
                    style={{ color: summary?.mlServiceReachable ? "#16a34a" : "#b45309" }}
                  >
                    {summary?.mlServiceReachable ? "Online" : "Offline (Safe Floor)"}
                  </span>
                </div>
                <div className="security-row">
                  <span>ML Model Version</span>
                  <span className="secure-time">{summary?.mlModelVersion || "Unavailable"}</span>
                </div>
                <div className="security-row">
                  <span>SHA-256 Integrity</span>
                  <span className="secure-value">
                    <CheckCircle2 size={14} />
                    {validIntegrity} Valid
                  </span>
                </div>
                <div className="security-row">
                  <span>Rule Engine</span>
                  <span className="secure-value">6 Rules Active</span>
                </div>
              </div>

              <button
                className="verify-security-button"
                onClick={() => navigate("/fraud-detection")}
              >
                <BrainCircuit size={16} />
                Open Fraud Analyzer
              </button>
              <button
                className="verify-security-button"
                style={{ marginTop: "8px", background: "#0f172a" }}
                onClick={() => navigate("/integrity")}
              >
                <ArrowLeftRight size={16} />
                Verify Transaction Hash
              </button>
            </aside>
          </div>
        </div>
      </main>
    </div>
  );
}

export default Dashboard;
