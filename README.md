# Scan and Plan — backend пользователей и образов

Эта ветка содержит реализацию части @azwsdq. Это модули одного общего backend, а не отдельный сервер для каждого разработчика.

```text
backend/
  app/
    main.py                 # общее FastAPI-приложение
    api/router.py           # общий router, /api/v1/health
    core/config.py          # настройки из окружения
    core/database.py        # общий Base и async session
    modules/
      users/                # регистрация, вход, сессии, текущий пользователь
      outfits/              # образы, состав и проверка владельца
  migrations/               # общая история Alembic
  tests/
  .env.example
  pyproject.toml
  uv.lock
```

## Запуск

Для запуска нужны Python 3.12+ и uv. Без настройки DATABASE_URL приложение использует локальную SQLite. Для PostgreSQL укажите адрес отдельно запущенной БД в .env.

```bash
cd backend
cp .env.example .env
# Укажите подключение к своей PostgreSQL в .env
uv sync
uv run uvicorn app.main:app --reload
```

API: http://localhost:8000/docs. `/api/v1/health` проверяет только запуск приложения, а не БД.

```bash
uv run pytest
uv run ruff check app tests
uv run alembic upgrade head
```

## Модули

- `backend/app/modules/users/` — регистрация, вход, продление и завершение сессии, проверка текущего пользователя.
- `backend/app/modules/outfits/` — CRUD образов, проверка принадлежности вещей, порядок и координаты на холсте.

Список маршрутов и схемы доступны в `/docs`. Для создания образа нужны идентификаторы вещей текущего пользователя. Модуль образов использует общую таблицу `clothing_items`; её наполняет API гардероба из зоны ответственности @mercurystars. При интеграции обоим модулям нужна одна декларация этой таблицы.

Как и в исходной MVP-реализации, приложение создаёт отсутствующие таблицы при старте через SQLAlchemy. В каталоге Alembic пока только конфигурация.
