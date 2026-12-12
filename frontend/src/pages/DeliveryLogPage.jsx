import { useEffect, useState } from "react";

import { getCampaigns } from "../api/campaignsApi.js";
import { getDeliveryLog } from "../api/deliveryLogApi.js";

import "../styles/delivery-log.css";

const PAGE_SIZE = 20;

// Названия статусов доставки
const STATUS_LABELS = {
  QUEUED: "В очереди",
  SENT: "Отправлено",
  FAILED: "Ошибка",
};

// Форматируем дату для таблицы
function formatDate(value) {
  if (!value) {
    return "—";
  }

  const date = new Date(value);

  if (Number.isNaN(date.getTime())) {
    return "—";
  }

  return date.toLocaleString("ru-RU", {
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

function DeliveryLogPage() {
  // Кампании для фильтра
  const [campaigns, setCampaigns] = useState([]);
  const [campaignsLoading, setCampaignsLoading] = useState(true);
  const [campaignsError, setCampaignsError] = useState("");

  // Фильтры
  const [campaignId, setCampaignId] = useState("");
  const [status, setStatus] = useState("");

  // Номер страницы
  const [page, setPage] = useState(0);

  // Ответ сервера
  const [result, setResult] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  // Ключ для ручного обновления
  const [reloadKey, setReloadKey] = useState(0);

  // Загружаем кампании
  useEffect(() => {
    let cancelled = false;

    async function loadCampaigns() {
      try {
        const data = await getCampaigns();

        if (!Array.isArray(data)) {
          throw new Error("Неверный формат списка кампаний.");
        }

        if (!cancelled) {
          setCampaigns(data);
          setCampaignsError("");
        }
      } catch (err) {
        if (!cancelled) {
          setCampaignsError(err.message || "Не удалось загрузить кампании.");
        }
      } finally {
        if (!cancelled) {
          setCampaignsLoading(false);
        }
      }
    }

    loadCampaigns();

    return () => {
      cancelled = true;
    };
  }, []);

  // Загружаем записи доставки
  useEffect(() => {
    let cancelled = false;

    async function loadLog() {
      setLoading(true);
      setError("");

      try {
        const data = await getDeliveryLog({
          campaignId,
          status,
          page,
          size: PAGE_SIZE,
        });

        if (!Array.isArray(data.items)) {
          throw new Error("Неверный формат журнала доставки.");
        }

        if (!cancelled) {
          setResult(data);
        }
      } catch (err) {
        if (!cancelled) {
          setError(err.message || "Не удалось загрузить журнал доставки.");
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    }

    loadLog();

    return () => {
      cancelled = true;
    };
  }, [campaignId, status, page, reloadKey]);

  // Меняем выбранную кампанию
  function handleCampaignChange(event) {
    setCampaignId(event.target.value);
    setPage(0);
  }

  // Меняем статус
  function handleStatusChange(event) {
    setStatus(event.target.value);
    setPage(0);
  }

  // Повторно запрашиваем записи
  function handleRefresh() {
    setReloadKey((current) => current + 1);
  }

  const items = result?.items ?? [];
  const totalPages = result?.totalPages ?? 0;

  return (
    <main className="delivery-page">
      <header className="delivery-page-header">
        <h1>Журнал доставки</h1>
      </header>

      <section
        className="delivery-panel"
        aria-labelledby="delivery-panel-title"
      >
        {/* Заголовок карточки */}
        <div className="delivery-panel-heading">
          <h2 id="delivery-panel-title">История отправок</h2>

          {!loading && !error && result && (
            <span className="delivery-api-label">
              Всего записей: {result.totalElements}
            </span>
          )}
        </div>

        {/* Фильтры */}
        <div className="delivery-toolbar">
          <div className="delivery-filter">
            <label htmlFor="delivery-campaign">Кампания</label>

            <select
              id="delivery-campaign"
              value={campaignId}
              onChange={handleCampaignChange}
              disabled={campaignsLoading || Boolean(campaignsError)}
            >
              <option value="">Все кампании</option>

              {campaigns.map((campaign) => (
                <option key={campaign.id} value={campaign.id}>
                  {campaign.name} (№{campaign.id})
                </option>
              ))}
            </select>
          </div>

          <div className="delivery-filter">
            <label htmlFor="delivery-status">Статус</label>

            <select
              id="delivery-status"
              value={status}
              onChange={handleStatusChange}
            >
              <option value="">Все статусы</option>
              <option value="QUEUED">В очереди</option>
              <option value="SENT">Отправлено</option>
              <option value="FAILED">Ошибка</option>
            </select>
          </div>

          <button
            type="button"
            className="delivery-refresh-button"
            onClick={handleRefresh}
            disabled={loading}
          >
            {loading ? "Обновляем..." : "Обновить"}
          </button>
        </div>

        {campaignsError && (
          <p className="delivery-filter-error" role="alert">
            Ошибка загрузки кампаний: {campaignsError}
          </p>
        )}

        {/* Обозначения статусов */}
        <div className="delivery-status-legend">
          <span className="delivery-legend-title">Статусы доставки:</span>

          <div className="delivery-legend-items">
            <span className="delivery-status delivery-status--queued">
              <span className="delivery-status-dot" />В очереди
            </span>

            <span className="delivery-status delivery-status--sent">
              <span className="delivery-status-dot" />
              Отправлено
            </span>

            <span className="delivery-status delivery-status--failed">
              <span className="delivery-status-dot" />
              Ошибка
            </span>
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
              {loading && (
                <tr>
                  <td colSpan={6} className="delivery-empty-cell">
                    <div className="delivery-empty">
                      <p>Загружаем журнал доставки...</p>
                    </div>
                  </td>
                </tr>
              )}

              {!loading && error && (
                <tr>
                  <td colSpan={6} className="delivery-empty-cell">
                    <div className="delivery-empty">
                      <h3>Ошибка загрузки</h3>
                      <p role="alert">{error}</p>
                    </div>
                  </td>
                </tr>
              )}

              {!loading && !error && items.length === 0 && (
                <tr>
                  <td colSpan={6} className="delivery-empty-cell">
                    <div className="delivery-empty">
                      <div className="delivery-empty-icon">✉</div>

                      <h3>Нет записей доставки</h3>

                      <p>
                        Записи появятся после начала обработки запланированных
                        кампаний.
                      </p>
                    </div>
                  </td>
                </tr>
              )}

              {!loading &&
                !error &&
                items.map((item) => (
                  <tr key={item.id}>
                    <td>{item.campaignName || "—"}</td>

                    <td>{item.email || "—"}</td>

                    <td>
                      <span
                        className={
                          "delivery-status " +
                          "delivery-status--" +
                          (STATUS_LABELS[item.status]
                            ? item.status.toLowerCase()
                            : "unknown")
                        }
                      >
                        <span className="delivery-status-dot" />

                        {STATUS_LABELS[item.status] || item.status || "—"}
                      </span>
                    </td>

                    <td>{item.attemptCount ?? 0}</td>

                    <td>{formatDate(item.sentAt)}</td>

                    <td className="delivery-error-text">
                      {item.lastError || "—"}
                    </td>
                  </tr>
                ))}
            </tbody>
          </table>
        </div>

        {/* Переход между страницами */}
        {!loading && !error && totalPages > 1 && (
          <div className="delivery-pagination">
            <button
              type="button"
              disabled={page === 0}
              onClick={() => setPage((current) => current - 1)}
            >
              Назад
            </button>

            <span>
              Страница {page + 1} из {totalPages}
            </span>

            <button
              type="button"
              disabled={page + 1 >= totalPages}
              onClick={() => setPage((current) => current + 1)}
            >
              Далее
            </button>
          </div>
        )}
      </section>
    </main>
  );
}

export default DeliveryLogPage;
