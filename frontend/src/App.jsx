import { Routes, Route } from "react-router";

import LoginPage from "./pages/LoginPage.jsx";
import ProtectedLayout from "./components/ProtectedLayout.jsx";

import HomePage from "./pages/HomePage.jsx";
import TemplatesPage from "./pages/TemplatesPage.jsx";
import CampaignsPage from "./pages/CampaignsPage.jsx";
import DeliveryLogPage from "./pages/DeliveryLogPage.jsx";
import ClientsPage from "./pages/ClientsPage.jsx";
import SegmentsPage from "./pages/SegmentsPage.jsx";
import AnalyticsPage from "./pages/AnalyticsPage.jsx";

import "./App.css";

function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />

      {/* Страницы с авторизацией */}
      <Route element={<ProtectedLayout />}>
        <Route path="/" element={<HomePage />} />
        <Route path="/templates" element={<TemplatesPage />} />
        <Route path="/clients" element={<ClientsPage />} />
        <Route path="/segments" element={<SegmentsPage />} />
        <Route path="/campaigns" element={<CampaignsPage />} />
        <Route path="/delivery-log" element={<DeliveryLogPage />} />
        <Route path="/analytics" element={<AnalyticsPage />} />
      </Route>
    </Routes>
  );
}

export default App;
