import { useEffect, useState } from "react";

import { getCampaignReport } from "../api/reportsApi.js";

import "../styles/campaign-report.css";

// Переводим статусы кампании
const STATUS_NAMES = {
  SCHEDULED: "Запланирована",
  PROCESSING: "Выполняется",
  FINISHED: "Завершена",
  FAILED: "Ошибка",
};

// Форматируем числовые показатели
function formatNumber(value) {
  return Number(value ?? 0).toLocaleString("ru-RU");
}

function CampaignReport({ campaignId, refreshKey }) {
  // Данные отчёта
  const [report, setReport] = useState(null);

  // Состояния загрузки и ошибки
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");

  // Получаем отчёт при выборе кампании
  useEffect(() => {
    if (!campaignId) {
      return;
    }

    let cancelled = false;

    async function loadReport() {
      setLoading(true);
      setError("");

      try {
        const data = await getCampaignReport(campaignId);

        if (!cancelled) {
          setReport(data);
        }
      } catch (err) {
        if (!cancelled) {
          setError(err.message || "Не удалось получить отчёт.");
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    }

    loadReport();

    return () => {
      cancelled = true;
    };
  }, [campaignId, refreshKey]);

  // Пока кампания не выбрана
  if (!campaignId) {
    return (
      <section className="delivery-report">
        <h2>Отчёт по кампании</h2>

        <p className="delivery-report-message">
          Выберите кампанию в фильтре выше, чтобы посмотреть её статистику.
        </p>
      </section>
    );
  }

  return (
    <section
      className="delivery-report"
      aria-labelledby="delivery-report-title"
    >
      <div className="delivery-report-header">
        <div>
          <h2 id="delivery-report-title">Отчёт по кампании</h2>

          <p>Статистика отправки писем</p>
        </div>

        <span className="delivery-report-id">Кампания №{campaignId}</span>
      </div>

      {loading && (
        <p className="delivery-report-message" role="status">
          Загружаем отчёт...
        </p>
      )}

      {!loading && error && (
        <p className="delivery-report-error" role="alert">
          {error}
        </p>
      )}

      {!loading && !error && report && (
        <>
          <div className="delivery-report-info">
            <strong>{report.campaignName}</strong>

            <span>{STATUS_NAMES[report.status] || report.status}</span>
          </div>

          {/* Основные показатели */}
          <div className="delivery-report-stats">
            <div className="delivery-report-stat">
              <span>Отправлено</span>

              <strong>{formatNumber(report.sent)}</strong>
            </div>

            <div className="delivery-report-stat">
              <span>Ошибок</span>

              <strong>{formatNumber(report.failed)}</strong>
            </div>

            <div className="delivery-report-stat">
              <span>В очереди</span>

              <strong>{formatNumber(report.queued)}</strong>
            </div>

            <div className="delivery-report-stat">
              <span>Успешность</span>

              <strong>
                {report.successRate === null || report.successRate === undefined
                  ? "—"
                  : `${Number(report.successRate).toLocaleString("ru-RU", {
                      maximumFractionDigits: 1,
                    })}%`}
              </strong>
            </div>
          </div>

          {/* Дополнительные показатели */}
          <div className="delivery-report-details">
            <p>
              Клиентов в сегменте:{" "}
              <strong>{formatNumber(report.segmentSize)}</strong>
            </p>

            <p>
              Не включено в очередь из-за ограничений:{" "}
              <strong>{formatNumber(report.skippedWithoutConsent)}</strong>
            </p>

            <p>
              Поставлено в очередь всего:{" "}
              <strong>{formatNumber(report.queuedTotal)}</strong>
            </p>

            <p>
              Без согласия поставлено в очередь:{" "}
              <strong>{formatNumber(report.queuedWithoutConsent)}</strong>
            </p>

            <p>
              Целевой показатель успешности:{" "}
              <strong>{report.kpiThreshold}%</strong>
            </p>

            <p>
              Достигнут ли показатель:{" "}
              <strong>
                {report.successRate == null
                  ? "Пока нет итогов"
                  : report.kpiReached
                    ? "Да"
                    : "Нет"}
              </strong>
            </p>
          </div>

          <div className="delivery-report-footer">
            <p>
              {report.successRate == null
                ? "Кампания ещё не имеет итоговых результатов отправки."
                : "Показатели рассчитаны по данным сервера."}
            </p>

            <a
              className="delivery-report-export"
              href={`/api/reports/campaigns/${campaignId}/export`}
              download
            >
              Скачать CSV
            </a>
          </div>
        </>
      )}
    </section>
  );
}

export default CampaignReport;
