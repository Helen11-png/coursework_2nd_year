# Bruno: проверка API MailForge

Папка является коллекцией для [Bruno](https://www.usebruno.com/) (бесплатный клиент для запросов к API).
Запросы лежат обычными текстовыми файлами `.bru`, поэтому хранятся в git вместе с кодом.

## Как начать

1. Установить Bruno и открыть коллекцию: **Open Collection** и выбрать папку `bruno/` из репозитория.
2. Запустить базу и бэкенд (см. README в корне). Администратор создаётся при старте, если задан `ADMIN_PASSWORD`.
3. В правом верхнем углу выбрать окружение **local**. Открыть **Configure** и в переменной `adminPassword` указать пароль администратора (значение `ADMIN_PASSWORD`). Эта переменная секретная, в git она не попадает.
4. Выполнить запрос `auth / Login`: ответ `200` и в Cookies появится `JSESSIONID`. Дальше Bruno сам отправляет cookie с каждым запросом.
5. Выполнять запросы нужной папки сверху вниз (выбор запроса и кнопка со стрелкой, либо правый клик по папке и **Run** для запуска всех сразу).

Если после входа запросы отвечают `401`, проверьте, что `Login` прошёл успешно, и что адрес в `baseUrl` совпадает с адресом бэкенда.

## Порядок и зависимости

Запросы передают друг другу данные через переменные (`templateId`, `clientId`, `segmentId`), поэтому порядок важен:

1. `auth / Login` (один раз).
2. `templates`: сначала `Create`, потом остальные.
3. `clients`: сначала `Create`, потом остальные. Папка завершается активным клиентом, он нужен для сегментов.
4. `segments`: выполнять **после** `clients` (запрос `Replace members` использует `clientId`). Внутри папки сначала `Create`, `Delete` ближе к концу.
5. `users`: войти нужно под `ADMIN`; сначала `Create`, потом остальные.

Каждый запуск создаёт новых клиентов (email уникальный, с меткой времени) и новые шаблоны/сегменты, прежние не мешают.

## Что внутри

| Папка | Запрос | Ожидаемый ответ |
|---|---|---|
| auth | Login | 200, роль ADMIN |
| auth | Me | 200 (после выхода 401) |
| templates | Create | 201, id шаблона запоминается в `templateId` |
| templates | List | 200, шаблоны без `htmlBody`, архивные скрыты |
| templates | List with archived | 200, включая архивные |
| templates | Get | 200, с `htmlBody` |
| templates | Update | 200 |
| templates | Archive | 200, `archived: true` |
| templates | Update archived (409) | 409 `TEMPLATE_ARCHIVED` |
| templates | Restore | 200, `archived: false` |
| templates | Create validation error (400) | 400 `VALIDATION_ERROR` |
| templates | Create malformed JSON (400) | 400 `MALFORMED_REQUEST` |
| templates | Get not found (404) | 404 `NOT_FOUND` |
| templates | Get invalid id (400) | 400 `INVALID_PARAMETER` |
| templates | Versions | 200, список версий шаблона, новые сверху (у нового шаблона пустой) |
| templates | Version not found (404) | 404 `NOT_FOUND` |
| templates | Restore version not found (404) | 404 `NOT_FOUND` |
| clients | Create | 201, email нормализован, id и email запоминаются |
| clients | List | 200, страница (`items`, `page`, `size`, `totalElements`, `totalPages`) |
| clients | List search | 200, поиск `q` по email и имени |
| clients | Get | 200 |
| clients | Update | 200 |
| clients | Archive | 200, `archived: true` |
| clients | Update archived (409) | 409 `CLIENT_ARCHIVED` |
| clients | Restore | 200, `archived: false` |
| clients | Create duplicate (409) | 409 `EMAIL_TAKEN` (email в другом регистре) |
| clients | Create invalid email (400) | 400 `VALIDATION_ERROR` |
| clients | List invalid size (400) | 400 `INVALID_PARAMETER` |
| clients | Get not found (404) | 404 `NOT_FOUND` |
| clients | Import dry run | 200, `dryRun: true`, 1 принят, 2 отклонены, в базе ничего не меняется |
| clients | Import | 200, тот же отчёт с `importBatchId`; повтор с тем же `requestId` возвращает его без изменений |
| clients | Import audit | 200, последняя запись `CLIENTS_IMPORTED` в журнале аудита (только ADMIN) |
| segments | Create | 201, id запоминается в `segmentId` |
| segments | List | 200, массив без пагинации |
| segments | Get | 200 |
| segments | Update | 200 |
| segments | Replace members | 204, состав заменён целиком |
| segments | Members | 200, страница клиентов сегмента |
| segments | Replace members invalid (400) | 400 `INVALID_CLIENT_IDS` |
| segments | Create validation error (400) | 400 `VALIDATION_ERROR` |
| segments | Members not found (404) | 404 `NOT_FOUND` |
| segments | Delete | 204, связи с клиентами удалены, клиенты остались |
| segments | Get deleted (404) | 404 `NOT_FOUND` |
| users | List | 200, пользователи без паролей (только ADMIN) |
| users | Create | 201, email в нижнем регистре, id и email запоминаются |
| users | Change role | 200, роль сохранена, в аудите `USER_ROLE_CHANGED` |
| users | Disable | 200, `active: false` |
| users | Enable | 200, `active: true` |
| users | Create duplicate (409) | 409 `USER_EXISTS` |
| users | Create validation error (400) | 400 `VALIDATION_ERROR` |
| users | Change role invalid (400) | 400 `VALIDATION_ERROR` |
| users | Change role not found (404) | 404 `NOT_FOUND` |
| z-logout | Logout | 204 |

В каждом запросе есть проверки (вкладка **Assert**): после отправки Bruno показывает, прошли они или нет.
Формат ошибок и пагинации описан в `docs/api-errors.md`, вход в систему в `docs/auth.md`.

Не показано в Bruno: `409 SEGMENT_IN_USE` (сегмент используется в кампании) и успешный возврат шаблона к версии. Оба случая требуют кампании, а запросов к кампаниям в этой коллекции пока нет (версия шаблона появляется при создании кампании). Оба случая проверяются автотестами.
Чтобы увидеть `401 UNAUTHORIZED`, выполните `Logout`, а затем любой запрос.
