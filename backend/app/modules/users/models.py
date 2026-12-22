from uuid import uuid4

from sqlalchemy import Column, ForeignKey, Integer, String, Table, event

from app.core.database import Base, engine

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

if engine.dialect.name == "sqlite":

    @event.listens_for(engine.sync_engine, "connect")
    def pragmas(conn, _):
        conn.execute("PRAGMA foreign_keys=ON")
