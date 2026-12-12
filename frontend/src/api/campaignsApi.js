import { apiRequest } from "./apiClient.js";

// Получить все созданные кампании
export function getCampaigns() {
  return apiRequest("/campaigns");
}

// Получить одну кампанию по ID
export function getCampaign(id) {
  return apiRequest(`/campaigns/${id}`);
}

// Создать новую кампанию
export function createCampaign(data) {
  return apiRequest("/campaigns", {
    method: "POST",
    body: data,
  });
}

// Запустить запланированную кампанию немедленно
export function launchCampaign(id) {
  return apiRequest(`/campaigns/${id}/launch`, {
    method: "POST",
  });
}
