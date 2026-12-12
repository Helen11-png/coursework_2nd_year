package com.mailforge.backend.audit;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.mailforge.backend.common.PageResponse;

/** Экран администратора: список действий. GET /api/audit?entityType&action&page&size. Только ADMIN. */
@RestController
@RequestMapping("/api/audit")
@PreAuthorize("hasRole('ADMIN')")
public class AuditController {

    private final JdbcTemplate jdbc;

    public AuditController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public PageResponse<AuditItem> list(@RequestParam(required = false) String entityType,
                                        @RequestParam(required = false) String action,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size) {
        PageResponse.pageable(page, size, Sort.unsorted());   // только проверка page и size

        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (entityType != null && !entityType.isBlank()) {
            where.append(" AND a.entity_type = ?");
            args.add(entityType);
        }
        if (action != null && !action.isBlank()) {
            where.append(" AND a.action = ?");
            args.add(action);
        }
        Long total = jdbc.queryForObject("SELECT count(*) FROM audit_log a" + where, Long.class, args.toArray());
        long totalElements = total == null ? 0 : total;

        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add((long) page * size);
        List<AuditItem> items = jdbc.query(
                "SELECT a.id, a.user_id, u.email, a.action, a.entity_type, a.entity_id, "
                        + "a.details::text AS details, a.created_at "
                        + "FROM audit_log a LEFT JOIN users u ON u.id = a.user_id" + where
                        + " ORDER BY a.id DESC LIMIT ? OFFSET ?",
                (rs, i) -> {
                    long uid = rs.getLong("user_id");
                    Long userId = rs.wasNull() ? null : uid;
                    long eid = rs.getLong("entity_id");
                    Long entityId = rs.wasNull() ? null : eid;
                    Timestamp ts = rs.getTimestamp("created_at");
                    return new AuditItem(rs.getLong("id"), userId, rs.getString("email"),
                            rs.getString("action"), rs.getString("entity_type"), entityId,
                            rs.getString("details"), ts == null ? null : ts.toInstant());
                },
                pageArgs.toArray());
        int totalPages = (int) Math.ceil(totalElements / (double) size);
        return new PageResponse<>(items, page, size, totalElements, totalPages);
    }
}
