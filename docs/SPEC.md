# SPEC: что строим

## 1. Цель
Backend MVP «Город говорит спасибо» (экосистема «Моя Казань»):
- Организаторы создают и редактируют мероприятия (`Event` + неизменяемые версии `EventVersion`).
- Конвейер модерации (скрипт-проверки → фоновый LLM-агент) автоматически проверяет мероприятия: типовые помечает флагом «нет вопросов» (`ALLOW`), нарушения блокирует (`DENY`), спорные отправляет в приоритетную очередь (`REVIEW`). Публикация — только после решения модератора.
- Модератор видит приоритетную очередь (`REVIEW`), ленту надзора со всеми `summary` от LLM, сравнение версий (diff) и может разрешить, запретить, вернуть на доработку или отозвать мероприятие (с сохранением или изъятием баллов).
- Жители участвуют в мероприятиях трёх типов (`survey` — закрытый опрос, `qr` — очное присутствие с записью и walk-in, `secret_word` — подтверждение секретным словом, объявленным на мероприятии), автоматически получают баллы и меняют их на награды.

Сквозной путь:
`Организатор создаёт/правит → Скрипты → Фоновый LLM → [ALLOW: флаг «нет вопросов» + PENDING_MODERATION | REVIEW: приоритетная очередь | DENY: блок] → Модератор: ALLOW → публикация → Житель участвует (survey / qr / secret_word) → Автоподтверждение → Баллы (Ledger) → Обмен на награду`.

---

## 2. Пользователи, роли и права (заглушка `X-Demo-User`)

Регистрации, паролей, сессий, JWT и Spring Security нет (псевдовход принимает любой ввод). Текущий пользователь определяется заголовком `X-Demo-User` (нет заголовка или неизвестный логин → `401`, нет разрешения → `403`).

### Предсозданные пользователи (seed)
| Логин (`X-Demo-User`) | Имя | Роль | Назначение в демо |
|---|---|---|---|
| `resident` | Айгуль | `RESIDENT` | Основной житель (проходит опрос, записывается на QR, меняет баллы) |
| `resident2` | Марат | `RESIDENT` | Второй житель (walk-in на QR, пропуск обязательного вопроса опроса) |
| `resident3` | Диляра | `RESIDENT` | Третий житель (сценарий нехватки баллов на дорогую награду) |
| `organizer` | Ренат | `ORGANIZER` | Создаёт и редактирует мероприятия, генерирует QR |
| `moderator` | Эльвира | `MODERATOR` | Разбирает `REVIEW`, смотрит ленту надзора и diff, отзывает мероприятия |

### Разрешения (Permissions)
Проверка прав идёт через разрешения роли, а не `role == "..."`:
- `CATALOG_VIEW`: житель, организатор, модератор.
- `EVENT_PARTICIPATE`, `REWARD_REDEEM`: только житель.
- `EVENT_CREATE`, `EVENT_EDIT_OWN`, `EVENT_VIEW_OWN`, `QR_GENERATE_OWN`: только организатор.
- `MODERATION_VIEW_ALL`, `MODERATION_DIFF_VIEW`, `MODERATION_DECIDE`, `AGENT_INSIGHTS_VIEW`, `AUDIT_VIEW`: только модератор.

---

## 3. Стек и архитектура

### Берём
- Java 21, Spring Boot 3.3+, Gradle (Kotlin DSL, `libs.versions.toml`), проект в `backend/`.
- Spring Web (REST, JSON, `RestClient` для LLM), Jakarta Validation, springdoc-openapi (Swagger).
- QR (опционально): ZXing (или строковый подписанный payload).
- Фоновое выполнение конвейера и таймаут `checking`: `ExecutorService` / `@Async` / планировщик Spring.
- Тесты: JUnit 5, AssertJ, MockMvc, ArchUnit.
- Любая новая зависимость вне списка требует согласования с пользователем.

