# API: контракт REST API

Базовый префикс: `/api/v1`. Формат: `application/json; charset=UTF-8`. Время: `ISO 8601` в UTC (`2026-05-10T09:00:00Z`).

## 1. Авторизация и ошибки

### Заголовок пользователя
Каждый запрос (кроме `GET /api/v1/auth/demo-users`) требует заголовок `X-Demo-User: <login>`.
- Демо-логины: `resident`, `resident2`, `resident3`, `organizer`, `moderator`.
- Нет заголовка или неизвестный логин → `401 Unauthorized`.
- У роли пользователя нет нужного разрешения (`Permission`) → `403 Forbidden`.

### Единый формат ошибки (`ErrorResponse`)
```json
{
  "code": "VALIDATION_ERROR",
  "message": "Ответьте на все обязательные вопросы",
  "details": {
    "missingQuestionIds": ["q2"]
  },
  "timestamp": "2026-05-01T12:00:00Z"
}
```

Стандартные HTTP-коды и `code`:
- `400 Bad Request` (`BAD_REQUEST`) — невалидный JSON или параметры запроса.
- `401 Unauthorized` (`UNAUTHORIZED`) — отсутствует или неизвестен `X-Demo-User`.
- `403 Forbidden` (`FORBIDDEN`) — недостаточно прав или чужое мероприятие.
- `404 Not Found` (`NOT_FOUND`) — сущность не найдена (или скрыта от жителя).
- `409 Conflict` (`CONFLICT`, `VERSION_MISMATCH`, `EVENT_CHECKING`, `FIELD_LOCKED`, `ALREADY_PARTICIPATED`, `NO_SLOTS`, `INSUFFICIENT_POINTS`, `OUT_OF_STOCK`) — конфликт состояния.
- `422 Unprocessable Entity` (`VALIDATION_ERROR`, `WINDOW_CLOSED`, `INCOMPLETE_SURVEY`, `INVALID_SECRET_WORD`, `NOT_REGISTERED`, `WALK_IN_CLOSED`, `QR_TOKEN_INVALID`) — бизнес-ограничение.

### Пагинация (`PageResponse<T>`)
Параметры: `page` (с `0`, по умолчанию `0`), `size` (по умолчанию `20`, макс `100`).
```json
{
  "items": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0
}
```

---

## 2. Сводная таблица эндпоинтов

