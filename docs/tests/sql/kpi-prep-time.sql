-- =====================================================================
-- NFR-02: время подготовки кампании не более 30 минут (медиана по пилоту).
--
-- Методика из требований: время от создания шаблона до первого запуска
-- кампании. В схеме нет отдельного поля «кампания запущена», поэтому
-- моментом запуска считаем min(delivery_log.queued_at) — первую строку,
-- поставленную в очередь (это же значение отдаёт отчёт по кампании
-- как startedAt). Кампании, которые ещё не запускались, не учитываются.
--
-- Допущения:
--   * считается только пилотное окно — замер на демо-данных смысла не
--     имеет: в DemoDataSeeder шаблоны создаются раньше кампаний;
--   * пара «шаблон → кампания» учитывается один раз на кампанию;
--   * отрицательные значения (кампания старше шаблона) отбрасываются.
--
-- Запуск: psql ... -f docs/tests/sql/kpi-prep-time.sql
-- =====================================================================

WITH params AS (
    SELECT timestamptz '2027-05-01 00:00:00+03' AS pilot_start, -- заменить на дату начала пилота
           timestamptz '2027-06-01 00:00:00+03' AS pilot_end    -- заменить на дату конца пилота
),
launches AS (
    SELECT cm.id                    AS campaign_id,
           cm.name                  AS campaign_name,
           t.id                     AS template_id,
           t.name                   AS template_name,
           t.created_at             AS template_created_at,
           cm.created_at            AS campaign_created_at,
           min(d.queued_at)         AS launched_at
    FROM campaigns cm
    JOIN templates t ON t.id = cm.template_id
    LEFT JOIN delivery_log d ON d.campaign_id = cm.id
    GROUP BY cm.id, cm.name, t.id, t.name, t.created_at, cm.created_at
),
pilot AS (
    SELECT l.*, p.pilot_start, p.pilot_end
    FROM launches l CROSS JOIN params p
    WHERE l.launched_at IS NOT NULL
      AND l.launched_at >= p.pilot_start
      AND l.launched_at <  p.pilot_end
      AND l.launched_at >= l.template_created_at
)
SELECT count(*) AS campaigns,
       round((percentile_cont(0.5) WITHIN GROUP (
                  ORDER BY extract(epoch FROM launched_at - template_created_at) / 60.0))::numeric, 1) AS median_minutes,
       round((percentile_cont(0.9) WITHIN GROUP (
                  ORDER BY extract(epoch FROM launched_at - template_created_at) / 60.0))::numeric, 1) AS p90_minutes,
       round((max(extract(epoch FROM launched_at - template_created_at)) / 60.0)::numeric, 1)             AS max_minutes,
       CASE
           WHEN count(*) = 0 THEN 'нет данных: в окне пилота нет запущенных кампаний'
           WHEN (percentile_cont(0.5) WITHIN GROUP (
                     ORDER BY extract(epoch FROM launched_at - template_created_at) / 60.0)) <= 30
               THEN 'NFR-02 выполнен'
           ELSE 'NFR-02 не выполнен'
       END AS verdict
FROM pilot;

-- Диагностика: те же пары «шаблон → кампания» построчно, минуты.
WITH params AS (
    SELECT timestamptz '2027-05-01 00:00:00+03' AS pilot_start,
           timestamptz '2027-06-01 00:00:00+03' AS pilot_end
)
SELECT cm.id                    AS campaign_id,
       cm.name                  AS campaign_name,
       t.name                   AS template_name,
       t.created_at             AS template_created_at,
       min(d.queued_at)         AS launched_at,
       round((extract(epoch FROM min(d.queued_at) - t.created_at) / 60.0)::numeric, 1) AS minutes
FROM campaigns cm
JOIN templates t ON t.id = cm.template_id
JOIN delivery_log d ON d.campaign_id = cm.id
CROSS JOIN params p
WHERE d.queued_at >= p.pilot_start
  AND d.queued_at <  p.pilot_end
GROUP BY cm.id, cm.name, t.name, t.created_at
ORDER BY minutes DESC NULLS LAST;
