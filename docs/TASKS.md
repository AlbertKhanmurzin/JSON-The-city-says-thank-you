# TASKS: план реализации и журнал

Правила:
- Одна итерация агента = **одна** задача из списка по порядку.
- После реализации: `./gradlew test` зелёный → отметить `[x]` → добавить запись в «Журнал выполнения» внизу файла → остановиться.
- Пометка `✂` — задачу можно упростить при нехватке времени, не ломая сквозной сценарий.

---

## Задачи

- [x] **T-01. Каркас Gradle-проекта и базовые конвенции (`shared`)**
  - **Что сделать**: создать проект в `backend/` (Java 21, Spring Boot 3.3+, Kotlin DSL, `libs.versions.toml`), пакеты модулей (`shared`, `identity`, `event`, `moderation`, `participation`, `reward`), `Clock` (UTC), `ErrorResponse`, `@RestControllerAdvice`, `PageResponse`, `InMemoryAuditLogRepository` + `AuditService`, базовый ArchUnit-тест (`domain` не зависит от Spring, модули общаются через `.api`).
  - **Готово, когда**: `./gradlew test` проходит, ArchUnit-тест и тест глобального обработчика ошибок зелёные.

- [x] **T-02. Модуль `identity`: пользователи, разрешения и фильтр `X-Demo-User`**
  - **Что сделать**: доменная модель `User`, `Role` (`RESIDENT`, `ORGANIZER`, `MODERATOR`), `Permission`, `UserLimits` (`maxPointsPerEvent=100`, `maxEventsPerDay=10`), сид 5 пользователей (`resident`, `resident2`, `resident3`, `organizer`, `moderator`), фильтр/интерцептор `X-Demo-User` (`401`/`403`), эндпоинты `GET /api/v1/auth/demo-users` и `GET /api/v1/auth/me`.
  - **Готово, когда**: MockMvc-тесты подтверждают `401` без заголовка, `403` при нехватке `Permission`, `200` со списком демо-пользователей и профилем.

- [x] **T-03. Модуль `event`: создание `Event` и `EventVersion`, список организатора**
  - **Что сделать**: доменные сущности `Event` и неизменяемая `EventVersion` (`SURVEY` с закрытыми вопросами `SINGLE_CHOICE`/`MULTI_CHOICE`, `QR` со `slots >= 1`, `SECRET_WORD` с непустым `secretWord`, необязательный `imageUrl` — абсолютный `http(s)` URL), `InMemoryEventRepository`, создание версии `#1` в статусе `CHECKING`, эндпоинты `POST /api/v1/organizer/events`, `GET /api/v1/organizer/events`, `GET /api/v1/organizer/events/{id}` (без внутренних полей LLM).
  - **Готово, когда**: тесты проверяют создание `SURVEY`, `QR` и `SECRET_WORD` (с `imageUrl` и без), изоляцию чужих мероприятий организатора (`403`/`404`) и отсутствие полей `summary`/`reasoning`/`riskFlags` в DTO организатора.

- [x] **T-04. Модуль `moderation` (часть 1): реестр скрипт-проверок (`Check`)**
  - **Что сделать**: интерфейс `Check`, реестр проверок и 5 реализаций (`required_fields`, `dates_not_in_past`, `no_duplicate` с нормализацией названия, `points_within_limit`, `events_per_day_limit`), запись результата каждой проверки в `AuditLog`.
  - **Готово, когда**: unit-тесты покрывают `PASS`/`FAIL` каждой из 5 проверок (включая режим создания, режим правки и `SECRET_WORD`).

- [x] **T-05. Модуль `moderation` (часть 2): реестр вердиктов (`VerdictRegistry`) и `MockAgent`**
  - **Что сделать**: `VerdictRegistry` с эффектами (`publishes`, `needsModeratorAttention`, `showOrganizerComment`, `assignableByModerator`), формирование промпта и валидатора ответа агента из реестра (`riskFlags` с проверкой `field`), интерфейс `ModerationAgent` и детерминированный `MockAgent` (возвращает `ALLOW`, `REVIEW`, `DENY` или ошибку/таймаут по маркерам/конфигу).
  - **Готово, когда**: тесты проверяют добавление нового вердикта в реестр без правки кода ветвлений, валидацию `riskFlags` и перевод некорректного ответа LLM в `REVIEW` (`invalid_llm_output`).