| Метод и путь | Разрешение (Роль) | Описание |
|---|---|---|
| `GET /api/v1/auth/demo-users` | Публичный | Список демо-аккаунтов для переключателя/входа |
| `GET /api/v1/auth/me` | Любой авторизованный | Профиль текущего пользователя, роль, разрешения, баланс |
| `GET /api/v1/catalog/events` | `CATALOG_VIEW` (Все) | Каталог опубликованных не завершённых мероприятий для жителя |
| `GET /api/v1/catalog/events/{id}` | `CATALOG_VIEW` (Все) | Карточка опубликованного мероприятия (со слотами, окном и статусом участия) |
| `POST /api/v1/events/{id}/survey-submissions` | `EVENT_PARTICIPATE` (Житель) | Отправка ответов на опрос (`SURVEY`) → автоподтверждение и баллы |
| `POST /api/v1/events/{id}/secret-word-submissions` | `EVENT_PARTICIPATE` (Житель) | Подтверждение присутствия секретным словом (`SECRET_WORD`) → автоподтверждение и баллы |
| `POST /api/v1/events/{id}/registrations` | `EVENT_PARTICIPATE` (Житель) | Предварительная запись на `QR`/`SECRET_WORD`-мероприятие (до начала и первый час) |
| `DELETE /api/v1/events/{id}/registrations/me` | `EVENT_PARTICIPATE` (Житель) | Отмена своей записи на `QR`/`SECRET_WORD`-мероприятие (в том же окне) |
| `POST /api/v1/qr/check-in` | `EVENT_PARTICIPATE` (Житель) | Подтверждение участия по QR-токену (по записи или walk-in) |
| `GET /api/v1/me/participations` | `EVENT_PARTICIPATE` (Житель) | «Мои участия» и «Мои записи» (`Registration` + `Participation`) |
| `GET /api/v1/me/ledger` | `EVENT_PARTICIPATE` (Житель) | Баланс и история операций с баллами (`LedgerEntry`) |
| `GET /api/v1/rewards` | `CATALOG_VIEW` (Все) | Каталог наград с ценой и остатком |
| `POST /api/v1/rewards/{id}/redeem` | `REWARD_REDEEM` (Житель) | Обмен баллов на награду |
| `GET /api/v1/me/rewards` | `REWARD_REDEEM` (Житель) | «Мои награды» (выданные промокоды и QR-сертификаты) |
| `POST /api/v1/organizer/events` | `EVENT_CREATE` (Организатор) | Создание мероприятия (версия 1) и запуск конвейера |
| `PUT /api/v1/organizer/events/{id}` | `EVENT_EDIT_OWN` (Организатор) | Редактирование (создание новой версии) и перезапуск конвейера |
| `GET /api/v1/organizer/events` | `EVENT_VIEW_OWN` (Организатор) | «Мои мероприятия» организатора (все статусы) |
| `GET /api/v1/organizer/events/{id}` | `EVENT_VIEW_OWN` (Организатор) | Детали мероприятия организатора, история версий, участники (без `summary`/`riskFlags`!) |
| `POST /api/v1/organizer/events/{id}/qr-token` | `QR_GENERATE_OWN` (Организатор) | Генерация / перегенерация QR-токена для `QR`-мероприятия |
| `GET /api/v1/moderation/events` | `MODERATION_VIEW_ALL` (Модератор) | Новые, обработанные и завершённые заявки с `summary` LLM, включая ожидающие публикации; фильтры |
| `GET /api/v1/moderation/events/{id}` | `MODERATION_VIEW_ALL` (Модератор) | Полная карточка для модератора (`summary`, `reasoning`, `riskFlags`, скрипты, истории) |
| `GET /api/v1/moderation/events/{id}/diff` | `MODERATION_DIFF_VIEW` (Модератор) | Сравнение двух версий по полям (`fromVersion`, `toVersion`) |
| `POST /api/v1/moderation/events/{id}/decisions` | `MODERATION_DECIDE` (Модератор) | Решение модератора: `ALLOW`, `DENY`, `REVIEW` (возврат) или отзыв с `pointsPolicy` |
| `GET /api/v1/moderation/audit-logs` | `AUDIT_VIEW` (Модератор) | Просмотр журнала аудита (`AuditLog`) |

---

## 3. Ключевые DTO и контракты

### 3.1. Создание и редактирование мероприятия (`POST /api/v1/organizer/events`, `PUT /api/v1/organizer/events/{id}`)
Запрос `EventUpsertRequest`:
```json
{
  "title": "Опрос о благоустройстве сквера",
  "description": "Ответьте на вопросы о приоритетах ремонта дорожек и освещения.",
  "imageUrl": "https://cdn.example.com/events/survey.jpg",
  "points": 5,
  "startsAt": "2026-05-10T08:00:00Z",
  "endsAt": "2026-05-20T20:00:00Z",
  "verificationType": "SURVEY",
  "secretWord": null,
  "slots": null,
  "surveyQuestions": [
    {
      "id": "q1",
      "text": "Что нужно обновить в первую очередь?",
      "type": "SINGLE_CHOICE",
      "required": true,
      "options": [
        { "id": "opt1", "text": "Освещение" },
        { "id": "opt2", "text": "Скамейки" }
      ]
    }
  ]
}
```
Для `SECRET_WORD`: `verificationType = "SECRET_WORD"`, `secretWord` — непустая строка (до 100 символов), `slots >= 1`, `surveyQuestions = null`. `secretWord` не должен дублироваться в `title`/`description` — эти поля видны жителям. `slots` обязателен для обоих очных типов: `QR` и `SECRET_WORD`.
`imageUrl` — необязательный абсолютный `http(s)` URL до 2048 символов; загрузка файлов не поддерживается.
Ответ организатору (`OrganizerEventResponse`, **без внутренних полей LLM**):
```json
{
  "id": "evt-1",
  "currentVersion": 1,
  "status": "CHECKING",
  "verdict": null,
  "decisionSource": null,
  "organizerComment": null,
  "denyReason": null,
  "checkFailures": [],
  "warnings": [],
  "lockedFields": [],
  "versionData": {
    "version": 1,
    "title": "Опрос о благоустройстве сквера",
    "description": "...",
    "imageUrl": "https://cdn.example.com/events/survey.jpg",
    "points": 5,
    "startsAt": "2026-05-10T08:00:00Z",
    "endsAt": "2026-05-20T20:00:00Z",
    "verificationType": "SURVEY",
    "secretWord": null,
    "slots": null,
    "surveyQuestions": [ "..." ]
  }
}
```
- Статусы для организатора (`status`):
  - `CHECKING` — проверяется (решения по текущей версии ещё нет);
  - `PENDING_MODERATION` — агент вернул `ALLOW` (вопросов нет), ожидается решение модератора; мероприятие не опубликовано;
  - `PUBLISHED` — актуальное решение — `ALLOW` от модератора; мероприятие опубликовано;
  - `NEEDS_REVISION` — актуальный вердикт `REVIEW`, заполнено поле `organizerComment`;
  - `DENIED` — актуальный вердикт `DENY`, заполнены `denyReason` и/или `checkFailures`.