### Хранение: только оперативная память (In-Memory)
- Без БД и ORM: никаких PostgreSQL, H2, SQLite, JPA/Hibernate, JDBC, Flyway.
- Данные в `ConcurrentHashMap` и потокобезопасных коллекциях внутри `InMemory*Repository`.
- Атомарность и уникальность (`UNIQUE(eventId, version)`, `UNIQUE(eventId, userId)`, `idempotencyKey`) обеспечиваются синхронизацией / `compute` в памяти.
- Доступ к данным только через интерфейсы-порты в `domain/port`.
- Начальные данные создаёт seed при старте профиля `demo`.
- Время хранится в `UTC` (`Instant`), в API передаётся в `ISO 8601` (отображение `Europe/Moscow`).

### Модули (`backend/src/main/java/...`)
Модульный монолит. Внутри каждого модуля: `api` (фасад и DTO модуля), `domain` (чистая логика и порты, **без Spring**), `infra` (in-memory репозитории, адаптеры), `web` (контроллеры).
1. `shared` — ошибки, время (`Clock`), пагинация, аудит (`AuditLog`).
2. `identity` — пользователи, роли, разрешения, лимиты (`UserLimits`), фильтр `X-Demo-User`.
3. `event` — `Event`, `EventVersion`, создание, правила редактирования, сравнение версий (diff), каталог.
4. `moderation` — реестр скрипт-проверок (`Check`), реестр вердиктов (`VerdictRegistry`), `ModerationAgent` (`GigaChatAgent`, `OllamaAgent`, `MockAgent`), фоновый конвейер и таймаут `checking`, очередь и лента надзора.
5. `participation` — стратегии `SurveyHandler`, `QrHandler` и `SecretWordHandler`, предрегистрация (`Registration`), walk-in, `QrToken`, `Participation`.
6. `reward` — журнал баллов (`LedgerEntry`), идемпотентное начисление/списание/изъятие, каталог наград (`Reward`, `PromoCodePool`, `RewardIssue`).

---

## 4. Модель данных (в памяти)

- **User**: `id`, `login`, `displayName`, `role`, `limits` (`maxPointsPerEvent = 100`, `maxEventsPerDay = 10`).
- **Event**: `id`, `organizerId`, `createdAt`, `currentVersion` ($\ge 1$), `moderatorSeenVersion` (для пометок «Новая заявка» / «Изменено»).
- **EventVersion** (неизменяемая): `eventId`, `version`, `createdAt`, `createdBy`, `title`, `description`, `imageUrl` (необязательный абсолютный `http(s)` URL до 2048 символов, `null` если нет), `points` ($>0$), `startsAt`, `endsAt`, `verificationType` (`SURVEY` | `QR` | `SECRET_WORD`), `surveyQuestions` (список `{id, text, type: SINGLE_CHOICE|MULTI_CHOICE, options: [{id, text}], required}`; `null` для `QR`/`SECRET_WORD`), `slots` ($\ge 1$ для `QR`, `null` для `SURVEY`/`SECRET_WORD`), `secretWord` (непустое для `SECRET_WORD`, `null` для `SURVEY`/`QR`; жителю не отдаётся).
- **ModerationDecision** (неизменяемое): `id`, `eventId`, `eventVersion`, `verdict` (`ALLOW` | `DENY` | `REVIEW`), `source` (`SCRIPT` | `AGENT` | `MODERATOR`), `summary`, `reasoning`, `riskFlags` (`[{code, field, comment}]`), `organizerComment`, `checkResults` (`[{code, status: PASS|FAIL, message}]`), `reason`, `pointsPolicy` (`KEEP` | `REVOKE` | `null`), `llmMeta`, `authorId`, `createdAt`.
- **Registration** (для `QR`): `id`, `eventId`, `userId`, `status` (`REGISTERED` | `CANCELLED` | `CHECKED_IN`), `registeredAt`, `cancelledAt`, `checkedInAt`. Уникальна по `(eventId, userId)`.
- **Participation**: `id`, `eventId`, `userId`, `eventVersion`, `status` (`AUTO_ACCEPTED` | `REJECTED`), `answers` (для `SURVEY`), `createdAt`. Уникальна по `(eventId, userId)`.
- **QrToken**: `id`, `eventId`, `token` (подписанный), `createdAt`, `revokedAt`. Один активный на мероприятие.
- **LedgerEntry** (неизменяемая): `id`, `userId`, `type` (`ACCRUAL` | `REDEMPTION` | `REVOCATION`), `amount` (со знаком), `eventId`, `rewardId`, `participationId`, `idempotencyKey` (уникален), `createdAt`. Баланс = сумма `amount`.
- **Reward / PromoCodePool / RewardIssue**: `id`, `title`, `type` (`PROMO_CODE` | `CERTIFICATE`), `cost`, `stock`, `description`; пул кодов и выданные награды.
- **AuditLog**: `id`, `ts`, `actor` (`userId` или `system`/`script`/`agent`), `action`, `entity`, `entityId`, `details`.

