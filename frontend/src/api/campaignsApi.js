import { apiRequest } from "./apiClient.js";

// Получить все кампании
export function getCampaigns() {
  return apiRequest("/campaigns");
}

// Получить одну кампанию
export function getCampaign(id) {
  return apiRequest(`/campaigns/${id}`);
}

// Создать кампанию
export function createCampaign(data) {
  return apiRequest("/campaigns", {
    method: "POST",
    body: data,
  });
}

export function launchCampaign(id) {
  return apiRequest(`/campaigns/${id}/launch`, {
    method: "POST",
  });
}

export function getCampaignPreview(id) {
  return apiRequest(`/campaigns/${id}/preview`);
}
