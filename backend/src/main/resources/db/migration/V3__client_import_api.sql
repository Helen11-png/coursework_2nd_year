-- V3: импорт клиентов через API (POST /api/clients/import, первым его использует 1С).
--   * format = 'API' для пакетов, пришедших запросом, а не файлом;
--   * request_id — идентификатор запроса от клиента API: повтор с тем же значением
--     не создаёт дублей и возвращает сохранённый отчёт;
--   * report — отчёт, который вернули на первый запрос (тот же JSON, что в ответе API).
ALTER TABLE import_batches DROP CONSTRAINT import_batches_format_check;
ALTER TABLE import_batches ADD CONSTRAINT ck_import_batches_format
    CHECK (format IN ('CSV', 'JSON', 'API'));

ALTER TABLE import_batches ADD COLUMN request_id VARCHAR(64);
ALTER TABLE import_batches ADD COLUMN report JSONB;

CREATE UNIQUE INDEX ux_import_batches_request_id ON import_batches (request_id)
    WHERE request_id IS NOT NULL;
