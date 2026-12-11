import { useEffect, useMemo, useState } from "react";

import { apiRequest } from "../api/apiClient.js";
import {
  getSegmentMembers,
  replaceSegmentMembers,
} from "../api/segmentsApi.js";

import "../styles/segment-members-editor.css";

// Максимум клиентов за один запрос
const PAGE_SIZE = 100;

// Собираем данные со всех страниц API
async function loadAllPages(getPage) {
  const firstPage = await getPage(0);
  const items = [...firstPage.items];

  for (let page = 1; page < firstPage.totalPages; page++) {
    const nextPage = await getPage(page);
    items.push(...nextPage.items);
  }

  return items;
}

function SegmentMembersEditor({ segment, onCancel, onSaved }) {
  // Все доступные клиенты
  const [clients, setClients] = useState([]);

  // ID клиентов, отмеченных галочками
  const [selectedIds, setSelectedIds] = useState(new Set());

  // Состав сегмента до редактирования
  const [initialIds, setInitialIds] = useState(new Set());

  // Поиск
  const [query, setQuery] = useState("");

  // Загрузка и сохранение
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");

  // Получаем клиентов и текущий состав сегмента
  useEffect(() => {
    let cancelled = false;

    async function loadData() {
      try {
        const [allClients, members] = await Promise.all([
          // Все активные клиенты
          loadAllPages((page) =>
            apiRequest(
              `/clients?page=${page}&size=${PAGE_SIZE}&includeArchived=false`,
            ),
          ),

          // Все участники выбранного сегмента
          loadAllPages((page) =>
            getSegmentMembers(segment.id, page, PAGE_SIZE),
          ),
        ]);

        if (cancelled) {
          return;
        }

        // Проверяем, что все участники доступны для редактирования
        const availableIds = new Set(allClients.map((client) => client.id));

        const unavailableMembers = members.filter(
          (member) => !availableIds.has(member.id),
        );

        if (unavailableMembers.length > 0) {
          throw new Error(
            "В сегменте есть архивные или недоступные клиенты. " +
              "Редактирование состава пока заблокировано, " +
              "чтобы случайно не исключить их.",
          );
        }

        const memberIds = new Set(members.map((member) => member.id));

        setClients(allClients);
        setSelectedIds(memberIds);
        setInitialIds(new Set(memberIds));
      } catch (err) {
        if (!cancelled) {
          setError(err.message || "Не удалось загрузить клиентов.");
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    }

    loadData();

    return () => {
      cancelled = true;
    };
  }, [segment.id]);

  // Для "Всех подписчиков" разрешаем выбирать
  // только клиентов с согласием
  const isSubscribersSegment = segment.name === "Все подписчики";

  // Отбираем клиентов по поисковому запросу
  const filteredClients = useMemo(() => {
    const search = query.trim().toLowerCase();

    if (!search) {
      return clients;
    }

    return clients.filter((client) => {
      const name = (client.fullName || "").toLowerCase();
      const email = (client.email || "").toLowerCase();

      return name.includes(search) || email.includes(search);
    });
  }, [clients, query]);

  // Меняем галочку у одного клиента
  function toggleClient(id, checked) {
    setSelectedIds((current) => {
      const updated = new Set(current);

      if (checked) {
        updated.add(id);
      } else {
        updated.delete(id);
      }

      return updated;
    });

    setError("");
  }

  // Выделяем всех подходящих клиентов
  function selectAll() {
    const ids = clients
      .filter((client) => !isSubscribersSegment || client.consentFlag)
      .map((client) => client.id);

    setSelectedIds(new Set(ids));
    setError("");
  }

  // Снимаем все галочки
  function clearSelection() {
    setSelectedIds(new Set());
    setError("");
  }

  // Сохраняем новый состав на сервере
  async function handleSave() {
    if (saving || loading) {
      return;
    }

    setError("");

    // Проверяем правило "Все подписчики"
    if (isSubscribersSegment) {
      const invalidSelection = clients.some(
        (client) => selectedIds.has(client.id) && !client.consentFlag,
      );

      if (invalidSelection) {
        setError(
          "В сегмент «Все подписчики» можно включать " +
            "только клиентов с согласием.",
        );
        return;
      }
    }

    // Сколько старых участников будет исключено?
    const removedCount = [...initialIds].filter(
      (id) => !selectedIds.has(id),
    ).length;

    if (removedCount > 0) {
      const confirmed = window.confirm(
        `Из сегмента будут исключены ${removedCount} клиентов.\n\n` +
          "Сами клиенты останутся в базе. Продолжить?",
      );

      if (!confirmed) {
        return;
      }
    }

    setSaving(true);

    try {
      const clientIds = [...selectedIds];

      await replaceSegmentMembers(segment.id, clientIds);

      onSaved(clientIds.length);
    } catch (err) {
      setError(err.message || "Не удалось сохранить состав сегмента.");
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="segments-editor">
      <div className="segments-editor-top">
        <div>
          <h3>Редактирование состава</h3>

          <p>
            Отмечено клиентов: <strong>{selectedIds.size}</strong>
          </p>
        </div>

        <button
          type="button"
          className="segments-cancel-button"
          onClick={onCancel}
          disabled={saving}
        >
          Назад
        </button>
      </div>

      {loading && (
        <p className="segments-editor-message">Загружаем клиентов...</p>
      )}

      {!loading && (
        <>
          {error && (
            <p className="segments-editor-error" role="alert">
              {error}
            </p>
          )}

          {clients.length > 0 && (
            <>
              <div className="segments-editor-controls">
                <input
                  type="search"
                  aria-label="Поиск клиентов"
                  placeholder="Поиск по имени или email"
                  value={query}
                  onChange={(event) => setQuery(event.target.value)}
                />

                <div className="segments-editor-bulk">
                  <button type="button" onClick={selectAll} disabled={saving}>
                    Выбрать всех
                  </button>

                  <button
                    type="button"
                    onClick={clearSelection}
                    disabled={saving}
                  >
                    Снять выделение
                  </button>
                </div>
              </div>

              <div className="segments-editor-list">
                <div className="segments-editor-row segments-editor-row--head">
                  <span>Выбор</span>
                  <span>Имя</span>
                  <span>Email</span>
                  <span>Согласие</span>
                </div>

                {filteredClients.map((client) => {
                  const checked = selectedIds.has(client.id);

                  const selectionDisabled =
                    saving ||
                    (isSubscribersSegment && !client.consentFlag && !checked);

                  return (
                    <label className="segments-editor-row" key={client.id}>
                      <span>
                        <input
                          type="checkbox"
                          checked={checked}
                          disabled={selectionDisabled}
                          onChange={(event) =>
                            toggleClient(client.id, event.target.checked)
                          }
                        />
                      </span>

                      <span>{client.fullName}</span>

                      <span className="segments-editor-email">
                        {client.email}
                      </span>

                      <span>{client.consentFlag ? "Есть" : "Нет"}</span>
                    </label>
                  );
                })}
              </div>

              {filteredClients.length === 0 && (
                <p className="segments-editor-message">Клиенты не найдены.</p>
              )}

              {isSubscribersSegment && (
                <p className="segments-editor-note">
                  Для группы «Все подписчики» нельзя выбрать клиента без
                  согласия на рассылку.
                </p>
              )}

              <div className="segments-editor-footer">
                <button
                  type="button"
                  className="segments-cancel-button"
                  onClick={onCancel}
                  disabled={saving}
                >
                  Отмена
                </button>

                <button
                  type="button"
                  className="segments-create-button"
                  onClick={handleSave}
                  disabled={saving || Boolean(error)}
                >
                  {saving ? "Сохранение..." : "Сохранить состав"}
                </button>
              </div>
            </>
          )}

          {clients.length === 0 && !error && (
            <p className="segments-editor-message">Нет доступных клиентов.</p>
          )}
        </>
      )}
    </div>
  );
}

export default SegmentMembersEditor;
