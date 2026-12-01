# Архитектура проекта

**Состояние документа:** план целевого устройства (схемы C4 и ERD v2 с этапа проектирования); раздел «Компоненты» отражает реализацию на 01.12.2026.

## Общая схема

![C4 Container: контейнеры MailForge](images/c4-container.png)

Маркетолог, аналитик и администратор работают в веб-приложении (React), которое вызывает Backend API (Spring Boot). Backend хранит данные в PostgreSQL. Сервис отправки забирает письма из очереди в той же базе и отправляет их в Mailtrap (тестовый SMTP), получая статус. Конфигурация 1С обращается к Backend API по HTTPS/JSON: передаёт клиентов на импорт и забирает данные для аналитики.

Устройство Backend API по компонентам:

![C4 Component: Backend API](images/c4-component-backend.png)

## Компоненты

| Компонент | Назначение | С чем взаимодействует | Каталог / файл |
| --- | --- | --- | --- |
| Веб-приложение (SPA) | Экраны входа, шаблонов, кампаний, клиентов, журнала доставки. Реализованы вход и шаблоны, остальные экраны — заглушки. | Backend API через `/api/` (nginx в Docker, Vite proxy в разработке), cookie сессии. | `frontend/` (`src/pages/`, `src/api/`) |
| Backend API: вход и безопасность | Вход, выход, текущий пользователь; сессия `JSESSIONID`; создание администратора при старте. Проверок по ролям пока нет. | SPA, таблицы `users`, `roles`. | `backend/src/main/java/com/mailforge/backend/auth/`, `config/SecurityConfig.java` |
| Backend API: шаблоны | CRUD, архивация и восстановление шаблонов. Версии, предпросмотр и проверка HTML — план. | SPA, таблицы `templates`, `template_versions`. | `backend/.../template/` |
| Backend API: клиенты | Список с поиском и пагинацией, CRUD, архивация и восстановление. | SPA, 1С, таблица `clients`. | `backend/.../client/` |
| Backend API: сегменты | CRUD, замена состава клиентов. | SPA, таблицы `segments`, `segment_clients`. | `backend/.../segment/` |
| Backend API: общий слой ошибок | Единый формат ответа об ошибке, `ApiException`. | Все контроллеры. | `backend/.../common/` |
| Backend API: импорт, кампании, очередь, журнал, отчёты, аудит, экспорт для 1С | План (см. схему компонентов). | SPA, 1С, все таблицы. | Ещё не реализовано |
| Сервис отправки (Dispatcher) | Берёт письма со статусом `QUEUED`, отправляет, повторяет попытки. Отдельный контейнер по схеме C4. | БД, Mailtrap. | Ещё не реализовано |
| База данных | Хранение всех сущностей, схема создаётся миграциями. | Backend, сервис отправки. | `backend/src/main/resources/db/migration/` (`V1__init.sql`, `V2__clients_archived.sql`) |
| Конфигурация 1С | Справочники клиентов и сегментов, обработка «Выгрузка клиентов в MailForge»: проверка и отправка через API, сохранение в CSV/JSON, тестовые данные. Аналитика — план. | Backend API (`POST /api/clients/import`). | `1c/configuration/` |
| Инфраструктура | Сборка и запуск БД, backend и frontend одной командой; CI; зеркало в GitVerse. | — | `infra/docker-compose.yml`, `.github/workflows/` |

## Выбранные технологии

