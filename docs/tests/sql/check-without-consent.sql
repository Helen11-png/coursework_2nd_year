-- =====================================================================
-- FR-12 / T-08: SQL-проверка «0 писем без согласия».
--
-- Что проверяем: в журнал доставки (delivery_log) не попадает ни один
-- клиент без согласия, с невалидным email или архивный. Фильтр в коде
-- один — DeliveryService.ELIGIBLE_CLIENT, поэтому проверка идёт по всем
-- кампаниям сразу, без привязки к тому, как кампания запускалась.
--
-- Как запускать (пример):
--   psql "postgresql://mailforge:ПАРОЛЬ@localhost:5432/mailforge" \
--        -f docs/tests/sql/check-without-consent.sql
-- или вставить файл целиком в DBeaver / pgAdmin.
--
-- Ожидаемый результат:
--   1) rows_without_consent = 0  -> проверка пройдена;
--   2) второй запрос не возвращает строк -> нарушений нет;
--   3) третий запрос: queued = eligible (после запуска кампании).
-- =====================================================================

-- 1. Ключевой показатель: сколько строк очереди нарушают правило.
SELECT count(*) AS rows_without_consent
FROM delivery_log d
JOIN clients c ON c.id = d.client_id
WHERE NOT (c.consent_flag AND c.is_email_valid AND NOT c.archived);

-- 2. Те же строки подробно — нужны, если проверка не прошла (для разбора).
SELECT d.id            AS delivery_log_id,
       d.campaign_id,
       d.status,
       d.queued_at,
       c.id            AS client_id,
       c.email,
       c.consent_flag,
       c.is_email_valid,
       c.archived
FROM delivery_log d
JOIN clients c ON c.id = d.client_id
WHERE NOT (c.consent_flag AND c.is_email_valid AND NOT c.archived)
ORDER BY d.id;

-- 3. Контроль постановки в очередь: сколько строк попало в очередь
--    и сколько клиентов сегмента подходят по правилу.
--    После запуска кампании queued = eligible; до запуска queued = 0.
--    queued > eligible означает постановку в обход фильтра.
SELECT cm.id           AS campaign_id,
       cm.name         AS campaign_name,
       cm.status       AS campaign_status,
       count(d.id)     AS queued,
       (SELECT count(*)
        FROM segment_clients sc
        JOIN clients c2 ON c2.id = sc.client_id
        WHERE sc.segment_id = cm.segment_id
          AND c2.consent_flag
          AND c2.is_email_valid
          AND NOT c2.archived) AS eligible
FROM campaigns cm
LEFT JOIN delivery_log d ON d.campaign_id = cm.id
GROUP BY cm.id, cm.name, cm.status, cm.segment_id
ORDER BY cm.id;
