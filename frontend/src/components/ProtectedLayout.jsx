import { useEffect, useState } from "react";
import { Navigate } from "react-router";

import { getCurrentUser } from "../api/authApi.js";
import AppLayout from "./AppLayout.jsx";
import { CurrentUserContext } from "../context/CurrentUserContext.js";

function ProtectedLayout() {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let cancelled = false;

    getCurrentUser()
      .then((data) => {
        if (!cancelled) {
          setUser(data);
        }
      })
      .catch((err) => {
        if (cancelled) return;

        if (err.status !== 401) {
          setError(err.message || "Не удалось проверить вход.");
        }
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, []);

  if (loading) {
    return <p>Проверяем авторизацию...</p>;
  }

  if (error) {
    return <p role="alert">{error}</p>;
  }

  if (!user) {
    return <Navigate to="/login" replace />;
  }

  // Делаем данные пользователя доступными
  // всем вложенным страницам приложения.
  return (
    <CurrentUserContext.Provider value={user}>
      <AppLayout user={user} />
    </CurrentUserContext.Provider>
  );
}

export default ProtectedLayout;
