package com.mailforge.backend.audit;

import java.time.Instant;

/** Строка журнала аудита. details приходит как готовый JSON-текст. */
public record AuditItem(long id, Long userId, String userEmail, String action, String entityType,
                        Long entityId, String details, Instant createdAt) { }
