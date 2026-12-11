# Scan and Plan — backend пользователей и образов

Эта ветка содержит стартовую структуру части @azwsdq. Это модули одного общего backend, а не отдельный сервер для каждого разработчика.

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

Требуется Python 3.12+, uv и отдельно запущенный PostgreSQL.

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

## Что реализовать дальше

- users: модели и схемы регистрации/входа, хеширование паролей, сессии, зависимость текущего пользователя.
- outfits: модели outfits/outfit_items, схемы, сервис и CRUD API с проверкой владельца.
- tests: доступ двух пользователей, валидация состава, транзакционность и операции с образами.

В каждом модуле предусмотрены models.py, schemas.py, service.py и router.py; код авторизации будет в users/dependencies.py. Это пустые заготовки, не реализованные функции.

БД следует уже выбранному контракту. Модель clothing_items реализует @mercurystars; не создавайте её дубль здесь. Согласуйте с ним общий Base, зависимости и порядок миграций. Модели при реализации нужно импортировать в migrations/env.py для autogenerate.

```bash
uv run alembic revision --autogenerate -m "описание"
# Проверить сгенерированную миграцию перед применением
uv run alembic upgrade head
```

Миграций бизнес-таблиц пока нет: подготовлена только конфигурация Alembic. Структура мобильного клиента, обработчика изображений и API вещей в эту ветку не входит.
