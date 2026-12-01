import { useState } from "react";
import { useNavigate } from "react-router";
import { logout } from "../api/authApi.js";

function Header({ pageTitle, user }) {
  const navigate = useNavigate();

  const [leaving, setLeaving] = useState(false);
  const [logoutError, setLogoutError] = useState("");

  const displayName = user?.fullName || user?.email || "Пользователь";
  const avatarLetter = displayName.charAt(0).toUpperCase();

  async function handleLogout() {
    setLeaving(true);
    setLogoutError("");

    try {
      await logout();
      navigate("/login", { replace: true });
    } catch (err) {
      setLogoutError(err.message || "Не удалось выйти.");
    } finally {
      setLeaving(false);
    }
  }

  return (
    <header className="topbar">
      <span className="topbar-title">MailForge / {pageTitle}</span>

      <div className="topbar-account">
        <span className="topbar-username">{displayName}</span>

        <span className="topbar-avatar" aria-hidden="true">
          {avatarLetter}
        </span>

        <button
          type="button"
          className="topbar-logout-button"
          onClick={handleLogout}
          disabled={leaving}
        >
          {leaving ? "Выходим..." : "Выйти"}
        </button>

        {logoutError && <span role="alert">{logoutError}</span>}
      </div>
    </header>
  );
}

export default Header;
