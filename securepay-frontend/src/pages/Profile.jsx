import React, { useEffect, useState } from "react";
import { ArrowLeft, ShieldCheck, Settings, CreditCard } from "lucide-react";
import { useNavigate } from "react-router-dom";
import { getProfile } from "../services/authApi";
import "./AccountPages.css";

function Profile() {
  const navigate = useNavigate();
  const [profile, setProfile] = useState({
    name: localStorage.getItem("username") || "User",
    email: localStorage.getItem("userEmail") || "-",
    role: "USER",
  });
  const [txCount, setTxCount] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    const token =
      localStorage.getItem("token") ||
      localStorage.getItem("jwtToken") ||
      localStorage.getItem("accessToken");

    if (!token) {
      navigate("/");
      return;
    }

    const loadData = async () => {
      try {
        setLoading(true);
        const [profileRes, historyRes] = await Promise.all([
          getProfile(token),
          fetch("http://localhost:8080/payment/history", {
            headers: {
              Authorization: `Bearer ${token}`,
            },
          }),
        ]);

        if (profileRes.data) {
          setProfile({
            name: profileRes.data.name || "User",
            email: profileRes.data.email || "-",
            role: profileRes.data.role || "USER",
          });
          if (profileRes.data.name) {
            localStorage.setItem("username", profileRes.data.name);
          }
          if (profileRes.data.email) {
            localStorage.setItem("userEmail", profileRes.data.email);
          }
        }

        if (historyRes.ok) {
          const historyData = await historyRes.json();
          if (Array.isArray(historyData)) {
            setTxCount(historyData.length);
          }
        }
      } catch (err) {
        if (err.response?.status === 401 || err.response?.status === 403) {
          localStorage.removeItem("token");
          navigate("/");
          return;
        }
        setError("Unable to load full profile details.");
      } finally {
        setLoading(false);
      }
    };

    loadData();
  }, [navigate]);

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
          <h1>Account Profile</h1>
          <p>View your SecurePay identity and verification overview</p>
        </div>
      </div>

      <div className="account-container">
        {error && <div className="account-feedback error">{error}</div>}

        <div className="account-card">
          <div className="profile-hero">
            <div className="profile-identity">
              <div className="profile-avatar-lg">
                {profile.name.charAt(0).toUpperCase()}
              </div>
              <div>
                <h2>{loading ? "Loading..." : profile.name}</h2>
                <p>{profile.email}</p>
              </div>
            </div>

            <div className="profile-badge">
              <ShieldCheck size={16} />
              SHA-256 Account Verified
            </div>
          </div>

          <div className="account-grid">
            <div className="account-info-item">
              <span>Full Name</span>
              <strong>{profile.name}</strong>
            </div>
            <div className="account-info-item">
              <span>Email Address</span>
              <strong>{profile.email}</strong>
            </div>
            <div className="account-info-item">
              <span>Account Role</span>
              <strong>{profile.role}</strong>
            </div>
            <div className="account-info-item">
              <span>Total Payments</span>
              <strong>{txCount}</strong>
            </div>
          </div>

          <div className="settings-actions" style={{ marginTop: "22px" }}>
            <button
              className="account-primary-btn"
              onClick={() => navigate("/settings")}
            >
              <Settings size={16} />
              Security Settings
            </button>
            <button
              className="account-secondary-btn"
              onClick={() => navigate("/payment")}
            >
              <CreditCard size={16} />
              Send Payment
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}

export default Profile;
