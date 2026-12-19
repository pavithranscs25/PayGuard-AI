import { BrowserRouter, Routes, Route, Navigate } from "react-router-dom";
import Login from "./pages/Login";
import Register from "./pages/Register";
import Dashboard from "./pages/Dashboard";
import Payment from "./pages/Payment";
import History from "./pages/History";
import IntegrityEngine from "./pages/IntegrityEngine";
import TransactionDetails from "./pages/TransactionDetails";
import FraudDetection from "./pages/FraudDetection";
import FraudAlerts from "./pages/FraudAlerts";
import Profile from "./pages/Profile";
import Settings from "./pages/Settings";

function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/" element={<Login />} />
        <Route path="/login" element={<Login />} />
        <Route path="/register" element={<Register />} />
        <Route path="/dashboard" element={<Dashboard />} />
        <Route path="/payment" element={<Payment />} />
        <Route path="/history" element={<History />} />
        <Route path="/transaction/:transactionId" element={<TransactionDetails />} />
        <Route path="/fraud-detection" element={<FraudDetection />} />
        <Route path="/alerts" element={<FraudAlerts />} />
        <Route path="/integrity" element={<IntegrityEngine />} />
        <Route path="/profile" element={<Profile />} />
        <Route path="/settings" element={<Settings />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </BrowserRouter>
  );
}

export default App;