- Для `PENDING_MODERATION` `verdict = "ALLOW"`, `decisionSource = "AGENT"`; для `PUBLISHED` — `decisionSource = "MODERATOR"`.
- Поле `secretWord` возвращается только организатору (в `versionData`) и модератору; жителю — никогда.
- `imageUrl` — публичное поле, возвращается организатору, модератору и жителю (после публикации).
- Редактирование (`PUT`) доступно только для статусов `PENDING_MODERATION`, `PUBLISHED` и `NEEDS_REVISION`. Для `DENIED`, `CHECKING` и завершённых мероприятий возвращается `409 Conflict`.
- В ответах организатору и жителю **никогда не возвращаются** `summary`, `reasoning`, `riskFlags`, `llmMeta`.

### 3.2. Каталог жителя (`GET /api/v1/catalog/events`, `GET /api/v1/catalog/events/{id}`)
Список возвращает только мероприятия с `publishes = true` (публикация после `ALLOW` модератора) и `endsAt >= now`, дополнительно исключая мероприятия с подтверждённым участием текущего жителя. Прямая карточка `GET /api/v1/catalog/events/{id}` остаётся доступной после участия, чтобы показать результат; история сохраняется в `GET /api/v1/me/participations`.
Для `QR` и `SECRET_WORD` возвращаются `slotsTotal`, `slotsAvailable`, `registrationWindowOpen`, `registrationOpen` и `myRegistrationStatus`. Окно записи открыто до начала и в первый час после начала, но не позже `endsAt`; `registrationWindowOpen` показывает состояние окна, а `registrationOpen` — можно ли записаться текущему жителю (окно открыто, есть места, нет активной записи и участия). При заполненных местах `slotsAvailable = 0`, а `registrationOpen = false`.
Для `SECRET_WORD`: `surveyQuestions = null`, `secretWord` в ответе отсутствует — жителю это поле не возвращается.
`imageUrl` возвращается жителю (если задан) и не является секретным.
```json
{
  "id": "evt-2",
  "version": 1,
  "title": "Субботник в парке Горького",
  "description": "Уборка территории, перчатки и мешки выдаём на месте.",
  "imageUrl": "https://cdn.example.com/events/cleanup.jpg",
  "points": 25,
  "startsAt": "2026-05-15T07:00:00Z",
  "endsAt": "2026-05-15T11:00:00Z",
  "verificationType": "QR",
  "badge": "UPCOMING",
  "registrationWindowOpen": true,
  "slotsTotal": 10,
  "slotsAvailable": 7,
  "registrationOpen": true,
  "participationOpen": false,
  "walkInOpen": false,
  "myRegistrationStatus": null,
  "myParticipationStatus": null,
  "surveyQuestions": null
}
```
- `badge`: `UPCOMING` («Скоро», если `now < startsAt`) или `ACTIVE` (если `startsAt <= now <= endsAt`).

### 3.3. Участие жителя (`SURVEY`, `QR` и `SECRET_WORD`)
- **Прохождение опроса**: `POST /api/v1/events/{id}/survey-submissions`
```json
{
  "answers": [
    { "questionId": "q1", "selectedOptionIds": ["opt1"] }
  ]
}
```
Ответ `200 OK`: `{ "participationId": "part-1", "status": "AUTO_ACCEPTED", "pointsAccrued": 5, "newBalance": 30 }`.
Если пропущен обязательный вопрос → `422 Unprocessable Entity` (`code: "INCOMPLETE_SURVEY"`).

- **Подтверждение секретным словом**: `POST /api/v1/events/{id}/secret-word-submissions`
```json
{
  "secretWord": "КАЗАНЬ"
}
```
Ответ `200 OK`: `{ "participationId": "part-3", "status": "AUTO_ACCEPTED", "pointsAccrued": 5, "newBalance": 35 }`.
Неверное слово → `422 Unprocessable Entity` (`code: "INVALID_SECRET_WORD"`); вне окна → `422 WINDOW_CLOSED`; повтор → `409 ALREADY_PARTICIPATED`.

