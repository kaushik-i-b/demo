"""Tests for investor crawler extractors and confidence handling."""

from __future__ import annotations

from bs4 import BeautifulSoup

from app.infrastructure.crawler.base import CrawledPage
from app.infrastructure.crawler.extractors import InvestorValidator, InvestorWebsiteExtractor
from app.infrastructure.crawler.pipeline import CrawlPipeline


def _page(url: str, domain: str, html: str, title: str | None = None) -> CrawledPage:
    soup = BeautifulSoup(html, "lxml")
    return CrawledPage(
        url=url,
        domain=domain,
        status_code=200,
        html=html,
        text=soup.get_text(" ", strip=True),
        title=title or (soup.title.string if soup.title else None),
    )


async def test_investor_website_extractor_extracts_public_facts_from_sample_html():
    pages = [
        _page(
            "https://example.vc",
            "example.vc",
            """
            <html><head><title>Example Ventures</title></head>
            <body>
              <p>Example Ventures is a seed venture capital firm backing AI,
              fintech, healthcare, and enterprise SaaS founders across the
              United States with hands-on company building support.</p>
              <p>Contact founders@example.vc for introductions.</p>
            </body></html>
            """,
        ),
        _page(
            "https://example.vc/about",
            "example.vc",
            """
            <main>Our thesis is to invest in pre-seed and seed AI software
            companies serving regulated financial workflows in the United States.</main>
            """,
        ),
        _page(
            "https://example.vc/fund",
            "example.vc",
            "<section>Example Fund II is a $50m fund raised in 2024.</section>",
        ),
        _page(
            "https://example.vc/team",
            "example.vc",
            "<section>Alice Smith and Bob Jones are investing partners.</section>",
        ),
        _page(
            "https://example.vc/portfolio",
            "example.vc",
            "<section>Acme Payments and Health Stack are portfolio companies.</section>",
        ),
    ]

    result = await InvestorWebsiteExtractor().extract(pages)

    assert result.errors == []
    assert result.source_url == "https://example.vc"
    assert result.data["name"] == "Example Ventures"
    assert result.data["domain"] == "example.vc"
    assert result.data["public_email"] == "founders@example.vc"
    assert result.data["funds"][0]["size"] == 50_000_000
    assert result.data["funds"][0]["vintage_year"] == 2024
    assert {"ai", "fintech", "healthcare", "enterprise", "saas"} <= set(
        result.data["sectors"],
    )
    assert {"pre_seed", "seed"} <= set(result.data["stages"])
    assert "United States" in result.data["geographies"]
    assert result.data["partners"]
    assert result.data["portfolio_companies"]
    assert result.confidence >= 0.75


async def test_extractor_reports_no_pages_without_hallucinating_data():
    result = await InvestorWebsiteExtractor().extract([])

    assert result.data == {}
    assert result.confidence == 0.0
    assert result.errors == ["no pages"]


async def test_validator_reduces_confidence_for_missing_required_fields():
    result = await InvestorValidator().validate(
        await InvestorWebsiteExtractor().extract(
            [
                CrawledPage(
                    url="https://unknown.example",
                    domain="",
                    status_code=200,
                    text="Short page with no reliable investor name.",
                    title="",
                )
            ],
        ),
    )

    assert "missing domain" in result.errors
    assert result.confidence < 0.25


def test_unknown_page_type_stays_unknown():
    assert CrawlPipeline._page_type("https://example.vc/legal/privacy") == "unknown"
    assert CrawlPipeline._page_type("https://example.vc/team") == "team"
