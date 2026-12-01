package com.mailforge.backend.segment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Тело запроса на создание и изменение сегмента (состав задаётся отдельным методом). */
public record SegmentRequest(
        @NotBlank(message = "не должно быть пустым")
        @Size(max = 100, message = "не длиннее 100 символов")
        String name,

        @Size(max = 500, message = "не длиннее 500 символов")
        String description) {

    public SegmentRequest {
        name = (name == null || name.isBlank()) ? null : name.strip();
        description = (description == null || description.isBlank()) ? null : description.strip();
    }
}