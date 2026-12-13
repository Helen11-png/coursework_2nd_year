import { Routes, Route } from "react-router";

import LoginPage from "./pages/LoginPage.jsx";
import ProtectedLayout from "./components/ProtectedLayout.jsx";
import RoleRoute from "./components/RoleRoute.jsx";

import HomePage from "./pages/HomePage.jsx";
import TemplatesPage from "./pages/TemplatesPage.jsx";
import ClientsPage from "./pages/ClientsPage.jsx";
import SegmentsPage from "./pages/SegmentsPage.jsx";
import CampaignsPage from "./pages/CampaignsPage.jsx";
import DeliveryLogPage from "./pages/DeliveryLogPage.jsx";
import AnalyticsPage from "./pages/AnalyticsPage.jsx";

import "./App.css";

function App() {
  return (
    <Routes>
      {/* Страница входа */}
      <Route path="/login" element={<LoginPage />} />

      {/* Все авторизованные пользователи */}
      <Route element={<ProtectedLayout />}>
        <Route path="/" element={<HomePage />} />

        <Route path="/analytics" element={<AnalyticsPage />} />

        {/* Администратор и маркетолог */}
        <Route element={<RoleRoute allowedRoles={["ADMIN", "MARKETER"]} />}>
          <Route path="/templates" element={<TemplatesPage />} />

          <Route path="/clients" element={<ClientsPage />} />

          <Route path="/segments" element={<SegmentsPage />} />

          <Route path="/campaigns" element={<CampaignsPage />} />
        </Route>

        {/* Администратор и аналитик */}
        <Route element={<RoleRoute allowedRoles={["ADMIN", "ANALYST"]} />}>
          <Route path="/delivery-log" element={<DeliveryLogPage />} />
        </Route>
      </Route>
    </Routes>
  );
}

export default App;
