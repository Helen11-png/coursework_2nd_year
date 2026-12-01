import { Navigate, Outlet, useLocation } from "react-router";

import Header from "./Header.jsx";
import Sidebar from "./Sidebar.jsx";

// Разделы приложения и роли, которым они доступны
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
    name: "Кампании",
    path: "/campaigns",
    roles: ["ADMIN", "MARKETER"],
  },
  {
    name: "Журнал доставки",
    path: "/delivery-log",
    roles: ["ADMIN", "ANALYST"],
  },
  {
    name: "Клиенты",
    path: "/clients",
    roles: ["ADMIN", "MARKETER"],
  },
];

function AppLayout({ user }) {
  const location = useLocation();

  // Роль пользователя, полученная с сервера
  const role = user?.role;

  // Проверяем, известна ли нам эта роль
  if (!["ADMIN", "MARKETER", "ANALYST"].includes(role)) {
    return <p role="alert">Неизвестная роль пользователя.</p>;
  }

  // Оставляем в меню только доступные разделы
  const visibleMenuItems = menuItems.filter((item) =>
    item.roles.includes(role),
  );

  // Определяем текущую страницу
  const currentPage = menuItems.find((item) => item.path === location.pathname);

  // Запрещаем открывать недоступную страницу по адресу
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
