import time

from sqlalchemy import func
from app.core.database import engine
from fastapi import APIRouter, Depends, Response
from sqlalchemy import delete, insert, select, update
from sqlalchemy.exc import IntegrityError
from starlette.concurrency import run_in_threadpool

from app.core.database import get_session

from .models import ident, sessions, users
from .schemas import Credentials, Refresh
from .service import digest, fail, passwords, tokens

api = APIRouter()


@api.post("/auth/register", status_code=201)
async def register(c: Credentials, db=Depends(get_session)):
    email = str(c.email).lower()
    h = await run_in_threadpool(passwords.hash, c.password)
    try:
        id_ = ident()
        await db.execute(insert(users).values(id=id_, email=email, password_hash=h))
        await db.commit()
    except IntegrityError:
        fail(409, "Email уже зарегистрирован")
    return dict(id=id_, email=email)


@api.post("/auth/login")
async def login(c: Credentials, db=Depends(get_session)):
    row = (
        (await db.execute(select(users).where(users.c.email == str(c.email).lower())))
        .mappings()
        .first()
    )
    if not row or not await run_in_threadpool(
        passwords.verify, c.password, row.password_hash
    ):
        fail(401, "Неверный email или пароль")
    t = tokens()
    now = int(time.time())
    await db.execute(
        insert(sessions).values(
            user_id=row.id,
            access=digest(t["access_token"]),
            refresh=digest(t["refresh_token"]),
            until=now + 900,
            expires=now + 2592000,
        )
    )
    await db.commit()
    return t


@api.post("/auth/refresh")
async def refresh(c: Refresh, db=Depends(get_session)):
    t = tokens()
    now = int(time.time())
    res = await db.execute(
        update(sessions)
        .where(sessions.c.refresh == digest(c.refresh_token), sessions.c.expires > now)
        .values(
            access=digest(t["access_token"]),
            refresh=digest(t["refresh_token"]),
            until=func.least(now + 900, sessions.c.expires)
            if engine.dialect.name != "sqlite"
            else func.min(now + 900, sessions.c.expires),
        )
    )
    if not res.rowcount:
        fail(401, "Сессия истекла")
    await db.commit()
    return t


@api.post("/auth/logout", status_code=204)
async def logout(c: Refresh, db=Depends(get_session)):
    await db.execute(
        delete(sessions).where(sessions.c.refresh == digest(c.refresh_token))
    )
    await db.commit()
    return Response(status_code=204)
