from sqlalchemy import (
    CheckConstraint,
    Column,
    ForeignKey,
    Integer,
    String,
    Table,
    UniqueConstraint,
    JSON,
)
from app.modules.users.models import meta, owner, pk

# Shared wardrobe table used for ownership checks and the outfit composition.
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

layouts = Table(
    "outfit_layouts",
    meta,
    Column("outfit_id", ForeignKey("outfits.id", ondelete="CASCADE"), primary_key=True),
    Column("coordinates", JSON, nullable=False),
)
