import { useEffect, useRef, useState } from "react";

import { getTemplates } from "../api/templatesApi.js";
import { getSegments } from "../api/segmentsApi.js";
import { createCampaign } from "../api/campaignsApi.js";

import CampaignsList from "../components/CampaignsList.jsx";

import "../styles/campaigns.css";
import "../styles/campaigns-modal.css";

function CampaignsPage() {
  // Данные с сервера
  const [templates, setTemplates] = useState([]);
  const [segments, setSegments] = useState([]);

  // Поля формы
  const [templateId, setTemplateId] = useState("");
  const [segmentId, setSegmentId] = useState("");
  const [scheduledAt, setScheduledAt] = useState("");

  // Загрузка данных
  const [templatesLoading, setTemplatesLoading] = useState(true);
  const [segmentsLoading, setSegmentsLoading] = useState(true);

  // Ошибки загрузки
  const [templatesError, setTemplatesError] = useState("");
  const [segmentsError, setSegmentsError] = useState("");

  // Создание кампании
  const [saving, setSaving] = useState(false);
  const [formError, setFormError] = useState("");
  const [successMessage, setSuccessMessage] = useState("");

  // Обновление списка кампаний
  const [campaignsRefreshKey, setCampaignsRefreshKey] = useState(0);

  // Ссылка на HTML-элемент dialog
  const dialogRef = useRef(null);

  // Получаем шаблоны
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

  // Получаем сегменты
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

  // Открываем модальное окно создания
  function openCreateDialog() {
    // Очищаем данные предыдущей формы
    setTemplateId("");
    setSegmentId("");
    setScheduledAt("");

    setFormError("");
    setSuccessMessage("");

    // Показываем окно поверх страницы
    if (dialogRef.current && !dialogRef.current.open) {
      dialogRef.current.showModal();
    }
  }

  // Закрываем модальное окно
  function closeCreateDialog() {
    if (saving) {
      return;
    }

    dialogRef.current?.close();
  }

  // Создаём кампанию
  async function handleCreateCampaign(event) {
    event.preventDefault();

    if (saving) {
      return;
    }

    setFormError("");

    // Проверка шаблона
    if (!templateId) {
      setFormError("Сначала выберите шаблон письма.");
      return;
    }

    // Проверка сегмента
    if (!segmentId) {
      setFormError("Выберите сегмент клиентов.");
      return;
    }

    // Проверка даты
    if (!scheduledAt) {
      setFormError("Укажите дату и время отправки.");
      return;
    }

    const selectedDate = new Date(scheduledAt);

    if (
      Number.isNaN(selectedDate.getTime()) ||
      selectedDate.getTime() <= Date.now()
    ) {
      setFormError("Дата и время отправки должны быть в будущем.");
      return;
    }

    setSaving(true);

    try {
      // Отправляем данные в API
      const created = await createCampaign({
        templateId: Number(templateId),
        segmentId: Number(segmentId),
        scheduledAt: selectedDate.toISOString(),
      });

      // Обновляем таблицу созданных кампаний
      setCampaignsRefreshKey((current) => current + 1);

      // Показываем сообщение на основной странице
      setSuccessMessage(
        `Кампания «${created.name}» успешно создана. ` +
          `ID: ${created.id}. Статус: ${created.status}.`,
      );

      // Закрываем окно
      dialogRef.current?.close();

      // Очищаем поля
      setTemplateId("");
      setSegmentId("");
      setScheduledAt("");
    } catch (error) {
      let message = error.message || "Не удалось создать кампанию.";

      if (error.code === "NO_ELIGIBLE_RECIPIENTS") {
        message =
          "В выбранном сегменте нет подходящих клиентов " +
          "с согласием на рассылку.";
      } else if (error.code === "TEMPLATE_ARCHIVED") {
        message = "Выбранный шаблон находится в архиве.";
      } else if (error.status === 403) {
        message = "Недостаточно прав для создания кампании.";
      }

      setFormError(message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <main className="campaigns-page">
      {/* Заголовок страницы и кнопка */}
      <header className="campaigns-header campaigns-header-with-action">
        <h1>Кампании</h1>

        <button
          type="button"
          className="campaigns-create-open-button"
          onClick={openCreateDialog}
        >
          Создать кампанию
        </button>
      </header>

      {/* Сообщение об успешном создании */}
      {successMessage && (
        <div className="campaigns-page-success" role="status">
          {successMessage}
        </div>
      )}

      {/* Список существующих кампаний */}
      <CampaignsList refreshKey={campaignsRefreshKey} />

      {/* Модальное окно */}
      <dialog
        ref={dialogRef}
        className="campaigns-create-dialog"
        aria-labelledby="campaigns-dialog-title"
        onCancel={(event) => {
          if (saving) {
            event.preventDefault();
          }
        }}
      >
        {/* Тёмная шапка */}
        <div className="campaigns-dialog-header">
          <h2 id="campaigns-dialog-title">Новая кампания</h2>

          <button
            type="button"
            className="campaigns-dialog-close"
            onClick={closeCreateDialog}
            disabled={saving}
            aria-label="Закрыть окно"
          >
            ×
          </button>
        </div>

        {/* Форма создания */}
        <form
          className="campaigns-form campaigns-modal-form"
          onSubmit={handleCreateCampaign}
          noValidate
        >
          {/* Шаг 1 */}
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
                  setFormError("");
                }}
                disabled={
                  saving ||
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
            </div>
          </div>

          {/* Шаг 2 */}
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
                  setFormError("");
                }}
                disabled={
                  saving ||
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
            </div>
          </div>

          {/* Шаг 3 */}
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
                  setFormError("");
                }}
                disabled={saving}
              />
            </div>
          </div>

          {/* Ошибка создания */}
          {formError && (
            <div
              className="campaigns-check-result campaigns-check-result--error"
              role="alert"
            >
              {formError}
            </div>
          )}

          {/* Кнопки формы */}
          <div className="campaigns-form-footer campaigns-modal-footer">
            <button
              type="button"
              className="campaigns-modal-cancel"
              onClick={closeCreateDialog}
              disabled={saving}
            >
              Отмена
            </button>

            <button
              type="submit"
              className="campaigns-check-button"
              disabled={saving}
            >
              {saving ? "Создаём кампанию..." : "Запланировать кампанию"}
            </button>
          </div>
        </form>
      </dialog>
    </main>
  );
}

export default CampaignsPage;
