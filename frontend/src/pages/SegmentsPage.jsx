import { useEffect, useRef, useState } from "react";

import {
  getSegments,
  getSegmentMembers,
  createSegment,
  updateSegment,
  deleteSegment,
} from "../api/segmentsApi.js";

import SegmentMembersEditor from "../components/SegmentMembersEditor.jsx";

import "../styles/segments.css";

function SegmentsPage() {
  // Все сегменты
  const [segments, setSegments] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  // Модальное окно создания и редактирования
  const formDialogRef = useRef(null);
  const [editingSegment, setEditingSegment] = useState(null);

  // Поля формы
  const [name, setName] = useState("");
  const [description, setDescription] = useState("");

  // Сохранение формы
  const [saving, setSaving] = useState(false);
  const [formError, setFormError] = useState("");

  // Удаление и сообщения
  const [deletingId, setDeletingId] = useState(null);
  const [actionError, setActionError] = useState("");
  const [message, setMessage] = useState("");

  // Модальное окно просмотра клиентов
  const membersDialogRef = useRef(null);
  const membersRequestRef = useRef(0);
  const activeMembersSegmentRef = useRef(null);

  // Выбранный сегмент и его участники
  const [selectedSegment, setSelectedSegment] = useState(null);
  const [membersData, setMembersData] = useState(null);
  const [membersLoading, setMembersLoading] = useState(false);
  const [membersError, setMembersError] = useState("");
  const [membersEditing, setMembersEditing] = useState(false);

  // Получаем список сегментов из PostgreSQL
  useEffect(() => {
    let cancelled = false;

    async function loadSegments() {
      try {
        const data = await getSegments();

        const result = await Promise.all(
          data.map(async (segment) => {
            try {
              const members = await getSegmentMembers(segment.id, 0, 1);

              return {
                ...segment,
                clientCount: members.totalElements,
              };
            } catch {
              return {
                ...segment,
                clientCount: null,
              };
            }
          }),
        );

        if (!cancelled) {
          setSegments(result);
        }
      } catch (err) {
        if (!cancelled) {
          setError(err.message || "Не удалось загрузить сегменты.");
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    }

    loadSegments();

    return () => {
      cancelled = true;
    };
  }, []);

  // Открываем форму создания или редактирования
  function openSegmentForm(segment = null) {
    setEditingSegment(segment);

    setName(segment?.name || "");
    setDescription(segment?.description || "");

    setFormError("");
    setMessage("");

    const dialog = formDialogRef.current;

    if (dialog && !dialog.open) {
      dialog.showModal();
    }
  }

  // Закрываем форму
  function closeSegmentForm() {
    if (!saving) {
      formDialogRef.current?.close();
    }
  }

  // Создаём или обновляем сегмент
  async function handleSaveSegment(event) {
    event.preventDefault();

    setFormError("");

    const cleanName = name.trim();
    const cleanDescription = description.trim();

    if (!cleanName) {
      setFormError("Введите название сегмента.");
      return;
    }

    // Проверяем повторяющиеся названия
    const exists = segments.some(
      (segment) =>
        segment.id !== editingSegment?.id &&
        segment.name.toLowerCase() === cleanName.toLowerCase(),
    );

    if (exists) {
      setFormError("Сегмент с таким названием уже существует.");
      return;
    }

    setSaving(true);

    try {
      const data = {
        name: cleanName,
        description: cleanDescription,
      };

      if (editingSegment) {
        // Изменяем существующий сегмент
        const updated = await updateSegment(editingSegment.id, data);

        setSegments((current) =>
          current.map((segment) =>
            segment.id === updated.id
              ? {
                  ...segment,
                  ...updated,
                }
              : segment,
          ),
        );

        setMessage(`Сегмент «${updated.name}» обновлён.`);
      } else {
        // Создаём новый сегмент
        const created = await createSegment(data);

        setSegments((current) =>
          [
            ...current,
            {
              ...created,
              clientCount: 0,
            },
          ].sort((a, b) => a.id - b.id),
        );

        setMessage(`Сегмент «${created.name}» создан.`);
      }

      formDialogRef.current?.close();
    } catch (err) {
      setFormError(err.message || "Не удалось сохранить сегмент.");
    } finally {
      setSaving(false);
    }
  }

  // Удаляем сегмент
  async function handleDelete(segment) {
    if (deletingId !== null) {
      return;
    }

    const confirmed = window.confirm(
      `Удалить сегмент «${segment.name}»?\n\n` +
        "Клиенты останутся в базе, но их связи " +
        "с этим сегментом будут удалены.",
    );

    if (!confirmed) {
      return;
    }

    setDeletingId(segment.id);
    setActionError("");
    setMessage("");

    try {
      await deleteSegment(segment.id);

      setSegments((current) =>
        current.filter((item) => item.id !== segment.id),
      );

      setMessage(`Сегмент «${segment.name}» удалён.`);
    } catch (err) {
      setActionError(err.message || "Не удалось удалить сегмент.");
    } finally {
      setDeletingId(null);
    }
  }

  // Загружаем страницу клиентов сегмента
  async function loadMembers(segmentId, page = 0) {
    const requestId = ++membersRequestRef.current;

    setMembersLoading(true);
    setMembersError("");

    try {
      const data = await getSegmentMembers(segmentId, page, 20);

      if (requestId === membersRequestRef.current) {
        setMembersData(data);
      }
    } catch (err) {
      if (requestId === membersRequestRef.current) {
        setMembersError(err.message || "Не удалось загрузить клиентов.");
      }
    } finally {
      if (requestId === membersRequestRef.current) {
        setMembersLoading(false);
      }
    }
  }

  // Открываем просмотр состава
  function openMembers(segment) {
    activeMembersSegmentRef.current = segment.id;

    setSelectedSegment(segment);
    setMembersData(null);
    setMembersError("");
    setMembersEditing(false);

    const dialog = membersDialogRef.current;

    if (dialog && !dialog.open) {
      dialog.showModal();
    }

    loadMembers(segment.id, 0);
  }

  // Закрываем просмотр состава
  function closeMembers() {
    membersDialogRef.current?.close();
  }

  // После сохранения состава обновляем число клиентов
  function handleMembersSaved(segmentId, count) {
    setSegments((current) =>
      current.map((segment) =>
        segment.id === segmentId ? { ...segment, clientCount: count } : segment,
      ),
    );

    // Обновляем просмотр, только если он всё ещё открыт
    if (
      membersDialogRef.current?.open &&
      activeMembersSegmentRef.current === segmentId
    ) {
      setMembersEditing(false);
      setMembersData(null);
      loadMembers(segmentId, 0);
    }
  }

  return (
    <section className="segments-page">
      {/* Заголовок страницы */}
      <header className="segments-header">
        <h1>Сегменты</h1>

        <button
          type="button"
          className="segments-create-button"
          onClick={() => openSegmentForm()}
        >
          Создать сегмент
        </button>
      </header>

      {message && (
        <div className="segments-success" role="status">
          {message}
        </div>
      )}

      {actionError && (
        <div className="segments-action-error" role="alert">
          {actionError}
        </div>
      )}

      {/* Основная таблица */}
      <div className="segments-table-card">
        <div className="segments-table-title">
          <h2>Список сегментов</h2>

          {!loading && !error && (
            <span className="segments-total">Всего: {segments.length}</span>
          )}
        </div>

        {loading && <p className="segments-state">Загружаем сегменты...</p>}

        {error && (
          <p className="segments-state segments-error" role="alert">
            {error}
          </p>
        )}

        {!loading && !error && segments.length === 0 && (
          <p className="segments-state">Пока нет созданных сегментов.</p>
        )}

        {!loading && !error && segments.length > 0 && (
          <div className="segments-table-scroll">
            <table className="segments-table">
              <thead>
                <tr>
                  <th scope="col">Название</th>
                  <th scope="col">Описание</th>
                  <th scope="col">Клиентов</th>
                  <th scope="col">Действия</th>
                </tr>
              </thead>

              <tbody>
                {segments.map((segment) => (
                  <tr key={segment.id}>
                    <td className="segments-name">{segment.name}</td>

                    <td className="segments-description">
                      {segment.description || "—"}
                    </td>

                    <td>
                      <span className="segments-count">
                        {segment.clientCount === null
                          ? "—"
                          : segment.clientCount}
                      </span>
                    </td>

                    <td>
                      <div className="segments-actions">
                        <button
                          type="button"
                          className="segments-open-button"
                          onClick={() => openMembers(segment)}
                        >
                          Открыть
                        </button>

                        <button
                          type="button"
                          className="segments-cancel-button"
                          onClick={() => openSegmentForm(segment)}
                        >
                          Изменить
                        </button>

                        <button
                          type="button"
                          className="segments-delete-button"
                          disabled={deletingId !== null}
                          onClick={() => handleDelete(segment)}
                        >
                          {deletingId === segment.id ? "Удаляем..." : "Удалить"}
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {/* Окно создания и редактирования */}
      <dialog
        ref={formDialogRef}
        className="segments-dialog"
        aria-labelledby="segment-form-title"
        onClose={() => setEditingSegment(null)}
        onCancel={(event) => {
          if (saving) {
            event.preventDefault();
          }
        }}
      >
        <div className="segments-dialog-header">
          <h2 id="segment-form-title">
            {editingSegment ? "Редактировать сегмент" : "Новый сегмент"}
          </h2>

          <button
            type="button"
            className="segments-dialog-close"
            onClick={closeSegmentForm}
            disabled={saving}
            aria-label="Закрыть"
          >
            ×
          </button>
        </div>

        <form
          className="segments-dialog-form"
          onSubmit={handleSaveSegment}
          noValidate
        >
          <div className="segments-form-field">
            <label htmlFor="segment-name">Название</label>

            <input
              id="segment-name"
              type="text"
              value={name}
              onChange={(event) => setName(event.target.value)}
              placeholder="Название сегмента"
              autoFocus
            />
          </div>

          <div className="segments-form-field">
            <label htmlFor="segment-description">Описание</label>

            <textarea
              id="segment-description"
              rows={3}
              value={description}
              onChange={(event) => setDescription(event.target.value)}
              placeholder="Для каких клиентов предназначен сегмент"
            />
          </div>

          {formError && (
            <p className="segments-form-error" role="alert">
              {formError}
            </p>
          )}

          <div className="segments-form-actions">
            <button
              type="button"
              className="segments-cancel-button"
              onClick={closeSegmentForm}
              disabled={saving}
            >
              Отмена
            </button>

            <button
              type="submit"
              className="segments-create-button"
              disabled={saving}
            >
              {saving ? "Сохранение..." : "Сохранить"}
            </button>
          </div>
        </form>
      </dialog>

      {/* Окно просмотра и редактирования клиентов */}
      <dialog
        ref={membersDialogRef}
        className="segments-dialog segments-members-dialog"
        aria-labelledby="members-dialog-title"
        onClose={() => {
          membersRequestRef.current += 1;
          activeMembersSegmentRef.current = null;

          setSelectedSegment(null);
          setMembersEditing(false);
        }}
      >
        <div className="segments-dialog-header">
          <div>
            <h2 id="members-dialog-title">
              {selectedSegment?.name || "Состав сегмента"}
            </h2>

            <p>Клиенты, включённые в сегмент</p>
          </div>

          <button
            type="button"
            className="segments-dialog-close"
            onClick={closeMembers}
            aria-label="Закрыть"
          >
            ×
          </button>
        </div>

        <div className="segments-members-content">
          {selectedSegment && membersEditing ? (
            <SegmentMembersEditor
              key={selectedSegment.id}
              segment={selectedSegment}
              onCancel={() => setMembersEditing(false)}
              onSaved={(count) => handleMembersSaved(selectedSegment.id, count)}
            />
          ) : (
            <>
              {selectedSegment && (
                <div className="segments-editor-entry">
                  <button
                    type="button"
                    className="segments-member-edit-button"
                    onClick={() => setMembersEditing(true)}
                    disabled={
                      membersLoading || !membersData || Boolean(membersError)
                    }
                  >
                    Изменить состав
                  </button>
                </div>
              )}

              {membersLoading && (
                <p className="segments-state">Загружаем клиентов...</p>
              )}

              {membersError && (
                <p className="segments-error" role="alert">
                  {membersError}
                </p>
              )}

              {!membersLoading &&
                !membersError &&
                membersData &&
                membersData.items.length === 0 && (
                  <p className="segments-empty-members">
                    В этом сегменте пока нет клиентов.
                  </p>
                )}

              {!membersLoading &&
                !membersError &&
                membersData &&
                membersData.items.length > 0 && (
                  <>
                    <p className="segments-members-total">
                      Всего клиентов: {membersData.totalElements}
                    </p>

                    <div className="segments-table-scroll">
                      <table className="segments-table segments-members-table">
                        <thead>
                          <tr>
                            <th scope="col">Имя</th>
                            <th scope="col">Email</th>
                            <th scope="col">Согласие</th>
                          </tr>
                        </thead>

                        <tbody>
                          {membersData.items.map((client) => (
                            <tr key={client.id}>
                              <td>{client.fullName}</td>
                              <td>{client.email}</td>
                              <td>{client.consentFlag ? "Есть" : "Нет"}</td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>

                    {membersData.totalPages > 1 && (
                      <div className="segments-pagination">
                        <button
                          type="button"
                          disabled={membersLoading || membersData.page === 0}
                          onClick={() =>
                            loadMembers(
                              selectedSegment.id,
                              membersData.page - 1,
                            )
                          }
                        >
                          Назад
                        </button>

                        <span>
                          Страница {membersData.page + 1} из{" "}
                          {membersData.totalPages}
                        </span>

                        <button
                          type="button"
                          disabled={
                            membersLoading ||
                            membersData.page + 1 >= membersData.totalPages
                          }
                          onClick={() =>
                            loadMembers(
                              selectedSegment.id,
                              membersData.page + 1,
                            )
                          }
                        >
                          Далее
                        </button>
                      </div>
                    )}
                  </>
                )}
            </>
          )}
        </div>
      </dialog>
    </section>
  );
}

export default SegmentsPage;
