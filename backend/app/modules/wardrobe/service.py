from sqlalchemy import select

from app.modules.users.service import fail

from .models import categories


def card(r):
    return dict(
        id=r.id,
        name=r.name,
        category=r.category,
        image_url=f"/api/v1/clothing-items/{r.id}/image",
    )


def validate(name, category=None):
    if not 1 <= len(name.strip()) <= 100:
        fail(422, "Введите название до 100 символов")
    if category is not None and category not in categories:
        fail(422, "Неизвестная категория")


async def owned(db, t, id_, u):
    row = (
        (await db.execute(select(t).where(t.c.id == id_, t.c.user_id == u)))
        .mappings()
        .first()
    )
    if not row:
        fail(404, "Объект не найден")
    return row
