import asyncio
import sys
import types
from pathlib import Path
from types import SimpleNamespace
from uuid import uuid4

import pytest
from fastapi import FastAPI, HTTPException
from fastapi.testclient import TestClient
from sqlalchemy import CheckConstraint, Column, ForeignKey, MetaData, String, Table, event, insert
from sqlalchemy.ext.asyncio import async_sessionmaker, create_async_engine

BACKEND_DIR = Path(__file__).resolve().parents[1]
if str(BACKEND_DIR) not in sys.path:
    sys.path.insert(0, str(BACKEND_DIR))

meta = MetaData()
users_tbl = Table("users", meta, Column("id", String(36), primary_key=True))
items_tbl = Table(
    "clothing_items",
    meta,
    Column("id", String(36), primary_key=True),
    Column("user_id", ForeignKey("users.id"), nullable=False),
    Column("name", String(100), nullable=False),
    Column("category", String, nullable=False),
    Column("image_key", String, nullable=False),
    CheckConstraint("category IN ('tops','bottoms','dresses','outerwear','shoes','accessories')"),
)
outfits_tbl = Table("outfits", meta, Column("id", String(36), primary_key=True))
links_tbl = Table(
    "outfit_items",
    meta,
    Column("outfit_id", ForeignKey("outfits.id", ondelete="CASCADE"), primary_key=True),
    Column("clothing_item_id", ForeignKey("clothing_items.id", ondelete="RESTRICT"), primary_key=True),
)

FAKE_PNG = b"\x89PNG\r\n\x1a\nfakepng"
settings_obj = SimpleNamespace(storage_path="./test_storage")


def _install_stubs():
    def fail(status, msg):
        raise HTTPException(status, msg)

    async def stub_get_session():
        raise NotImplementedError

    async def stub_uid():
        return "user-1"

    for name in [
        "app",
        "app.core",
        "app.core.config",
        "app.core.database",
        "app.modules",
        "app.modules.users",
        "app.modules.users.dependencies",
        "app.modules.users.models",
        "app.modules.users.service",
        "app.modules.outfits",
        "app.modules.outfits.models",
        "app.modules.image_processing",
        "app.modules.image_processing.service",
    ]:
        sys.modules.setdefault(name, types.ModuleType(name))

    sys.modules["app.core.config"].settings = settings_obj
    sys.modules["app.core.database"].get_session = stub_get_session
    sys.modules["app.modules.users.dependencies"].uid = stub_uid
    sys.modules["app.modules.users.models"].ident = lambda: str(uuid4())
    sys.modules["app.modules.users.service"].fail = fail
    sys.modules["app.modules.outfits.models"].items = items_tbl
    sys.modules["app.modules.image_processing.service"].cut = lambda raw: FAKE_PNG


_install_stubs()
sys.modules["app.modules"].__path__ = [str(BACKEND_DIR / "app" / "modules")]

from app.core.database import get_session  # noqa: E402
from app.modules.users.dependencies import uid  # noqa: E402
from app.modules.wardrobe.router import api as wardrobe_api  # noqa: E402


@pytest.fixture
def env(tmp_path):
    settings_obj.storage_path = str(tmp_path / "storage")
    db_file = tmp_path / "test.db"
    engine = create_async_engine(f"sqlite+aiosqlite:///{db_file}")

    @event.listens_for(engine.sync_engine, "connect")
    def _fk_on(conn, _):
        conn.execute("PRAGMA foreign_keys=ON")

    session_factory = async_sessionmaker(engine, expire_on_commit=False)
    current_user = {"id": "user-1"}

    async def override_session():
        async with session_factory() as s:
            yield s

    async def override_uid():
        return current_user["id"]

    app = FastAPI()
    app.include_router(wardrobe_api, prefix="/api/v1")
    app.dependency_overrides[get_session] = override_session
    app.dependency_overrides[uid] = override_uid

    async def _init_db():
        async with engine.begin() as conn:
            await conn.run_sync(meta.create_all)
            await conn.execute(insert(users_tbl), [{"id": "user-1"}, {"id": "user-2"}])
            await conn.execute(insert(outfits_tbl), [{"id": "outfit-1"}])

    asyncio.run(_init_db())

    with TestClient(app) as client:
        yield client, current_user, session_factory

    asyncio.run(engine.dispose())


def test_upload_list_image_edit_and_access_control(env):
    client, current_user, _ = env

    big = client.post(
        "/api/v1/clothing-items",
        data={"name": "Big", "category": "tops"},
        files={"photo": ("big.jpg", b"x" * 10485761, "image/jpeg")},
    )
    assert big.status_code == 413

    res = client.post(
        "/api/v1/clothing-items",
        data={"name": "  White Shirt  ", "category": "tops"},
        files={"photo": ("shirt.jpg", b"raw-image", "image/jpeg")},
    )
    assert res.status_code == 201
    item = res.json()
    assert item["name"] == "White Shirt"
    assert item["category"] == "tops"
    item_id = item["id"]

    listed = client.get("/api/v1/clothing-items", params={"category": "tops"})
    assert listed.status_code == 200
    assert len(listed.json()["items"]) == 1

    img = client.get(f"/api/v1/clothing-items/{item_id}/image")
    assert img.status_code == 200
    assert img.headers["content-type"] == "image/png"
    assert img.content == FAKE_PNG

    patched = client.patch(
        f"/api/v1/clothing-items/{item_id}",
        json={"name": "Blue Jacket", "category": "outerwear"},
    )
    assert patched.status_code == 200
    assert patched.json()["name"] == "Blue Jacket"
    assert patched.json()["category"] == "outerwear"

    current_user["id"] = "user-2"
    assert client.get(f"/api/v1/clothing-items/{item_id}/image").status_code == 404
    assert (
        client.patch(
            f"/api/v1/clothing-items/{item_id}",
            json={"name": "Hacked", "category": "tops"},
        ).status_code
        == 404
    )
    assert client.delete(f"/api/v1/clothing-items/{item_id}").status_code == 404


def test_delete_blocked_when_in_outfit_and_allowed_when_free(env):
    client, _, session_factory = env

    res = client.post(
        "/api/v1/clothing-items",
        data={"name": "Sneakers", "category": "shoes"},
        files={"photo": ("shoes.png", b"raw", "image/png")},
    )
    item_id = res.json()["id"]
    png_path = Path(settings_obj.storage_path) / f"{item_id}.png"
    assert png_path.exists()

    async def _link():
        async with session_factory() as s:
            await s.execute(
                insert(links_tbl).values(outfit_id="outfit-1", clothing_item_id=item_id)
            )
            await s.commit()

    async def _unlink():
        async with session_factory() as s:
            await s.execute(links_tbl.delete())
            await s.commit()

    asyncio.run(_link())
    blocked = client.delete(f"/api/v1/clothing-items/{item_id}")
    assert blocked.status_code == 409
    assert png_path.exists()

    asyncio.run(_unlink())
    deleted = client.delete(f"/api/v1/clothing-items/{item_id}")
    assert deleted.status_code == 204
    assert not png_path.exists()
