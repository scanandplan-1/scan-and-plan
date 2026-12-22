from fastapi import APIRouter, Depends, Response
from sqlalchemy import delete, insert, select, update
from app.core.database import get_session
from app.modules.users.dependencies import uid
from app.modules.users.models import ident
from app.modules.users.service import fail
from .schemas import Look
from .models import items, links, outfits, layouts

api = APIRouter()


async def owned(db, t, id_, u):
    row = (
        (await db.execute(select(t).where(t.c.id == id_, t.c.user_id == u)))
        .mappings()
        .first()
    )
    if not row:
        fail(404, "Объект не найден")
    return row


def card(r):
    return dict(
        id=r.id,
        name=r.name,
        category=r.category,
        image_url=f"/api/v1/clothing-items/{r.id}/image",
    )


def validate(name):
    if not 1 <= len(name.strip()) <= 100:
        fail(422, "Введите название до 100 символов")


async def save(id_, c, u, db, new):
    validate(c.name)
    ids = c.clothing_item_ids
    if len(set(ids)) != len(ids):
        fail(422, "Повтор вещи")
    if not new:
        await owned(db, outfits, id_, u)
    found = await db.scalars(
        select(items.c.id)
        .where(items.c.user_id == u, items.c.id.in_(ids))
        .with_for_update()
    )
    if set(found) != set(ids):
        fail(404, "Вещь недоступна")
    if new:
        await db.execute(insert(outfits).values(id=id_, user_id=u, name=c.name.strip()))
    else:
        await db.execute(
            update(outfits).where(outfits.c.id == id_).values(name=c.name.strip())
        )
        await db.execute(delete(links).where(links.c.outfit_id == id_))
    await db.execute(
        insert(links),
        [
            dict(outfit_id=id_, clothing_item_id=i, position=j)
            for j, i in enumerate(ids)
        ],
    )
    if c.layout is not None:
        if set(c.layout) != set(ids):
            fail(422, "Координаты должны соответствовать вещам")
        await db.execute(delete(layouts).where(layouts.c.outfit_id == id_))
        await db.execute(
            insert(layouts).values(
                outfit_id=id_,
                coordinates={k: v.model_dump() for k, v in c.layout.items()},
            )
        )
    await db.commit()
    return await detail(id_, u, db)


@api.post("/outfits", status_code=201)
async def create(c: Look, u=Depends(uid), db=Depends(get_session)):
    return await save(ident(), c, u, db, True)


@api.patch("/outfits/{id}")
async def change(id: str, c: Look, u=Depends(uid), db=Depends(get_session)):
    return await save(id, c, u, db, False)


@api.get("/outfits/{id}")
async def detail(id: str, u=Depends(uid), db=Depends(get_session)):
    row = await owned(db, outfits, id, u)
    result = await db.execute(
        select(items)
        .join(links)
        .where(links.c.outfit_id == id)
        .order_by(links.c.position)
    )
    return dict(
        id=id,
        name=row.name,
        layout=(
            await db.scalar(
                select(layouts.c.coordinates).where(layouts.c.outfit_id == id)
            )
        )
        or {},
        items=[card(r) for r in result.mappings()],
    )


@api.get("/outfits")
async def looks(u=Depends(uid), db=Depends(get_session)):
    ids = (
        await db.scalars(
            select(outfits.c.id).where(outfits.c.user_id == u).order_by(outfits.c.name)
        )
    ).all()
    return dict(items=[await detail(i, u, db) for i in ids])


@api.delete("/outfits/{id}", status_code=204)
async def remove_look(id: str, u=Depends(uid), db=Depends(get_session)):
    await owned(db, outfits, id, u)
    await db.execute(delete(outfits).where(outfits.c.id == id))
    await db.commit()
    return Response(status_code=204)