- [x] **T-06. Модуль `moderation` (часть 3): фоновый конвейер, таймаут `checking` и флаг `agentNoIssues`**
  - **Что сделать**: конвейер `ModerationPipeline` по `(eventId, version)`: слой скриптов выполняется **синхронно** в запросе создания/редактирования → при `FAIL` решение `DENY (source=SCRIPT)` без вызова LLM (ответ уже содержит `DENY` и `checkFailures`) → иначе ответ возвращает `CHECKING`, а `ModerationAgent` вызывается **асинхронно** → сохранение `ModerationDecision`. При `ALLOW` — не публиковать: выставить `agentNoIssues = true`, перевести версию в `PENDING_MODERATION`; публикация — только после `ALLOW` модератора. При ошибке агента или превышении таймаута `checking` (60с) — fallback в `REVIEW` (`llm_unavailable` / `timeout`). Интеграция запуска конвейера при `POST /api/v1/organizer/events`. Репозиторий решений — append-only: на `(eventId, version)` может быть несколько решений, активное — последнее добавленное; перезапись запрещена.
  - **Готово, когда**: интеграционные тесты проверяют: 1) провал скрипта блокирует без вызова агента и сразу возвращает `DENIED`; 2) `ALLOW` агента не публикует мероприятие, выставляет `agentNoIssues = true` и переводит в `PENDING_MODERATION`; 3) `REVIEW` агента отдаёт `organizerComment`; 4) сбой/таймаут агента переводит версию из `CHECKING` в `REVIEW`. Тесты дожидаются завершения асинхронного конвейера (синхронный executor в тестовом профиле или ожидание статуса), чтобы не зависеть от гонки потоков.

- [x] **T-07.✂ Адаптеры `GigaChatAgent` и `OllamaAgent`**
  - **Что сделать**: HTTP-адаптеры `GigaChatAgent` (с кэшированием OAuth-токена) и `OllamaAgent` через `RestClient`, защита от prompt injection (разделители для недоверенного текста организатора в системном промпте), переключение провайдера через конфиг (`moderation.agent.provider=mock|ollama|gigachat`, по умолчанию `mock`).
  - **Готово, когда**: тесты на мок-сервере проверяют парсинг ответа, экранирование данных организатора и fallback в `REVIEW (llm_unavailable)` при сетевой ошибке.

- [x] **T-08. Редактирование мероприятия, блокировка полей и перепроверка**
  - **Что сделать**: `PUT /api/v1/organizer/events/{id}`: запрет правки завершённых и находящихся в `CHECKING` (`409`), блокировка `points`, `verificationType`, `surveyQuestions`, `slots`, `secretWord` при наличии участий (`409`), правила смены `startsAt`/`endsAt` (включая предупреждение при наличии `Registration`), создание `currentVersion + 1`, скрытие от жителей до публикации, перезапуск конвейера. После `DENY` от `MODERATOR` вердикт `ALLOW` от агента помечается как требующий внимания (PRIORITY), но публикация всё равно только после `ALLOW` модератора.
  - **Готово, когда**: тесты проверяют создание новой версии, перепроверку без автопубликации (`ALLOW` агента → `PENDING_MODERATION`), отклонение заблокированных полей (включая `secretWord`), `409` во время `CHECKING` и приоритизацию `ALLOW` агента после `DENY` модератора.

- [x] **T-09. Кабинет модератора: очередь `REVIEW`, лента надзора, карточка и diff версий**
  - **Что сделать**: эндпоинты `GET /api/v1/moderation/events` (группы `PRIORITY` и `SUPERVISION` со всеми `summary`, флаг `agentNoIssues` для `ALLOW`, сортировка по `startsAt`, скрытие завершённых кроме `PRIORITY`, фильтры), `GET /api/v1/moderation/events/{id}` (обновление `moderatorSeenVersion`, снятие пометок «Новая заявка» / «Изменено»), `GET /api/v1/moderation/events/{id}/diff`, `GET /api/v1/moderation/audit-logs`.
  - **Готово, когда**: тесты проверяют сортировку очереди, видимость `summary`/`reasoning`/`riskFlags` только модератору, флаг `agentNoIssues` для `ALLOW`, `imageUrl` в `currentVersionData`, расчёт diff между версиями и сброс пометки `isChanged` при открытии карточки.

- [x] **T-10. Решения модератора: разрешить, запретить, вернуть организатору**
  - **Что сделать**: `POST /api/v1/moderation/events/{id}/decisions` для вердиктов `ALLOW`, `DENY` (с обязательной `reason`), `REVIEW` («вернуть организатору» с обязательным `organizerComment`), проверка `expectedVersion == currentVersion` (`409 VERSION_MISMATCH`), запись в `AuditLog`. `ALLOW` модератора — единственный способ публикации; `DENY`/`REVIEW` не публикуют.
  - **Готово, когда**: тесты проверяют все 3 действия модератора, `409` при устаревшей версии, `422` без обязательной причины/комментария, то, что `ALLOW` публикует, а `DENY`/`REVIEW` — нет, и то, что повторное решение по той же версии добавляется в историю, а не перезаписывает предыдущее.

