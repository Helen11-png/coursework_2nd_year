import { apiRequest } from "./apiClient.js";

// Получить все сегменты клиентов
export function getSegments() {
  return apiRequest("/segments");
}
