package com.mailforge.backend.report;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mailforge.backend.common.ApiException;

/** Отчёты и KPI по данным журнала доставки. */
@Service
public class ReportService {

    /** Отчёт по одной кампании. successRate в процентах (null, пока нет завершённых отправок). */
    public record CampaignReport(
            long campaignId,
            String campaignName,
            String status,
            long segmentSize,
            long queuedTotal,
            long skippedWithoutConsent,
            long queued,
            long sent,
            long failed,
            Double successRate,
            long queuedWithoutConsent,
            int kpiThreshold,
            boolean kpiReached,
            Instant startedAt,
            Instant lastSentAt) { }

    /** Сводка по всем кампаниям. */
    public record SummaryReport(
            long campaigns,
            long sent,
            long failed,
            long queued,
            Double successRate,
            long queuedWithoutConsent,
            int kpiThreshold,
            boolean kpiReached) { }

    private final JdbcTemplate jdbc;

    public ReportService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public CampaignReport campaign(long id) {
        List<CampaignReport> found = jdbc.query(
                "SELECT cm.id, cm.name, cm.status, "
                        + "(SELECT count(*) FROM segment_clients sc WHERE sc.segment_id = cm.segment_id) AS segment_size, "
                        + "count(d.id) AS queued_total, "
                        + "count(*) FILTER (WHERE d.status = 'QUEUED') AS queued, "
                        + "count(*) FILTER (WHERE d.status = 'SENT') AS sent, "
                        + "count(*) FILTER (WHERE d.status = 'FAILED') AS failed, "
                        + "count(*) FILTER (WHERE c.consent_flag = FALSE) AS without_consent, "
                        + "min(d.queued_at) AS started_at, max(d.sent_at) AS last_sent_at "
                        + "FROM campaigns cm "
                        + "LEFT JOIN delivery_log d ON d.campaign_id = cm.id "
                        + "LEFT JOIN clients c ON c.id = d.client_id "
                        + "WHERE cm.id = ? GROUP BY cm.id",
                (rs, i) -> {
                    long sent = rs.getLong("sent");
                    long failed = rs.getLong("failed");
                    long queuedTotal = rs.getLong("queued_total");
                    long segmentSize = rs.getLong("segment_size");
                    Double rate = rate(sent, failed);
                    int threshold = threshold();
                    return new CampaignReport(
                            rs.getLong("id"), rs.getString("name"), rs.getString("status"),
                            segmentSize, queuedTotal, Math.max(0, segmentSize - queuedTotal),
                            rs.getLong("queued"), sent, failed, rate,
                            rs.getLong("without_consent"), threshold,
                            rate != null && rate >= threshold,
                            instant(rs.getTimestamp("started_at")), instant(rs.getTimestamp("last_sent_at")));
                }, id);
        if (found.isEmpty()) {
            throw ApiException.notFound("Кампания");
        }
        return found.get(0);
    }

    @Transactional(readOnly = true)
    public SummaryReport summary() {
        Long campaigns = jdbc.queryForObject("SELECT count(*) FROM campaigns", Long.class);
        return jdbc.queryForObject(
                "SELECT count(*) FILTER (WHERE d.status = 'SENT') AS sent, "
                        + "count(*) FILTER (WHERE d.status = 'FAILED') AS failed, "
                        + "count(*) FILTER (WHERE d.status = 'QUEUED') AS queued, "
                        + "count(*) FILTER (WHERE c.consent_flag = FALSE) AS without_consent "
                        + "FROM delivery_log d JOIN clients c ON c.id = d.client_id",
                (rs, i) -> {
                    long sent = rs.getLong("sent");
                    long failed = rs.getLong("failed");
                    Double rate = rate(sent, failed);
                    int threshold = threshold();
                    return new SummaryReport(campaigns == null ? 0 : campaigns, sent, failed,
                            rs.getLong("queued"), rate, rs.getLong("without_consent"),
                            threshold, rate != null && rate >= threshold);
                });
    }

    /** Записи журнала кампании для выгрузки в CSV. */
    @Transactional(readOnly = true)
    public String exportCsv(long campaignId) {
        campaign(campaignId); // проверка, что кампания существует
        StringBuilder csv = new StringBuilder("﻿email;status;attempts;sent_at;last_error\n");
        jdbc.query(
                "SELECT c.email, d.status, d.attempt_count, d.sent_at, d.last_error "
                        + "FROM delivery_log d JOIN clients c ON c.id = d.client_id "
                        + "WHERE d.campaign_id = ? ORDER BY d.id",
                rs -> {
                    Timestamp sentAt = rs.getTimestamp("sent_at");
                    csv.append(cell(rs.getString("email"))).append(';')
                            .append(cell(rs.getString("status"))).append(';')
                            .append(rs.getInt("attempt_count")).append(';')
                            .append(sentAt == null ? "" : sentAt.toInstant().toString()).append(';')
                            .append(cell(rs.getString("last_error"))).append('\n');
                }, campaignId);
        return csv.toString();
    }

    private int threshold() {
        List<String> values = jdbc.queryForList(
                "SELECT value FROM settings WHERE key = 'kpi.success_threshold'", String.class);
        if (values.isEmpty()) {
            return 99;
        }
        try {
            return Integer.parseInt(values.get(0).trim());
        } catch (NumberFormatException e) {
            return 99;
        }
    }

    private static Double rate(long sent, long failed) {
        long done = sent + failed;
        if (done == 0) {
            return null;
        }
        return Math.round(sent * 1000.0 / done) / 10.0;
    }

    private static String cell(String value) {
        if (value == null) {
            return "";
        }
        String escaped = value.replace("\"", "\"\"").replace("\n", " ").replace("\r", " ");
        return "\"" + escaped + "\"";
    }

    private static Instant instant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