- [x] **T-11. Модуль `reward` (часть 1): журнал баллов (`LedgerEntry`) и идемпотентное начисление**
  - **Что сделать**: `LedgerEntry` (`ACCRUAL`, `REDEMPTION`, `REVOCATION`), расчёт баланса как суммы записей, `InMemoryLedgerRepository` с контролем уникальности `idempotencyKey`, фасад `RewardApi` для атомарного начисления `accrual:{eventId}:{userId}`, эндпоинт `GET /api/v1/me/ledger` и баланс в `GET /api/v1/auth/me`.
  - **Готово, когда**: тесты подтверждают, что повторный вызов начисления с тем же `idempotencyKey` не дублирует баллы.

- [x] **T-12. Каталог жителя и прохождение опроса (`SurveyHandler`)**
  - **Что сделать**: реестр стратегий подтверждения участия; `GET /api/v1/catalog/events` и `GET /api/v1/catalog/events/{id}` (только `publishes=true` и `endsAt >= now`, бейдж `UPCOMING`/`ACTIVE`, для всех типов; `secretWord` жителю не отдаётся, `imageUrl` отдаётся); `POST /api/v1/events/{id}/survey-submissions` (проверка окна `startsAt <= now <= endsAt`, проверка ответов на все `required` вопросы, атомарное создание `Participation(AUTO_ACCEPTED)` + начисление баллов).
  - **Готово, когда**: тесты покрывают успешное прохождение опроса (+баллы), отказ при пропуске обязательного вопроса (`422`, 0 баллов), отказ вне окна дат, защиту от повторного прохождения (`409`) и `imageUrl` в карточке каталога.

- [x] **T-13. Очное присутствие (`QrHandler`): предрегистрация, QR-токен, скан и walk-in**
  - **Что сделать**: `POST /api/v1/events/{id}/registrations` и `DELETE /api/v1/events/{id}/registrations/me` (до `startsAt`, контроль `slots`, повторная запись после отмены); `POST /api/v1/organizer/events/{id}/qr-token` (аннулирование старого токена); `POST /api/v1/qr/check-in` (проверка публикации, окна дат, токена, записи или walk-in при `now <= endsAt - 30m` и наличии слотов → `AUTO_ACCEPTED` + баллы); `GET /api/v1/me/participations` и список участников у организатора.
  - **Готово, когда**: тесты покрывают запись → скан (+баллы), повторный скан (`409`), walk-in за 40 мин до конца (+баллы), отказ walk-in за 20 мин до конца (`422`), отказ при нехватке слотов и блокировку скана при скрытии мероприятия.

- [x] **T-14. Подтверждение присутствия секретным словом (`SecretWordHandler`)**
  - **Что сделать**: добавить `verificationType = SECRET_WORD` и поле `secretWord` в `EventVersion`; `SecretWordHandler` в реестре стратегий; `POST /api/v1/events/{id}/secret-word-submissions` (окно `startsAt <= now <= endsAt`, нормализованное сравнение без регистра и лишних пробелов, `422 INVALID_SECRET_WORD`, повтор — `409`, запрос к другому типу — `409 CONFLICT`); при успехе — `Participation(AUTO_ACCEPTED)` + баллы. `secretWord` не отдавать жителю, не передавать LLM и не дублировать в публичных `title`/`description`; блокировать изменение после первого `Participation`.
  - **Готово, когда**: тесты покрывают успешное подтверждение, неверное слово, повтор, закрытое окно, другой тип мероприятия, отсутствие `secretWord` в ответах жителя и в промпте агента.

- [x] **T-15. Награды (`Reward`), каталог и обмен баллов**
  - **Что сделать**: доменная модель `Reward` (`PROMO_CODE`, `CERTIFICATE`), `PromoCodePool`, `RewardIssue`, эндпоинты `GET /api/v1/rewards`, `POST /api/v1/rewards/{id}/redeem`, `GET /api/v1/me/rewards`. Атомарная проверка `balance >= cost` (блокировка при отрицательном балансе) и `stock > 0`, списание в `LedgerEntry`, выдача кода/QR, защита от двойного списания по `idempotencyKey`.
  - **Готово, когда**: тесты проверяют успешный обмен, отказ при нехватке баллов (`409`), отказ при нулевом остатке (`409`) и идемпотентность при повторном запросе.

