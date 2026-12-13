package com.mailforge.backend.user;

import com.mailforge.backend.client.EmailRules;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Тело запроса на создание пользователя. Допустимость роли проверяет сервис (400 INVALID_ROLE). */
public record UserRequest(
        @NotBlank(message = "не должно быть пустым")
        @Size(max = EmailRules.MAX_LENGTH, message = "не длиннее 254 символов")
        @Pattern(regexp = EmailRules.PATTERN, message = "неверный формат email")
        String email,

        @NotBlank(message = "не должно быть пустым")
        @Size(min = 8, max = 64, message = "от 8 до 64 символов")
        String password,

        @NotBlank(message = "не должно быть пустым")
        @Size(max = 200, message = "не длиннее 200 символов")
        String fullName,

        @NotBlank(message = "не должно быть пустым")
        String role) {

    /** Нормализация при разборе JSON, до проверки аннотаций. Пароль не трогаем: пробелы в нём допустимы. */
    public UserRequest {
        email = EmailRules.normalize(email);
        fullName = (fullName == null || fullName.isBlank()) ? null : fullName.strip();
    }
}