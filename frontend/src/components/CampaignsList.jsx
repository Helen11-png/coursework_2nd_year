import { useEffect, useRef, useState } from "react";

import { getCampaigns, getCampaignPreview } from "../api/campaignsApi.js";

import "../styles/campaigns-list.css";
import "../styles/campaign-preview.css";

// Статусы кампаний
const STATUS_LABELS = {
  SCHEDULED: "Запланирована",
  PROCESSING: "Выполняется",
  FINISHED: "Завершена",
  FAILED: "Ошибка",
};

// Форматируем дату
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
  // Данные списка кампаний
  const [campaigns, setCampaigns] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  // Повторная загрузка списка
  const [reloadKey, setReloadKey] = useState(0);

  // Модальное окно предпросмотра
  const previewDialogRef = useRef(null);

  // Номер запроса для защиты от устаревших ответов
  const previewRequestRef = useRef(0);

  // Выбранная кампания и её HTML
  const [selectedCampaignId, setSelectedCampaignId] = useState(null);

  const [preview, setPreview] = useState(null);
  const [previewLoading, setPreviewLoading] = useState(false);

  const [previewError, setPreviewError] = useState("");

  // Загружаем список кампаний
  useEffect(() => {
    let cancelled = false;

    async function loadCampaigns() {
      setLoading(true);
      setError("");

      try {
        const data = await getCampaigns();

        if (!Array.isArray(data)) {
          throw new Error("Неверный формат списка кампаний.");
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

  // Кнопка обновления списка
  function handleRefresh() {
    setReloadKey((current) => current + 1);
  }

  // Открываем предпросмотр выбранной кампании
  async function handlePreview(campaignId) {
    const requestId = ++previewRequestRef.current;

    setSelectedCampaignId(campaignId);
    setPreview(null);
    setPreviewError("");
    setPreviewLoading(true);

    if (previewDialogRef.current && !previewDialogRef.current.open) {
      previewDialogRef.current.showModal();
    }

    try {
      // Получаем именно сохранённую версию шаблона
      const data = await getCampaignPreview(campaignId);

      if (typeof data?.htmlBody !== "string") {
        throw new Error("Сервер не вернул HTML письма.");
      }

      // Не принимаем ответ от устаревшего запроса
      if (requestId !== previewRequestRef.current) {
        return;
      }

      setPreview(data);
    } catch (err) {
      if (requestId !== previewRequestRef.current) {
        return;
      }

      setPreviewError(err.message || "Не удалось загрузить предпросмотр.");
    } finally {
      if (requestId === previewRequestRef.current) {
        setPreviewLoading(false);
      }
    }
  }

  // Закрываем окно
  function closePreview() {
    previewDialogRef.current?.close();
  }

  // Срабатывает при закрытии крестиком или Esc
  function handleDialogClose() {
    previewRequestRef.current += 1;

    setSelectedCampaignId(null);
    setPreview(null);
    setPreviewError("");
    setPreviewLoading(false);
  }

  return (
    <section
      className="campaigns-list-panel"
      aria-labelledby="campaigns-list-title"
    >
      {/* Заголовок списка */}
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

      {/* Загрузка */}
      {loading && campaigns === null && (
        <p className="campaigns-list-message">Загружаем кампании...</p>
      )}

      {/* Ошибка */}
      {error && (
        <p className="campaigns-list-message campaigns-list-error" role="alert">
          {error}
        </p>
      )}

      {/* Пустой список */}
      {!loading && !error && campaigns?.length === 0 && (
        <p className="campaigns-list-message">
          Кампаний пока нет. Нажмите «Создать кампанию» вверху страницы.
        </p>
      )}

      {/* Таблица кампаний */}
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
                <th scope="col">Письмо</th>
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

                  {/* Новая кнопка FR-05 */}
                  <td>
                    <button
                      type="button"
                      className="campaign-preview-open"
                      onClick={() => handlePreview(campaign.id)}
                    >
                      Предпросмотр
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {/* Модальное окно HTML-письма */}
      <dialog
        ref={previewDialogRef}
        className="campaign-preview-dialog"
        aria-labelledby="campaign-preview-title"
        onClose={handleDialogClose}
      >
        <div className="campaign-preview-header">
          <div>
            <h2 id="campaign-preview-title">Предпросмотр письма</h2>

            <p>Кампания №{selectedCampaignId}</p>
          </div>

          <button
            type="button"
            className="campaign-preview-close"
            onClick={closePreview}
            aria-label="Закрыть предпросмотр"
          >
            ×
          </button>
        </div>

        <div className="campaign-preview-content">
          {previewLoading && (
            <p role="status">Загружаем сохранённую версию письма...</p>
          )}

          {previewError && (
            <p className="campaign-preview-error" role="alert">
              {previewError}
            </p>
          )}

          {!previewLoading && preview && (
            <>
              <div className="campaign-preview-version">
                Зафиксированная версия шаблона:{" "}
                <strong>№{preview.templateVersionNo}</strong>
              </div>

              {/* Показываем HTML в изолированном iframe */}
              <iframe
                title={"Письмо кампании №" + selectedCampaignId}
                className="campaign-preview-frame"
                srcDoc={preview.htmlBody}
                sandbox=""
                referrerPolicy="no-referrer"
              />
            </>
          )}
        </div>
      </dialog>
    </section>
  );
}

export default CampaignsList;
