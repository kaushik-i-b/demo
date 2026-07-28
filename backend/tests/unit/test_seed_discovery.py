"""Tests for seed-catalog discovery fallback."""

from __future__ import annotations

from uuid import uuid4

import pytest

from app.application.services.sourcing_job_service import SourcingJobService
from app.infrastructure.database.models import (
    InvestorSearchProfile,
    SourcingJob,
    SourcingJobStatus,
)
from app.infrastructure.discovery.seed_catalog import filter_seed_investors, get_seed_by_domain


def test_filter_seed_investors_prefers_india_ai_seed():
    results = filter_seed_investors(
        sectors=["AI", "SaaS"],
        stages=["seed", "pre_seed"],
        geographies=["India"],
        limit=10,
    )
    assert results
    domains = {item["domain"] for item in results}
    assert "blume.vc" in domains or "piventures.in" in domains or "peakxv.com" in domains


def test_get_seed_by_domain():
    assert get_seed_by_domain("sequoiacap.com")["name"] == "Sequoia Capital"
    assert get_seed_by_domain("www.sequoiacap.com")["name"] == "Sequoia Capital"


class FakeSession:
    def __init__(self) -> None:
        self.added = []

    def add(self, obj) -> None:
        self.added.append(obj)

    async def flush(self) -> None:
        return None

    async def execute(self, _stmt):
        class Result:
            def scalars(self):
                return self

            def first(self):
                return None

            def all(self):
                return []

            def scalar_one_or_none(self):
                return None

        return Result()


@pytest.mark.asyncio
async def test_discover_domains_falls_back_to_seed_when_search_empty():
    session = FakeSession()
    service = SourcingJobService(session)
    profile = InvestorSearchProfile(
        id=uuid4(),
        startup_id=uuid4(),
        owner_id=uuid4(),
        name="India AI seed",
        funding_stages=["seed", "pre_seed"],
        geographies=["India"],
        sectors=["AI"],
        investor_types=["vc"],
        max_domains=12,
        max_crawl_depth=2,
    )
    job = SourcingJob(
        id=uuid4(),
        startup_id=profile.startup_id,
        search_profile_id=profile.id,
        created_by=uuid4(),
        status=SourcingJobStatus.DISCOVERING,
        plan={
            "queries": ["India AI pre seed investors", {"query": "AI seed VC India"}],
            "search_profile": {"max_domains": 12},
            "startup": {"geography": "India", "sectors": ["AI"]},
            "excluded_domains": [],
        },
        progress={},
        search_profile=profile,
    )

    async def fake_search(_query: str, _max_results: int):
        return [], "RatelimitException: 202"

    async def fake_existing(_job, _limit: int):
        return []

    async def fake_emit(*_args, **_kwargs):
        return None

    service._search_duckduckgo = fake_search
    service._domains_from_existing_investors = fake_existing
    service._emit = fake_emit

    domains, meta = await service._discover_domains(job)

    assert len(domains) >= 8
    assert meta["source"] == "seed_catalog"
    assert meta["search_hits"] == 0
    assert any("RatelimitException" in err for err in meta["search_errors"])
    assert any(item.source == "seed_catalog" for item in session.added)