Для **ModerationDecision**: по одной паре `(eventId, eventVersion)` может храниться цепочка решений (например, `AGENT: REVIEW` → `MODERATOR: ALLOW` → `MODERATOR: DENY` при отзыве → `MODERATOR: ALLOW`). Решения хранятся **append-only** и не перезаписываются; актуальное решение версии — последнее добавленное.

---

## 5. Жизненный цикл, редактирование и видимость

### Состояние мероприятия
Определяется актуальным (последним) решением по `currentVersion`:
- Нет решения → служебное состояние `CHECKING` (скрипты пройдены, ожидается фоновый ответ агента).
- `ALLOW` от агента → `PENDING_MODERATION`: `agentNoIssues = true` (`riskFlags` пуст), мероприятие **не опубликовано**, ожидает решения модератора.
- `ALLOW` от модератора → `PUBLISHED`.
- `DENY` → `DENIED` (скрыто).
- `REVIEW` → `NEEDS_REVISION` (скрыто; `REVIEW` от агента — в приоритетной очереди, `REVIEW` от модератора — ожидает правки организатора).

Эффекты вердиктов берём из **Реестра вердиктов**:

| Вердикт | `publishes` | `needsModeratorAttention` | `showOrganizerComment` | `assignableByModerator` |
|---|:-:|:-:|:-:|:-:|
| `ALLOW` (РАЗРЕШИТЬ) | `true` | `false` | `false` | `true` |
| `DENY` (ЗАПРЕТИТЬ) | `false` | `false` | `true` (при наличии) | `true` (причина обязательна) |
| `REVIEW` (ПРОВЕРИТЬ) | `false` | `true` | `true` (обязательно) | `true` («вернуть организатору») |

> `publishes` применяется только к финальным решениям модератора (`source = MODERATOR`). Решения скриптов и агента — рекомендации: `ALLOW` агента не публикует мероприятие, а выставляет `agentNoIssues = true` и переводит его в `PENDING_MODERATION`. `needsModeratorAttention = true` относится к `REVIEW` от агента; `REVIEW` от модератора — возврат организатору и в приоритетную очередь не попадает.

### Видимость
- **Житель (каталог)**: видит только версии с `publishes = true` и `endsAt >= now` (до `startsAt` — пометка `UPCOMING` «Скоро», для `QR` доступна запись; при `startsAt <= now <= endsAt` — окно участия открыто). Завершённые (`endsAt < now`) и находящиеся на перепроверке (`CHECKING`, `PENDING_MODERATION`, `REVIEW`, `DENY`) скрыты от жителей полностью.
- **Организатор**: видит все свои мероприятия и историю своих версий. Видит статус (`PUBLISHED`, `PENDING_MODERATION`, `NEEDS_REVISION` + `organizerComment`, `DENIED` + `reason`, `CHECKING`). Не видит `summary`, `reasoning`, `riskFlags` и diff.
- **Модератор**: видит все мероприятия, все версии, diff версий, результаты скриптов, `summary`, `reasoning`, `riskFlags`.
- **`secretWord`**: виден только организатору и модератору; жителю не возвращается; в промпт LLM-агенту не передаётся.

