import { Navigate, Outlet, useLocation } from "react-router";

import Header from "./Header.jsx";
import Sidebar from "./Sidebar.jsx";

// Разделы приложения и доступные роли
const menuItems = [
  {
    name: "Главная",
    path: "/",
    roles: ["ADMIN", "MARKETER", "ANALYST"],
  },
  {
    name: "Шаблоны",
    path: "/templates",
    roles: ["ADMIN", "MARKETER"],
  },
  {
    name: "Клиенты",
    path: "/clients",
    roles: ["ADMIN", "MARKETER"],
  },
  {
    name: "Сегменты",
    path: "/segments",
    roles: ["ADMIN", "MARKETER"],
  },
  {
    name: "Кампании",
    path: "/campaigns",
    roles: ["ADMIN", "MARKETER"],
  },
  {
    name: "Журнал доставки",
    path: "/delivery-log",
    roles: ["ADMIN", "ANALYST"],
  },
];

function AppLayout({ user }) {
  const location = useLocation();

  const role = user?.role;

  // Проверка известной роли
  if (!["ADMIN", "MARKETER", "ANALYST"].includes(role)) {
    return <p role="alert">Неизвестная роль пользователя.</p>;
  }

  // Доступные пользователю пункты меню
  const visibleMenuItems = menuItems.filter((item) =>
    item.roles.includes(role),
  );

  // Текущая страница
  const currentPage = menuItems.find((item) => item.path === location.pathname);

  // Проверка доступа к странице
  if (currentPage && !currentPage.roles.includes(role)) {
    return <Navigate to="/" replace />;
  }

  const pageTitle = currentPage?.name ?? "Страница";

  return (
    <div className="mailforge-app">
      <Header pageTitle={pageTitle} user={user} />

      <div className="app-layout">
        <Sidebar menuItems={visibleMenuItems} />

        <main className="main-content">
          <Outlet />
        </main>
      </div>
    </div>
  );
}

export default AppLayout;
