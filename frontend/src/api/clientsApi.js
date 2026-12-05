import { apiRequest } from "./apiClient.js";

// Получение списка клиентов
export function getClients({
  q = "",
  includeArchived = false,
  page = 0,
  size = 20,
} = {}) {
  const params = new URLSearchParams();

  // Поиск по имени или email
  if (q.trim()) {
    params.set("q", q.trim());
  }

  // Показывать ли архивных клиентов
  params.set("includeArchived", String(includeArchived));

  // Номер страницы и количество записей
  params.set("page", String(page));
  params.set("size", String(size));

  return apiRequest(`/clients?${params.toString()}`);
}

// Создание нового клиента
export function createClient(client) {
  return apiRequest("/clients", {
    method: "POST",
    body: client,
  });
}

// Изменение существующего клиента
export function updateClient(id, client) {
  return apiRequest(`/clients/${id}`, {
    method: "PUT",
    body: client,
  });
}

// Отправить клиента в архив
export function archiveClient(id) {
  return apiRequest(`/clients/${id}/archive`, {
    method: "POST",
  });
}

// Восстановить клиента из архива
export function restoreClient(id) {
  return apiRequest(`/clients/${id}/restore`, {
    method: "POST",
  });
}
