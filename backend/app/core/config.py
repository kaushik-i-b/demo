"""Application settings loaded from environment variables."""

from functools import lru_cache
from typing import List

from pydantic import Field, field_validator
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """Central configuration for FundRaise AI."""

    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        case_sensitive=False,
        extra="ignore",
    )

    app_name: str = "FundRaise AI"
    app_env: str = "development"
    debug: bool = False
    secret_key: str = Field(default="change-me-in-production")
    api_v1_prefix: str = "/api/v1"
    cors_origins: str = "http://localhost:5173,http://localhost:3000"

    postgres_user: str = "fundraise"
    postgres_password: str = "fundraise_secret"
    postgres_db: str = "fundraise_ai"
    postgres_host: str = "localhost"
    postgres_port: int = 5432
    database_url: str = (
        "postgresql+asyncpg://fundraise:fundraise_secret@localhost:5432/fundraise_ai"
    )
    database_url_sync: str = (
        "postgresql://fundraise:fundraise_secret@localhost:5432/fundraise_ai"
    )

    redis_url: str = "redis://localhost:6379/0"

    jwt_algorithm: str = "HS256"
    access_token_expire_minutes: int = 720
    refresh_token_expire_days: int = 14

    ollama_base_url: str = "http://localhost:11434"
    ollama_chat_model: str = "gemma2:2b"
    ollama_embed_model: str = "nomic-embed-text"
    ollama_timeout: int = 120
    embedding_dimensions: int = 768

    gmail_client_id: str | None = None
    gmail_client_secret: str | None = None
    gmail_redirect_uri: str | None = "http://127.0.0.1:8000/gmail"
    # When true (default), Gmail works without Google OAuth — local demo only.
    gmail_demo_mode: bool = True
    gmail_demo_email: str = "demo.founder@fundraise.ai"

    upload_dir: str = "./uploads"
    max_upload_size_mb: int = 25
    allowed_upload_extensions: str = ".pdf,.ppt,.pptx,.doc,.docx,.png,.jpg,.jpeg"

    crawler_user_agent: str = "FundRaiseAIBot/1.0"
    crawler_respect_robots: bool = True
    crawler_rate_limit_seconds: float = 2.0
    crawler_max_pages_per_domain: int = 50
    crawler_request_timeout: int = 30

    worker_recrawl_interval_hours: int = 168
    worker_match_refresh_interval_hours: int = 24
    worker_news_refresh_interval_hours: int = 48

    rate_limit_per_minute: int = 300
    rate_limit_authenticated_per_minute: int = 900
    log_level: str = "INFO"
    log_json: bool = True

    @property
    def cors_origin_list(self) -> List[str]:
        return [o.strip() for o in self.cors_origins.split(",") if o.strip()]

    @property
    def allowed_extensions(self) -> List[str]:
        return [
            e.strip().lower()
            for e in self.allowed_upload_extensions.split(",")
            if e.strip()
        ]

    @property
    def max_upload_bytes(self) -> int:
        return self.max_upload_size_mb * 1024 * 1024

    @field_validator("secret_key")
    @classmethod
    def validate_secret_key(cls, v: str) -> str:
        if len(v) < 16:
            raise ValueError("SECRET_KEY must be at least 16 characters")
        return v


@lru_cache
def get_settings() -> Settings:
    return Settings()
