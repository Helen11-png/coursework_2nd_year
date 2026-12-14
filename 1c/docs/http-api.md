# HTTP API на стороне 1С

Конфигурация публикует HTTP-сервис `MailForgeAPI`: MailForge (или любой клиент) может сам забрать из 1С клиентов, группы и сегменты, а также готовое тело запроса для `POST /api/clients/import`. Сервис только читает данные, в 1С ничего не пишет.

| Объект | Что делает |
| --- | --- |
| HTTP-сервис `MailForgeAPI` (корневой URL `mailforge`) | Шаблоны URL и обработчики, каждый обработчик вызывает общий модуль |
| Общий модуль `СервисAPIMailForge` (Сервер) | Запросы к справочникам, проверка параметров, JSON-ответы |

## Адрес

```
http://<веб-сервер>/<имя публикации>/hs/mailforge/v1/...
```

Например, при публикации под именем `MailForge1C` на локальном Apache: `http://localhost/MailForge1C/hs/mailforge/v1/ping`. Из контейнера backend (docker compose) 1С на хост-машине доступна как `http://host.docker.internal/MailForge1C/hs/mailforge/v1/...`.

## Публикация

1. Установите Apache 2.4 (или IIS) и модуль веб-расширения 1С (входит в дистрибутив платформы).
2. Загрузите конфигурацию из `1c/configuration/` и нажмите F7 (см. README, шаг 1).
3. Запустите Конфигуратор от имени администратора: «Администрирование» → «Публикация на веб-сервере…».
4. Имя: `MailForge1C`, веб-сервер: Apache 2.4, каталог: любой пустой. Отметьте «Публиковать HTTP сервисы по умолчанию» и в списке HTTP-сервисов — `MailForgeAPI`. Нажмите «Опубликовать», согласитесь на перезапуск веб-сервера.
5. Проверьте: откройте в браузере `http://localhost/MailForge1C/hs/mailforge/v1/ping`.

## Авторизация

Работает обычная авторизация 1С (HTTP Basic). Пока в базе нет пользователей, сервис доступен без логина. Если пользователи заведены, передавайте `Authorization: Basic base64(логин:пароль)` пользователя 1С (для backend лучше завести отдельного пользователя, например `mailforge`). Ответ `401` при неверном логине возвращает сама платформа.

## Общие правила

- Все ответы — JSON, UTF-8 без BOM, `Content-Type: application/json; charset=utf-8`.
- Поля клиента такие же, как в контракте импорта ([import-format.md](import-format.md)): `email`, `full_name`, `consent`, `consent_date` (`ГГГГ-ММ-ДД`), `segments`. Пустые значения — `null`.
- `id` — уникальный идентификатор ссылки 1С (UUID), он не меняется при переименовании.
- Удалённые (помеченные на удаление) клиенты, группы и сегменты не возвращаются.
- Ошибки — в общем формате MailForge (`docs/original/api-errors.md`): `{code, message, timestamp, fields[]}`.

## Методы

| Метод и путь | Что возвращает |
| --- | --- |
| `GET /v1/ping` | Проверка доступности |
| `GET /v1/groups` | Группы клиентов («Корректные», «Проблемные случаи») |
| `GET /v1/segments` | Сегменты |
| `GET /v1/clients` | Клиенты постранично, с отборами |
| `GET /v1/clients/{id}` | Один клиент |
| `GET /v1/import-request` | Готовое тело для `POST /api/clients/import` |

### Отборы `GET /v1/clients` и `GET /v1/import-request`

| Параметр | Пример | Комментарий |
| --- | --- | --- |
| `group` | `Корректные` или UUID | Группа клиентов, включая подгруппы |
| `segment` | `VIP` или UUID | Только клиенты с этим сегментом |
| `consent` | `true` / `false` | Только с согласием / без согласия |
| `email` | `ivan.petrov@example.com` | Точное совпадение |
| `limit` | `100` | Только `/v1/clients`: от 1 до 1000, по умолчанию 100 |
| `offset` | `0` | Только `/v1/clients`: сколько пропустить, по умолчанию 0 |

