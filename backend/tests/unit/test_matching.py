"""Tests for deterministic investor matching scores."""

from __future__ import annotations

from uuid import uuid4

import pytest

from app.application.services.matching_service import MatchingService, WEIGHTS
from app.infrastructure.database.models import Investor, InvestorType, Startup, StartupStage


@pytest.fixture
def matching_service():
    return object.__new__(MatchingService)


def test_score_uses_deterministic_weights(
    matching_service,
    sample_startup,
    sample_investor,
):
    investor, breakdown = matching_service.score(sample_startup, sample_investor)

    assert investor is sample_investor
    assert breakdown["sector"] == WEIGHTS["sector"]
    assert breakdown["stage"] == WEIGHTS["stage"]
    assert breakdown["country"] == WEIGHTS["country"]
    assert breakdown["business_model"] == WEIGHTS["business_model"]
    assert breakdown["thesis"] > 0
    assert breakdown["recent"] == WEIGHTS["recent"]
    assert breakdown["total"] == round(
        sum(breakdown[key] for key in WEIGHTS),
        2,
    )


def test_no_overlap_scores_low(matching_service, sample_startup):
    investor = Investor(
        id=uuid4(),
        name="Mismatch Capital",
        slug="mismatch-capital",
        investor_type=InvestorType.VC,
        domain="mismatch.example",
        description=None,
        investment_thesis=None,
        stages=["series_b"],
        sectors=["biotech"],
        geographies=["Europe"],
        social_links={},
        news_urls=[],
        source_urls=[],
        confidence_score=0.5,
        is_blacklisted=False,
        raw_data={},
    )
    investor.portfolio_companies = []

    _, breakdown = matching_service.score(sample_startup, investor)

    assert breakdown["total"] <= 10
    assert breakdown["sector"] == 0
    assert breakdown["stage"] == 0
    assert breakdown["country"] == 0
    assert breakdown["portfolio_similarity"] == 0


def test_score_breakdown_is_explainable(matching_service, sample_startup, sample_investor):
    _, breakdown = matching_service.score(sample_startup, sample_investor)

    assert set(WEIGHTS) <= breakdown.keys()
    assert breakdown["weights"] == WEIGHTS
    assert set(WEIGHTS) == set(breakdown["evidence"])
    assert breakdown["evidence"]["sector"]["matched"] == ["ai", "fintech"]
    assert breakdown["evidence"]["stage"]["matched"] == StartupStage.SEED.value
    assert breakdown["evidence"]["country"]["matched"] == "united states"


def test_near_stage_match_gets_half_weight(matching_service, sample_startup):
    investor = Investor(
        id=uuid4(),
        name="Adjacent Ventures",
        slug="adjacent-ventures",
        investor_type=InvestorType.VC,
        domain="adjacent.example",
        description="Software investor",
        investment_thesis="Software",
        stages=["pre seed"],
        sectors=[],
        geographies=[],
        social_links={},
        news_urls=[],
        source_urls=[],
        confidence_score=0.5,
        is_blacklisted=False,
        raw_data={},
    )
    investor.portfolio_companies = []

    _, breakdown = matching_service.score(sample_startup, investor)

    assert breakdown["stage"] == WEIGHTS["stage"] * 0.5
