from pydantic import BaseModel, Field


class Point(BaseModel):
    x: float = Field(ge=0, le=1)
    y: float = Field(ge=0, le=1)


class Look(BaseModel):
    layout: dict[str, Point] | None = None
    name: str
    clothing_item_ids: list[str] = Field(min_length=1, max_length=50)
