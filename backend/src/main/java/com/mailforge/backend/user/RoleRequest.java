package com.mailforge.backend.user;

import jakarta.validation.constraints.NotBlank;

/** Тело запроса на смену роли. Допустимость роли проверяет сервис (400 INVALID_ROLE). */
public record RoleRequest(
        @NotBlank(message = "не должно быть пустым")
        String role) { }