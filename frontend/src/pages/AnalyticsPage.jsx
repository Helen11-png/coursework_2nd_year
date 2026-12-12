import { useEffect, useState } from "react";

import HomeKpi from "../components/HomeKpi.jsx";
import CampaignReport from "../components/CampaignReport.jsx";
import { getCampaigns } from "../api/campaignsApi.js";

import "../styles/analytics.css";

function AnalyticsPage() {
  // Список кампаний из базы данных
  const [campaigns, setCampaigns] = useState([]);

  // Кампания, выбранная для отчёта
  const [campaignId, setCampaignId] = useState("");

  // Загрузка и ошибка
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  // Ключ обновления отчёта
  const [refreshKey, setRefreshKey] = useState(0);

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
  }, []);

  function handleCampaignChange(event) {
    setCampaignId(event.target.value);
  }

  function handleRefreshReport() {
    setRefreshKey((current) => current + 1);
  }

  return (
    <main className="analytics-page">
      {/* Только заголовок, без лишних описаний */}
      <header className="analytics-header">
        <h1>Аналитика</h1>
      </header>

      {/* Общая статистика всех рассылок */}
      <HomeKpi />

      {/* Подробный отчёт по одной кампании */}
      <section
        className="analytics-panel"
        aria-labelledby="analytics-panel-title"
      >
        <div className="analytics-panel-heading">
          <h2 id="analytics-panel-title">Подробная аналитика</h2>

          <p>Выберите кампанию, чтобы посмотреть результаты её отправки.</p>
        </div>

        {/* Выбор кампании */}
        <div className="analytics-controls">
          <div className="analytics-field">
            <label htmlFor="analytics-campaign">Кампания</label>

            <select
              id="analytics-campaign"
              value={campaignId}
              onChange={handleCampaignChange}
              disabled={loading || Boolean(error)}
            >
              <option value="">Выберите кампанию</option>

              {campaigns.map((campaign) => (
                <option key={campaign.id} value={campaign.id}>
                  {campaign.name} (№{campaign.id})
                </option>
              ))}
            </select>
          </div>

          <button
            type="button"
            className="analytics-refresh"
            onClick={handleRefreshReport}
            disabled={!campaignId}
          >
            Обновить отчёт
          </button>
        </div>

        {/* Сообщения загрузки */}
        {loading && (
          <p className="analytics-message" role="status">
            Загружаем кампании...
          </p>
        )}

        {error && (
          <p className="analytics-error" role="alert">
            {error}
          </p>
        )}

        {!loading && !error && campaigns.length === 0 && (
          <p className="analytics-message">
            Кампаний пока нет. Создайте первую рассылку в разделе «Кампании».
          </p>
        )}

        {/* Пока не выбрана конкретная кампания */}
        {!campaignId && !loading && !error && campaigns.length > 0 && (
          <div className="analytics-empty">
            <h3>Выберите кампанию</h3>

            <p>
              Здесь появятся показатели доставки, успешность рассылки и экспорт
              CSV.
            </p>
          </div>
        )}

        {/* Отчёт с настоящими данными */}
        {campaignId && (
          <div className="analytics-report">
            <CampaignReport campaignId={campaignId} refreshKey={refreshKey} />
          </div>
        )}
      </section>
    </main>
  );
}

export default AnalyticsPage;
