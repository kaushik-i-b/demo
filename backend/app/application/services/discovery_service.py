"""Investor discovery service using local rules, DuckDuckGo, and seed fallback."""

from __future__ import annotations

import asyncio
import logging
from urllib.parse import urlparse
from uuid import UUID

import tldextract
from duckduckgo_search import DDGS
from sqlalchemy.ext.asyncio import AsyncSession

from app.infrastructure.ai.ollama_client import get_ollama_client
from app.infrastructure.ai.prompts import QUERY_GENERATION_SYSTEM, query_generation_prompt
from app.infrastructure.database.models import DiscoveredDomain, JobType, Startup, User
from app.infrastructure.discovery.seed_catalog import filter_seed_investors
from app.infrastructure.repositories.investor_repo import InvestorRepository
from app.infrastructure.repositories.job_repo import JobRepository
from app.infrastructure.repositories.startup_repo import StartupRepository

logger = logging.getLogger(__name__)


class DiscoveryService:
    def __init__(self, session: AsyncSession) -> None:
        self.session = session
        self.investors = InvestorRepository(session)
        self.startups = StartupRepository(session)
        self.jobs = JobRepository(session)
        self.ollama = get_ollama_client()

    async def generate_queries(self, startup: Startup) -> list[str]:
        profile = {
            "name": startup.name,
            "stage": startup.stage.value,
            "geography": startup.geography,
            "sectors": startup.sectors or [],
            "business_model": startup.business_model,
        }
        fallback = {"queries": self._rules_queries(startup)}
        generated = await self.ollama.chat_json_safe(
            query_generation_prompt(profile),
            system=QUERY_GENERATION_SYSTEM,
            temperature=0.1,
            fallback=fallback,
        )
        queries = generated.get("queries") or fallback["queries"]
        return [q.strip() for q in queries if isinstance(q, str) and q.strip()][:12]

    async def discover_for_startup(
        self,
        startup_id: UUID,
        user: User,
        *,
        max_results_per_query: int = 10,
    ) -> list[DiscoveredDomain]:
        startup = await self.startups.get(startup_id)
        if startup is None:
            return []
        queries = await self.generate_queries(startup)
        discovered: list[DiscoveredDomain] = []
        seen: set[str] = set()
        for query in queries:
            results = await self._search_duckduckgo(query, max_results_per_query)
            for result in results:
                domain = self.normalized_domain(result.get("href") or result.get("url"))
                if not domain or domain in seen or await self.investors.is_blacklisted_domain(domain):
                    continue
                seen.add(domain)
                existing = await self.investors.get_discovered_domain(domain)
                if existing is not None:
                    discovered.append(existing)
                    continue
                item = await self.investors.create_discovered_domain(
                    {
                        "domain": domain,
                        "url": result.get("href") or result.get("url") or "",
                        "title": result.get("title"),
                        "snippet": result.get("body") or result.get("snippet"),
                        "query_used": query,
                        "startup_id": startup.id,
                        "status": "pending",
                        "source": "duckduckgo",
                    }
                )
                discovered.append(item)

        if len(discovered) < 8:
            seeds = filter_seed_investors(
                sectors=list(startup.sectors or []),
                stages=[startup.stage.value],
                geographies=[startup.geography],
                limit=20,
            )
            for seed in seeds:
                domain = str(seed["domain"]).lower()
                if domain in seen or await self.investors.is_blacklisted_domain(domain):
                    continue
                seen.add(domain)
                existing = await self.investors.get_discovered_domain(domain)
                if existing is not None:
                    discovered.append(existing)
                    continue
                item = await self.investors.create_discovered_domain(
                    {
                        "domain": domain,
                        "url": seed.get("website") or f"https://{domain}",
                        "title": seed.get("name"),
                        "snippet": seed.get("investment_thesis"),
                        "query_used": "seed_catalog",
                        "startup_id": startup.id,
                        "status": "pending",
                        "source": "seed_catalog",
                    }
                )
                discovered.append(item)

        await self.jobs.enqueue(
            JobType.CRAWL,
            {"domains": [item.domain for item in discovered], "startup_id": str(startup.id)},
            created_by=user.id,
        )
        return discovered

    async def list_discovered(
        self,
        *,
        offset: int = 0,
        limit: int = 100,
        status: str | None = None,
    ) -> tuple[list[DiscoveredDomain], int]:
        return await self.investors.list_discovered_domains(
            offset=offset,
            limit=limit,
            status=status,
        )

    async def _search_duckduckgo(self, query: str, max_results: int) -> list[dict]:
        def run() -> list[dict]:
            last_error: Exception | None = None
            for backend in ("api", "html", "lite"):
                try:
                    with DDGS() as ddgs:
                        return list(ddgs.text(query, max_results=max_results, backend=backend))
                except Exception as exc:  # noqa: BLE001
                    last_error = exc
                    continue
            if last_error is not None:
                raise last_error
            return []

        try:
            return await asyncio.to_thread(run)
        except Exception as exc:  # noqa: BLE001
            logger.warning("DuckDuckGo search failed for %r: %s", query, exc)
            return []

    @staticmethod
    def normalized_domain(url: str | None) -> str | None:
        if not url:
            return None
        parsed = urlparse(url if "://" in url else f"https://{url}")
        extracted = tldextract.extract(parsed.netloc or parsed.path)
        if not extracted.domain or not extracted.suffix:
            return None
        return f"{extracted.domain}.{extracted.suffix}".lower()

    @staticmethod
    def _rules_queries(startup: Startup) -> list[str]:
        sectors = startup.sectors or ["startup"]
        stage = startup.stage.value.replace("_", " ")
        geography = startup.geography
        queries: list[str] = []
        for sector in sectors[:4]:
            queries.extend(
                [
                    f"{geography} {sector} {stage} venture capital investors",
                    f"{sector} angel investors {geography}",
                    f"{sector} accelerator {stage} startups",
                ]
            )
        return list(dict.fromkeys(queries))[:12]
