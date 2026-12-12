import { useEffect, useState } from "react";

import { getReportsSummary } from "../api/reportsApi.js";

import "../styles/home-kpi.css";

// Форматируем числовые показатели
function formatNumber(value) {
  if (value === null || value === undefined) {
    return "—";
  }

  return Number(value).toLocaleString("ru-RU");
}

function HomeKpi() {
  // Статистика с сервера
  const [summary, setSummary] = useState(null);

  // Состояния загрузки и ошибки
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  // Время последнего успешного обновления
  const [updatedAt, setUpdatedAt] = useState(null);

  // Повторная загрузка по кнопке
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;

    async function loadSummary() {
      setLoading(true);
      setError("");

      try {
        const data = await getReportsSummary();

        if (!data || typeof data !== "object") {
          throw new Error("Сервер вернул неверный формат статистики.");
        }

        if (!cancelled) {
          setSummary(data);
          setUpdatedAt(new Date());
        }
      } catch (err) {
        if (!cancelled) {
          setError(err.message || "Не удалось загрузить статистику.");
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    }

    loadSummary();

    return () => {
      cancelled = true;
    };
  }, [reloadKey]);

  function handleRefresh() {
    setReloadKey((current) => current + 1);
  }

  // Есть ли уже результаты отправки
  const hasResults =
    summary !== null &&
    Number(summary.sent || 0) + Number(summary.failed || 0) > 0;

  // Показатели карточек
  const indicators = summary
    ? [
        {
          label: "Всего кампаний",
          value: formatNumber(summary.campaigns),
        },
        {
          label: "Отправлено писем",
          value: formatNumber(summary.sent),
        },
        {
          label: "Ошибок доставки",
          value: formatNumber(summary.failed),
        },
        {
          label: "Успешность",
          value:
            hasResults && summary.successRate != null
              ? `${Number(summary.successRate).toLocaleString("ru-RU", {
                  maximumFractionDigits: 1,
                })}%`
              : "—",
        },
      ]
    : [];

  return (
    <section className="home-kpi" aria-labelledby="home-kpi-title">
      <div className="home-kpi-heading">
        <div>
          <h2 id="home-kpi-title">Статистика рассылок</h2>

          <p>Показатели по всем кампаниям MailForge</p>
        </div>

        <button
          type="button"
          className="home-kpi-refresh"
          onClick={handleRefresh}
          disabled={loading}
        >
          {loading ? "Обновляем..." : "Обновить"}
        </button>
      </div>

      {loading && !summary && (
        <p className="home-kpi-message" role="status">
          Загружаем статистику...
        </p>
      )}

      {error && (
        <p className="home-kpi-error" role="alert">
          {error}
        </p>
      )}

      {summary && (
        <>
          <div className="home-kpi-grid">
            {indicators.map((indicator) => (
              <div key={indicator.label} className="home-kpi-card">
                <span>{indicator.label}</span>

                <strong>{indicator.value}</strong>
              </div>
            ))}
          </div>

          <div className="home-kpi-details">
            <p>
              В очереди: <strong>{formatNumber(summary.queued)}</strong>
            </p>

            <p>
              Без согласия поставлено в очередь:{" "}
              <strong>{formatNumber(summary.queuedWithoutConsent)}</strong>
            </p>

            <p>
              Целевой показатель:{" "}
              <strong>{formatNumber(summary.kpiThreshold)}%</strong>
            </p>

            <p>
              KPI достигнут:{" "}
              <strong>
                {!hasResults
                  ? "Пока нет итогов"
                  : summary.kpiReached
                    ? "Да"
                    : "Нет"}
              </strong>
            </p>
          </div>

          {!hasResults && (
            <p className="home-kpi-note">
              Итоговых результатов отправки пока нет. Статистика обновится после
              обработки кампаний.
            </p>
          )}
        </>
      )}

      {updatedAt && (
        <p className="home-kpi-updated">
          Последнее обновление: {updatedAt.toLocaleTimeString("ru-RU")}
        </p>
      )}
    </section>
  );
}

export default HomeKpi;
