package com.mailforge.backend.delivery;

import java.time.Instant;

/** Строка журнала доставки для фронтенда. */
public record DeliveryLogItem(
        long id,
        long campaignId,
        String campaignName,
        long clientId,
        String email,
        String status,
        int attemptCount,
        Instant sentAt,
        Instant queuedAt,
        Instant nextRetryAt,
        String lastError) {
}
