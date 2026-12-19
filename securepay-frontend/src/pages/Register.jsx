import "./Login.css";
import { useState } from "react";
import { register } from "../services/authApi";
import { useNavigate } from "react-router-dom";

function Register() {
  const navigate = useNavigate();
  const [userData, setUserData] = useState({
    name: "",
    email: "",
    password: "",
    confirmPassword: "",
  });
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");
  const [loading, setLoading] = useState(false);

  const handleChange = (e) => {
    setUserData({
      ...userData,
      [e.target.name]: e.target.value,
    });
    if (error) setError("");
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError("");
    setSuccess("");

    if (!userData.name.trim() || !userData.email.trim() || !userData.password) {
      setError("Please fill in all required fields.");
      return;
    }

    if (userData.password.length < 6) {
      setError("Password must be at least 6 characters long.");
      return;
    }

    if (userData.password !== userData.confirmPassword) {
      setError("Passwords do not match.");
      return;
    }

    try {
      setLoading(true);
      const response = await register({
        name: userData.name.trim(),
        email: userData.email.trim(),
        password: userData.password,
      });

      const msg =
        response.data?.message ||
        (typeof response.data === "string" ? response.data : "");

      if (msg && msg.toLowerCase().includes("already exists")) {
        setError(msg);
        return;
      }

      setSuccess("Account created successfully! Redirecting to login...");
      setTimeout(() => {
        navigate("/login");
      }, 1000);
    } catch (err) {
      const message =
        err.response?.data?.message ||
        err.response?.data?.error ||
        (typeof err.response?.data === "string" && err.response.data) ||
        "Registration failed. Please check your details.";
      setError(message);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="login-container">
      <div className="login-card">
        <div className="logo-section">
          <div className="shield">🛡️</div>

          <h1>SentinelPay</h1>

          <p>PayGuard AI Fraud Defense &amp; SHA-256 Integrity Platform</p>
        </div>

        <form onSubmit={handleSubmit}>
          {error && <div className="auth-feedback error">{error}</div>}
          {success && <div className="auth-feedback success">{success}</div>}

          <div className="input-group">
            <label>Full Name</label>
            <input
              type="text"
              name="name"
              value={userData.name}
              onChange={handleChange}
              placeholder="Enter your full name"
              disabled={loading}
            />
          </div>

          <div className="input-group">
            <label>Email Address</label>
            <input
              type="email"
              name="email"
              value={userData.email}
              onChange={handleChange}
              placeholder="Enter your email"
              disabled={loading}
            />
          </div>

          <div className="input-group">
            <label>Password</label>
            <input
              type="password"
              name="password"
              value={userData.password}
              onChange={handleChange}
              placeholder="Create a password"
              disabled={loading}
            />
          </div>

          <div className="input-group">
            <label>Confirm Password</label>
            <input
              type="password"
              name="confirmPassword"
              value={userData.confirmPassword}
              onChange={handleChange}
              placeholder="Confirm your password"
              disabled={loading}
            />
          </div>

          <button type="submit" disabled={loading}>
            {loading ? "Creating Account..." : "Create Secure Account"}
          </button>
        </form>

        <div className="register">
          Already have an account?{" "}
          <a
            href="#"
            onClick={(e) => {
              e.preventDefault();
              navigate("/login");
            }}
          >
            Login
          </a>
        </div>

        <div className="security">
          🔒 SHA-256 Integrity Verification
          <br />
          End-to-End Transaction Protection
        </div>
      </div>
    </div>
  );
}

export default Register;
