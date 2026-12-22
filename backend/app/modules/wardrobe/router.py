import asyncio
from pathlib import Path

from fastapi import APIRouter, Depends, File, Form, Response, UploadFile
from fastapi.responses import FileResponse
from sqlalchemy import delete, insert, select, update
from sqlalchemy.exc import IntegrityError
from starlette.concurrency import run_in_threadpool

from app.core.config import settings
from app.core.database import get_session
from app.modules.image_processing.service import cut
from app.modules.users.dependencies import uid
from app.modules.users.models import ident
from app.modules.users.service import fail

from .models import items
from .schemas import Edit
from .service import card, owned, validate

api = APIRouter()
gate = asyncio.Semaphore(1)


@api.post("/clothing-items", status_code=201)
async def add_item(
    name: str = Form(),
    category: str = Form(),
    photo: UploadFile = File(),
    u=Depends(uid),
    db=Depends(get_session),
):
    validate(name, category)
    raw = await photo.read(10485761)
    if len(raw) > 10485760:
        fail(413, "Максимум 10 МиБ")
    async with gate:
        png = await run_in_threadpool(cut, raw)
    id_ = ident()
    path = Path(settings.storage_path)
    path.mkdir(parents=True, exist_ok=True)
    file = path / (id_ + ".png")
    try:
        file.write_bytes(png)
        await db.execute(
            insert(items).values(
                id=id_,
                user_id=u,
                name=name.strip(),
                category=category,
                image_key=file.name,
            )
        )
        await db.commit()
    except Exception:
        file.unlink(missing_ok=True)
        raise
    return card(await owned(db, items, id_, u))


@api.get("/clothing-items")
async def wardrobe(
    category: str | None = None, u=Depends(uid), db=Depends(get_session)
):
    q = select(items).where(items.c.user_id == u)
    if category:
        q = q.where(items.c.category == category)
    return dict(
        items=[card(r) for r in (await db.execute(q.order_by(items.c.name))).mappings()]
    )


@api.get("/clothing-items/{id}/image")
async def image(id: str, u=Depends(uid), db=Depends(get_session)):
    row = await owned(db, items, id, u)
    return FileResponse(
        Path(settings.storage_path) / row.image_key, media_type="image/png"
    )


@api.patch("/clothing-items/{id}")
async def edit(id: str, c: Edit, u=Depends(uid), db=Depends(get_session)):
    await owned(db, items, id, u)
    validate(c.name, c.category)
    await db.execute(
        update(items)
        .where(items.c.id == id)
        .values(name=c.name.strip(), category=c.category)
    )
    await db.commit()
    return card(await owned(db, items, id, u))


@api.delete("/clothing-items/{id}", status_code=204)
async def drop(id: str, u=Depends(uid), db=Depends(get_session)):
    row = await owned(db, items, id, u)
    try:
        await db.execute(delete(items).where(items.c.id == id))
        await db.commit()
    except IntegrityError:
        fail(409, "Сначала уберите вещь из образов")
    (Path(settings.storage_path) / row.image_key).unlink(missing_ok=True)
    return Response(status_code=204)
