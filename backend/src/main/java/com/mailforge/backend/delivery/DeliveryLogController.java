package com.mailforge.backend.delivery;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.mailforge.backend.common.ApiException;
import com.mailforge.backend.common.PageResponse;

/** Журнал доставки: GET /api/delivery-log?campaignId=&status=&page=&size= */
@RestController
@RequestMapping("/api/delivery-log")
public class DeliveryLogController {

    private static final Set<String> STATUSES = Set.of("QUEUED", "SENT", "FAILED");

    private static final String FROM_SQL =
            "FROM delivery_log d JOIN campaigns cm ON cm.id = d.campaign_id JOIN clients c ON c.id = d.client_id";

    private static final RowMapper<DeliveryLogItem> MAPPER = (rs, i) -> new DeliveryLogItem(
            rs.getLong("id"),
            rs.getLong("campaign_id"),
            rs.getString("campaign_name"),
            rs.getLong("client_id"),
            rs.getString("email"),
            rs.getString("status"),
            rs.getInt("attempt_count"),
            instant(rs.getTimestamp("sent_at")),
            instant(rs.getTimestamp("queued_at")),
            instant(rs.getTimestamp("next_retry_at")),
            rs.getString("last_error"));

    private final JdbcTemplate jdbc;

    public DeliveryLogController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public PageResponse<DeliveryLogItem> list(@RequestParam(required = false) Long campaignId,
                                              @RequestParam(required = false) String status,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageResponse.pageable(page, size, Sort.by("id"));

        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (campaignId != null) {
            where.append(" AND d.campaign_id = ?");
            args.add(campaignId);
        }
        if (status != null && !status.isBlank()) {
            String normalized = status.trim().toUpperCase();
            if (!STATUSES.contains(normalized)) {
                throw ApiException.badRequest("INVALID_PARAMETER", "Статус должен быть QUEUED, SENT или FAILED");
            }
            where.append(" AND d.status = ?");
            args.add(normalized);
        }

        Long total = jdbc.queryForObject("SELECT count(*) " + FROM_SQL + where, Long.class, args.toArray());
        long totalElements = total == null ? 0 : total;

        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageable.getPageSize());
        pageArgs.add(pageable.getOffset());
        List<DeliveryLogItem> items = jdbc.query(
                "SELECT d.id, d.campaign_id, cm.name AS campaign_name, d.client_id, c.email, d.status, "
                        + "d.attempt_count, d.sent_at, d.queued_at, d.next_retry_at, d.last_error "
                        + FROM_SQL + where + " ORDER BY d.id DESC LIMIT ? OFFSET ?",
                MAPPER, pageArgs.toArray());

        int totalPages = (int) Math.ceil(totalElements / (double) pageable.getPageSize());
        return new PageResponse<>(items, pageable.getPageNumber(), pageable.getPageSize(), totalElements, totalPages);
    }

    private static Instant instant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
