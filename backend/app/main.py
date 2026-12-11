from contextlib import asynccontextmanager
from fastapi import FastAPI
from app.api.router import router
from app.api.mvp import api, meta, engine


@asynccontextmanager
async def lifespan(app):
    async with engine.begin() as conn:
        await conn.run_sync(meta.create_all)
    yield
    await engine.dispose()


app = FastAPI(title="Scan and Plan", lifespan=lifespan)
app.include_router(router, prefix="/api/v1")
app.include_router(api, prefix="/api/v1")