### Правила редактирования (создание новой версии)
- Редактирует только организатор-владелец, при любом вердикте (`ALLOW`, `REVIEW`, `DENY`).
- Нельзя редактировать завершённое (`endsAt < now`) или пока статус `CHECKING` (`409 Conflict`).
- Блокировка полей:
  - `title`, `description`, `imageUrl` — можно менять всегда (до завершения).
  - `points`, `verificationType`, `surveyQuestions`, `slots`, `secretWord` — **только пока нет ни одного `Participation`** (`409 Conflict`).
  - `startsAt`, `endsAt` — до начала можно менять оба; если уже началось (`startsAt <= now`), менять `startsAt` нельзя, только `endsAt`. Для `QR` при наличии `Registration` смена дат разрешена (существующие записи сохраняются, возвращается предупреждение).
- Сохранение правки создаёт `EventVersion (currentVersion + 1)`, скрывает мероприятие от жителей и запускает конвейер: скрипты выполняются синхронно (при `FAIL` — сразу `DENY`), при `PASS` версия остаётся в `CHECKING` до завершения фонового вызова агента.
- **Публикация только после модератора**: решение агента `ALLOW` не публикует мероприятие, а выставляет флаг `agentNoIssues = true` и переводит версию в `PENDING_MODERATION`. Публикация происходит только после решения модератора `ALLOW`. Если последнее решение по предыдущей версии было `DENY` от `MODERATOR`, `ALLOW` агента дополнительно помечается как требующий внимания и попадает в приоритетную очередь.

---

## 6. Конвейер автоматической модерации

Запускается по `(eventId, version)` при создании и редактировании.

Порядок выполнения: слой скрипт-проверок выполняется **синхронно** в рамках запроса создания/редактирования — при `FAIL` ответ уже содержит `DENY` и `checkResults`, при `PASS` ответ возвращает `CHECKING`. Вызов `ModerationAgent` после успешных скриптов выполняется **асинхронно** (фоновый воркер).

### Шаг 1. Слой скрипт-проверок (`Check`)
Детерминированные проверки из реестра:
1. `required_fields` — заполнены `title`, `description`, `points`, `startsAt`, `endsAt`, `verificationType`; для `SURVEY` $\ge 1$ закрытого вопроса с вариантами; для `QR` `slots >= 1`; для `SECRET_WORD` непустой `secretWord` (до 100 символов).
2. `dates_not_in_past` — при создании: `startsAt >= now - 5 минут` (допуск, чтобы мероприятие можно было сразу опубликовать активным для демонстрации), `endsAt > now` и `endsAt > startsAt`; при правке: `endsAt > now`, `endsAt > startsAt`, если уже началось — `startsAt` не изменён, если изменён — `startsAt >= now - 5 минут`.
3. `no_duplicate` — у того же организатора нет **другого** мероприятия с тем же нормализованным `title` (регистр, пробелы, пунктуация) и теми же `startsAt`/`endsAt` (по текущим версиям).
4. `points_within_limit` — `0 < points <= maxPointsPerEvent` (100).
5. `events_per_day_limit` — новых мероприятий организатора за 24ч $\le$ `maxEventsPerDay` (10). К правкам не применяется.

Если любой скрипт вернул `FAIL` → сразу сохраняется решение `DENY (source = SCRIPT)` с причиной из провалившихся проверок, запись в `AuditLog`, **LLM не вызывается**.

