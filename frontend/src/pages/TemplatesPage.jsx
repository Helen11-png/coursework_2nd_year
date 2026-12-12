import { useEffect, useState } from "react";
import TemplatePreview from "../components/TemplatePreview.jsx";
import {
  getTemplates,
  createTemplate,
  getTemplate,
  updateTemplate,
  archiveTemplate,
  restoreTemplate,
} from "../api/templatesApi.js";

import { demoTemplates } from "../data/demoTemplates.js";
import "../styles/templates.css";

function TemplatesPage() {
  // Список шаблонов
  const [templates, setTemplates] = useState(null);
  const [error, setError] = useState("");
  const [includeArchived, setIncludeArchived] = useState(false);

  // Загрузка демонстрационных шаблонов
  const [demoLoading, setDemoLoading] = useState(false);
  const [demoMessage, setDemoMessage] = useState("");
  const [demoError, setDemoError] = useState("");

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

  // Восстановление из архива
  const [restoring, setRestoring] = useState(false);
  const [restoreError, setRestoreError] = useState("");

  // Создание демонстрационных шаблонов

  async function handleLoadDemoTemplates() {
    if (demoLoading) return;

    setDemoLoading(true);
    setDemoMessage("");
    setDemoError("");

    try {
      // Загружаем все шаблоны, в том числе архивные
      const existingTemplates = await getTemplates(true);

      const operations = [];
      let unchanged = 0;
      let skipped = 0;

      // Проверяем каждый демонстрационный шаблон

      for (const demo of demoTemplates) {
        // Находим шаблоны с таким же названием
        const matches = existingTemplates.filter(
          (template) => template.name === demo.name,
        );

        // Если совпадений нет — создаём новый шаблон
        if (matches.length === 0) {
          operations.push({ type: "create", demo });
          continue;
        }

        // Архивные шаблоны не изменяем
        const activeMatches = matches.filter((template) => !template.archived);

        if (activeMatches.length === 0) {
          skipped++;
          continue;
        }

        // Загружаем полный HTML всех активных совпадений
        const versions = await Promise.all(
          activeMatches.map((template) => getTemplate(template.id)),
        );

        // Проверяем, есть ли хотя бы один с таким же HTML
        const identical = versions.some(
          (template) => template.htmlBody === demo.htmlBody,
        );

        if (identical) {
          unchanged++;
          continue;
        }

        // Несколько разных версий — не выбираем случайную
        if (versions.length > 1) {
          skipped++;
          continue;
        }

        // Одна активная версия с другим HTML — обновляем
        operations.push({
          type: "update",
          id: versions[0].id,
          demo,
        });
      }

      const updates = operations.filter(
        (operation) => operation.type === "update",
      ).length;

      // Подтверждаем перезапись существующих писем
      if (updates > 0) {
        const confirmed = window.confirm(
          `Найдено ${updates} шаблонов с изменённым HTML.\n\n` +
            "Обновить их содержимое из файлов проекта?\n" +
            "Текущие версии в базе будут заменены.",
        );

        if (!confirmed) {
          setDemoMessage("Загрузка отменена. Данные не изменены.");
          return;
        }
      }

      let created = 0;
      let updated = 0;

      // Выполняем создание и обновление
      for (const operation of operations) {
        if (operation.type === "create") {
          await createTemplate(operation.demo);
          created++;
        } else {
          await updateTemplate(operation.id, operation.demo);
          updated++;
        }
      }

      // Получаем обновлённый список
      const refreshedTemplates = await getTemplates(includeArchived);

      setTemplates(refreshedTemplates);
      setError("");

      setDemoMessage(
        `Создано: ${created}. Обновлено: ${updated}. ` +
          `Без изменений: ${unchanged}. Пропущено: ${skipped}.`,
      );
    } catch (err) {
      setDemoError(err.message || "Не удалось загрузить шаблоны.");
    } finally {
      setDemoLoading(false);
    }
  }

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
      // Ошибка 409: конфликт состояния шаблона
      if (err.status === 409) {
        setSaveError(
          "Не удалось сохранить шаблон. Возможно, он уже архивирован или его состояние изменилось. Обновите список шаблонов.",
        );
      } else if (err.code === "VALIDATION_ERROR") {
        // Преобразуем ошибки сервера в объект по названиям полей
        const fieldErrors = Array.isArray(err.fields)
          ? Object.fromEntries(
              err.fields.map(({ field, message }) => [field, message]),
            )
          : err.fields && typeof err.fields === "object"
            ? err.fields
            : {};

        setServerFieldErrors(fieldErrors);

        const hasFieldErrors =
          Boolean(fieldErrors.name) || Boolean(fieldErrors.htmlBody);

        setSaveError(
          hasFieldErrors ? "" : err.message || "Проверьте данные шаблона.",
        );
      } else {
        // Другие ошибки сохранения
        setSaveError(err.message || "Не удалось сохранить шаблон.");
      }
    } finally {
      setSaving(false);
    }
  }

  // Получение одного шаблона
  async function handleOpenTemplate(id) {
    setArchiveError("");
    setRestoreError("");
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
    if (!openedTemplate || archiving || restoring || openedTemplate.archived) {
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

  // Восстановление архивного шаблона
  async function handleRestoreTemplate() {
    // Проверяем, что шаблон существует и находится в архиве
    if (!openedTemplate || !openedTemplate.archived || restoring || archiving) {
      return;
    }

    setRestoring(true);
    setRestoreError("");

    try {
      // Отправляем запрос восстановления на сервер
      await restoreTemplate(openedTemplate.id);

      // Получаем обновлённый список шаблонов
      const updatedTemplates = await getTemplates(includeArchived);

      // Обновляем таблицу
      setTemplates(updatedTemplates);
      setOpenedTemplate(null);
      setError("");
    } catch (err) {
      // Показываем ошибку восстановления
      setRestoreError(err.message || "Не удалось восстановить шаблон.");
    } finally {
      // Завершаем состояние загрузки
      setRestoring(false);
    }
  }

  return (
    <section className="templates-page">
      <header className="templates-page-header">
        <h1>Шаблоны</h1>
        <div className="templates-header-actions">
          {/* Кнопка создания шаблона */}
          <button
            type="button"
            className="templates-create-button"
            onClick={handleToggleForm}
            disabled={saving}
          >
            {showForm ? "Отменить" : "Создать шаблон"}
          </button>

          {!showForm && (
            <button
              type="button"
              className="templates-create-button templates-demo-button"
              onClick={handleLoadDemoTemplates}
              disabled={demoLoading || saving}
            >
              {demoLoading ? "Загружаем..." : "Загрузить шаблоны"}
            </button>
          )}
        </div>
      </header>

      {demoMessage && <p role="status">{demoMessage}</p>}

      {demoError && (
        <p className="template-form-error" role="alert">
          {demoError}
        </p>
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

              // Очищаем старую ошибку названия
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
          {((triedSave && !templateName.trim()) || serverFieldErrors.name) && (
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
          {((triedSave && !htmlBody.trim()) || serverFieldErrors.htmlBody) && (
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

      {/* Общая карточка списка шаблонов */}
      {!showForm && (
        <section
          className="templates-card"
          aria-labelledby="templates-list-title"
        >
          <div className="templates-card-header">
            <h2 id="templates-list-title">Список шаблонов</h2>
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
          </div>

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
                <div className="templates-table-scroll">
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

                          {/* Статус шаблона */}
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
                              disabled={opening || archiving || restoring}
                            >
                              Открыть
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>

                {/* Загрузка выбранного шаблона */}
                {opening && <p>Открываем шаблон...</p>}

                {/* Ошибка открытия */}
                {openError && <p role="alert">{openError}</p>}

                {/* Просмотр отдельного шаблона */}
                {openedTemplate && (
                  <section className="template-details">
                    <h2>{openedTemplate.name}</h2>

                    <p>ID: {openedTemplate.id}</p>

                    <h3>Предпросмотр письма</h3>

                    <TemplatePreview
                      html={openedTemplate.htmlBody}
                      name={openedTemplate.name}
                    />

                    <h3>HTML-код письма</h3>

                    <pre>{openedTemplate.htmlBody}</pre>

                    <div className="template-detail-actions">
                      {/* Кнопки активного шаблона */}
                      {!openedTemplate.archived && (
                        <>
                          <button
                            type="button"
                            className="template-edit-button"
                            onClick={handleEditTemplate}
                            disabled={archiving || restoring}
                          >
                            Редактировать
                          </button>

                          <button
                            type="button"
                            className="template-archive-button"
                            onClick={handleArchiveTemplate}
                            disabled={archiving || restoring}
                          >
                            {archiving ? "Архивируем..." : "В архив"}
                          </button>
                        </>
                      )}

                      {/* Кнопка архивного шаблона */}
                      {openedTemplate.archived && (
                        <button
                          type="button"
                          className="template-restore-button"
                          onClick={handleRestoreTemplate}
                          disabled={restoring}
                        >
                          {restoring ? "Восстанавливаем..." : "Восстановить"}
                        </button>
                      )}

                      {/* Закрытие карточки */}
                      <button
                        type="button"
                        className="template-close-button"
                        onClick={() => setOpenedTemplate(null)}
                        disabled={archiving || restoring}
                      >
                        Закрыть
                      </button>
                    </div>

                    {/* Ошибка архивирования */}
                    {archiveError && (
                      <p className="template-form-error" role="alert">
                        {archiveError}
                      </p>
                    )}

                    {/* Ошибка восстановления */}
                    {restoreError && (
                      <p className="template-form-error" role="alert">
                        {restoreError}
                      </p>
                    )}
                  </section>
                )}
              </>
            ))}
        </section>
      )}
    </section>
  );
}

export default TemplatesPage;
