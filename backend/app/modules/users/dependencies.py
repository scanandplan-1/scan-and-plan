import time

from fastapi import Depends, Header
from sqlalchemy import select

from app.core.database import get_session

from .models import sessions
from .service import digest, fail


async def uid(authorization: str = Header(""), db=Depends(get_session)):
    token = authorization.removeprefix("Bearer ")
    user = await db.scalar(
        select(sessions.c.user_id).where(
            sessions.c.access == digest(token), sessions.c.until > time.time()
        )
    )
    if not user or token == authorization:
        fail(401, "Требуется вход")
    return user
