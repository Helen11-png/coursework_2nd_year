package com.mailforge.backend.campaign;

import java.time.Instant;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Создание кампании. Название необязательное (если пусто, будет «шаблон → сегмент»).
 * scheduledAt: момент отправки в формате ISO с часовым поясом, например 2026-12-14T10:00:00Z.
 * Если не указан, кампания отправится при ближайшем цикле отправщика.
 */
public record CampaignRequest(
        @Size(max = 100, message = "не длиннее 100 символов") String name,
        @NotNull(message = "выберите шаблон") Long templateId,
        @NotNull(message = "выберите сегмент") Long segmentId,
        Instant scheduledAt) {
}
