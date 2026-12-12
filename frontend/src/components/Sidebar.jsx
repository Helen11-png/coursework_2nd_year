import { NavLink } from "react-router";

function Sidebar({ menuItems }) {
  // Добавляем аналитику, если её ещё нет
  // в общем списке пунктов меню.
  const navigationItems = menuItems.some((item) => item.path === "/analytics")
    ? menuItems
    : [
        ...menuItems,
        {
          path: "/analytics",
          name: "Аналитика",
        },
      ];

  return (
    <aside className="sidebar">
      <div className="sidebar-brand">
        Конструктор
        <br />
        рассылок
      </div>

      <nav aria-label="Главное меню">
        {navigationItems.map((item) => (
          <NavLink
            key={item.path}
            to={item.path}
            end={item.path === "/"}
            className={({ isActive }) =>
              `menu-item ${isActive ? "active" : ""}`
            }
          >
            {item.name}
          </NavLink>
        ))}
      </nav>
    </aside>
  );
}

export default Sidebar;
