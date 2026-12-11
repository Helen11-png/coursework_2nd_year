import { useEffect, useState } from "react";
import { getTemplates } from "../api/templatesApi.js";
import { getSegments } from "../api/segmentsApi.js";
import "../styles/campaigns.css";

function CampaignsPage() {
  const [templates, setTemplates] = useState([]);
  const [segments, setSegments] = useState([]);

  const [templateId, setTemplateId] = useState("");
  const [segmentId, setSegmentId] = useState("");
  const [scheduledAt, setScheduledAt] = useState("");

  const [templatesLoading, setTemplatesLoading] = useState(true);
  const [segmentsLoading, setSegmentsLoading] = useState(true);

  const [templatesError, setTemplatesError] = useState("");
  const [segmentsError, setSegmentsError] = useState("");

  const [checkResult, setCheckResult] = useState(null);

  useEffect(() => {
    let cancelled = false;

    getTemplates()
      .then((data) => {
        if (!cancelled) {
          setTemplates(data);
          setTemplatesError("");
        }
      })
      .catch((error) => {
        if (!cancelled) {
          setTemplatesError(error.message || "Не удалось загрузить шаблоны.");
        }
      })
      .finally(() => {
        if (!cancelled) {
          setTemplatesLoading(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, []);

  useEffect(() => {
    let cancelled = false;

    getSegments()
      .then((data) => {
        if (!cancelled) {
          setSegments(data);
          setSegmentsError("");
        }
      })
      .catch((error) => {
        if (!cancelled) {
          setSegmentsError(error.message || "Не удалось загрузить сегменты.");
        }
      })
      .finally(() => {
        if (!cancelled) {
          setSegmentsLoading(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, []);

  function handleCheck(event) {
    event.preventDefault();

    if (!templateId) {
      setCheckResult({
        type: "error",
        message: "Сначала выберите шаблон письма.",
      });
      return;
    }

    if (!segmentId) {
      setCheckResult({
        type: "error",
        message: "Выберите сегмент клиентов.",
      });
      return;
    }

    if (!scheduledAt) {
      setCheckResult({
        type: "error",
        message: "Укажите дату и время отправки.",
      });
      return;
    }

    const selectedDate = new Date(scheduledAt);

    if (
      Number.isNaN(selectedDate.getTime()) ||
      selectedDate.getTime() <= Date.now()
    ) {
      setCheckResult({
        type: "error",
        message: "Дата и время отправки должны быть в будущем.",
      });
      return;
    }

    setCheckResult({
      type: "success",
      message: "Поля заполнены корректно.",
    });
  }

  return (
    <main className="campaigns-page">
      <header className="campaigns-header">
        <h1>Кампании</h1>
      </header>

      <section
        className="campaigns-panel"
        aria-labelledby="campaigns-form-title"
      >
        <div className="campaigns-panel-header">
          <h2 id="campaigns-form-title">Новая кампания</h2>
        </div>

        <form className="campaigns-form" onSubmit={handleCheck} noValidate>
          <div className="campaigns-step">
            <div className="campaigns-step-info">
              <span className="campaigns-step-number">01</span>

              <div>
                <h3>Шаблон письма</h3>
                <p>Выберите содержимое будущей рассылки</p>
              </div>
            </div>

            <div className="campaigns-step-field">
              <label htmlFor="campaign-template">Выберите шаблон</label>

              <select
                id="campaign-template"
                value={templateId}
                onChange={(event) => {
                  setTemplateId(event.target.value);
                  setCheckResult(null);
                }}
                disabled={
                  templatesLoading ||
                  Boolean(templatesError) ||
                  templates.length === 0
                }
              >
                <option value="">
                  {templatesLoading
                    ? "Загрузка шаблонов..."
                    : "Выберите шаблон письма"}
                </option>

                {templates.map((template) => (
                  <option key={template.id} value={template.id}>
                    {template.name}
                  </option>
                ))}
              </select>

              {templatesError && (
                <p className="campaigns-field-error" role="alert">
                  {templatesError}
                </p>
              )}

              {!templatesLoading &&
                !templatesError &&
                templates.length === 0 && (
                  <p className="campaigns-field-muted">
                    Пока нет доступных шаблонов.
                  </p>
                )}
            </div>
          </div>

          <div className="campaigns-step">
            <div className="campaigns-step-info">
              <span className="campaigns-step-number">02</span>

              <div>
                <h3>Получатели</h3>
                <p>Укажите сегмент клиентов</p>
              </div>
            </div>

            <div className="campaigns-step-field">
              <label htmlFor="campaign-segment">Сегмент клиентов</label>

              <select
                id="campaign-segment"
                value={segmentId}
                onChange={(event) => {
                  setSegmentId(event.target.value);
                  setCheckResult(null);
                }}
                disabled={
                  segmentsLoading ||
                  Boolean(segmentsError) ||
                  segments.length === 0
                }
              >
                <option value="">
                  {segmentsLoading
                    ? "Загрузка сегментов..."
                    : "Выберите сегмент"}
                </option>

                {segments.map((segment) => (
                  <option key={segment.id} value={segment.id}>
                    {segment.name}
                  </option>
                ))}
              </select>

              {segmentsError && (
                <p className="campaigns-field-error" role="alert">
                  {segmentsError}
                </p>
              )}

              {!segmentsLoading && !segmentsError && segments.length === 0 && (
                <p className="campaigns-field-muted">
                  Пока нет созданных сегментов.
                </p>
              )}
            </div>
          </div>

          <div className="campaigns-step">
            <div className="campaigns-step-info">
              <span className="campaigns-step-number">03</span>

              <div>
                <h3>Время отправки</h3>
                <p>Запланируйте запуск кампании</p>
              </div>
            </div>

            <div className="campaigns-step-field">
              <label htmlFor="campaign-date">Дата и время</label>

              <input
                id="campaign-date"
                type="datetime-local"
                value={scheduledAt}
                onChange={(event) => {
                  setScheduledAt(event.target.value);
                  setCheckResult(null);
                }}
              />
            </div>
          </div>

          <div className="campaigns-form-footer">
            <button type="submit" className="campaigns-check-button">
              Проверить данные
            </button>
          </div>

          {checkResult && (
            <div
              className={`campaigns-check-result campaigns-check-result--${checkResult.type}`}
              role="status"
              aria-live="polite"
            >
              {checkResult.message}
            </div>
          )}
        </form>
      </section>
    </main>
  );
}

export default CampaignsPage;
