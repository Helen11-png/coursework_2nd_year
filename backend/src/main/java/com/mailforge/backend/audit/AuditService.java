package com.mailforge.backend.audit;

import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import com.mailforge.backend.auth.AppUser;

/**
 * Запись действий в журнал аудита (таблица audit_log).
 * Пользователь берётся из сессии. Вызывайте record внутри той же транзакции, что и само изменение:
 * тогда запись откатится вместе с ним.
 */
@Service
public class AuditService {

    private final JdbcTemplate jdbc;

    public AuditService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * @param action     что сделано, например CLIENT_CREATED, SEGMENT_DELETED, CAMPAIGN_LAUNCHED
     * @param entityType тип объекта: CLIENT, SEGMENT, TEMPLATE, CAMPAIGN, USER, SETTING
     * @param entityId   id объекта (может быть null)
     * @param details    подробности (строки, числа, true/false); не кладите сюда пароли
     */
    public void record(String action, String entityType, Long entityId, Map<String, Object> details) {
        jdbc.update("INSERT INTO audit_log (user_id, action, entity_type, entity_id, details) "
                        + "VALUES (?, ?, ?, ?, ?::jsonb)",
                currentUserId(), action, entityType, entityId, toJson(details));
    }

    private static Long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AppUser user) {
            return user.getId();
        }
        return null;   // системное действие (планировщик, заполнение демо-данных)
    }

    static String toJson(Map<String, Object> details) {
        if (details == null || details.isEmpty()) {
            return "{}";
        }
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Object> e : details.entrySet()) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            sb.append(quote(e.getKey())).append(':');
            Object v = e.getValue();
            if (v == null) {
                sb.append("null");
            } else if (v instanceof Number || v instanceof Boolean) {
                sb.append(v);
            } else {
                sb.append(quote(String.valueOf(v)));
            }
        }
        return sb.append('}').toString();
    }

    private static String quote(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }
}
