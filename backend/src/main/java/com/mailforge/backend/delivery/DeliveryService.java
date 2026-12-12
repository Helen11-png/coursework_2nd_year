package com.mailforge.backend.delivery;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Движок отправки: ставит получателей кампании в очередь и обрабатывает очередь.
 *
 * <p>Правила:
 * <ul>
 *   <li>В очередь попадают только клиенты с согласием (consent_flag), с валидным email и не из архива.</li>
 *   <li>Повторный запуск не создаёт дублей: уникальный ключ (request_id, client_id) в delivery_log.</li>
 *   <li>Неудачная отправка повторяется через retry.delay_seconds, всего не более retry.max_attempts попыток.</li>
 *   <li>Каждая попытка записывается в delivery_attempts.</li>
 * </ul>
 */
@Service
public class DeliveryService {

    private static final Logger log = LoggerFactory.getLogger(DeliveryService.class);

    /** Условие «получателю можно писать». Используется и при создании кампании (проверка), и при постановке в очередь. */
    public static final String ELIGIBLE_CLIENT =
            "c.consent_flag = TRUE AND c.is_email_valid = TRUE AND c.archived = FALSE";

    private static final String ENQUEUE_SQL =
            "INSERT INTO delivery_log (campaign_id, client_id, request_id, status) "
            + "SELECT CAST(? AS BIGINT), c.id, CAST(? AS VARCHAR), 'QUEUED' "
            + "FROM segment_clients sc JOIN clients c ON c.id = sc.client_id "
            + "WHERE sc.segment_id = ? AND " + ELIGIBLE_CLIENT + " "
            + "ON CONFLICT (request_id, client_id) DO NOTHING";

    private static final String DUE_SQL =
            "SELECT d.id, d.attempt_count, c.email, cm.name AS campaign_name, v.html_body "
            + "FROM delivery_log d "
            + "JOIN clients c ON c.id = d.client_id "
            + "JOIN campaigns cm ON cm.id = d.campaign_id "
            + "JOIN template_versions v ON v.id = cm.template_version_id "
            + "WHERE d.status = 'QUEUED' AND (d.next_retry_at IS NULL OR d.next_retry_at <= now()) "
            + "ORDER BY d.id LIMIT 50 FOR UPDATE OF d SKIP LOCKED";

    private static final String FINISH_SQL =
            "UPDATE campaigns c SET status = CASE "
            + "WHEN EXISTS (SELECT 1 FROM delivery_log d WHERE d.campaign_id = c.id AND d.status = 'SENT') "
            + "  OR NOT EXISTS (SELECT 1 FROM delivery_log d WHERE d.campaign_id = c.id) THEN 'FINISHED' "
            + "ELSE 'FAILED' END "
            + "WHERE c.status = 'PROCESSING' "
            + "AND NOT EXISTS (SELECT 1 FROM delivery_log d WHERE d.campaign_id = c.id AND d.status = 'QUEUED')";

    private record DueRow(long id, int attemptCount, String email, String campaignName, String html) { }

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final MailSender sender;

    public DeliveryService(JdbcTemplate jdbc, TransactionTemplate tx, MailSender sender) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.sender = sender;
    }

    /**
     * Запускает кампанию: SCHEDULED -> PROCESSING и постановка получателей в очередь.
     * Вызывать внутри транзакции. Возвращает число поставленных в очередь писем (0, если кампания уже запущена).
     */
    public int start(long campaignId) {
        int changed = jdbc.update(
                "UPDATE campaigns SET status = 'PROCESSING' WHERE id = ? AND status = 'SCHEDULED'", campaignId);
        if (changed == 0) {
            return 0;
        }
        Long segmentId = jdbc.queryForObject("SELECT segment_id FROM campaigns WHERE id = ?", Long.class, campaignId);
        int queued = jdbc.update(ENQUEUE_SQL, campaignId, "campaign-" + campaignId, segmentId);
        log.info("Кампания {} запущена, в очередь поставлено писем: {}", campaignId, queued);
        return queued;
    }

    /** Запускает кампании, у которых наступило время отправки. */
    public int launchDueCampaigns() {
        List<Long> ids = jdbc.queryForList(
                "SELECT id FROM campaigns WHERE status = 'SCHEDULED' "
                        + "AND (scheduled_at IS NULL OR scheduled_at <= now()) ORDER BY id", Long.class);
        for (Long id : ids) {
            tx.executeWithoutResult(status -> start(id));
        }
        return ids.size();
    }

    /** Обрабатывает одну порцию очереди (до 50 писем). Возвращает, сколько писем обработано. */
    public int processBatch() {
        Integer processed = tx.execute(status -> doProcess());
        return processed == null ? 0 : processed;
    }

    private int doProcess() {
        int maxAttempts = intSetting("retry.max_attempts", 3);
        int delaySeconds = intSetting("retry.delay_seconds", 30);

        List<DueRow> rows = jdbc.query(DUE_SQL, (rs, i) -> new DueRow(
                rs.getLong("id"),
                rs.getInt("attempt_count"),
                rs.getString("email"),
                rs.getString("campaign_name"),
                rs.getString("html_body")));

        for (DueRow row : rows) {
            SendResult result;
            try {
                result = sender.send(row.email(), row.campaignName(), row.html());
            } catch (RuntimeException e) {
                result = SendResult.failed("Ошибка отправки: " + e.getMessage());
            }

            int attemptNo = row.attemptCount() + 1;
            String response = abbreviate(result.response(), 500);

            jdbc.update("INSERT INTO delivery_attempts (delivery_log_id, attempt_no, status, provider_response) "
                    + "VALUES (?, ?, ?, ?)", row.id(), attemptNo, result.ok() ? "SENT" : "FAILED", response);

            if (result.ok()) {
                jdbc.update("UPDATE delivery_log SET status = 'SENT', attempt_count = ?, sent_at = now(), "
                        + "last_error = NULL, next_retry_at = NULL WHERE id = ?", attemptNo, row.id());
            } else if (attemptNo >= maxAttempts) {
                jdbc.update("UPDATE delivery_log SET status = 'FAILED', attempt_count = ?, last_error = ?, "
                        + "next_retry_at = NULL WHERE id = ?", attemptNo, response, row.id());
            } else {
                jdbc.update("UPDATE delivery_log SET attempt_count = ?, last_error = ?, "
                        + "next_retry_at = now() + (CAST(? AS INT) * INTERVAL '1 second') WHERE id = ?",
                        attemptNo, response, delaySeconds, row.id());
            }
        }

        jdbc.update(FINISH_SQL);
        return rows.size();
    }

    private int intSetting(String key, int defaultValue) {
        List<String> values = jdbc.queryForList("SELECT value FROM settings WHERE key = ?", String.class, key);
        if (values.isEmpty()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(values.get(0).trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private static String abbreviate(String text, int max) {
        if (text == null) {
            return null;
        }
        return text.length() <= max ? text : text.substring(0, max);
    }
}
