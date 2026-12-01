import { apiRequest } from "./apiClient.js";

// Вход пользователя
export function login(email, password) {
  return apiRequest("/auth/login", {
    method: "POST",
    body: { email, password },
  });
}

// Проверка текущего пользователя
export function getCurrentUser() {
  return apiRequest("/auth/me");
}

// Выход из системы
export function logout() {
  return apiRequest("/auth/logout", {
    method: "POST",
  });
}
