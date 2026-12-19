import React from "react";
import {
  CheckCircle2,
  Clock3,
  XCircle,
  ShieldAlert,
  AlertTriangle,
  ShieldCheck,
  ShieldOff,
} from "lucide-react";

export function PaymentStatusBadge({ status }) {
  const s = String(status || "").toUpperCase();
  if (s === "SUCCESS" || s === "COMPLETED") {
    return (
      <span className="pg-badge pg-badge-success">
        <CheckCircle2 size={12} />
        SUCCESS
      </span>
    );
  }
  if (s === "PENDING") {
    return (
      <span className="pg-badge pg-badge-warning">
        <Clock3 size={12} />
        PENDING
      </span>
    );
  }
  if (s === "HELD" || s === "BLOCKED") {
    return (
      <span className="pg-badge pg-badge-danger">
        <ShieldAlert size={12} />
        {s}
      </span>
    );
  }
  return (
    <span className="pg-badge pg-badge-neutral">
      <XCircle size={12} />
      {s || "UNKNOWN"}
    </span>
  );
}

export function DecisionBadge({ decision }) {
  const d = String(decision || "").toUpperCase();
  if (d === "ALLOW") {
    return <span className="pg-badge pg-badge-success">ALLOW</span>;
  }
  if (d === "VERIFY") {
    return <span className="pg-badge pg-badge-warning">VERIFY</span>;
  }
  if (d === "HOLD" || d === "BLOCK") {
    return <span className="pg-badge pg-badge-danger">{d}</span>;
  }
  return <span className="pg-badge pg-badge-neutral">{d || "N/A"}</span>;
}

export function RiskScoreBadge({ score }) {
  if (score === null || score === undefined || Number.isNaN(Number(score))) {
    return <span className="pg-badge pg-badge-neutral">N/A</span>;
  }
  const num = Number(score);
  const cls =
    num <= 30
      ? "pg-badge-success"
      : num <= 70
      ? "pg-badge-warning"
      : "pg-badge-danger";
  return <span className={`pg-badge ${cls}`}>{num.toFixed(1)} / 100</span>;
}

export function IntegrityBadge({ status }) {
  const s = String(status || "").toUpperCase();
  if (s === "VALID" || s === "NO TAMPER") {
    return (
      <span className="pg-badge pg-badge-success">
        <ShieldCheck size={12} />
        VALID
      </span>
    );
  }
  if (s === "TAMPERED" || s === "TAMPER DETECTED") {
    return (
      <span className="pg-badge pg-badge-danger">
        <AlertTriangle size={12} />
        TAMPERED
      </span>
    );
  }
  return (
    <span className="pg-badge pg-badge-neutral">
      <ShieldOff size={12} />
      {s === "NOT_APPLICABLE" ? "N/A (NOT COMPLETED)" : s || "UNCHECKED"}
    </span>
  );
}

export function SeverityBadge({ severity }) {
  const s = String(severity || "").toUpperCase();
  if (s === "CRITICAL" || s === "HIGH") {
    return <span className="pg-badge pg-badge-danger">{s}</span>;
  }
  if (s === "MEDIUM") {
    return <span className="pg-badge pg-badge-warning">{s}</span>;
  }
  if (s === "LOW") {
    return <span className="pg-badge pg-badge-info">{s}</span>;
  }
  return <span className="pg-badge pg-badge-neutral">{s || "NONE"}</span>;
}
