"""Tests for sourcing plan generation without crawling."""

from __future__ import annotations

from uuid import uuid4

from app.application.services.sourcing_plan_service import SourcingPlanService
from app.infrastructure.database.models import InvestorSearchProfile


def test_plan_generation_uses_heuristics_without_domains(sample_startup):
    profile = InvestorSearchProfile(
        id=uuid4(),
        startup_id=sample_startup.id,
        owner_id=sample_startup.owner_id,
        name="Seed fintech profile",
        investor_types=["vc"],
        funding_stages=["seed"],
        geographies=["United States"],
        sectors=["fintech"],
        keywords=["payments automation"],
        exclude_domains=["example.com"],
        max_crawl_depth=2,
        max_domains=40,
        is_active=True,
    )

    plan = SourcingPlanService.build_plan(
        profile,
        sample_startup,
        blacklisted_domains=["blocked.vc"],
    )

    assert plan["approval_required"] is True
    assert plan["start_sourcing_required"] is True
    assert plan["queries"]
    assert "example.com" in plan["excluded_domains"]
    assert "blocked.vc" in plan["excluded_domains"]
    assert plan["estimates"]["domains_to_review"] == 40
    assert plan["estimates"]["verified_investors_low"] == 6
    assert "Search result investor homepages" in plan["sources_to_crawl"]
    assert all("http://" not in query and "https://" not in query for query in plan["queries"])


def test_plan_queries_combine_profile_and_startup_fields(sample_startup):
    profile = InvestorSearchProfile(
        id=uuid4(),
        startup_id=sample_startup.id,
        owner_id=sample_startup.owner_id,
        name="AI angels",
        investor_types=["angel investor"],
        funding_stages=["pre_seed"],
        geographies=["Canada"],
        sectors=["devtools"],
        keywords=[],
        exclude_domains=[],
        max_crawl_depth=1,
        max_domains=10,
        is_active=True,
    )

    queries = SourcingPlanService.generate_queries(profile, sample_startup)

    assert any("Canada devtools pre seed investors" == query for query in queries)
    assert any("United States ai seed investors" == query for query in queries)
    assert len(queries) <= 20
