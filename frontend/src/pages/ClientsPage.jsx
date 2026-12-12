import { useEffect, useState } from "react";
import {
  getClients,
  createClient,
  updateClient,
  archiveClient,
  restoreClient,
} from "../api/clientsApi.js";
import demoClients from "../data/demoClients.json";
import "../styles/clients.css";

const PAGE_SIZE = 20;

function formatClientName(fullName) {
  if (!fullName) return "—";

  const parts = fullName.trim().split(/\s+/);

  if (parts.length === 2) {
    return `${parts[1]} ${parts[0]}`;
  }

  return fullName.trim();
}

function ClientsPage() {
  // Данные клиентов с сервера
  const [result, setResult] = useState(null);
  const [error, setError] = useState("");

  // Поиск клиентов
  const [searchText, setSearchText] = useState("");
  const [searchQuery, setSearchQuery] = useState("");

  // Номер страницы и обновление списка
  const [page, setPage] = useState(0);
  // Отображение архивных клиентов
  const [includeArchived, setIncludeArchived] = useState(false);

  // Архивирование и восстановление
  const [changingClientId, setChangingClientId] = useState(null);
  const [actionError, setActionError] = useState("");
  const [reloadKey, setReloadKey] = useState(0);

  // Загрузка демонстрационных клиентов
  const [demoLoading, setDemoLoading] = useState(false);
  const [demoMessage, setDemoMessage] = useState("");
  const [demoError, setDemoError] = useState("");

  // Форма создания клиента
  const [showCreateForm, setShowCreateForm] = useState(false);
  // ID клиента, которого редактируем
  // null означает создание нового клиента
  const [editingId, setEditingId] = useState(null);
  const [newEmail, setNewEmail] = useState("");
  const [newName, setNewName] = useState("");
  const [newConsent, setNewConsent] = useState(false);

  const [creating, setCreating] = useState(false);
  const [createError, setCreateError] = useState("");
  const [createMessage, setCreateMessage] = useState("");

  // Получение клиентов с сервера
  useEffect(() => {
    let cancelled = false;

    getClients({
      q: searchQuery,
      includeArchived,
      page,
      size: PAGE_SIZE,
    })
      .then((data) => {
        if (cancelled) return;

        setResult(data);
        setError("");
      })
      .catch((err) => {
        if (!cancelled) {
          setError(err.message || "Не удалось загрузить клиентов.");
        }
      });

    return () => {
      cancelled = true;
    };
  }, [searchQuery, includeArchived, page, reloadKey]);

  // Поиск клиентов
  function handleSearch(event) {
    event.preventDefault();

    const query = searchText.trim();

    if (query === searchQuery && page === 0) return;

    setResult(null);
    setError("");
    setPage(0);
    setSearchQuery(query);
  }

  // Сброс поиска
  function handleReset() {
    setSearchText("");

    if (searchQuery === "" && page === 0) return;

    setResult(null);
    setError("");
    setSearchQuery("");
    setPage(0);
  }

  // Переключение страницы
  function changePage(nextPage) {
    setResult(null);
    setError("");
    setPage(nextPage);
  }

  // Открытие и закрытие формы создания
  function handleToggleCreateForm() {
    setShowCreateForm((previous) => !previous);

    // Сбрасываем данные предыдущего редактирования
    setEditingId(null);
    setNewEmail("");
    setNewName("");
    setNewConsent(false);
    setCreateError("");
    setCreateMessage("");
  }

  // Открытие формы редактирования клиента
  function handleEditClient(client) {
    if (client.archived) return;

    // Запоминаем, какого клиента изменяем
    setEditingId(client.id);

    // Заполняем форму текущими данными
    setNewEmail(client.email);
    setNewName(client.fullName ?? "");
    setNewConsent(client.consentFlag);

    setCreateError("");
    setCreateMessage("");
    setShowCreateForm(true);
  }

  // Загрузка демонстрационных клиентов
  async function handleLoadDemoClients() {
    if (demoLoading) return;

    const confirmed = window.confirm(
      "Загрузить демонстрационных клиентов в базу данных?",
    );

    if (!confirmed) return;

    setDemoLoading(true);
    setDemoMessage("");
    setDemoError("");

    let created = 0;
    let existing = 0;

    try {
      for (const client of demoClients) {
        try {
          await createClient({
            email: client.email,
            fullName: client.full_name,
            consentFlag: client.consent,
          });

          created++;
        } catch (err) {
          if (err.status === 409 && err.code === "EMAIL_TAKEN") {
            existing++;
          } else {
            throw err;
          }
        }
      }

      // Сбрасываем поиск и возвращаемся на первую страницу
      setSearchText("");
      setSearchQuery("");
      setPage(0);
      setResult(null);

      // Обновляем список клиентов
      setReloadKey((previous) => previous + 1);

      setDemoMessage(
        `Добавлено клиентов: ${created}. Уже существовали: ${existing}.`,
      );
    } catch (err) {
      setDemoError(
        `Не удалось завершить загрузку: ${err.message}. ` +
          `Успешно добавлено: ${created}.`,
      );

      // Обновляем список даже после частичной загрузки
      setReloadKey((previous) => previous + 1);
    } finally {
      setDemoLoading(false);
    }
  }

  // Создание нового клиента

  // Сохранение нового или изменённого клиента
  async function handleSaveClient(event) {
    event.preventDefault();

    if (creating) return;

    setCreating(true);
    setCreateError("");
    setCreateMessage("");

    const isEditing = editingId !== null;

    try {
      const clientData = {
        email: newEmail.trim(),
        fullName: newName.trim() || null,
        consentFlag: newConsent,
      };

      if (isEditing) {
        // Обновляем существующего клиента
        await updateClient(editingId, clientData);
      } else {
        // Создаём нового клиента
        await createClient(clientData);
      }

      // Очищаем форму
      setNewEmail("");
      setNewName("");
      setNewConsent(false);
      setEditingId(null);
      setShowCreateForm(false);

      setCreateMessage(
        isEditing
          ? "Данные клиента успешно обновлены."
          : "Клиент успешно добавлен.",
      );

      // Обновляем список
      setSearchText("");
      setSearchQuery("");
      setPage(0);
      setResult(null);
      setReloadKey((previous) => previous + 1);
    } catch (err) {
      if (err.status === 409 && err.code === "EMAIL_TAKEN") {
        setCreateError("Клиент с таким email уже существует.");
      } else if (err.status === 409 && err.code === "CLIENT_ARCHIVED") {
        setCreateError("Архивного клиента нельзя редактировать.");
      } else {
        setCreateError(err.message || "Не удалось сохранить клиента.");
      }
    } finally {
      setCreating(false);
    }
  }

  // Данные для таблицы и пагинации
  const clients = result?.items ?? [];
  const totalClients = result?.totalElements ?? 0;
  const totalPages = result?.totalPages ?? 0;

  // Архивирование или восстановление клиента
  async function handleToggleArchive(client) {
    if (changingClientId !== null) return;

    // Перед архивированием просим подтверждение
    if (!client.archived) {
      const confirmed = window.confirm(
        `Отправить клиента «${client.fullName || client.email}» в архив?`,
      );

      if (!confirmed) return;
    }

    setChangingClientId(client.id);
    setActionError("");

    try {
      if (client.archived) {
        await restoreClient(client.id);
      } else {
        await archiveClient(client.id);
      }

      // Возвращаемся на первую страницу
      setPage(0);
      setResult(null);

      // Обновляем таблицу после изменения
      setReloadKey((previous) => previous + 1);
    } catch (err) {
      setActionError(err.message || "Не удалось изменить статус клиента.");
    } finally {
      setChangingClientId(null);
    }
  }

  return (
    <section className="clients-page">
      {/* Заголовок и основные кнопки */}
      <div className="clients-heading">
        <h1>Клиенты</h1>

        <div className="clients-header-actions">
          <button
            type="button"
            className="clients-reset-button"
            onClick={handleToggleCreateForm}
            disabled={creating}
            aria-expanded={showCreateForm}
          >
            {showCreateForm ? "Отменить" : "Добавить клиента"}
          </button>

          <button
            type="button"
            className="clients-find-button"
            onClick={handleLoadDemoClients}
            disabled={demoLoading}
          >
            {demoLoading ? "Загружаем..." : "Загрузить тестовых клиентов"}
          </button>

          <span className="clients-counter">
            Всего клиентов: {totalClients}
          </span>
        </div>
      </div>

      {/* Сообщение об успешном создании */}
      {createMessage && <p role="status">{createMessage}</p>}

      {/* Форма создания клиента */}
      {showCreateForm && (
        <form className="clients-create-form" onSubmit={handleSaveClient}>
          <h2>
            {editingId === null ? "Новый клиент" : "Редактирование клиента"}
          </h2>

          <label htmlFor="new-client-email">Email *</label>

          <input
            id="new-client-email"
            type="email"
            value={newEmail}
            onChange={(event) => {
              setNewEmail(event.target.value);
              setCreateError("");
            }}
            placeholder="client@example.com"
            maxLength={254}
            autoComplete="email"
            required
          />

          <label htmlFor="new-client-name">Имя клиента</label>

          <input
            id="new-client-name"
            type="text"
            value={newName}
            onChange={(event) => setNewName(event.target.value)}
            placeholder="Анна Иванова"
            maxLength={200}
          />

          <label className="clients-consent-label">
            <input
              type="checkbox"
              checked={newConsent}
              onChange={(event) => setNewConsent(event.target.checked)}
            />
            Есть согласие на получение рассылок
          </label>

          {createError && (
            <p className="clients-create-error" role="alert">
              {createError}
            </p>
          )}

          <button
            type="submit"
            className="clients-find-button"
            disabled={creating}
          >
            {creating
              ? "Сохраняем..."
              : editingId === null
                ? "Сохранить клиента"
                : "Сохранить изменения"}
          </button>
        </form>
      )}

      {/* Сообщения о загрузке тестовых клиентов */}
      {demoMessage && <p role="status">{demoMessage}</p>}

      {demoError && <p role="alert">{demoError}</p>}

      {/* Таблица клиентов */}
      {actionError && (
        <p className="clients-create-error" role="alert">
          {actionError}
        </p>
      )}
      <div className="clients-card">
        <div className="clients-card-heading">
          <h2>Список клиентов</h2>
        </div>

        {/* Поиск клиентов */}
        <form className="clients-search" onSubmit={handleSearch}>
          <input
            type="search"
            className="clients-search-input"
            placeholder="Поиск по имени или email"
            aria-label="Поиск клиентов"
            value={searchText}
            onChange={(event) => setSearchText(event.target.value)}
          />

          <button type="submit" className="clients-find-button">
            Найти
          </button>

          <button
            type="button"
            className="clients-reset-button"
            onClick={handleReset}
          >
            Сбросить
          </button>

          <label className="clients-archive-filter">
            <input
              type="checkbox"
              checked={includeArchived}
              onChange={(event) => {
                setIncludeArchived(event.target.checked);
                setPage(0);
                setResult(null);
              }}
            />
            Показать архивные
          </label>
        </form>

        {error && <p role="alert">Ошибка: {error}</p>}

        {!error && result === null && <p>Загружаем клиентов...</p>}

        {!error && result !== null && (
          <>
            <div className="clients-table-wrapper">
              <table className="clients-table">
                <thead>
                  <tr>
                    <th>Имя</th>
                    <th>Email</th>
                    <th>Согласие</th>
                    <th>Статус</th>
                    <th>Действие</th>
                  </tr>
                </thead>

                <tbody>
                  {clients.length === 0 ? (
                    <tr>
                      <td colSpan={5} className="clients-empty">
                        {searchQuery
                          ? "По вашему запросу ничего не найдено."
                          : "Пока нет клиентов. После добавления они появятся здесь."}
                      </td>
                    </tr>
                  ) : (
                    clients.map((client) => (
                      <tr key={client.id}>
                        <td>{formatClientName(client.fullName)}</td>

                        <td>{client.email}</td>

                        <td>{client.consentFlag ? "Есть" : "Нет"}</td>

                        <td>{client.archived ? "В архиве" : "Активный"}</td>

                        <td>
                          <div className="clients-actions">
                            <button
                              type="button"
                              className="clients-edit-button"
                              onClick={() => handleEditClient(client)}
                              disabled={
                                client.archived || changingClientId !== null
                              }
                            >
                              Изменить
                            </button>

                            <button
                              type="button"
                              className="clients-edit-button"
                              onClick={() => handleToggleArchive(client)}
                              disabled={changingClientId !== null}
                            >
                              {changingClientId === client.id
                                ? "Подождите..."
                                : client.archived
                                  ? "Восстановить"
                                  : "В архив"}
                            </button>
                          </div>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>

            {/* Переключение страниц */}
            {totalPages > 1 && (
              <div className="clients-pagination">
                <button
                  type="button"
                  disabled={page === 0}
                  onClick={() => changePage(page - 1)}
                >
                  Назад
                </button>

                <span>
                  Страница {page + 1} из {totalPages}
                </span>

                <button
                  type="button"
                  disabled={page + 1 >= totalPages}
                  onClick={() => changePage(page + 1)}
                >
                  Далее
                </button>
              </div>
            )}
          </>
        )}
      </div>
    </section>
  );
}

export default ClientsPage;
