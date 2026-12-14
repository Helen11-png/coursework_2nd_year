# API импорта клиентов

Клиенты передаются из 1С в MailForge через REST API: 1С отправляет `POST` с JSON, MailForge проверяет каждого клиента и возвращает отчёт. Файлы CSV/JSON используются как примеры и для ручной проверки импорта.

## Способ передачи

В 1С обработка «Выгрузка клиентов в MailForge» отправляет выбранную группу клиентов двумя кнопками:

1. **«Проверить в MailForge»** — `POST /api/clients/import?dryRun=true`. MailForge проверяет данные и возвращает отчёт, в БД ничего не пишет.
2. **«Отправить в MailForge»** — `POST /api/clients/import`. MailForge сохраняет корректных клиентов и возвращает такой же отчёт.

Импорт идёт в два шага: сначала проверка, потом загрузка. Тот же эндпоинт использует экран импорта во фронтенде.

На каждое нажатие 1С выполняет три запроса: вход, импорт, выход.

## Вход

Все методы `/api/**`, кроме входа, требуют сессию (подробно в `docs/auth.md`).

```
POST /api/auth/login
Content-Type: application/json

{ "email": "admin", "password": "<пароль>" }
```

Ответ `200` приходит с заголовком `Set-Cookie: JSESSIONID=...`. 1С передаёт эту cookie в запросе импорта заголовком `Cookie: JSESSIONID=...`, а после импорта вызывает `POST /api/auth/logout`.

- Сессия живёт 8 часов без активности.
- Неверный логин или пароль: `401 INVALID_CREDENTIALS`.
- Импорт без сессии или с истёкшей сессией: `401 UNAUTHORIZED`.
- Логин и пароль вводятся в форме обработки. Логин запоминается, пароль нет.
- Пользователь для 1С: пока администратор (`admin`), потом отдельный пользователь для интеграции.

## Запрос

```
POST /api/clients/import?dryRun=true|false
Content-Type: application/json; charset=utf-8
Cookie: JSESSIONID=<из ответа на вход>
```

```json
{
  "source": "1C",
  "requestId": "3f0c9a52-7d1e-4b8a-9c3e-1a2b3c4d5e6f",
  "clients": [
    {
      "email": "mariya.fedorova@example.com",
      "full_name": "Мария Фёдорова",
      "consent": true,
      "consent_date": "2026-04-10",
      "segments": ["VIP", "Москва", "Постоянные"]
    }
  ]
}
```

| Поле | Обязательное | Тип | Комментарий |
| --- | --- | --- | --- |
| `source` | да | строка | Откуда пришли данные, из 1С всегда `"1C"` |
| `requestId` | да | строка, UUID | Новый на каждую отправку. Повтор с тем же `requestId` не создаёт дублей (KPI «дубли при повторном запросе = 0») |
| `clients` | да | массив, 1–10 000 | Клиенты, порядок важен: по нему считается `index` в ответе |

Поля клиента:

| Поле | Обязательное | Тип | Пример | Откуда в 1С | Комментарий |
| --- | --- | --- | --- | --- | --- |
| `email` | да | строка до 254 | `ivan.petrov@example.com` | Клиенты.ЭлектроннаяПочта | Уникален без учёта регистра. 1С отправляет как есть, проверку делает MailForge |
| `full_name` | нет | строка до 200 или `null` | `Иван Петров` | Клиенты.ПолноеИмя | |
| `consent` | да | `true` / `false` | `true` | Клиенты.СогласиеНаРассылку | |
| `consent_date` | нет | `"ГГГГ-ММ-ДД"` или `null` | `"2026-09-15"` | Клиенты.ДатаСогласия | |
| `segments` | нет | массив строк | `["VIP", "Москва"]` | Табличная часть Клиенты.Сегменты | Названия сегментов; пустой массив — без сегментов |

Имена полей клиента в snake_case, как в ERD.

Хранение в БД: `email` → `clients.email`, `full_name` → `clients.full_name`, `consent` → `clients.consent_flag`, `consent_date` → `clients.consent_at`, `segments` → `segments` + `segment_clients` по названию. Каждая отправка (не `dryRun`) создаёт запись в `import_batches`.

## Ответ

**200 OK** — запрос обработан, даже если часть клиентов отклонена. Отклонённые клиенты не прерывают импорт остальных.

```json
{
  "importBatchId": 2,
  "requestId": "3f0c9a52-7d1e-4b8a-9c3e-1a2b3c4d5e6f",
  "dryRun": false,
  "totalRows": 18,
  "acceptedRows": 9,
  "rejectedRows": 9,
  "errors": [
    { "index": 1, "email": null, "code": "EMAIL_REQUIRED", "message": "Не указан email" },
    { "index": 2, "email": "ivan.sokolovexample.com", "code": "EMAIL_INVALID", "message": "Неверный формат email" }
  ]
}
```

`index` — номер клиента в массиве `clients`, с единицы. При `dryRun=true` поле `importBatchId` равно `null`. Полный пример: `samples/api-import-request.json` → `samples/api-import-response.json`.

Коды отказа по клиенту:

| `code` | Когда |
| --- | --- |
| `EMAIL_REQUIRED` | Пустой или отсутствующий email |
| `EMAIL_INVALID` | Неверный формат email |
| `EMAIL_DUPLICATE_IN_REQUEST` | Такой email (без учёта регистра) уже был выше в этом же запросе |
| `EMAIL_ALREADY_EXISTS` | Клиент с таким email уже есть в MailForge |
| `CONSENT_REQUIRED` | Нет `consent` или он не `true`/`false` |
| `DATE_INVALID` | `consent_date` не в формате `ГГГГ-ММ-ДД` |
| `NAME_TOO_LONG` | `full_name` длиннее 200 символов |
| `SEGMENTS_INVALID` | `segments` не массив строк |

**Ошибки всего запроса** — в общем формате из `docs/api-errors.md`:

| HTTP | `code` | Когда |
| --- | --- | --- |
| 400 | `MALFORMED_REQUEST` | Тело не JSON |
| 400 | `VALIDATION_ERROR` | Нет `source`, `requestId` или `clients`, либо `clients` пустой |
| 400 | `IMPORT_TOO_LARGE` | В `clients` больше 10 000 записей |
| 401 | `UNAUTHORIZED` | Нет сессии или она истекла |

## Файлы CSV и JSON

Обработка 1С умеет сохранять клиентов в файлы («Сохранить в файлы»), примеры лежат в `1c/samples/`. Содержимое `clients.json` — готовый массив `clients` для запроса.

- JSON: массив объектов клиента в том же формате, что и в API, UTF-8 без BOM.
- CSV: UTF-8 без BOM, разделитель `;`, заголовок `email;full_name;consent;consent_date;segments`, кавычки по RFC 4180, сегменты через `|` (если делить их `;`, строка без кавычек разваливается на лишние колонки — см. `clients_bad_manual.csv`, строка 6).

## Правила проверки

- Пробелы в начале и в конце email обрезаются.
- Email сравнивается без учёта регистра. Если email повторяется в одном запросе, принимается первая запись, остальные отклоняются с `EMAIL_DUPLICATE_IN_REQUEST`.
- Если `consent` = `false`, дата согласия не сохраняется.
- Сегмент, которого нет в MailForge, создаётся.
- Повторный запрос с тем же `requestId` возвращает отчёт первого запроса и ничего не меняет (`requestId` хранится в `import_batches`).
- Запись в `import_batches` создаётся с `format` = `API`.
