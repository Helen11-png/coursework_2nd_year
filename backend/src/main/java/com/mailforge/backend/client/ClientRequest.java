package com.mailforge.backend.client;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Тело запроса на создание и изменение клиента. */
public record ClientRequest(
        @NotBlank(message = "не должно быть пустым")
        @Size(max = EmailRules.MAX_LENGTH, message = "не длиннее 254 символов")
        @Email(message = "неверный формат email")
        @Pattern(regexp = EmailRules.PATTERN, message = "неверный формат email")
        String email,

        @Size(max = 200, message = "не длиннее 200 символов")
        String fullName,

        @NotNull(message = "обязательное поле")
        Boolean consentFlag) {

    /** Нормализация выполняется при разборе JSON, до проверки аннотаций. */
    public ClientRequest {
        email = EmailRules.normalize(email);
        fullName = (fullName == null || fullName.isBlank()) ? null : fullName.strip();
    }
}