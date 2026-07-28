"""Approval-gated sourcing plan generation with no crawling side effects."""

from __future__ import annotations

from datetime import datetime, timezone
from uuid import UUID

from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.application.services.search_profile_service import SearchProfileService
from app.application.services.startup_service import StartupService
from app.infrastructure.database.models import (
    DomainBlacklist,
    InvestorSearchProfile,
    Startup,
    User,
)


class SourcingPlanService:
    def __init__(self, session: AsyncSession) -> None:
        self.session = session

    async def preview(self, user: User, search_profile_id: UUID) -> dict:
        profile = await SearchProfileService(self.session).get_for_user(user, search_profile_id)
        startup = await StartupService(self.session).get_for_user(user, profile.startup_id)
        blacklisted_domains = await self._blacklisted_domains()
        return self.build_plan(profile, startup, blacklisted_domains=blacklisted_domains)

    async def build_for_profile(self, profile: InvestorSearchProfile, user: User) -> dict:
        startup = await StartupService(self.session).get_for_user(user, profile.startup_id)
        blacklisted_domains = await self._blacklisted_domains()
        return self.build_plan(profile, startup, blacklisted_domains=blacklisted_domains)

    async def _blacklisted_domains(self) -> list[str]:
        rows = (
            (await self.session.execute(select(DomainBlacklist.domain).order_by(DomainBlacklist.domain)))
            .scalars()
            .all()
        )
        return list(rows)

    @classmethod
    def build_plan(
        cls,
        profile: InvestorSearchProfile,
        startup: Startup,
        *,
        blacklisted_domains: list[str] | None = None,
    ) -> dict:
        queries = cls.generate_queries(profile, startup)
        max_domains = max(1, int(profile.max_domains or 50))
        excluded_domains = cls._dedupe(
            [
                *[domain.lower() for domain in profile.exclude_domains or []],
                *[domain.lower() for domain in blacklisted_domains or []],
            ]
        )
        estimated_domains = max_domains
        estimated_investors_low = max(1, int(max_domains * 0.15))
        estimated_investors_high = max(estimated_investors_low, int(max_domains * 0.45))
        max_pages = max_domains * max(1, int(profile.max_crawl_depth or 2))
        estimated_minutes_low = max(5, int(max_pages * 0.5))
        estimated_minutes_high = max(estimated_minutes_low + 5, int(max_pages * 1.5))
        return {
            "version": 2,
            "generated_at": datetime.now(timezone.utc).isoformat(),
            "startup": {
                "id": str(startup.id),
                "name": startup.name,
                "stage": cls._value(startup.stage),
                "geography": startup.geography,
                "sectors": startup.sectors or [],
            },
            "search_profile": {
                "id": str(profile.id),
                "name": profile.name,
                "max_domains": max_domains,
                "max_crawl_depth": profile.max_crawl_depth,
            },
            "queries": queries,
            "sources_to_crawl": [
                "Search result investor homepages",
                "About, thesis, and approach pages",
                "Team and partner pages",
                "Portfolio and companies pages",
                "Fund, FAQ, application, and contact pages",
            ],
            "excluded_domains": excluded_domains,
            "excluded_keywords": profile.exclude_keywords or [],
            "estimates": {
                "domains_to_review": estimated_domains,
                "crawl_pages_limit": max_pages,
                "time_minutes_low": estimated_minutes_low,
                "time_minutes_high": estimated_minutes_high,
                "verified_investors_low": estimated_investors_low,
                "verified_investors_high": estimated_investors_high,
            },
            "crawler_rules": [
                "Do not crawl until the founder explicitly starts sourcing.",
                "Respect robots.txt and configured crawler rate limits.",
                "Only store facts extracted from crawled public pages.",
                "Keep unknown investor facts unknown; do not infer missing values.",
                "Persist source URLs, confidence, and extraction timestamps.",
                "Never send outreach email automatically.",
            ],
            "approval_required": True,
            "start_sourcing_required": True,
        }

    @classmethod
    def generate_queries(cls, profile: InvestorSearchProfile, startup: Startup) -> list[str]:
        sectors = cls._dedupe([*(profile.sectors or []), *(startup.sectors or [])]) or ["startup"]
        stages = cls._dedupe([*(profile.funding_stages or []), cls._value(startup.stage)])
        geographies = cls._dedupe([*(profile.geographies or []), startup.geography])
        investor_types = profile.investor_types or ["venture capital", "angel investor"]
        keywords = profile.keywords or []
        thesis = [profile.preferred_thesis] if profile.preferred_thesis else []
        phrases: list[str] = []
        for sector in sectors[:4]:
            for stage in stages[:3]:
                for geography in geographies[:3]:
                    phrases.append(f"{geography} {sector} {stage.replace('_', ' ')} investors")
                    phrases.append(f"{sector} {stage.replace('_', ' ')} venture capital {geography}")
        for investor_type in investor_types[:4]:
            phrases.append(f"{startup.geography} {investor_type} {' '.join(sectors[:2])}".strip())
        for keyword in [*keywords, *thesis][:6]:
            phrases.append(f"{keyword} investor {startup.geography}".strip())
        cold_filter = (
            " accepts startup applications"
            if profile.accept_cold_applications is True
            else ""
        )
        if cold_filter:
            phrases.extend(f"{query}{cold_filter}" for query in phrases[:6])
        return cls._dedupe(phrases)[:20]

    @staticmethod
    def _value(value: object) -> str:
        return str(getattr(value, "value", value) or "")

    @staticmethod
    def _dedupe(values: list[str]) -> list[str]:
        result: list[str] = []
        for value in values:
            cleaned = " ".join(str(value or "").strip().split())
            if cleaned and cleaned not in result:
                result.append(cleaned)
        return result
