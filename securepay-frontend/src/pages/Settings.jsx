import React, { useState, useEffect } from "react";
import { ArrowLeft, ShieldCheck, Lock } from "lucide-react";
import { useNavigate } from "react-router-dom";
import { changePassword } from "../services/authApi";
import "./AccountPages.css";

function Settings() {
  const navigate = useNavigate();
  const [form, setForm] = useState({
    currentPassword: "",
    newPassword: "",
    confirmPassword: "",
  });
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  useEffect(() => {
    const token =
      localStorage.getItem("token") ||
      localStorage.getItem("jwtToken") ||
      localStorage.getItem("accessToken");
    if (!token) {
      navigate("/");
    }
  }, [navigate]);

  const handleChange = (e) => {
    setForm((prev) => ({ ...prev, [e.target.name]: e.target.value }));
    if (error) setError("");
    if (success) setSuccess("");
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError("");
    setSuccess("");

    if (!form.currentPassword || !form.newPassword || !form.confirmPassword) {
      setError("Please fill in all password fields.");
      return;
    }

    if (form.newPassword.length < 6) {
      setError("New password must be at least 6 characters long.");
      return;
    }

    if (form.newPassword !== form.confirmPassword) {
      setError("New passwords do not match.");
      return;
    }

    const token =
      localStorage.getItem("token") ||
      localStorage.getItem("jwtToken") ||
      localStorage.getItem("accessToken");

    if (!token) {
      navigate("/");
      return;
    }

    try {
      setLoading(true);
      await changePassword(token, {
        currentPassword: form.currentPassword,
        newPassword: form.newPassword,
      });
      setSuccess("Password updated successfully.");
      setForm({
        currentPassword: "",
        newPassword: "",
        confirmPassword: "",
      });
    } catch (err) {
      const msg =
        err.response?.data?.message ||
        err.response?.data?.error ||
        "Unable to update password.";
      setError(msg);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="account-page">
      <div className="account-header">
        <button
          className="account-back-btn"
          onClick={() => navigate("/dashboard")}
        >
          <ArrowLeft size={18} />
        </button>
        <div>
          <h1>Account Settings</h1>
          <p>Manage your password and security preferences</p>
        </div>
      </div>

      <div className="account-container">
        <div className="account-card">
          <div className="profile-hero">
            <div>
              <h2 style={{ margin: 0, fontSize: "18px" }}>Security Status</h2>
              <p style={{ margin: "4px 0 0", color: "#64748b", fontSize: "14px" }}>
                JWT authentication and SHA-256 transaction integrity verification are active.
              </p>
            </div>
            <div className="profile-badge">
              <ShieldCheck size={16} />
              Protection Active
            </div>
          </div>
        </div>

        <div className="account-card">
          <h2 style={{ margin: 0, fontSize: "18px" }}>Change Password</h2>
          <p style={{ margin: "4px 0 0", color: "#64748b", fontSize: "14px" }}>
            Keep your account secure by updating your password regularly.
          </p>

          <form className="settings-form" onSubmit={handleSubmit}>
            {error && <div className="account-feedback error">{error}</div>}
            {success && <div className="account-feedback success">{success}</div>}

            <div className="settings-field">
              <label htmlFor="currentPassword">Current Password</label>
              <input
                id="currentPassword"
                type="password"
                name="currentPassword"
                value={form.currentPassword}
                onChange={handleChange}
                placeholder="Enter current password"
                disabled={loading}
              />
            </div>

            <div className="settings-field">
              <label htmlFor="newPassword">New Password</label>
              <input
                id="newPassword"
                type="password"
                name="newPassword"
                value={form.newPassword}
                onChange={handleChange}
                placeholder="Enter new password (min 6 characters)"
                disabled={loading}
              />
            </div>

            <div className="settings-field">
              <label htmlFor="confirmPassword">Confirm New Password</label>
              <input
                id="confirmPassword"
                type="password"
                name="confirmPassword"
                value={form.confirmPassword}
                onChange={handleChange}
                placeholder="Confirm new password"
                disabled={loading}
              />
            </div>

            <div className="settings-actions">
              <button
                type="submit"
                className="account-primary-btn"
                disabled={loading}
              >
                <Lock size={15} />
                {loading ? "Updating..." : "Update Password"}
              </button>
              <button
                type="button"
                className="account-secondary-btn"
                onClick={() => navigate("/dashboard")}
              >
                Back to Dashboard
              </button>
            </div>
          </form>
        </div>
      </div>
    </div>
  );
}

export default Settings;