### Шаг 2. Фоновый вызов ИИ-агента (`ModerationAgent`)
- Если скрипты прошли (`PASS`), версия переходит в `CHECKING`, задача уходит в фоновый воркер.
- Реализации `ModerationAgent`: `GigaChatAgent` → `OllamaAgent` → `MockAgent` (выбирается явно в конфиге; в профиле `demo` по умолчанию `MockAgent`, детерминированно отрабатывающий кейсы `ALLOW`, `REVIEW`, `DENY` и сбой).
- Вход агента: поля `EventVersion` + результаты скриптов (без ПД жителей, без `secretWord` и без `imageUrl`; содержимое картинки автоматически не проверяется). Текст организатора оборачивается в разделители как недоверенные данные (защита от prompt injection).
- Выход агента (строго валидируется):
  - `verdict`: код из `VerdictRegistry` (`ALLOW` | `DENY` | `REVIEW`);
  - `summary`: до 600 символов, по-русски (попадает в ленту надзора для **всех** вердиктов);
  - `reasoning`: обоснование;
  - `riskFlags`: массив `[{code, field, comment}]`, где `field` — одно из полей версии или `null`;
  - `organizerComment`: обязателен при `REVIEW`.
- `ALLOW` от агента не публикует мероприятие: выставляется `agentNoIssues = true`, версия переходит в `PENDING_MODERATION` и ждёт решения модератора.
- **Обработка сбоев и таймаута**: при ошибке сети, невалидном JSON/полях или превышении времени `CHECKING` (60 секунд, настраивается) версия **не застревает** в `CHECKING` — создаётся решение `REVIEW (source = AGENT)` с флагом `llm_unavailable` / `invalid_llm_output` / `timeout` и нейтральным `organizerComment`, событие пишется в `AuditLog`.

---

## 7. Подтверждение участия (`survey`, `qr` и `secret_word`)

Обработчики регистрируются в реестре стратегий по `verificationType`. Участие возможно только при `publishes = true`.

### 7.1 Опрос (`SURVEY`)
- Окно участия: `startsAt <= now <= endsAt`.
- Только закрытые вопросы (`SINGLE_CHOICE`, `MULTI_CHOICE`).
- При отправке ответов сервер проверяет, что даны валидные ответы на **все обязательные** (`required = true`) вопросы.
- Если обязательный вопрос пропущен → ошибка `422`, `Participation` не создаётся, баллы не начисляются.
- Если всё заполнено → атомарно создаётся `Participation (AUTO_ACCEPTED)` и начисляются баллы. Повторная отправка отклоняется (`409`).

### 7.2 Очное присутствие (`QR`)
- **Предрегистрация**: пока мероприятие опубликовано и `now < startsAt`, житель может записаться (`Registration` со статусом `REGISTERED`), если `activeRegistrations < slots` (иначе отказ «Свободных мест нет»). До `startsAt` запись можно отменить (`CANCELLED`) и записаться снова (та же запись переводится обратно в `REGISTERED`).
- **Генерация QR**: организатор генерирует `QrToken` для своего мероприятия. Перегенерация отзывает (`revokedAt`) предыдущий токен.
- **Сканирование QR и Walk-in**:
  - Условия: мероприятие опубликовано (`publishes = true`), `startsAt <= now <= endsAt`, токен валиден и не отозван, житель ещё не получал баллы.
  - Если у жителя есть `Registration (REGISTERED)` → статус записи меняется на `CHECKED_IN`, создаётся `Participation (AUTO_ACCEPTED)`, начисляются баллы.
  - **Walk-in** (житель без активной записи): если `startsAt <= now <= endsAt - 30 мин` и есть свободные слоты (`activeRegistrations < slots`), при скане создаётся `Participation (AUTO_ACCEPTED)` и начисляются баллы. Если у жителя уже есть запись в статусе `CANCELLED`, она переиспользуется и переводится в `CHECKED_IN`; если записи не было — создаётся новая `Registration (CHECKED_IN)`. Позже чем за 30 минут до `endsAt` — отказ «Запись закрыта»; при отсутствии мест — «Свободных мест нет».