- **Запись на очное мероприятие (`QR`/`SECRET_WORD`)**: `POST /api/v1/events/{id}/registrations` → `200 OK`: `{ "registrationId": "reg-1", "status": "REGISTERED" }`. Доступна для опубликованного мероприятия, если `now <= min(startsAt + 1 час, endsAt)`. При заполненных местах → `409 NO_SLOTS`; если участие уже подтверждено → `409 ALREADY_PARTICIPATED`; для `SURVEY` → `409 CONFLICT`.
- **Отмена записи**: `DELETE /api/v1/events/{id}/registrations/me` → `200 OK`: `{ "registrationId": "reg-1", "status": "CANCELLED" }`. Доступна в том же окне, что и запись. Если активной записи нет → `422 Unprocessable Entity` (`code: "NOT_REGISTERED"`).
- Предрегистрация не создаёт `Participation` и не начисляет баллы; для `SECRET_WORD` после записи всё равно нужно отправить секретное слово в период проведения.
- **Сканирование QR (включая walk-in)**: `POST /api/v1/qr/check-in`
```json
{
  "token": "qr_evt-2_a8f9..."
}
```
(Признак walk-in сервер определяет сам по отсутствию активной записи жителя и возвращает его только в ответе. Если житель не был записан, но `startsAt <= now <= endsAt - 30m` и есть свободные слоты — сервер автоматически оформляет walk-in запись и подтверждает участие).
Ответ `200 OK`: `{ "participationId": "part-2", "status": "AUTO_ACCEPTED", "walkIn": true, "pointsAccrued": 25, "newBalance": 55 }`.

### 3.4. Модерация (`GET /api/v1/moderation/events`, `GET /api/v1/moderation/events/{id}`)
Параметры фильтрации `GET /api/v1/moderation/events`:
`group` (`PRIORITY` | `SUPERVISION` | `ALL` — служебная группировка, сохранённая для совместимости), `verdict`, `source` (`SCRIPT` | `AGENT` | `MODERATOR`), `verificationType`, `organizerId`, `changedOnly` (`boolean`), `includeFinished` (`boolean`, по умолчанию `false` — скрывает все завершённые мероприятия).

Интерфейс модератора использует поле `bucket`:
- `NEW` — `CHECKING`, `PENDING_MODERATION` и `REVIEW` от агента;
- `PROCESSED` — остальные незавершённые мероприятия с финальным решением, включая решения модератора и автоматические `DENY`;
- `FINISHED` — все мероприятия с `endsAt < now`, независимо от решения.

Чтобы получить все три категории, интерфейс запрашивает `includeFinished=true` и фильтрует по `bucket`.

Элемент очереди/карточки модератора (`ModerationEventDetailResponse`):
```json
{
  "id": "evt-1",
  "organizerId": "organizer",
  "currentVersion": 2,
  "moderatorSeenVersion": 1,
  "isNew": false,
  "isChanged": true,
  "group": "PRIORITY",
  "bucket": "NEW",
  "agentNoIssues": false,
  "currentVersionData": { "version": 2, "title": "Субботник в парке Горького", "imageUrl": "https://cdn.example.com/events/cleanup.jpg", "points": 25, "verificationType": "QR" },
  "activeDecision": {
    "id": "dec-2",
    "eventVersion": 2,
    "verdict": "REVIEW",
    "source": "AGENT",
    "summary": "Мероприятие общественно полезное, но не указано место выдачи инвентаря.",
    "reasoning": "Баллы (25) соответствуют 3 часам работы, однако описание содержит неопределённость.",
    "riskFlags": [
      {
        "code": "vague_conditions",
        "field": "description",
        "comment": "Не указана точка сбора и кто выдаёт инвентарь"
      }
    ],
    "organizerComment": "Уточните в описании точку сбора участников и условия выдачи инвентаря.",
    "checkResults": [
      { "code": "required_fields", "status": "PASS", "message": "OK" }
    ],
    "pointsPolicy": null,
    "createdAt": "2026-05-01T10:05:00Z"
  },
  "versionHistory": [ "..." ],
  "decisionHistory": [ "..." ],
  "registrationsCount": 3,
  "participationsCount": 0
}
```
- `activeDecision` — последнее добавленное решение по `currentVersion`; для `CHECKING` отсутствует.
- `bucket` — пользовательская категория `NEW` | `PROCESSED` | `FINISHED`; завершённость (`endsAt < now`) имеет приоритет над решением.
- `isNew` — `true`, если модератор ещё не открывал текущую версию; в интерфейсе отображается как «Не просмотрено» только в `NEW`.
- `decisionHistory` — все решения мероприятия по всем версиям в порядке добавления (скрипты, агент, модератор); история не перезаписывается.
- `agentNoIssues` — `true`, если последнее решение агента по текущей версии — `ALLOW` и `riskFlags` пуст («вопросов нет»); флаг не публикует мероприятие, решение о публикации принимает модератор.
- `currentVersionData` содержит полные поля версии; для `SECRET_WORD` — `secretWord` (виден модератору и организатору, но не жителю).
- Для `CHECKING` форма решения недоступна, пока автоматическая проверка не завершена.
- Для `ALLOW` агента: `agentNoIssues = true`, `activeDecision.verdict = "ALLOW"`, `activeDecision.source = "AGENT"`, `bucket = "NEW"`. Публикация — только после `ALLOW` модератора.
- Одобренное модератором мероприятие остаётся доступным в `PROCESSED` и может быть отозвано через `DENY`.

