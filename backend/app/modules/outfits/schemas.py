from pydantic import BaseModel, Field


class Look(BaseModel):
    name: str
    clothing_item_ids: list[str] = Field(min_length=1, max_length=50)
