# API кампаний, журнала доставки и отчётов

Для фронтенда. Все методы требуют входа (cookie сессии, см. [auth.md](auth.md)). Ошибки приходят в общем формате ([api-errors.md](api-errors.md)).
Изменять данные (создавать и запускать кампании) могут роли `MARKETER` и `ADMIN`; `ANALYST` только читает (иначе `403 FORBIDDEN`).

## Как идёт кампания

```
POST /api/campaigns          создаёт кампанию, статус SCHEDULED (снимок шаблона фиксируется сразу)
   ↓ наступило время scheduledAt (или POST /{id}/launch)
PROCESSING                    получатели поставлены в очередь, письма уходят
   ↓ все письма обработаны
FINISHED                      хотя бы одно письмо отправлено
FAILED                        ни одно письмо не доставлено
```

Получатели: клиенты сегмента, у которых есть согласие, корректный email и которые не в архиве. Остальные в очередь не попадают.
Неудачная отправка повторяется (по умолчанию до 3 попыток), после этого письмо получает статус `FAILED`.

## Кампании

### GET /api/campaigns
Список (новые сверху), без пагинации. Подходит для выпадающего списка на странице журнала.

```json
[
  {
    "id": 3,
    "name": "Приветственное письмо → Новые клиенты",
    "templateId": 1,
    "templateName": "Приветственное письмо",
    "templateVersionNo": 1,
    "segmentId": 2,
    "segmentName": "Новые клиенты",
    "scheduledAt": "2026-12-14T10:00:00Z",
    "status": "PROCESSING",
    "createdAt": "2026-12-13T18:20:11.512Z",
    "queuedCount": 3,
    "sentCount": 5,
    "failedCount": 0
  }
]
```

### GET /api/campaigns/{id}
Одна кампания, поля те же.

### POST /api/campaigns
Создать и запланировать.

```json
{
  "name": "Весенняя акция",
  "templateId": 1,
  "segmentId": 2,
  "scheduledAt": "2026-12-14T10:00:00Z"
}
```

- `name` необязательное. Если пусто, название будет «шаблон → сегмент».
- `scheduledAt` необязательное. **Формат ISO с часовым поясом.** Поле `datetime-local` отдаёт строку без пояса, поэтому нужно слать
  `new Date(значение).toISOString()`. Если не указать, кампания стартует при ближайшем цикле отправки (через несколько секунд).
- Ответ `201`: объект кампании, статус `SCHEDULED`.

Ошибки:

| HTTP | `code` | Когда |
|---|---|---|
| 400 | `VALIDATION_ERROR` | не выбран шаблон или сегмент (подробности в `fields`) |
| 400 | `NO_ELIGIBLE_RECIPIENTS` | в сегменте нет ни одного клиента с согласием |
| 404 | `NOT_FOUND` | шаблон или сегмент не найден |
| 409 | `TEMPLATE_ARCHIVED` | выбран архивный шаблон |

### POST /api/campaigns/{id}/launch
Запустить сразу, не дожидаясь времени (удобно для демонстрации). Ответ `200`: кампания со статусом `PROCESSING`.
Повторный запуск: `409 CAMPAIGN_NOT_SCHEDULED`.

## Журнал доставки

### GET /api/delivery-log
Параметры (все необязательные): `campaignId`, `status` (`QUEUED`, `SENT`, `FAILED`), `page` (с 0), `size` (по умолчанию 20, максимум 100).
Новые записи сверху.

```json
{
  "items": [
    {
      "id": 17,
      "campaignId": 3,
      "campaignName": "Приветственное письмо → Новые клиенты",
      "clientId": 13,
      "email": "yulia.orlova@example.com",
      "status": "SENT",
      "attemptCount": 1,
      "sentAt": "2026-12-13T18:20:15.101Z",
      "queuedAt": "2026-12-13T18:20:12.004Z",
      "nextRetryAt": null,
      "lastError": null
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 8,
  "totalPages": 1
}
```

Пока кампания в статусе `PROCESSING`, записи меняются: на странице журнала удобно обновлять данные раз в 3 секунды.
У записи `QUEUED` после неудачной попытки заполнено `lastError`, а `nextRetryAt` показывает время следующей попытки.

