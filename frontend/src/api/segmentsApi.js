import { apiRequest } from "./apiClient.js";

// Получить все сегменты
export function getSegments() {
  return apiRequest("/segments");
}

// Получить страницу клиентов сегмента
export function getSegmentMembers(id, page = 0, size = 20) {
  return apiRequest(`/segments/${id}/clients?page=${page}&size=${size}`);
}

// Создать новый сегмент
export function createSegment(data) {
  return apiRequest("/segments", {
    method: "POST",
    body: data,
  });
}

// Изменить название и описание сегмента
export function updateSegment(id, data) {
  return apiRequest(`/segments/${id}`, {
    method: "PUT",
    body: data,
  });
}

// Удалить сегмент
export function deleteSegment(id) {
  return apiRequest(`/segments/${id}`, {
    method: "DELETE",
  });
}

// Заменить состав сегмента
export function replaceSegmentMembers(id, clientIds) {
  return apiRequest(`/segments/${id}/clients`, {
    method: "PUT",
    body: { clientIds },
  });
}
