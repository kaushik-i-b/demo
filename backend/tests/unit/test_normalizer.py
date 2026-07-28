"""Tests for investor extraction normalization."""

from __future__ import annotations

from app.infrastructure.crawler.base import ExtractionResult
from app.infrastructure.crawler.extractors import InvestorNormalizer


async def test_investor_normalizer_lowercases_and_deduplicates_fields():
    result = await InvestorNormalizer().normalize(
        ExtractionResult(
            data={
                "domain": "WWW.ExampleVC.COM",
                "sectors": ["AI", " ai ", "FinTech", ""],
                "stages": ["Seed", "seed", " pre_seed "],
                "geographies": ["United States", "United States", " Europe "],
                "source_urls": ["https://example.vc", "https://example.vc", "https://example.vc/team"],
            },
            confidence=0.8,
            source_url="https://example.vc",
        ),
    )

    assert result.data["domain"] == "examplevc.com"
    assert result.data["sectors"] == ["ai", "fintech"]
    assert result.data["stages"] == ["pre_seed", "seed"]
    assert result.data["geographies"] == ["Europe", "United States"]
    assert result.data["source_urls"] == ["https://example.vc", "https://example.vc/team"]
    assert result.confidence == 0.8


async def test_investor_normalizer_does_not_invent_missing_facts():
    result = await InvestorNormalizer().normalize(
        ExtractionResult(data={}, confidence=0.0, source_url=""),
    )

    assert result.data["domain"] == ""
    assert result.data["sectors"] == []
    assert result.data["stages"] == []
    assert result.data["geographies"] == []
    assert result.data["source_urls"] == []
