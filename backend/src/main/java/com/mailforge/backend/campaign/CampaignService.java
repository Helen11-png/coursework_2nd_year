package com.mailforge.backend.campaign;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mailforge.backend.audit.AuditService;
import com.mailforge.backend.common.ApiException;
import com.mailforge.backend.delivery.DeliveryService;
import com.mailforge.backend.template.CurrentUserProvider;

/**
 * Кампании: шаблон + сегмент + время отправки.
 * При создании делается снимок шаблона (template_versions), чтобы последующие правки шаблона не меняли
 * уже запланированную рассылку.
 */
@Service
public class CampaignService {

    private static final String SELECT_SQL =
            "SELECT c.id, c.name, c.template_id, t.name AS template_name, v.version_no, "
            + "c.segment_id, s.name AS segment_name, c.scheduled_at, c.status, c.created_at, "
            + "(SELECT count(*) FROM delivery_log d WHERE d.campaign_id = c.id AND d.status = 'QUEUED') AS queued_count, "
            + "(SELECT count(*) FROM delivery_log d WHERE d.campaign_id = c.id AND d.status = 'SENT') AS sent_count, "
            + "(SELECT count(*) FROM delivery_log d WHERE d.campaign_id = c.id AND d.status = 'FAILED') AS failed_count "
            + "FROM campaigns c "
            + "JOIN templates t ON t.id = c.template_id "
            + "JOIN segments s ON s.id = c.segment_id "
            + "LEFT JOIN template_versions v ON v.id = c.template_version_id ";

    private static final RowMapper<CampaignResponse> MAPPER = (rs, i) -> new CampaignResponse(
            rs.getLong("id"),
            rs.getString("name"),
            rs.getLong("template_id"),
            rs.getString("template_name"),
            rs.getObject("version_no", Integer.class),
            rs.getLong("segment_id"),
            rs.getString("segment_name"),
            instant(rs.getTimestamp("scheduled_at")),
            rs.getString("status"),
            instant(rs.getTimestamp("created_at")),
            rs.getLong("queued_count"),
            rs.getLong("sent_count"),
            rs.getLong("failed_count"));

    private final JdbcTemplate jdbc;
    private final CurrentUserProvider currentUser;
    private final DeliveryService delivery;
    private final AuditService audit;

    public CampaignService(JdbcTemplate jdbc, CurrentUserProvider currentUser, DeliveryService delivery,
                           AuditService audit) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
        this.delivery = delivery;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<CampaignResponse> list() {
        return jdbc.query(SELECT_SQL + "ORDER BY c.id DESC", MAPPER);
    }

    /** Предпросмотр: HTML из снимка шаблона (template_versions), который закреплён за кампанией. */
    @Transactional(readOnly = true)
    public CampaignPreview preview(long id) {
        List<CampaignPreview> found = jdbc.query(
                "SELECT c.id, v.version_no, v.html_body FROM campaigns c "
                        + "JOIN template_versions v ON v.id = c.template_version_id WHERE c.id = ?",
                (rs, i) -> new CampaignPreview(rs.getLong("id"), rs.getInt("version_no"), rs.getString("html_body")),
                id);
        if (found.isEmpty()) {
            throw ApiException.notFound("Кампания");
        }
        return found.get(0);
    }

    @Transactional(readOnly = true)
    public CampaignResponse get(long id) {
        List<CampaignResponse> found = jdbc.query(SELECT_SQL + "WHERE c.id = ?", MAPPER, id);
        if (found.isEmpty()) {
            throw ApiException.notFound("Кампания");
        }
        return found.get(0);
    }

    @Transactional
    public CampaignResponse create(CampaignRequest request) {
        List<Map<String, Object>> templates = jdbc.queryForList(
                "SELECT name, html_body, archived FROM templates WHERE id = ?", request.templateId());
        if (templates.isEmpty()) {
            throw ApiException.notFound("Шаблон");
        }
        Map<String, Object> template = templates.get(0);
        if (Boolean.TRUE.equals(template.get("archived"))) {
            throw ApiException.conflict("TEMPLATE_ARCHIVED", "Архивный шаблон нельзя использовать в кампании");
        }

        List<String> segments = jdbc.queryForList(
                "SELECT name FROM segments WHERE id = ?", String.class, request.segmentId());
        if (segments.isEmpty()) {
            throw ApiException.notFound("Сегмент");
        }

        Long eligible = jdbc.queryForObject(
                "SELECT count(*) FROM segment_clients sc JOIN clients c ON c.id = sc.client_id "
                        + "WHERE sc.segment_id = ? AND " + DeliveryService.ELIGIBLE_CLIENT,
                Long.class, request.segmentId());
        if (eligible == null || eligible == 0) {
            throw ApiException.badRequest("NO_ELIGIBLE_RECIPIENTS",
                    "В сегменте нет клиентов с согласием на рассылку");
        }

        Long userId = currentUser.currentUserId();

        // снимок шаблона на момент планирования
        Integer versionNo = jdbc.queryForObject(
                "SELECT COALESCE(MAX(version_no), 0) + 1 FROM template_versions WHERE template_id = ?",
                Integer.class, request.templateId());
        Long versionId = jdbc.queryForObject(
                "INSERT INTO template_versions (template_id, version_no, html_body, created_by) "
                        + "VALUES (?, ?, ?, ?) RETURNING id",
                Long.class, request.templateId(), versionNo, template.get("html_body"), userId);

        String name = request.name() == null ? "" : request.name().strip();
        if (name.isEmpty()) {
            name = abbreviate(template.get("name") + " → " + segments.get(0), 100);
        }

        Timestamp scheduled = request.scheduledAt() == null ? null : Timestamp.from(request.scheduledAt());
        Long campaignId = jdbc.queryForObject(
                "INSERT INTO campaigns (name, template_id, template_version_id, segment_id, scheduled_at, "
                        + "status, created_by) VALUES (?, ?, ?, ?, ?, 'SCHEDULED', ?) RETURNING id",
                Long.class, name, request.templateId(), versionId, request.segmentId(), scheduled, userId);

        audit.record("CAMPAIGN_CREATED", "CAMPAIGN", campaignId,
                Map.of("templateId", request.templateId(), "segmentId", request.segmentId()));
        return get(campaignId);
    }

    /** Запустить кампанию сразу, не дожидаясь времени отправки. */
    @Transactional
    public CampaignResponse launch(long id) {
        CampaignResponse campaign = get(id);
        if (!"SCHEDULED".equals(campaign.status())) {
            throw ApiException.conflict("CAMPAIGN_NOT_SCHEDULED", "Кампания уже запущена или завершена");
        }
        delivery.start(id);
        audit.record("CAMPAIGN_LAUNCHED", "CAMPAIGN", id, Map.of());
        return get(id);
    }

    private static Instant instant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }

    private static String abbreviate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }
}
