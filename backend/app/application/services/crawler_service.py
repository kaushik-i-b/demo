"""Application service for crawling investor domains."""

from __future__ import annotations

from uuid import UUID

from sqlalchemy.ext.asyncio import AsyncSession

from app.infrastructure.crawler.pipeline import CrawlPipeline
from app.infrastructure.crawler.registry import default_registry
from app.infrastructure.database.models import JobType, User
from app.infrastructure.repositories.job_repo import JobRepository


class CrawlerService:
    def __init__(self, session: AsyncSession) -> None:
        self.session = session
        self.jobs = JobRepository(session)
        registry = default_registry()
        self.pipeline = CrawlPipeline(
            crawler=registry.crawler(),
            extractor=registry.extractor(),
            normalizer=registry.normalizer(),
            validator=registry.validator(),
            session=session,
        )

    async def crawl_url(self, url: str, *, max_pages: int | None = None) -> dict:
        return await self.pipeline.run(url, max_pages=max_pages)

    async def enqueue_crawl(
        self,
        urls: list[str],
        *,
        user: User | None = None,
    ):
        return await self.jobs.enqueue(
            JobType.CRAWL,
            {"urls": urls},
            created_by=user.id if user else None,
        )

    async def crawl_domains(self, domains: list[str]) -> list[dict]:
        results: list[dict] = []
        for domain in domains:
            results.append(await self.crawl_url(domain))
        return results

    async def recrawl_investor(self, investor_id: UUID, website: str | None) -> dict:
        if not website:
            return {"investor_id": str(investor_id), "error": "missing website"}
        result = await self.crawl_url(website)
        result["requested_investor_id"] = str(investor_id)
        return result
