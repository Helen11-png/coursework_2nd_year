-- =====================================================================
-- NFR-04: синтетический набор «1 000 клиентов» для нагрузочного прогона.
--
-- Почему SQL, а не импорт: POST /api/clients/import (FR-08) на 13.12.2026
-- ещё не реализован, а нагрузочный прогон нужен на пилотном объёме.
-- Когда импорт появится, этот же набор можно загружать через API
-- (файл на 1 000 строк) — результат замера не изменится.
--
-- Состав набора:
--   1 000 клиентов, email load-1..load-1000@example.com;
--   каждый 10-й (100 шт.) — без согласия (consent_flag = false);
--   каждый 47-й (~21 шт.) — с is_email_valid = false;
--   каждый 33-й (~30 шт.) — архивный (archived = true);
--   сегмент «Нагрузочный прогон (1 000)» со всеми 1 000 клиентами.
--
-- Клиенты без согласия и невалидные/архивные специально включены в
-- сегмент: на запуске кампании проверяется фильтр FR-12 и видно, сколько
-- получателей отсечено (skippedWithoutConsent в отчёте).
-- Ожидаемый итог: 1 000 в наборе, 854 подходят под фильтр, 146 отсечены
-- (фильтр ELIGIBLE_CLIENT: согласие, валидный email, не архив).
--
-- Скрипт запускается на БД, где уже создан хотя бы один пользователь
-- (backend стартовал и AdminSeeder создал администратора).
--
-- Запуск: psql ... -f docs/tests/sql/seed-1000-clients.sql
-- =====================================================================

BEGIN;

INSERT INTO clients (email, full_name, consent_flag, consent_at, is_email_valid, archived)
SELECT 'load-' || g || '@example.com',
       'Нагрузочный клиент ' || g,
       (g % 10 <> 0),
       CASE WHEN g % 10 <> 0 THEN now() END,
       (g % 47 <> 0),
       (g % 33 = 0)
FROM generate_series(1, 1000) AS g
ON CONFLICT DO NOTHING;

INSERT INTO segments (name, description, created_by)
SELECT 'Нагрузочный прогон (1 000)',
       'Синтетический сегмент для замера NFR-04 и SQL-проверки FR-12',
       (SELECT id FROM users ORDER BY id LIMIT 1)
WHERE NOT EXISTS (SELECT 1 FROM segments WHERE name = 'Нагрузочный прогон (1 000)');

INSERT INTO segment_clients (segment_id, client_id)
SELECT s.id, c.id
FROM segments s
CROSS JOIN clients c
WHERE s.name = 'Нагрузочный прогон (1 000)'
  AND c.email LIKE 'load-%@example.com'
ON CONFLICT DO NOTHING;

COMMIT;

-- Контроль набора: total = 1000; eligible — сколько должно попасть в очередь.
SELECT count(*)                                                   AS total,
       count(*) FILTER (WHERE consent_flag AND is_email_valid AND NOT archived) AS eligible,
       count(*) FILTER (WHERE NOT consent_flag)                   AS no_consent,
       count(*) FILTER (WHERE NOT is_email_valid)                 AS invalid_email,
       count(*) FILTER (WHERE archived)                           AS archived
FROM clients
WHERE email LIKE 'load-%@example.com';
