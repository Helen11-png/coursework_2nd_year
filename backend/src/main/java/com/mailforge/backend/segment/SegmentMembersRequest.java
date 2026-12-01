package com.mailforge.backend.segment;

import java.util.List;

import jakarta.validation.constraints.NotNull;

/** Новый состав сегмента: заменяет прежний целиком. */
public record SegmentMembersRequest(
        @NotNull(message = "обязательное поле")
        List<@NotNull(message = "id не может быть пустым") Long> clientIds) {
}