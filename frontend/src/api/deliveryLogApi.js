import { apiRequest } from "./apiClient.js";

// Получить записи журнала доставки
export function getDeliveryLog({
  campaignId = "",
  status = "",
  page = 0,
  size = 20,
} = {}) {
  // Создаём параметры адреса запроса
  const params = new URLSearchParams();

  // Если выбрана конкретная кампания
  if (campaignId !== "") {
    params.set("campaignId", String(campaignId));
  }

  // Если выбран конкретный статус
  if (status !== "") {
    params.set("status", status);
  }

  // Параметры пагинации
  params.set("page", String(page));
  params.set("size", String(size));

  // Запрашиваем реальные записи у бэкенда
  return apiRequest(`/delivery-log?${params.toString()}`);
}
