package com.mailforge.backend.campaign;

import java.time.Instant;

/** Кампания в ответах API. Счётчики показывают прогресс отправки. */
public record CampaignResponse(
        long id,
        String name,
        long templateId,
        String templateName,
        Integer templateVersionNo,
        long segmentId,
        String segmentName,
        Instant scheduledAt,
        String status,
        Instant createdAt,
        long queuedCount,
        long sentCount,
        long failedCount) {
}
