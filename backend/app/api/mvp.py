import asyncio
import hashlib
import io
import secrets
import time
from functools import lru_cache
from pathlib import Path
from uuid import uuid4

from fastapi import (
    APIRouter,
    Depends,
    File,
    Form,
    Header,
    HTTPException,
    Response,
    UploadFile,
)
from fastapi.responses import FileResponse
from pydantic import BaseModel, EmailStr, Field
from pwdlib import PasswordHash
from sqlalchemy import (
    Column,
    String,
    Integer,
    ForeignKey,
    Table,
    UniqueConstraint,
    select,
    insert,
    delete,
    update,
    func,
    CheckConstraint,
    event,
)
from sqlalchemy.exc import IntegrityError
from starlette.concurrency import run_in_threadpool
from app.core.database import Base, engine, get_session
from app.core.config import settings

api = APIRouter()
meta = Base.metadata


def ident():
    return str(uuid4())


def pk():
    return Column("id", String(36), primary_key=True, default=ident)


def owner():
    return Column("user_id", ForeignKey("users.id"), nullable=False, index=True)


users = Table(
    "users",
    meta,
    pk(),
    Column("email", String(255), unique=True, nullable=False),
    Column("password_hash", String, nullable=False),
)
sessions = Table(
    "auth_sessions",
    meta,
    pk(),
    owner(),
    Column("access", String, unique=True),
    Column("refresh", String, unique=True),
    Column("until", Integer),
    Column("expires", Integer),
)
categories = ("tops", "bottoms", "dresses", "outerwear", "shoes", "accessories")
items = Table(
    "clothing_items",
    meta,
    pk(),
    owner(),
    Column("name", String(100), nullable=False),
    Column("category", String, nullable=False),
    Column("image_key", String, nullable=False),
    CheckConstraint(
        "category IN ('tops','bottoms','dresses','outerwear','shoes','accessories')"
    ),
)
outfits = Table(
    "outfits", meta, pk(), owner(), Column("name", String(100), nullable=False)
)
links = Table(
    "outfit_items",
    meta,
    Column("outfit_id", ForeignKey("outfits.id", ondelete="CASCADE"), primary_key=True),
    Column(
        "clothing_item_id",
        ForeignKey("clothing_items.id", ondelete="RESTRICT"),
        primary_key=True,
        index=True,
    ),
    Column("position", Integer, nullable=False),
    UniqueConstraint("outfit_id", "position"),
)
if engine.dialect.name == "sqlite":

    @event.listens_for(engine.sync_engine, "connect")
    def pragmas(conn, _):
        conn.execute("PRAGMA foreign_keys=ON")


passwords = PasswordHash.recommended()


def fail(status, msg):
    raise HTTPException(status, msg)


def digest(s):
    return hashlib.sha256(s.encode()).hexdigest()


class Credentials(BaseModel):
    email: EmailStr
    password: str = Field(min_length=12, max_length=128)


class Refresh(BaseModel):
    refresh_token: str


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


def tokens():
    a, r = secrets.token_urlsafe(32), secrets.token_urlsafe(32)
    return dict(access_token=a, refresh_token=r, token_type="Bearer", expires_in=900)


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


async def owned(db, t, id_, u):
    row = (
        (await db.execute(select(t).where(t.c.id == id_, t.c.user_id == u)))
        .mappings()
        .first()
    )
    if not row:
        fail(404, "Объект не найден")
    return row


@lru_cache(maxsize=1)
def model():
    from rembg import new_session

    return new_session("isnet-general-use")


def cut(raw):
    from PIL import Image, ImageOps, UnidentifiedImageError
    from rembg import remove

    try:
        im = Image.open(io.BytesIO(raw))
        if im.format not in ("JPEG", "PNG", "WEBP"):
            fail(415, "Выберите JPEG, PNG или WebP")
        if im.width * im.height > 20000000:
            fail(413, "Фото больше 20 Мп")
        im = ImageOps.exif_transpose(im).convert("RGB")
        im.thumbnail((1600, 1600))
    except (UnidentifiedImageError, OSError):
        fail(422, "Фото не читается")
    out = io.BytesIO()
    mask = remove(im, session=model(), only_mask=True).convert("L")
    histogram = mask.histogram()
    pixels = im.width * im.height
    if sum(histogram[210:]) < pixels * 0.008 or sum(histogram[:51]) < pixels * 0.005:
        fail(422, "Не удалось выделить вещь. Выделите её на фото или выберите другой снимок")
    # Keep only a narrow antialiasing band along the silhouette.
    mask = mask.point(lambda value: max(0, min(255, (value - 140) * 12)))
    bounds = mask.getbbox()
    pad = max(3, round(max(bounds[2] - bounds[0], bounds[3] - bounds[1]) * 0.035))
    box = (
        max(0, bounds[0] - pad),
        max(0, bounds[1] - pad),
        min(im.width, bounds[2] + pad),
        min(im.height, bounds[3] + pad),
    )
    im.putalpha(mask)
    im.crop(box).save(out, "PNG")
    return out.getvalue()


gate = asyncio.Semaphore(1)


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


class Edit(BaseModel):
    name: str
    category: str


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


from sqlalchemy import JSON

layouts = Table(
    "outfit_layouts",
    meta,
    Column("outfit_id", ForeignKey("outfits.id", ondelete="CASCADE"), primary_key=True),
    Column("coordinates", JSON, nullable=False),
)


class Point(BaseModel):
    x: float = Field(ge=0, le=1)
    y: float = Field(ge=0, le=1)


class Look(BaseModel):
    layout: dict[str, Point] | None = None
    name: str
    clothing_item_ids: list[str] = Field(min_length=1, max_length=50)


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
