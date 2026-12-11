from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", extra="ignore")
    database_url: str = "postgresql+asyncpg://scanplan:scanplan@localhost:5432/scanplan"
    storage_path: str = "./storage"


settings = Settings()