### 7.3 Секретное слово (`SECRET_WORD`)
- Окно участия: `startsAt <= now <= endsAt`.
- Организатор задаёт `secretWord` при создании/редактировании; поле непустое, до 100 символов.
- Житель отправляет слово через `POST /api/v1/events/{id}/secret-word-submissions`.
- Сравнение нормализованное: без учёта регистра, ведущих/замыкающих пробелов и повторных пробелов.
- Неверное слово → `422 INVALID_SECRET_WORD`, `Participation` не создаётся, баллы не начисляются.
- Верное слово → атомарно создаётся `Participation (AUTO_ACCEPTED)` и начисляются баллы. Повторная отправка отклоняется (`409`).
- Запрос к мероприятию с другим `verificationType` → `409 CONFLICT`.
- `secretWord` не возвращается жителю и не передаётся LLM-агенту. Слово не должно дублироваться в `title`/`description` — эти поля видны жителям.

---

## 8. Баллы, награды и кабинет модератора

### Баллы (`LedgerEntry`) и награды (`Reward`)
- Баланс жителя = сумма всех его `LedgerEntry`.
- Начисление при `AUTO_ACCEPTED` идемпотентно по ключу `accrual:{eventId}:{userId}` на сумму `points` текущей версии.
- Обмен на награду (`PROMO_CODE` или `CERTIFICATE`) атомарен: проверка `balance >= cost` (отрицательный или недостаточный баланс блокирует обмен) и наличия (`stock > 0` / свободный код в пуле) → запись `REDEMPTION (-cost)` → уменьшение остатка → создание `RewardIssue`.
- Сид наград: промокод (25 баллов), сертификат (50 баллов), награда с нулевым остатком (`stock = 0`), дорогая награда (500 баллов).

### Кабинет модератора
- **Две группы**:
  1. **Приоритетная очередь** — актуальное решение имеет `needsModeratorAttention = true` (`REVIEW` от агента, а также `ALLOW` агента после `DENY` модератора по предыдущей версии).
  2. **Лента надзора** — все остальные мероприятия (`ALLOW`, `DENY`) с `summary` от LLM. Для `ALLOW` от агента показывается флаг `agentNoIssues = true`; публикация выполняется только после явного `ALLOW` модератора.
- Сортировка внутри групп — по возрастанию `startsAt`. Завершённые мероприятия скрыты по умолчанию в ленте надзора; в приоритетной группе показываются всегда. Параметр `includeFinished=true` добавляет завершённые и в ленту надзора.
- Пометки: «Новая заявка» (`moderatorSeenVersion == 0`) и «Изменено» (`currentVersion > moderatorSeenVersion > 0`). Снимаются при открытии карточки модератором (`moderatorSeenVersion = currentVersion`).
- **Действия модератора** (все требуют совпадения `expectedVersion == currentVersion`, иначе `409`):
  - `ALLOW` — разрешить и опубликовать (единственный способ публикации).
  - `DENY` — запретить (с обязательной `reason`).
  - `REVIEW` — вернуть организатору на доработку (с обязательным `organizerComment`).
  - **Отзыв опубликованного** (`DENY` для опубликованного мероприятия): скрывает мероприятие; если по нему уже были начисления, модератор обязан передать `pointsPolicy: KEEP | REVOKE`. При `REVOKE` создаются записи `LedgerEntry (REVOCATION, -amount)` с ключом `revocation:{eventId}:{userId}` (баланс может стать отрицательным, выданные награды не отзываются; повторный `ALLOW` баллы заново не начисляет).

---

## 9. Вне объёма MVP (Backlog)
- Тип подтверждения `report` (ручные текстовые/фото-отчёты) и загрузка файлов/фото — исключены из MVP (в демо заменяются сценариями «неполный опрос» и «возврат мероприятия модератором»). Картинка мероприятия задаётся внешним `imageUrl` (http/https), без загрузки файлов.
- Стоп-слова и эвристики «мусора» в названии/описании на уровне скриптов (это оценивает LLM-агент).
- Регистрация пользователей, пароли, Госуслуги, внешние уведомления (email/push/SMS).
