import { useContext } from "react";
import { Navigate, Outlet } from "react-router";

import { CurrentUserContext } from "../context/CurrentUserContext.js";

function RoleRoute({ allowedRoles }) {
  // Получаем текущего пользователя
  const user = useContext(CurrentUserContext);

  // Если пользователь не авторизован
  if (!user) {
    return <Navigate to="/login" replace />;
  }

  // Проверяем, разрешена ли его роль
  if (!allowedRoles.includes(user.role)) {
    return <Navigate to="/" replace />;
  }

  // Если роль подходит, показываем страницу
  return <Outlet />;
}

export default RoleRoute;
