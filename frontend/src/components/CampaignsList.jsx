import { useEffect, useState } from "react";
import { getCampaigns } from "../api/campaignsApi.js";

import "../styles/campaigns-list.css";

const STATUS_LABELS = {
  SCHEDULED: "Запланирована",
  PROCESSING: "Выполняется",
  FINISHED: "Завершена",
  FAILED: "Ошибка",
};

// Преобразуем дату сервера в понятный формат
function formatDate(value) {
  if (!value) {
    return "Ближайший запуск";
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

function CampaignsList({ refreshKey }) {
  // Данные кампаний
  const [campaigns, setCampaigns] = useState(null);

  // Загрузка и ошибки
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  // Дополнительный ключ для обновления вручную
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;

    async function loadCampaigns() {
      setLoading(true);
      setError("");

      try {
        const data = await getCampaigns();

        if (!Array.isArray(data)) {
          throw new Error("Сервер вернул неверный формат списка кампаний.");
        }

        if (!cancelled) {
          setCampaigns(data);
        }
      } catch (err) {
        if (!cancelled) {
          setError(err.message || "Не удалось загрузить кампании.");
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    }

    loadCampaigns();

    return () => {
      cancelled = true;
    };
  }, [refreshKey, reloadKey]);

  function handleRefresh() {
    setReloadKey((current) => current + 1);
  }

  return (
    <section
      className="campaigns-list-panel"
      aria-labelledby="campaigns-list-title"
    >
      <div className="campaigns-list-header">
        <div>
          <h2 id="campaigns-list-title">Созданные кампании</h2>

          {campaigns !== null && !error && <p>Всего: {campaigns.length}</p>}
        </div>

        <button
          type="button"
          className="campaigns-list-refresh"
          onClick={handleRefresh}
          disabled={loading}
        >
          {loading ? "Обновляем..." : "Обновить список"}
        </button>
      </div>

      {loading && campaigns === null && (
        <p className="campaigns-list-message">Загружаем кампании...</p>
      )}

      {error && (
        <p className="campaigns-list-message campaigns-list-error" role="alert">
          {error}
        </p>
      )}

      {!loading && !error && campaigns?.length === 0 && (
        <p className="campaigns-list-message">
          Кампаний пока нет. Нажмите «Создать кампанию» вверху страницы.
        </p>
      )}

      {!error && campaigns !== null && campaigns.length > 0 && (
        <div className="campaigns-list-table-scroll">
          <table className="campaigns-list-table">
            <thead>
              <tr>
                <th scope="col">ID</th>
                <th scope="col">Название</th>
                <th scope="col">Шаблон</th>
                <th scope="col">Сегмент</th>
                <th scope="col">Запланировано</th>
                <th scope="col">Статус</th>
                <th scope="col">Доставка</th>
              </tr>
            </thead>

            <tbody>
              {campaigns.map((campaign) => (
                <tr key={campaign.id}>
                  <td>{campaign.id}</td>

                  <td className="campaigns-list-name">{campaign.name}</td>

                  <td>{campaign.templateName || "—"}</td>

                  <td>{campaign.segmentName || "—"}</td>

                  <td className="campaigns-list-date">
                    {formatDate(campaign.scheduledAt)}
                  </td>

                  <td>
                    <span
                      className={
                        "campaigns-list-status " +
                        "campaigns-list-status--" +
                        (STATUS_LABELS[campaign.status]
                          ? campaign.status.toLowerCase()
                          : "unknown")
                      }
                    >
                      {STATUS_LABELS[campaign.status] || campaign.status || "—"}
                    </span>
                  </td>

                  <td>
                    <div className="campaigns-list-counts">
                      <span>В очереди: {campaign.queuedCount ?? 0}</span>

                      <span>Отправлено: {campaign.sentCount ?? 0}</span>

                      <span>Ошибок: {campaign.failedCount ?? 0}</span>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}

export default CampaignsList;
