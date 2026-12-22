from fastapi import APIRouter, Depends
from sqlalchemy import select

from app.core.database import get_session
from app.modules.users.dependencies import uid

from .models import items
from .service import card

api = APIRouter()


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
