-- =====================================================================
-- NFR-03: доля успешных отправок в тестовом контуре, не менее 99%.
--
-- Формула из требований: sent / (sent + failed) по последнему статусу
-- в delivery_log за период пилота. Пока идут повторы (статус QUEUED),
-- строка в расчёт не входит.
--
-- Настройки заглушки отправки берутся из settings: если
-- mock.failure_probability > 0, замер показывает работу генератора
-- сбоев, а не доставку. Для приёмки NFR-03 зафиксируйте значение
-- mock.failure_probability (для пилота — 0) в протоколе замера.
--
-- Запуск: psql ... -f docs/tests/sql/kpi-success-rate.sql
-- =====================================================================

WITH params AS (
    SELECT timestamptz '2027-05-01 00:00:00+03' AS pilot_start, -- заменить на дату начала пилота
           timestamptz '2027-06-01 00:00:00+03' AS pilot_end    -- заменить на дату конца пилота
),
pilot AS (
    SELECT d.*
    FROM delivery_log d, params p
    WHERE d.queued_at >= p.pilot_start
      AND d.queued_at <  p.pilot_end
)
SELECT count(*) FILTER (WHERE status = 'SENT')   AS sent,
       count(*) FILTER (WHERE status = 'FAILED') AS failed,
       count(*) FILTER (WHERE status = 'QUEUED') AS still_queued,
       round(100.0 * count(*) FILTER (WHERE status = 'SENT')
             / nullif(count(*) FILTER (WHERE status IN ('SENT', 'FAILED')), 0), 1) AS success_rate_pct,
       (SELECT value::int FROM settings WHERE key = 'kpi.success_threshold')            AS threshold_pct,
       (SELECT value      FROM settings WHERE key = 'mock.failure_probability')         AS mock_failure_pct,
       coalesce(round(100.0 * count(*) FILTER (WHERE status = 'SENT')
             / nullif(count(*) FILTER (WHERE status IN ('SENT', 'FAILED')), 0), 1)
             >= (SELECT value::int FROM settings WHERE key = 'kpi.success_threshold'), false) AS kpi_reached
FROM pilot;

-- Разбивка по кампаниям — видно, какая кампания тянет показатель вниз.
WITH params AS (
    SELECT timestamptz '2027-05-01 00:00:00+03' AS pilot_start,
           timestamptz '2027-06-01 00:00:00+03' AS pilot_end
)
SELECT cm.id          AS campaign_id,
       cm.name        AS campaign_name,
       count(*) FILTER (WHERE d.status = 'SENT')   AS sent,
       count(*) FILTER (WHERE d.status = 'FAILED') AS failed,
       round(100.0 * count(*) FILTER (WHERE d.status = 'SENT')
             / nullif(count(*) FILTER (WHERE d.status IN ('SENT', 'FAILED')), 0), 1) AS success_rate_pct
FROM delivery_log d
JOIN campaigns cm ON cm.id = d.campaign_id
CROSS JOIN params p
WHERE d.queued_at >= p.pilot_start
  AND d.queued_at <  p.pilot_end
GROUP BY cm.id, cm.name
ORDER BY cm.id;

-- Повторы: сколько попыток потребовалось на строку журнала.
-- Нужно для FR-13 и чтобы объяснить долю FAILED (исчерпан лимит retry.max_attempts).
WITH params AS (
    SELECT timestamptz '2027-05-01 00:00:00+03' AS pilot_start,
           timestamptz '2027-06-01 00:00:00+03' AS pilot_end
)
SELECT d.attempt_count,
       count(*) AS delivery_rows
FROM delivery_log d
CROSS JOIN params p
WHERE d.queued_at >= p.pilot_start
  AND d.queued_at <  p.pilot_end
GROUP BY d.attempt_count
ORDER BY d.attempt_count;
