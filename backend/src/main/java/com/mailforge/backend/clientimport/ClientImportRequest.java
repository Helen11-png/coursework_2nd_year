package com.mailforge.backend.clientimport;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/**
 * Тело POST /api/clients/import. Клиенты принимаются как «сырой» JSON: ошибки типов
 * (consent строкой, segments не массивом) должны отклонять одну строку, а не весь запрос.
 */
public record ClientImportRequest(
        @NotBlank(message = "не должно быть пустым")
        @Size(max = 50, message = "не длиннее 50 символов")
        String source,

        @NotBlank(message = "не должно быть пустым")
        @Size(max = 64, message = "не длиннее 64 символов")
        String requestId,

        @NotEmpty(message = "нужен хотя бы один клиент")
        List<JsonNode> clients) {

    public ClientImportRequest {
        source = source == null ? null : source.strip();
        requestId = requestId == null ? null : requestId.strip();
    }
}
