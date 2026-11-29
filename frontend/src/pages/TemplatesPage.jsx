import { useEffect, useState } from "react";

import {
  getTemplates,
  createTemplate,
  getTemplate,
  updateTemplate,
  archiveTemplate,
} from "../api/templatesApi.js";

import "../styles/templates.css";

function TemplatesPage() {
  // Список шаблонов
  const [templates, setTemplates] = useState(null);
  const [error, setError] = useState("");
  const [includeArchived, setIncludeArchived] = useState(false);

  // Форма создания или редактирования
  const [showForm, setShowForm] = useState(false);
  const [editingId, setEditingId] = useState(null);
  const [templateName, setTemplateName] = useState("");
  const [htmlBody, setHtmlBody] = useState("");
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState("");

  // Ошибки заполнения полей
  const [triedSave, setTriedSave] = useState(false);
  const [serverFieldErrors, setServerFieldErrors] = useState({});

  // Просмотр выбранного шаблона
  const [openedTemplate, setOpenedTemplate] = useState(null);
  const [opening, setOpening] = useState(false);
  const [openError, setOpenError] = useState("");

  // Архивирование
  const [archiving, setArchiving] = useState(false);
  const [archiveError, setArchiveError] = useState("");

  // Получение списка шаблонов
  useEffect(() => {
    let cancelled = false;

    getTemplates(includeArchived)
      .then((data) => {
        if (!cancelled) {
          setTemplates(data);
          setError("");
        }
      })
      .catch((err) => {
        if (!cancelled) {
          setError(err.message);
        }
      });

    return () => {
      cancelled = true;
    };
  }, [includeArchived]);

  // Открытие или закрытие формы создания
  function handleToggleForm() {
    setShowForm(!showForm);
    setEditingId(null);
    setTemplateName("");
    setHtmlBody("");
    setSaveError("");
    setTriedSave(false);
    setServerFieldErrors({});
    setOpenedTemplate(null);
  }

  // Открытие формы редактирования
  function handleEditTemplate() {
    if (!openedTemplate || openedTemplate.archived) return;

    setEditingId(openedTemplate.id);
    setTemplateName(openedTemplate.name);
    setHtmlBody(openedTemplate.htmlBody ?? "");

    setSaveError("");
    setTriedSave(false);
    setServerFieldErrors({});

    setOpenedTemplate(null);
    setShowForm(true);
  }

  // Сохранение нового или изменённого шаблона
  async function handleSaveTemplate(event) {
    event.preventDefault();

    setTriedSave(true);
    setServerFieldErrors({});

    // Проверяем пустые поля
    if (!templateName.trim() || !htmlBody.trim()) {
      setSaveError("");
      return;
    }

    setSaving(true);
    setSaveError("");

    try {
      const data = {
        name: templateName.trim(),
        htmlBody: htmlBody,
      };

      // Создаём или обновляем шаблон
      if (editingId === null) {
        await createTemplate(data);
      } else {
        await updateTemplate(editingId, data);
      }

      // Обновляем список после сохранения
      const updatedTemplates = await getTemplates(includeArchived);

      setTemplates(updatedTemplates);
      setError("");

      // Очищаем форму
      setTemplateName("");
      setHtmlBody("");
      setEditingId(null);
      setTriedSave(false);
      setServerFieldErrors({});
      setShowForm(false);
    } catch (err) {
      if (err.status === 409) {
        setSaveError(
          "Не удалось сохранить шаблон. Возможно, он уже архивирован или его состояние изменилось. Обновите список шаблонов.",
        );
      } else if (
        err.code === "VALIDATION_ERROR" &&
        err.fields &&
        typeof err.fields === "object" &&
        !Array.isArray(err.fields)
      ) {
        setServerFieldErrors(err.fields);

        const hasFieldErrors =
          Boolean(err.fields.name) || Boolean(err.fields.htmlBody);

        setSaveError(
          hasFieldErrors ? "" : err.message || "Проверьте данные шаблона.",
        );
      } else {
        setSaveError(err.message || "Не удалось сохранить шаблон.");
      }
    } finally {
      setSaving(false);
    }
  }

  // Получение одного шаблона
  async function handleOpenTemplate(id) {
    setArchiveError("");
    setOpening(true);
    setOpenError("");
    setOpenedTemplate(null);

    try {
      const data = await getTemplate(id);
      setOpenedTemplate(data);
    } catch (err) {
      setOpenError(err.message || "Не удалось открыть шаблон.");
    } finally {
      setOpening(false);
    }
  }

  // Архивирование выбранного шаблона
  async function handleArchiveTemplate() {
    if (!openedTemplate || archiving || openedTemplate.archived) {
      return;
    }

    const confirmed = window.confirm(
      `Отправить шаблон «${openedTemplate.name}» в архив?`,
    );

    if (!confirmed) return;

    setArchiving(true);
    setArchiveError("");

    try {
      await archiveTemplate(openedTemplate.id);

      const updatedTemplates = await getTemplates(includeArchived);

      setTemplates(updatedTemplates);
      setOpenedTemplate(null);
      setError("");
    } catch (err) {
      setArchiveError(err.message || "Не удалось архивировать шаблон.");
    } finally {
      setArchiving(false);
    }
  }

  return (
    <div className="page-heading">
      <div className="templates-page-content">
        <h1>Шаблоны</h1>

        {/* Кнопка создания */}
        <button
          type="button"
          className="templates-create-button"
          onClick={handleToggleForm}
          disabled={saving}
        >
          {showForm ? "Отменить" : "Создать шаблон"}
        </button>

        {/* Переключатель архивных шаблонов */}
        {!showForm && (
          <label className="templates-archive-filter">
            <input
              type="checkbox"
              checked={includeArchived}
              onChange={(event) => {
                setTemplates(null);
                setError("");
                setOpenedTemplate(null);
                setOpenError("");
                setIncludeArchived(event.target.checked);
              }}
            />
            Показать архивные
          </label>
        )}

        {/* Форма создания или редактирования */}
        {showForm && (
          <form
            className="template-form"
            onSubmit={handleSaveTemplate}
            noValidate
          >
            <h2>
              {editingId === null ? "Новый шаблон" : "Редактирование шаблона"}
            </h2>

            {/* Название шаблона */}
            <label htmlFor="template-name">Название шаблона</label>

            <input
              id="template-name"
              type="text"
              value={templateName}
              onChange={(event) => {
                setTemplateName(event.target.value);

                // Очищаем старую ошибку этого поля
                setServerFieldErrors((previous) => ({
                  ...previous,
                  name: "",
                }));
              }}
              placeholder="Название шаблона"
              maxLength={200}
              aria-invalid={Boolean(
                (triedSave && !templateName.trim()) || serverFieldErrors.name,
              )}
              required
            />

            {/* Ошибка названия */}
            {((triedSave && !templateName.trim()) ||
              serverFieldErrors.name) && (
              <p className="template-field-error" role="alert">
                {serverFieldErrors.name || "Введите название шаблона."}
              </p>
            )}

            {/* HTML-код письма */}
            <label htmlFor="template-body">HTML-код письма</label>

            <textarea
              id="template-body"
              rows="8"
              value={htmlBody}
              onChange={(event) => {
                setHtmlBody(event.target.value);

                // Очищаем старую ошибку HTML
                setServerFieldErrors((previous) => ({
                  ...previous,
                  htmlBody: "",
                }));
              }}
              placeholder="<h1>Здравствуйте!</h1>"
              aria-invalid={Boolean(
                (triedSave && !htmlBody.trim()) || serverFieldErrors.htmlBody,
              )}
              required
            />

            {/* Ошибка HTML-кода */}
            {((triedSave && !htmlBody.trim()) ||
              serverFieldErrors.htmlBody) && (
              <p className="template-field-error" role="alert">
                {serverFieldErrors.htmlBody || "Введите HTML-код письма."}
              </p>
            )}

            {/* Общая ошибка сохранения */}
            {saveError && (
              <p className="template-form-error" role="alert">
                {saveError}
              </p>
            )}

            <button type="submit" disabled={saving}>
              {saving
                ? "Сохраняем..."
                : editingId === null
                  ? "Сохранить шаблон"
                  : "Сохранить изменения"}
            </button>
          </form>
        )}

        {/* Список шаблонов */}
        {!showForm &&
          (error ? (
            <p role="alert">Ошибка загрузки: {error}</p>
          ) : templates === null ? (
            <p>Загружаем шаблоны...</p>
          ) : templates.length === 0 ? (
            <div className="templates-empty">
              <p>Пока нет шаблонов писем.</p>
              <p>Здесь появятся созданные шаблоны.</p>
            </div>
          ) : (
            <>
              <table className="templates-table">
                <thead>
                  <tr>
                    <th>Название</th>
                    <th>ID</th>
                    <th>Статус</th>
                    <th>Действие</th>
                  </tr>
                </thead>

                <tbody>
                  {templates.map((template) => (
                    <tr key={template.id}>
                      <td>{template.name}</td>
                      <td>{template.id}</td>

                      <td>
                        <span
                          className={
                            template.archived
                              ? "template-status archived"
                              : "template-status active"
                          }
                        >
                          {template.archived ? "В архиве" : "Активный"}
                        </span>
                      </td>

                      <td>
                        <button
                          type="button"
                          onClick={() => handleOpenTemplate(template.id)}
                          disabled={opening}
                        >
                          Открыть
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>

              {/* Загрузка выбранного шаблона */}
              {opening && <p>Открываем шаблон...</p>}

              {/* Ошибка открытия */}
              {openError && <p role="alert">{openError}</p>}

              {/* Просмотр отдельного шаблона */}
              {openedTemplate && (
                <section className="template-details">
                  <h2>{openedTemplate.name}</h2>

                  <p>ID: {openedTemplate.id}</p>

                  <h3>HTML-код письма</h3>

                  <pre>{openedTemplate.htmlBody}</pre>

                  <div className="template-detail-actions">
                    {!openedTemplate.archived && (
                      <>
                        <button
                          type="button"
                          className="template-edit-button"
                          onClick={handleEditTemplate}
                        >
                          Редактировать
                        </button>

                        <button
                          type="button"
                          className="template-archive-button"
                          onClick={handleArchiveTemplate}
                          disabled={archiving}
                        >
                          {archiving ? "Архивируем..." : "В архив"}
                        </button>
                      </>
                    )}

                    <button
                      type="button"
                      className="template-close-button"
                      onClick={() => setOpenedTemplate(null)}
                    >
                      Закрыть
                    </button>
                  </div>

                  {archiveError && (
                    <p className="template-form-error" role="alert">
                      {archiveError}
                    </p>
                  )}
                </section>
              )}
            </>
          ))}
      </div>
    </div>
  );
}

export default TemplatesPage;