При вызове `GET /api/v1/moderation/events/{id}` и при успешном решении модератора сервер обновляет `moderatorSeenVersion = currentVersion` (снимает пометки `isNew` и `isChanged`).

### 3.5. Сравнение версий (`GET /api/v1/moderation/events/{id}/diff?fromVersion=1&toVersion=2`)
Если параметры не переданы, сравниваются `currentVersion - 1` и `currentVersion`:
```json
{
  "eventId": "evt-1",
  "fromVersion": 1,
  "toVersion": 2,
  "changes": [
    {
      "field": "description",
      "oldValue": "Уборка территории.",
      "newValue": "Уборка территории. Сбор у главного входа, инвентарь выдаёт организатор."
    }
  ]
}
```

### 3.6. Вынесение решения модератором (`POST /api/v1/moderation/events/{id}/decisions`)
```json
{
  "expectedVersion": 2,
  "verdict": "ALLOW",
  "reason": null,
  "organizerComment": null,
  "pointsPolicy": null
}
```
Правила валидации:
- Только `ALLOW` модератора публикует мероприятие; `ALLOW` агента публикацией не является.
- Если `expectedVersion != event.currentVersion` → `409 Conflict` (`code: "VERSION_MISMATCH"`, `"Мероприятие изменено, обновите карточку"`).
- При `verdict = "DENY"` поле `reason` обязательно (`422` при отсутствии).
- При `verdict = "REVIEW"` («вернуть организатору») поле `organizerComment` обязательно (`422` при отсутствии).
- При отзыве уже опубликованного мероприятия (`verdict = "DENY"`), по которому есть начисленные баллы, поле `pointsPolicy` (`"KEEP"` | `"REVOKE"`) обязательно.

### 3.7. Награды и обмен (`POST /api/v1/rewards/{id}/redeem`)
Запрос (опционально принимает `idempotencyKey` или заголовок `Idempotency-Key`):
```json
{
  "idempotencyKey": "redeem-req-1"
}
```
Ответ `200 OK`:
```json
{
  "issueId": "iss-1",
  "rewardId": "rew-1",
  "title": "Промокод в кофейню",
  "type": "PROMO_CODE",
  "cost": 25,
  "code": "KZN-COFFEE-01",
  "qrPayload": null,
  "newBalance": 30,
  "createdAt": "2026-05-15T12:00:00Z"
}
```

### 3.8. Детальный ответ организатора (`GET /api/v1/organizer/events/{id}`)

