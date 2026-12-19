import { apiClient } from "./authApi";

export const fetchDashboardSummary = () =>
  apiClient.get("/api/dashboard/summary").then((res) => res.data);

export const fetchPaymentHistory = () =>
  apiClient.get("/payment/history").then((res) => res.data);

export const fetchTransactionById = (transactionId) =>
  apiClient.get(`/payment/${encodeURIComponent(transactionId)}`).then((res) => res.data);

export const fetchTransactionLifecycle = (transactionId) =>
  apiClient.get(`/api/transactions/${encodeURIComponent(transactionId)}`).then((res) => res.data);

export const sendPayment = (payload, idempotencyKey) =>
  apiClient
    .post(
      "/payment",
      { ...payload, idempotencyKey },
      {
        headers: idempotencyKey ? { "Idempotency-Key": idempotencyKey } : {},
      }
    )
    .then((res) => res.data);

export const confirmPendingPayment = (transactionId, payload) =>
  apiClient
    .post(`/payment/${encodeURIComponent(transactionId)}/confirm`, payload)
    .then((res) => res.data);

export const analyzeTransaction = (payload) =>
  apiClient.post("/api/transactions/analyze", payload).then((res) => res.data);

export const fetchAlerts = () =>
  apiClient.get("/api/alerts").then((res) => res.data);

export const reviewAlert = (alertId, reviewStatus) =>
  apiClient
    .put(`/api/alerts/${alertId}/review`, { reviewStatus })
    .then((res) => res.data);

export const fetchFraudHealth = () =>
  apiClient.get("/api/fraud/health").then((res) => res.data);

export const verifyTransactionIntegrity = (transactionId) =>
  apiClient
    .get(`/integrity/verify/${encodeURIComponent(transactionId)}`, {
      responseType: "text",
    })
    .then((res) => String(res.data || "").trim());

export const fetchIntegrityAuditLogs = (transactionId) =>
  apiClient
    .get(`/integrity/audit/${encodeURIComponent(transactionId)}`)
    .then((res) => (Array.isArray(res.data) ? res.data : []));
