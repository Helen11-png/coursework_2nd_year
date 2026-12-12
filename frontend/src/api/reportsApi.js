import { apiRequest } from "./apiClient.js";

// Получить отчёт по одной кампании
export function getCampaignReport(campaignId) {
  return apiRequest(`/reports/campaigns/${campaignId}`);
}

// Получить общую статистику всех кампаний
export function getReportsSummary() {
  return apiRequest("/reports/summary");
}
