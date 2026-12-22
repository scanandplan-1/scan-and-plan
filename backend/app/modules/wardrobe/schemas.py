from pydantic import BaseModel


class Edit(BaseModel):
    name: str
    category: str
