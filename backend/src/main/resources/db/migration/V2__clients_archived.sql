-- Архив клиентов: физически клиентов не удаляем, они остаются в delivery_log и отчётах.
ALTER TABLE clients ADD COLUMN archived BOOLEAN NOT NULL DEFAULT FALSE;