FROM python:3.12-slim
COPY --from=ghcr.io/astral-sh/uv:latest /uv /usr/local/bin/uv
WORKDIR /app
COPY backend/pyproject.toml backend/uv.lock ./
RUN uv sync --frozen --no-dev
COPY backend/app ./app
ENV U2NET_HOME=/data/models STORAGE_PATH=/data/storage DATABASE_URL=sqlite+aiosqlite:////data/scanplan.db OMP_NUM_THREADS=2
EXPOSE 8000
CMD ["/app/.venv/bin/uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