`OrganizerEventDetailResponse` = `OrganizerEventResponse` + история версий и участники (внутренние поля LLM по-прежнему отсутствуют):
```json
{
  "id": "evt-2",
  "currentVersion": 1,
  "status": "PUBLISHED",
  "verdict": "ALLOW",
  "decisionSource": "MODERATOR",
  "organizerComment": null,
  "denyReason": null,
  "checkFailures": [],
  "warnings": [],
  "lockedFields": [],
  "versionData": { "version": 1, "title": "Субботник в парке Горького", "imageUrl": "https://cdn.example.com/events/cleanup.jpg", "points": 25, "verificationType": "QR" },
  "versionHistory": [
    { "version": 1, "createdAt": "2026-05-01T10:00:00Z", "createdBy": "organizer", "title": "Субботник в парке Горького", "points": 25, "verificationType": "QR", "status": "PUBLISHED" }
  ],
  "participants": [
    { "participationId": "part-1", "userId": "resident", "displayName": "Айгуль", "status": "AUTO_ACCEPTED", "pointsAccrued": 25, "participatedAt": "2026-05-15T08:10:00Z" }
  ],
  "registrations": [
    { "registrationId": "reg-1", "userId": "resident2", "displayName": "Марат", "status": "REGISTERED", "registeredAt": "2026-05-14T18:00:00Z" }
  ]
}
```
- `versionData` содержит полный набор полей версии (как в `OrganizerEventResponse`).
- `versionHistory` — все версии мероприятия по возрастанию номера.
- `participants` — созданные `Participation` (для `SURVEY` — сдавшие опрос, для `QR` — подтвердившие участие, для `SECRET_WORD` — верно назвавшие слово).
- `registrations` — записи на `QR`/`SECRET_WORD`-мероприятие; для `SURVEY` — пустой массив.

### 3.9. Остальные DTO

`GET /api/v1/auth/demo-users` — массив демо-пользователей:
```json
[
  { "login": "resident", "displayName": "Айгуль", "role": "RESIDENT" }
]
```

`GET /api/v1/auth/me` — `CurrentUserResponse`:
```json
{
  "login": "resident",
  "displayName": "Айгуль",
  "role": "RESIDENT",
  "permissions": ["CATALOG_VIEW", "EVENT_PARTICIPATE", "REWARD_REDEEM"],
  "balance": 30,
  "limits": { "maxPointsPerEvent": 100, "maxEventsPerDay": 10 }
}
```

`GET /api/v1/me/participations` — `MyParticipationsResponse`:
```json
{
  "registrations": [
    {
      "registrationId": "reg-1",
      "eventId": "evt-2",
      "eventTitle": "Субботник в парке Горького",
      "status": "REGISTERED",
      "registeredAt": "2026-05-14T18:00:00Z",
      "cancelledAt": null,
      "checkedInAt": null
    }
  ],
  "participations": [
    {
      "participationId": "part-1",
      "eventId": "evt-1",
      "eventTitle": "Опрос о благоустройстве сквера",
      "eventVersion": 1,
      "status": "AUTO_ACCEPTED",
      "pointsAccrued": 5,
      "createdAt": "2026-05-10T12:00:00Z"
    }
  ]
}
```

`GET /api/v1/me/ledger` — `LedgerResponse`:
```json
{
  "balance": 30,
  "entries": [
    {
      "id": "led-1",
      "type": "ACCRUAL",
      "amount": 5,
      "eventId": "evt-1",
      "rewardId": null,
      "createdAt": "2026-05-10T12:00:00Z"
    }
  ]
}
```

`GET /api/v1/rewards` — `PageResponse<RewardResponse>`:
```json
{
  "items": [
    {
      "id": "rew-1",
      "title": "Промокод в кофейню",
      "type": "PROMO_CODE",
      "cost": 25,
      "stock": 10,
      "description": "Кофе на выбор в партнёрской кофейне"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1
}
```

`GET /api/v1/me/rewards` — `MyRewardsResponse`:
```json
{
  "items": [
    {
      "issueId": "iss-1",
      "rewardId": "rew-1",
      "title": "Промокод в кофейню",
      "type": "PROMO_CODE",
      "cost": 25,
      "code": "KZN-COFFEE-01",
      "qrPayload": null,
      "createdAt": "2026-05-15T12:00:00Z"
    }
  ]
}
```

`POST /api/v1/organizer/events/{id}/qr-token` — `QrTokenResponse`:
```json
{
  "id": "qrt-1",
  "eventId": "evt-2",
  "token": "qr_evt-2_a8f9...",
  "createdAt": "2026-05-14T09:00:00Z",
  "revokedAt": null
}
```

`GET /api/v1/moderation/audit-logs` — `PageResponse<AuditLogItemResponse>`:
```json
{
  "items": [
    {
      "id": "aud-1",
      "ts": "2026-05-01T10:05:00Z",
      "actor": "moderator",
      "action": "MODERATION_DECISION",
      "entity": "Event",
      "entityId": "evt-1",
      "details": "ALLOW"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1
}
```
