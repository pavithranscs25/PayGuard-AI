import React from "react";
import { useLocation, useNavigate } from "react-router-dom";
import {
  LayoutDashboard,
  CreditCard,
  ArrowLeftRight,
  ShieldCheck,
  ShieldAlert,
  BrainCircuit,
  User,
  Settings,
  LogOut,
} from "lucide-react";
import { clearStoredSession } from "../services/authApi";

function AppSidebar({ openAlertsCount = 0 }) {
  const navigate = useNavigate();
  const location = useLocation();

  const isActive = (path) => location.pathname === path;

  const handleLogout = () => {
    clearStoredSession();
    navigate("/");
  };

  return (
    <aside className="sidebar">
      <div className="sidebar-logo" onClick={() => navigate("/dashboard")} style={{ cursor: "pointer" }}>
        <div className="logo-icon">
          <ShieldCheck size={23} />
        </div>
        <div className="logo-text-group">
          <div className="logo-text">
            <span className="logo-name">Sentinel</span>
            <span className="logo-pay">Pay</span>
          </div>
          <span className="logo-subtag">PayGuard AI</span>
        </div>
      </div>

      <nav className="sidebar-nav">
        <div className="nav-section">
          <p className="nav-title">MAIN</p>
          <button
            className={`nav-item ${isActive("/dashboard") ? "active" : ""}`}
            onClick={() => navigate("/dashboard")}
          >
            <LayoutDashboard size={18} />
            <span>Dashboard</span>
          </button>
        </div>

        <div className="nav-section">
          <p className="nav-title">PAYMENTS</p>
          <button
            className={`nav-item ${isActive("/payment") ? "active" : ""}`}
            onClick={() => navigate("/payment")}
          >
            <CreditCard size={18} />
            <span>Send Payment</span>
          </button>
          <button
            className={`nav-item ${isActive("/history") ? "active" : ""}`}
            onClick={() => navigate("/history")}
          >
            <ArrowLeftRight size={18} />
            <span>Transactions</span>
          </button>
        </div>

        <div className="nav-section">
          <p className="nav-title">PAYGUARD SECURITY</p>
          <button
            className={`nav-item ${isActive("/fraud-detection") ? "active" : ""}`}
            onClick={() => navigate("/fraud-detection")}
          >
            <BrainCircuit size={18} />
            <span>Fraud Detection</span>
          </button>
          <button
            className={`nav-item ${isActive("/alerts") ? "active" : ""}`}
            onClick={() => navigate("/alerts")}
          >
            <ShieldAlert size={18} />
            <span>Fraud Alerts</span>
            {openAlertsCount > 0 && (
              <span className="nav-badge-count">{openAlertsCount}</span>
            )}
          </button>
          <button
            className={`nav-item ${isActive("/integrity") ? "active" : ""}`}
            onClick={() => navigate("/integrity")}
          >
            <ShieldCheck size={18} />
            <span>Integrity Engine</span>
          </button>
        </div>

        <div className="nav-section">
          <p className="nav-title">ACCOUNT</p>
          <button
            className={`nav-item ${isActive("/profile") ? "active" : ""}`}
            onClick={() => navigate("/profile")}
          >
            <User size={18} />
            <span>Profile</span>
          </button>
          <button
            className={`nav-item ${isActive("/settings") ? "active" : ""}`}
            onClick={() => navigate("/settings")}
          >
            <Settings size={18} />
            <span>Settings</span>
          </button>
        </div>
      </nav>

      <div className="sidebar-bottom">
        <button className="logout-button" onClick={handleLogout}>
          <LogOut size={18} />
          <span>Logout</span>
        </button>
      </div>
    </aside>
  );
}

export default AppSidebar;
