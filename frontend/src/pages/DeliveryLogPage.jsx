import "../styles/delivery-log.css";

// Статусы из требования FR-15
const deliveryStatuses = [
  {
    code: "QUEUED",
    label: "В очереди",
    description: "Письмо ожидает отправки",
    style: "queued",
  },
  {
    code: "SENT",
    label: "Отправлено",
    description: "Письмо успешно отправлено",
    style: "sent",
  },
  {
    code: "FAILED",
    label: "Ошибка",
    description: "Отправка завершилась ошибкой",
    style: "failed",
  },
];

function DeliveryLogPage() {
  return (
    <main className="delivery-page">
      {/* Заголовок страницы */}
      <header className="delivery-page-header">
        <h1>Журнал доставки</h1>
      </header>

      {/* Основная карточка */}
      <section
        className="delivery-panel"
        aria-labelledby="delivery-panel-title"
      >
        <div className="delivery-panel-heading">
          <h2 id="delivery-panel-title">История отправок</h2>

          <span className="delivery-api-label">Ожидается API</span>
        </div>

        {/* Выбор кампании */}
        <div className="delivery-toolbar">
          <div className="delivery-filter">
            <label htmlFor="delivery-campaign">Кампания</label>

            <select
              id="delivery-campaign"
              value=""
              disabled
              onChange={() => {}}
            >
              <option value="">Кампании пока недоступны</option>
            </select>
          </div>
        </div>

        {/* Обозначения статусов */}
        <div className="delivery-status-legend">
          <span className="delivery-legend-title">Возможные статусы:</span>

          <div className="delivery-legend-items">
            {deliveryStatuses.map((status) => (
              <span
                key={status.code}
                className={`delivery-status delivery-status--${status.style}`}
                title={status.description}
              >
                <span className="delivery-status-dot" />
                {status.label}
              </span>
            ))}
          </div>
        </div>

        {/* Таблица журнала */}
        <div className="delivery-table-container">
          <table className="delivery-table">
            <thead>
              <tr>
                <th scope="col">Кампания</th>
                <th scope="col">Получатель</th>
                <th scope="col">Статус</th>
                <th scope="col">Попытки</th>
                <th scope="col">Время отправки</th>
                <th scope="col">Последняя ошибка</th>
              </tr>
            </thead>

            <tbody>
              <tr>
                <td colSpan={6} className="delivery-empty-cell">
                  <div className="delivery-empty">
                    <div className="delivery-empty-icon">✉</div>

                    <h3>История отправок пока недоступна</h3>

                    <p>
                      После подключения серверного API здесь появятся записи о
                      доставке писем по кампаниям.
                    </p>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </main>
  );
}

export default DeliveryLogPage;