| Область | Инструмент / технология и версия | Зачем используется |
| --- | --- | --- |
| Backend | Java 21, Spring Boot 4.1 (Web MVC, Security, Data JPA, Validation, Actuator), Maven (`mvnw`) | REST API, бизнес-логика, вход по сессии, проверка входных данных, health-check. |
| Документация API | springdoc-openapi 3.2 (Swagger UI) | Описание и ручная проверка методов API. |
| Хранение | PostgreSQL 16, Flyway | Реляционная схема из ERD v2, версионируемые миграции. |
| Frontend | React 19, React Router 8, Vite 8, Bootstrap 5 | SPA и сборка интерфейса. |
| Отправка писем | Mailtrap (тестовый SMTP), Spring Scheduler | Тестовый контур отправки и планировщик очереди (план). |
| 1С | 1С:Предприятие 8.3, режим совместимости 8.3.18 | Выгрузка клиентов и аналитические отчёты. |
| Тестирование | JUnit, Testcontainers (PostgreSQL); `node --test`; Bruno | Интеграционные тесты API на настоящей БД, тесты клиента API, ручные запросы. |
| Инфраструктура | Docker, Docker Compose, nginx, GitHub Actions | Воспроизводимый запуск, раздача frontend и прокси `/api/`, сборка и тесты на каждый запрос на слияние. |
| Схемы | draw.io | C4 и ERD. |

Причины выбора и рассмотренные альтернативы — в [ADR-0001](adr/0001-tech-stack.md). Здесь хранится только актуальный состав решения.

## Данные и взаимодействие

Схема БД (ERD v2):

![ERD v2](images/erd-v2.png)

Основные сущности: пользователи и роли (`users`, `roles`); шаблоны и их зафиксированные версии (`templates`, `template_versions`); клиенты, партии импорта и сегменты (`clients`, `import_batches`, `segments`, `segment_clients`); кампании (`campaigns`: шаблон, версия при планировании, сегмент, расписание, статус `DRAFT/SCHEDULED/PROCESSING/FINISHED/FAILED`); журнал доставки и попытки (`delivery_log` со статусами `QUEUED/SENT/FAILED`, `delivery_attempts`); аудит (`audit_log`) и настройки (`settings`). Шаблоны и клиенты не удаляются, а архивируются, чтобы не терять историю в журнале и отчётах. Дубли при повторной постановке исключает `UNIQUE (request_id, client_id)` в `delivery_log`; отчёты и KPI считаются запросами к `delivery_log`.

Взаимодействие:

- SPA → Backend: REST/JSON через `/api/`, вход по cookie сессии ([auth.md](auth.md)); ошибки в едином формате ([api-errors.md](api-errors.md)); списки с пагинацией `page`/`size`.
- 1С → Backend: `POST /api/clients/import?dryRun=true|false` с JSON `{source, requestId, clients[]}`; ответ — отчёт `{importBatchId, totalRows, acceptedRows, rejectedRows, errors[]}` ([1c/docs/import-format.md](../1c/docs/import-format.md)). Для аналитики — read-only REST «Экспорт для 1С» по сервисному токену (план). 1С ничего не меняет в данных MailForge, кроме импорта клиентов.
- Сервис отправки → Mailtrap: SMTP; неудачная попытка записывается в `delivery_attempts`, письмо повторяется по настройкам `retry.max_attempts` и `retry.delay_seconds`.

Секреты (пароли БД и администратора, будущие параметры Mailtrap и сервисный токен) задаются переменными окружения в `infra/.env`, в репозитории только `infra/.env.example`.

## Существенные ограничения

- Только синтетические данные и тестовый контур Mailtrap; доставляемость в реальных почтовых сервисах не измеряется.
- Защита от CSRF отключена осознанно (cookie `SameSite=Lax`, запросы только с того же адреса); вернуться к этому перед выкладкой на сервер.
- Сессия хранится в памяти backend и живёт 8 часов без активности; при перезапуске backend пользователи выходят.
- Сервис отправки и backend работают с одной БД: выбор писем из очереди должен исключать двойную отправку одного письма (при реализации Dispatcher).

## Важные решения

| Запись | Состояние |
| --- | --- |
| [ADR-0001 — Выбор технологического стека](adr/0001-tech-stack.md) | Принято. |
| [ADR-0002 — Вход по сессии вместо JWT](adr/0002-session-auth.md) | Принято. |
| [ADR-0003 — Передача клиентов из 1С через API](adr/0003-1c-import-via-api.md) | Принято. |

Новые записи создаём по [шаблону ADR](adr/0000-template.md), только когда нужно сохранить причину значимого выбора.