Кириллицу в параметрах кодируйте в URL (`group=%D0%9A%D0%BE%D1%80%D1%80%D0%B5%D0%BA%D1%82%D0%BD%D1%8B%D0%B5`). Клиенты всегда отсортированы по коду.

### `GET /v1/ping`

```json
{
  "status": "ok",
  "service": "MailForge 1C",
  "configuration": "MailForge1C",
  "version": "0.1",
  "time": "2026-12-12T13:40:00Z"
}
```

### `GET /v1/groups`

```json
{
  "items": [
    { "id": "6f1c…", "name": "Корректные", "clients_count": 66 },
    { "id": "9a0e…", "name": "Проблемные случаи", "clients_count": 18 }
  ]
}
```

### `GET /v1/segments`

```json
{
  "items": [
    { "id": "1d2e…", "name": "VIP", "clients_count": 12 },
    { "id": "4b5c…", "name": "Москва", "clients_count": 20 }
  ]
}
```

### `GET /v1/clients?group=Корректные&limit=2`

```json
{
  "total": 66,
  "limit": 2,
  "offset": 0,
  "items": [
    {
      "id": "0b7a…",
      "code": "000000003",
      "group": "Корректные",
      "email": "mariya.fedorova@example.com",
      "full_name": "Мария Фёдорова",
      "consent": true,
      "consent_date": "2026-04-10",
      "segments": ["VIP", "Москва", "Постоянные"]
    }
  ]
}
```

Следующая страница: `offset=2`. Страницы кончились, когда `offset + limit >= total`.

### `GET /v1/clients/{id}`

Тот же объект клиента, что в `items`. Если клиента нет — `404 NOT_FOUND`.

### `GET /v1/import-request?group=Корректные`

Тело, которое можно без изменений отправить в `POST /api/clients/import` (сначала с `?dryRun=true`). `requestId` новый на каждый вызов; если нужно повторить отправку без дублей, переиспользуйте полученный `requestId`.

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

Если под отбор никто не попал, `clients` — пустой массив (MailForge такой запрос отклонит с `VALIDATION_ERROR`, проверяйте перед отправкой).

## Ошибки

| HTTP | `code` | Когда |
| --- | --- | --- |
| 400 | `VALIDATION_ERROR` | Неверный параметр: группа или сегмент не найдены, `consent` не `true`/`false`, `limit`/`offset` вне диапазона, `id` не UUID. Подробности в `fields` |
| 400 | `IMPORT_TOO_LARGE` | `/v1/import-request`: под отбор попало больше 10 000 клиентов |
| 401 | — | Неверный логин или пароль 1С (отвечает платформа) |
| 404 | `NOT_FOUND` | `/v1/clients/{id}`: клиента нет |
| 404 | — | Неизвестный путь (отвечает платформа) |
| 405 | — | Метод, кроме GET (отвечает платформа) |
| 500 | `INTERNAL_ERROR` | Ошибка в 1С, подробности в журнале регистрации, событие `MailForge.API` |

```json
{
  "code": "VALIDATION_ERROR",
  "message": "Проверьте параметры запроса",
  "timestamp": "2026-12-12T13:40:00Z",
  "fields": [
    { "field": "group", "message": "группа не найдена" }
  ]
}
```

## Проверка

```
curl http://localhost/MailForge1C/hs/mailforge/v1/ping
curl http://localhost/MailForge1C/hs/mailforge/v1/groups
curl "http://localhost/MailForge1C/hs/mailforge/v1/clients?limit=5"
curl -G http://localhost/MailForge1C/hs/mailforge/v1/import-request --data-urlencode "group=Корректные" -o request.json
curl -X POST "http://localhost:8080/api/clients/import?dryRun=true" -H "Content-Type: application/json" --data-binary @request.json
```

Ожидаемо после «Заполнить тестовыми клиентами»: в `/v1/groups` две группы на 66 и 18 клиентов, `/v1/clients` даёт `total` = 84, `/v1/import-request?group=Корректные` по составу клиентов совпадает с `samples/clients.json`.
