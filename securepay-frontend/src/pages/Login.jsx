import "./Login.css";
import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { login } from "../services/authApi";

function Login() {
  const navigate = useNavigate();
  const [loginData, setLoginData] = useState({
    email: "",
    password: "",
  });
  const [error, setError] = useState("");
  const [info, setInfo] = useState("");
  const [loading, setLoading] = useState(false);

  const handleChange = (e) => {
    setLoginData({
      ...loginData,
      [e.target.name]: e.target.value,
    });
    if (error) setError("");
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError("");
    setInfo("");

    if (!loginData.email.trim() || !loginData.password) {
      setError("Please enter both email and password.");
      return;
    }

    try {
      setLoading(true);
      const response = await login({
        email: loginData.email.trim(),
        password: loginData.password,
      });

      const token = response.data?.token;
      if (!token) {
        setError("Login failed: no token received from server.");
        return;
      }

      localStorage.setItem("token", token);
      if (response.data?.name) {
        localStorage.setItem("username", response.data.name);
      }
      if (response.data?.email) {
        localStorage.setItem("userEmail", response.data.email);
      }

      navigate("/dashboard");
    } catch (err) {
      const message =
        err.response?.data?.message ||
        err.response?.data?.error ||
        (typeof err.response?.data === "string" && err.response.data) ||
        "Invalid email or password.";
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
          {info && <div className="auth-feedback success">{info}</div>}

          <div className="input-group">
            <label>Email Address</label>
            <input
              type="email"
              name="email"
              value={loginData.email}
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
              value={loginData.password}
              onChange={handleChange}
              placeholder="Enter your password"
              disabled={loading}
            />
          </div>

          <div className="options">
            <label className="remember">
              <input type="checkbox" />
              Remember Me
            </label>

            <a
              href="#"
              onClick={(e) => {
                e.preventDefault();
                setError("");
                setInfo("You can update your password anytime from Settings after signing in.");
              }}
            >
              Forgot Password?
            </a>
          </div>

          <button type="submit" disabled={loading}>
            {loading ? "Logging in..." : "Login Securely"}
          </button>
        </form>

        <div className="register">
          Don't have an account?{" "}
          <a
            href="#"
            onClick={(e) => {
              e.preventDefault();
              navigate("/register");
            }}
          >
            Register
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

export default Login;