- [x] **T-16. Отзыв опубликованного мероприятия модератором и изъятие баллов (`pointsPolicy`)**
  - **Что сделать**: расширить `POST /api/v1/moderation/events/{id}/decisions`: при `DENY` опубликованного мероприятия с начисленными баллами требовать `pointsPolicy` (`KEEP` | `REVOKE`). При `REVOKE` создавать записи `LedgerEntry(REVOCATION, -amount)` по каждому участнику (`revocation:{eventId}:{userId}`), допускать отрицательный баланс, не начислять баллы повторно при последующем `ALLOW`.
  - **Готово, когда**: тесты проверяют отзыв с `KEEP` и `REVOKE`, уход баланса в минус, блокировку обмена наград при отрицательном балансе, отсутствие двойного начисления при повторном `ALLOW` и то, что после `ALLOW → DENY (REVOKE) → ALLOW` в истории остаются все три решения.

- [x] **T-17. Демо-сид (`demo` профиль) и сквозной интеграционный тест сценария**
  - **Что сделать**: `DemoDataSeeder` для профиля `demo` (5 пользователей, готовые мероприятия `SURVEY`, `QR` и `SECRET_WORD` с `imageUrl`, активные на момент запуска (`startsAt <= now <= endsAt`), примеры в очереди `REVIEW`, ленте надзора и `ALLOW`, ожидающий публикации, 4 награды: промокод 25, сертификат 50, остаток 0, дорогая 500) + сквозной автотест по всем шагам приёмки (опрос, неполный опрос, QR по записи, walk-in, секретное слово (успех/неверное), провал скрипта, возврат модератором → правка → `ALLOW` агента → `ALLOW` модератора → публикация, отзыв с `REVOKE`, обмен награды).
  - **Готово, когда**: `./gradlew test` проходит весь сквозной сценарий, а `./gradlew bootRun --args='--spring.profiles.active=demo'` поднимает готовый к демонстрации сервис со Swagger UI.

- [x] **F-01. Статический фронтенд портала и сервиса «Город говорит спасибо»**
  - **Что сделать**: собрать главную в стиле my.kzn.ru (шапка, hero, баннеры, новости, районы, сервисы, футер), переименовать баннер «Запись в подростковые клубы Казани» в «Город говорит спасибо» и направить его в сервис; реализовать SPA-страницу сервиса с демо-переключателем пользователей, каталогом, участием (`SURVEY`/`QR`/`SECRET_WORD`), наградами, кабинетом, кабинетом организатора и модератора; раздавать статику из Spring Boot.
  - **Готово, когда**: `./gradlew bootRun --args='--spring.profiles.active=demo'` отдаёт портал на `/`, сервис на `/thanks.html`, все сценарии проходят в браузере, а `./gradlew test` остаётся зелёным.

---

## Журнал выполнения

