"""Crawler orchestration: crawl -> extract -> normalize -> validate -> store."""

from __future__ import annotations

import re
from datetime import datetime, timezone

from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.infrastructure.crawler.base import Crawler, Extractor, Normalizer, Validator
from app.infrastructure.database.models import (
    CrawlRecord,
    Fund,
    Investor,
    InvestorType,
    Partner,
    PortfolioCompany,
)


class CrawlPipeline:
    def __init__(
        self,
        *,
        crawler: Crawler,
        extractor: Extractor,
        normalizer: Normalizer,
        validator: Validator,
        session: AsyncSession,
    ) -> None:
        self.crawler = crawler
        self.extractor = extractor
        self.normalizer = normalizer
        self.validator = validator
        self.session = session

    async def run(self, url: str, *, max_pages: int | None = None) -> dict:
        pages = await self.crawler.crawl(url, max_pages=max_pages)
        extracted = await self.extractor.extract(pages)
        normalized = await self.normalizer.normalize(extracted)
        validated = await self.validator.validate(normalized)
        investor = await self._store(validated.data, validated.confidence)
        for page in pages:
            self.session.add(
                CrawlRecord(
                    investor_id=investor.id if investor else None,
                    domain=page.domain,
                    url=page.url,
                    page_type=self._page_type(page.url),
                    status_code=page.status_code,
                    success=page.success,
                    extracted_data=validated.data if page.success else {},
                    confidence_score=validated.confidence,
                    error_message=page.error,
                )
            )
        await self.session.flush()
        return {
            "investor_id": str(investor.id) if investor else None,
            "domain": validated.data.get("domain"),
            "confidence": validated.confidence,
            "errors": validated.errors,
            "pages": len(pages),
        }

    async def _store(self, data: dict, confidence: float) -> Investor | None:
        if not data.get("domain") or not data.get("name"):
            return None
        investor = (
            await self.session.execute(
                select(Investor).where(Investor.domain == data["domain"])
            )
        ).scalars().first()
        if investor is None:
            investor = Investor(
                name=data["name"],
                slug=await self._unique_slug(data["name"]),
                investor_type=InvestorType.UNKNOWN,
                domain=data["domain"],
            )
            self.session.add(investor)
        investor.website = data.get("website") or investor.website
        investor.description = data.get("description") or investor.description
        investor.investment_thesis = data.get("investment_thesis") or investor.investment_thesis
        investor.public_email = data.get("public_email") or investor.public_email
        investor.sectors = data.get("sectors") or investor.sectors or []
        investor.stages = data.get("stages") or investor.stages or []
        investor.geographies = data.get("geographies") or investor.geographies or []
        investor.source_urls = data.get("source_urls") or investor.source_urls or []
        investor.confidence_score = max(investor.confidence_score or 0.0, confidence)
        investor.raw_data = data
        investor.last_crawled_at = datetime.now(timezone.utc)
        await self.session.flush()
        await self._store_children(investor, data)
        return investor

    async def _store_children(self, investor: Investor, data: dict) -> None:
        for partner in data.get("partners", []):
            if not partner.get("name"):
                continue
            existing = (
                await self.session.execute(
                    select(Partner).where(
                        Partner.investor_id == investor.id,
                        Partner.name == partner["name"],
                    )
                )
            ).scalars().first()
            if existing is None:
                self.session.add(Partner(investor_id=investor.id, **partner))

        for fund in data.get("funds", []):
            if not fund.get("name"):
                continue
            self.session.add(Fund(investor_id=investor.id, **fund))

        for company in data.get("portfolio_companies", []):
            if not company.get("name"):
                continue
            existing = (
                await self.session.execute(
                    select(PortfolioCompany).where(
                        PortfolioCompany.investor_id == investor.id,
                        PortfolioCompany.name == company["name"],
                    )
                )
            ).scalars().first()
            if existing is None:
                self.session.add(PortfolioCompany(investor_id=investor.id, **company))

    async def _unique_slug(self, name: str) -> str:
        base = re.sub(r"[^a-z0-9]+", "-", name.lower()).strip("-") or "investor"
        slug = base
        suffix = 2
        while (
            await self.session.execute(select(Investor).where(Investor.slug == slug))
        ).scalars().first():
            slug = f"{base}-{suffix}"
            suffix += 1
        return slug

    @staticmethod
    def _page_type(url: str) -> str:
        lower = url.lower()
        for page_type in ("portfolio", "team", "fund", "thesis", "contact", "about"):
            if page_type in lower:
                return page_type
        return "unknown"
