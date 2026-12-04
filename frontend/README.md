# Фронтенд «Город говорит спасибо»

Статический фронтенд без сборщика: HTML + CSS + ES-модули. Раздаётся Spring Boot
вместе с backend (см. `backend/build.gradle.kts`, задача `processResources`).

## Страницы

- `index.html` — главная портала «Моя Казань» в стиле сохранённого снимка
  `mirror/my-kzn/index.html`. Баннер «Город говорит спасибо» ведёт в сервис.
- `thanks.html` — SPA сервиса: каталог мероприятий, участие (`SURVEY`, `QR`,
  `SECRET_WORD`), награды, личный кабинет, кабинет организатора и модератора.

## Запуск

Из корня:

```bash
cd backend
./gradlew bootRun --args='--spring.profiles.active=demo'
```

- портал: <http://localhost:8080/>
- сервис: <http://localhost:8080/thanks.html>

Отдельный dev-сервер не нужен: API и статика на одном origin. Демо-пользователь
выбирается в шапке сервиса и передаётся в API заголовком `X-Demo-User`.

## Структура

```
frontend/
├── index.html          # главная портала
├── thanks.html         # SPA сервиса
├── assets/             # логотип, шрифты Golos, фото и иллюстрации
├── styles/
│   ├── tokens.css      # фирменные токены my.kzn.ru
│   ├── main.css        # общие компоненты и футер
│   ├── home.css        # главная портала
│   └── app.css         # сервис
└── js/
    ├── api.js          # fetch + X-Demo-User + ApiError
    ├── helpers.js      # форматирование дат, текста и изображений
    ├── ui.js           # тосты, модалки, общие fragments
    ├── app.js          # роутер и шапка SPA
    └── views/          # каталог, награды, кабинет, организатор, модерация
```

## Правила данных

- Секретное слово и внутренние поля агента (`summary`, `reasoning`, `riskFlags`)
  показываются только там, где их возвращает API соответствующей роли.
- Для `imageUrl` с недоступного CDN используется локальный fallback из
  `assets/events/`.
- Баллы и даты форматируются в `Europe/Moscow`.