| Дата | Задача | Статус | Комментарий |
|---|---|---|---|
| 2026-12-03 | T-01 | Готово | Gradle 9.2 / Java 21 / Spring Boot 3.5.6; `shared`: Clock UTC, `ErrorResponse`, глобальный обработчик, `PageResponse`, аудит в памяти; ArchUnit и тесты зелёные |
| 2026-12-03 | T-02 | Готово | `identity`: User/Role/Permission/UserLimits, сид 5 пользователей, `IdentityApi`, фильтр `X-Demo-User` (401), `@RequirePermission` (403), `/auth/demo-users` и `/auth/me`; MockMvc-тесты зелёные |
| 2026-12-03 | T-03 | Готово | `event`: Event/EventVersion (SURVEY, QR, SECRET_WORD, imageUrl), in-memory репозиторий, создание версии 1 в `CHECKING`, список/детали только владельцу (403/404), DTO без полей LLM; MockMvc-тесты зелёные |
| 2026-12-03 | T-04 | Готово | `moderation`: `Check`/`CheckRegistry`, 5 скрипт-проверок (поля, даты, дубликаты с нормализацией, лимит баллов, лимит мероприятий), `ScriptCheckService` пишет PASS/FAIL каждой проверки в `AuditLog`; unit-тесты зелёные |
| 2026-12-03 | T-05 | Готово | `VerdictRegistry` с эффектами, промпт и валидатор ответа агента из реестра, fallback `REVIEW`/`invalid_llm_output`, `ModerationAgent` + детерминированный `MockAgent` (ALLOW/REVIEW/DENY/error/timeout/invalid); тесты зелёные |
| 2026-12-03 | T-06 | Готово | `ModerationPipeline`: скрипты синхронно, агент асинхронно, таймаут `checking` 60с, append-only решения, `agentNoIssues`, fallback `llm_unavailable`/`timeout`; события из `POST /organizer/events`; интеграционные тесты зелёные |
| 2026-12-03 | T-07 | Готово | `GigaChatAgent` (OAuth-токен с кэшированием) и `OllamaAgent` через `RestClient`, JSON-парсер ответа, защита промпта разделителями, выбор провайдера `moderation.agent.provider` (mock по умолчанию); тесты на MockRestServiceServer зелёные |
| 2026-12-03 | T-08 | Готово | `PUT /organizer/events/{id}`: новая версия, запрет правки завершённых и `CHECKING`, блокировка полей при участиях (включая `secretWord`), правила дат и warning для `Registration`, перезапуск конвейера, PRIORITY для ALLOW агента после DENY модератора; тесты зелёные |
| 2026-12-03 | T-09 | Готово | Кабинет модератора: очередь `PRIORITY`/`SUPERVISION`, фильтры, сортировка по `startsAt`, карточка с `summary`/`reasoning`/`riskFlags`, снятие `isNew`/`isChanged`, diff версий, audit-logs; тесты зелёные |
| 2026-12-03 | T-10 | Готово | Решения модератора `ALLOW`/`DENY`/`REVIEW`, проверка `expectedVersion`, обязательные `reason`/`organizerComment`, публикация только по `ALLOW`, append-only история и аудит; тесты зелёные |
| 2026-12-03 | T-11 | Готово | `reward`: `LedgerEntry` (`ACCRUAL`/`REDEMPTION`/`REVOCATION`), in-memory журнал с уникальным `idempotencyKey`, `RewardApi.accrueForEvent` (`accrual:{eventId}:{userId}`), `GET /me/ledger`, реальный баланс в `/auth/me`; тесты идемпотентности зелёные |
| 2026-12-03 | T-12 | Готово | `participation`: `Participation`, ответы, реестр стратегий и `SurveyHandler`; `POST /events/{id}/survey-submissions` (окно, обязательные вопросы, повтор `409`, атомарное начисление); каталог только `PUBLISHED`/незавершённых с badge, слотами и статусами, без `secretWord`; тесты зелёные |
| 2026-12-03 | T-13 | Готово | `participation`: `Registration`/`QrToken`, запись и отмена с контролем слотов, генерация токена с отзывом старого, check-in по записи и walk-in за 30 минут до конца, `GET /me/participations`, участники и записи в карточке организатора; тесты с управляемыми часами зелёные |
| 2026-12-03 | T-14 | Готово | `SecretWordHandler` в реестре, нормализованное сравнение, `POST /events/{id}/secret-word-submissions`, `422 INVALID_SECRET_WORD`, блокировка смены слова после участия и защита от дублирования в `title`/`description`; слово не попадает жителю и в промпт агента; тесты зелёные |
| 2026-12-03 | T-15 | Готово | `Reward`/`PromoCodePool`/`RewardIssue`, `GET /rewards` с пагинацией, `POST /rewards/{id}/redeem` (баланс, остаток, промокод/QR, идемпотентность), `GET /me/rewards`; тесты успеха, нехватки баллов, нулевого остатка и повторного запроса зелёные |
| 2026-12-03 | T-16 | Готово | `pointsPolicy` (`KEEP`/`REVOKE`) при отзыве опубликованного мероприятия с начислениями, `LedgerEntry(REVOCATION, -amount)` с ключом `revocation:{eventId}:{userId}`, отрицательный баланс и блокировка обмена, отсутствие повторного начисления после `ALLOW`; тесты зелёные |
| 2026-12-03 | T-17 | Готово | `DemoDataSeeder` для профиля `demo`: 3 активных типа мероприятий с `imageUrl`, очередь `REVIEW`, лента надзора и `ALLOW` без вопросов, 4 награды; сквозной `DemoScenarioE2ETest` (опрос, QR по записи, walk-in, секретное слово, провал скрипта, возврат→правка→ALLOW→публикация, `REVOKE`, обмен) и проверка Swagger `/v3/api-docs`; 160 тестов зелёные |
| 2026-12-04 | F-01 | Готово | Статический фронтенд в `frontend/`: главная в стиле my.kzn.ru с баннером «Город говорит спасибо» → `/thanks.html`; SPA-сервис для жителя, организатора и модератора, демо-переключатель `X-Demo-User`; Gradle копирует статику в `static/`; `./gradlew test` зелёный, браузерные сценарии проверены |
