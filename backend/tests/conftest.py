"""Shared pytest fixtures for FundRaise AI backend tests."""

from __future__ import annotations

import os
from datetime import datetime, timezone
from uuid import uuid4

import pytest

os.environ.setdefault("SECRET_KEY", "test-secret-key-for-fundraise-ai")


class FakeOllamaClient:
    """Ollama double that always returns caller-provided fallback values."""

    async def chat_json_safe(self, *args, fallback=None, **kwargs):
        return fallback or {}

    async def health(self) -> bool:
        return False


@pytest.fixture
def fake_ollama() -> FakeOllamaClient:
    return FakeOllamaClient()


@pytest.fixture
def sample_startup():
    from app.infrastructure.database.models import Startup, StartupStage

    return Startup(
        id=uuid4(),
        owner_id=uuid4(),
        name="Acme AI",
        founder="Ada Founder",
        website="https://acme.ai",
        product_description="AI payments automation for finance teams and marketplaces.",
        stage=StartupStage.SEED,
        geography="United States",
        sectors=["ai", "fintech"],
        funding_amount=1_500_000,
        funding_currency="USD",
        business_model="B2B SaaS subscription",
        created_at=datetime.now(timezone.utc),
        updated_at=datetime.now(timezone.utc),
    )


@pytest.fixture
def sample_investor():
    from app.infrastructure.database.models import Investor, InvestorType, PortfolioCompany

    investor = Investor(
        id=uuid4(),
        name="Focused Ventures",
        slug="focused-ventures",
        investor_type=InvestorType.VC,
        website="https://focused.vc",
        domain="focused.vc",
        description="Seed investors backing B2B SaaS and AI fintech companies.",
        investment_thesis=(
            "We invest in seed stage United States AI and fintech startups with "
            "subscription business models."
        ),
        stages=["seed"],
        sectors=["AI", "FinTech"],
        geographies=["United States"],
        social_links={},
        news_urls=[],
        source_urls=[],
        confidence_score=0.9,
        is_blacklisted=False,
        raw_data={},
        last_crawled_at=datetime.now(timezone.utc),
        created_at=datetime.now(timezone.utc),
        updated_at=datetime.now(timezone.utc),
    )
    investor.portfolio_companies = [
        PortfolioCompany(
            id=uuid4(),
            investor_id=investor.id,
            name="LedgerFlow",
            sector="fintech",
            description="AI payments workflow software for finance teams.",
            confidence_score=0.7,
            created_at=datetime.now(timezone.utc),
            updated_at=datetime.now(timezone.utc),
        )
    ]
    return investor


def db_available() -> bool:
    """Return True only when the configured PostgreSQL database accepts queries."""

    from app.core.config import get_settings

    url = os.getenv("DATABASE_URL_SYNC") or get_settings().database_url_sync
    if not url:
        return False
    try:
        import psycopg2

        conn = psycopg2.connect(url, connect_timeout=1)
        try:
            with conn.cursor() as cursor:
                cursor.execute("SELECT 1")
                cursor.fetchone()
        finally:
            conn.close()
    except Exception:
        return False
    return True


@pytest.fixture
def require_db():
    if not db_available():
        pytest.skip("PostgreSQL database is not available")
    return True
