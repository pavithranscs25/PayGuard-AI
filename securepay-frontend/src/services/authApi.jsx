import axios from "axios";

export const API_BASE_URL =
  import.meta.env.VITE_API_BASE_URL || "http://localhost:8080";

export const getStoredToken = () =>
  localStorage.getItem("token") ||
  localStorage.getItem("jwtToken") ||
  localStorage.getItem("accessToken");

export const clearStoredSession = () => {
  localStorage.removeItem("token");
  localStorage.removeItem("jwtToken");
  localStorage.removeItem("accessToken");
  localStorage.removeItem("username");
  localStorage.removeItem("userEmail");
};

export const apiClient = axios.create({
  baseURL: API_BASE_URL,
});

apiClient.interceptors.request.use((config) => {
  const token = getStoredToken();
  if (token && !config.headers.Authorization) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

const API = axios.create({
  baseURL: API_BASE_URL,
});

export const register = (userData) => {
  return API.post("/auth/register", userData);
};

export const login = (loginData) => {
  return API.post("/auth/login", loginData);
};

export const dashboard = (token) =>
  API.get("/dashboard", {
    headers: {
      Authorization: `Bearer ${token}`,
    },
  });

export const getProfile = (token) =>
  API.get("/auth/me", {
    headers: {
      Authorization: `Bearer ${token || getStoredToken()}`,
    },
  });

export const changePassword = (token, payload) =>
  API.put("/auth/change-password", payload, {
    headers: {
      Authorization: `Bearer ${token || getStoredToken()}`,
    },
  });
