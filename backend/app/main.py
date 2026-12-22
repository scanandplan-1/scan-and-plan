from contextlib import asynccontextmanager
from fastapi import FastAPI
from app.modules.outfits.router import api as outfits_api
from app.api.router import router
from app.core.database import Base, engine
from app.modules.users.router import api as users_api


@asynccontextmanager
async def lifespan(app):
    async with engine.begin() as conn:
        await conn.run_sync(Base.metadata.create_all)
    yield
    await engine.dispose()


app = FastAPI(title="Scan and Plan", lifespan=lifespan)
app.include_router(router, prefix="/api/v1")
app.include_router(users_api, prefix="/api/v1")
app.include_router(outfits_api, prefix="/api/v1")
