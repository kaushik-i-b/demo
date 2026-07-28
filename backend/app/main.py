"""FundRaise AI FastAPI application."""

from __future__ import annotations

from contextlib import asynccontextmanager
from datetime import datetime, timezone

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from app.api.middleware import AuditMiddleware, RateLimitMiddleware, setup_exception_handlers
from app.api.v1.router import api_router
from app.application.dto.common import HealthResponse
from app.core.config import get_settings
from app.core.logging import setup_logging
from app.infrastructure.ai.ollama_client import get_ollama_client
from app.infrastructure.database.session import check_db_health, engine, init_db

OPENAPI_TAGS = [
    {"name": "auth", "description": "Authentication and current user endpoints"},
    {"name": "startups", "description": "Startup profile CRUD and summarization"},
    {"name": "discovery", "description": "Investor discovery via DuckDuckGo"},
    {"name": "investors", "description": "Investor knowledge base endpoints"},
    {"name": "matches", "description": "Deterministic investor matching"},
    {"name": "pipeline", "description": "Fundraising CRM kanban pipeline"},
    {"name": "outreach", "description": "Grounded editable outreach generation"},
    {"name": "recommendations", "description": "Rules-based fundraising recommendations"},
    {"name": "dashboard", "description": "Founder and admin dashboard aggregates"},
    {"name": "search", "description": "Keyword and semantic search"},
    {"name": "admin", "description": "Administrative platform operations"},
    {"name": "crawler", "description": "Investor website crawling and extraction"},
]


@asynccontextmanager
async def lifespan(app: FastAPI):
    setup_logging()
    await init_db()
    yield
    await engine.dispose()


settings = get_settings()

app = FastAPI(
    title=settings.app_name,
    version="1.0.0",
    debug=settings.debug,
    lifespan=lifespan,
    openapi_tags=OPENAPI_TAGS,
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.cors_origin_list,
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)
app.add_middleware(AuditMiddleware)
app.add_middleware(RateLimitMiddleware)
setup_exception_handlers(app)
app.include_router(api_router, prefix=settings.api_v1_prefix)


@app.get("/health", response_model=HealthResponse, tags=["health"])
async def health():
    db_health = await check_db_health()
    ollama_healthy = await get_ollama_client().health()
    return HealthResponse(
        status="healthy" if db_health.get("status") == "healthy" else "unhealthy",
        database=db_health.get("database"),
        ollama=ollama_healthy,
        timestamp=datetime.now(timezone.utc),
    )