## Отчёты

### GET /api/reports/campaigns/{id}

```json
{
  "campaignId": 3,
  "campaignName": "Приветственное письмо → Новые клиенты",
  "status": "FINISHED",
  "segmentSize": 10,
  "queuedTotal": 8,
  "skippedWithoutConsent": 2,
  "queued": 0,
  "sent": 8,
  "failed": 0,
  "successRate": 100.0,
  "queuedWithoutConsent": 0,
  "kpiThreshold": 99,
  "kpiReached": true,
  "startedAt": "2026-12-13T18:20:12.004Z",
  "lastSentAt": "2026-12-13T18:20:15.350Z"
}
```

- `segmentSize`: сколько клиентов в сегменте; `skippedWithoutConsent`: сколько из них не попало в очередь (нет согласия, архив).
- `successRate`: процент `sent / (sent + failed)`, `null`, пока нет итогов.
- `queuedWithoutConsent` должен быть всегда `0` (ключевой показатель проекта).
- `kpiReached`: достигнут ли порог успешных отправок (`kpiThreshold`, по умолчанию 99%).

### GET /api/reports/summary
Сводка по всем кампаниям (для главной страницы).

```json
{
  "campaigns": 3,
  "sent": 21,
  "failed": 1,
  "queued": 0,
  "successRate": 95.5,
  "queuedWithoutConsent": 0,
  "kpiThreshold": 99,
  "kpiReached": false
}
```

### GET /api/reports/campaigns/{id}/export
Скачивание журнала кампании в CSV (разделитель `;`, кодировка UTF-8, открывается в Excel).
Это обычная ссылка, `fetch` не нужен: `<a href="/api/reports/campaigns/3/export">Скачать CSV</a>`.

## Демонстрационные данные и пользователи (профиль dev)

При запуске в профиле `dev` создаются 30 тестовых клиентов (4 из них без согласия), сегменты «Все подписчики», «Новые клиенты»,
«Постоянные клиенты», «VIP-клиенты» и два шаблона. Также создаются демонстрационные пользователи для показа ролей:

| Логин | Пароль | Роль |
|---|---|---|
| `marketer@mailforge.local` | `Demo12345` | маркетолог |
| `analyst@mailforge.local` | `Demo12345` | аналитик |

Администратор: логин и пароль из `infra/.env` (`ADMIN_LOGIN`, `ADMIN_PASSWORD`).

## KPI, настройки и аудит

Все ответы в формате ошибок из `api-errors.md`.

### GET /api/kpi
Доступно всем вошедшим. Сводка по всем кампаниям: `campaigns`, `sent`, `failed`, `queued`, `successRate` (в процентах, `null`, пока нет завершённых отправок), `queuedWithoutConsent` (должно быть `0`), `kpiThreshold`, `kpiReached`.

### GET /api/settings (только ADMIN)
Список настроек: `[{ "key": "retry.max_attempts", "value": "3", "description": "...", "min": 1, "max": 10 }]`.

### PUT /api/settings/{key} (только ADMIN)
Тело: `{ "value": "5" }`. Значение целое, в пределах `min`..`max` из списка. Ответ: обновлённая настройка. Ошибки: `400 INVALID_SETTING_VALUE`, `404 SETTING_NOT_FOUND`.

### GET /api/audit?entityType=&action=&page=0&size=20 (только ADMIN)
Страница журнала действий, новые сверху: `id`, `userId`, `userEmail`, `action`, `entityType`, `entityId`, `details` (JSON в виде текста), `createdAt`.

### Выгрузка CSV
`GET /api/reports/campaigns/{id}/report.csv` (то же, что `/export`).

### Блокировка входа
После 5 неверных паролей подряд `POST /api/auth/login` отвечает `423 ACCOUNT_LOCKED` в течение 15 минут, даже если пароль верный.

### GET /api/campaigns/{id}/preview
HTML письма из снимка шаблона, закреплённого за кампанией (FR-05). Если шаблон потом изменили, здесь останется прежняя версия. Ответ: `{ "campaignId": 7, "templateVersionNo": 1, "htmlBody": "<p>...</p>" }`. `404 NOT_FOUND`, если кампании нет. Показывать в `iframe` через `srcdoc`.
