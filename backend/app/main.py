"""FundRaise AI FastAPI application."""

from __future__ import annotations

import os
from contextlib import asynccontextmanager
from datetime import datetime, timezone
from pathlib import Path

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import FileResponse
from fastapi.staticfiles import StaticFiles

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
    {"name": "workspace", "description": "V2 guided fundraising workspace state"},
    {"name": "search-profiles", "description": "V2 investor search profile criteria"},
    {"name": "sourcing", "description": "V2 approval-gated investor sourcing jobs"},
    {"name": "gmail", "description": "V2 Gmail OAuth, drafts, and explicit sends"},
    {"name": "smart-replies", "description": "V2 inbound reply classification"},
]

FRONTEND_DIST = Path(
    os.getenv(
        "FRONTEND_DIST",
        str(Path(__file__).resolve().parents[2] / "frontend" / "dist"),
    )
)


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

cors_origins = settings.cors_origin_list
allow_credentials = True
if cors_origins == ["*"]:
    allow_credentials = False

app.add_middleware(
    CORSMiddleware,
    allow_origins=cors_origins if cors_origins != ["*"] else ["*"],
    allow_credentials=allow_credentials,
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


# Serve the Vite SPA when frontend/dist exists (single-URL demo hosting).
if FRONTEND_DIST.is_dir() and (FRONTEND_DIST / "index.html").exists():
    assets_dir = FRONTEND_DIST / "assets"
    if assets_dir.is_dir():
        app.mount("/assets", StaticFiles(directory=assets_dir), name="assets")

    @app.get("/{full_path:path}")
    async def spa_fallback(full_path: str):
        candidate = FRONTEND_DIST / full_path
        if full_path and candidate.is_file():
            return FileResponse(candidate)
        return FileResponse(FRONTEND_DIST / "index.html")
