# Bruno: проверка API MailForge

Папка является коллекцией для [Bruno](https://www.usebruno.com/) (бесплатный клиент для запросов к API).
Запросы лежат обычными текстовыми файлами `.bru`, поэтому хранятся в git вместе с кодом.

## Как начать

1. Установить Bruno и открыть коллекцию: **Open Collection** и выбрать папку `bruno/` из репозитория.
2. Запустить базу и бэкенд (см. README в корне). Администратор создаётся при старте, если задан `ADMIN_PASSWORD`.
3. В правом верхнем углу выбрать окружение **local**. Открыть **Configure** и в переменной `adminPassword` указать пароль администратора (значение `ADMIN_PASSWORD`). Эта переменная секретная, в git она не попадает.
4. Выполнить запрос `auth / Login`: ответ `200` и в Cookies появится `JSESSIONID`. Дальше Bruno сам отправляет cookie с каждым запросом.
5. Выполнять запросы папки `templates` сверху вниз (выбор запроса и кнопка со стрелкой, либо правый клик по папке и **Run** для запуска всех сразу).

Если после входа запросы отвечают `401`, проверьте, что `Login` прошёл успешно, и что адрес в `baseUrl` совпадает с адресом бэкенда.

## Что внутри

| Папка | Запрос | Ожидаемый ответ |
|---|---|---|
| auth | Login | 200, роль ADMIN |
| auth | Me | 200 (после выхода 401) |
| auth | Logout | 204 |
| templates | Create | 201, id шаблона запоминается в переменной `templateId` |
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

В каждом запросе есть проверки (вкладка **Assert**): после отправки Bruno показывает, прошли они или нет.
Формат ошибок описан в `docs/api-errors.md`, вход в систему в `docs/auth.md`.

Порядок важен только для запросов с `{{templateId}}`: сначала `Create`, потом остальные.
Чтобы увидеть ответ `401 UNAUTHORIZED`, выполните `Logout`, а затем любой запрос шаблонов или `Me`.
