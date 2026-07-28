"""Background task handlers for scheduled and queued work."""

from __future__ import annotations

from datetime import datetime, timezone
from uuid import UUID

from sqlalchemy import select

from app.application.services.crawler_service import CrawlerService
from app.application.services.matching_service import MatchingService
from app.core.logging import get_logger
from app.infrastructure.database.models import (
    CrawlRecord,
    Investor,
    Job,
    JobType,
    PortfolioCompany,
    Startup,
)
from app.infrastructure.database.session import AsyncSessionLocal
from app.infrastructure.repositories.job_repo import JobRepository

logger = get_logger(__name__)


async def process_pending_jobs(limit: int = 10) -> None:
    async with AsyncSessionLocal() as session:
        repo = JobRepository(session)
        jobs = await repo.next_pending(limit=limit)
        for job in jobs:
            await repo.mark_running(job)
            try:
                result = await dispatch_job(session, job)
                await repo.mark_completed(job, result)
            except Exception as exc:
                logger.exception("job_failed", job_id=str(job.id), error=str(exc))
                await repo.mark_failed(job, str(exc))
        await session.commit()


async def dispatch_job(session, job: Job) -> dict:
    if job.job_type in {JobType.CRAWL, JobType.RECRAWL}:
        urls = job.payload.get("urls") or job.payload.get("domains") or []
        return {"results": await CrawlerService(session).crawl_domains(urls)}
    if job.job_type == JobType.MATCH:
        startup_id = UUID(job.payload["startup_id"])
        matches = await MatchingService(session).refresh_matches(startup_id)
        return {"matches": len(matches)}
    if job.job_type == JobType.NEWS_REFRESH:
        return await refresh_news_metadata(session)
    if job.job_type == JobType.THESIS_UPDATE:
        return await refresh_thesis_metadata(session)
    if job.job_type == JobType.PORTFOLIO_DETECT:
        return await detect_portfolio_changes(session)
    return {"status": "ignored", "job_type": job.job_type.value}


async def enqueue_recrawls() -> int:
    async with AsyncSessionLocal() as session:
        repo = JobRepository(session)
        investors = list((await session.execute(select(Investor))).scalars().all())
        count = 0
        for investor in investors:
            if investor.website or investor.domain:
                await repo.enqueue(
                    JobType.RECRAWL,
                    {"urls": [investor.website or investor.domain]},
                )
                count += 1
        await session.commit()
        return count


async def refresh_all_matches() -> int:
    async with AsyncSessionLocal() as session:
        startups = list((await session.execute(select(Startup.id))).scalars().all())
        count = 0
        for startup_id in startups:
            await MatchingService(session).refresh_matches(startup_id, explain=False)
            count += 1
        await session.commit()
        return count


async def refresh_news_metadata(session=None) -> dict:
    """Crawl configured public blog/news URLs and update investor raw metadata."""
    if session is None:
        async with AsyncSessionLocal() as owned_session:
            result = await refresh_news_metadata(owned_session)
            await owned_session.commit()
            return result

    investors = list(
        (
            await session.execute(
                select(Investor).where(
                    (Investor.blog_url.is_not(None)) | (Investor.news_urls != [])
                )
            )
        )
        .scalars()
        .all()
    )
    crawler = CrawlerService(session)
    refreshed = 0
    for investor in investors:
        urls = [url for url in [investor.blog_url, *(investor.news_urls or [])] if url]
        if not urls:
            continue
        results = []
        for url in urls[:5]:
            results.append(await crawler.crawl_url(url, max_pages=3))
        raw_data = dict(investor.raw_data or {})
        raw_data["news_refresh"] = {
            "refreshed_at": datetime.now(timezone.utc).isoformat(),
            "urls": urls[:5],
            "results": results,
        }
        investor.raw_data = raw_data
        refreshed += 1
    await session.flush()
    return {"investors_refreshed": refreshed, "source": "public_web"}


async def refresh_thesis_metadata(session=None) -> dict:
    """Refresh investor thesis fields from latest successful crawl extraction."""
    if session is None:
        async with AsyncSessionLocal() as owned_session:
            result = await refresh_thesis_metadata(owned_session)
            await owned_session.commit()
            return result

    records = list(
        (
            await session.execute(
                select(CrawlRecord)
                .where(
                    CrawlRecord.success.is_(True),
                    CrawlRecord.extracted_data["investment_thesis"].astext.is_not(None),
                )
                .order_by(CrawlRecord.crawled_at.desc())
            )
        )
        .scalars()
        .all()
    )
    updated: set = set()
    for record in records:
        if record.investor_id is None or record.investor_id in updated:
            continue
        thesis = (record.extracted_data or {}).get("investment_thesis")
        if not thesis:
            continue
        investor = await session.get(Investor, record.investor_id)
        if investor is None:
            continue
        investor.investment_thesis = thesis
        updated.add(record.investor_id)
    await session.flush()
    return {"investors_updated": len(updated), "source": "crawl_records"}


async def detect_portfolio_changes(session=None) -> dict:
    """Persist newly extracted portfolio companies from crawl records."""
    if session is None:
        async with AsyncSessionLocal() as owned_session:
            result = await detect_portfolio_changes(owned_session)
            await owned_session.commit()
            return result

    records = list(
        (
            await session.execute(
                select(CrawlRecord)
                .where(
                    CrawlRecord.success.is_(True),
                    CrawlRecord.extracted_data["portfolio_companies"].astext.is_not(None),
                )
                .order_by(CrawlRecord.crawled_at.desc())
            )
        )
        .scalars()
        .all()
    )
    inserted = 0
    for record in records:
        if record.investor_id is None:
            continue
        companies = (record.extracted_data or {}).get("portfolio_companies") or []
        for company in companies:
            name = company.get("name")
            if not name:
                continue
            exists = (
                await session.execute(
                    select(PortfolioCompany).where(
                        PortfolioCompany.investor_id == record.investor_id,
                        PortfolioCompany.name == name,
                    )
                )
            ).scalars().first()
            if exists is not None:
                continue
            session.add(
                PortfolioCompany(
                    investor_id=record.investor_id,
                    name=name,
                    website=company.get("website"),
                    sector=company.get("sector"),
                    stage_at_investment=company.get("stage_at_investment"),
                    description=company.get("description"),
                    investment_date=company.get("investment_date"),
                    source_url=company.get("source_url") or record.url,
                    confidence_score=company.get("confidence_score", 0.3),
                )
            )
            inserted += 1
    await session.flush()
    return {"portfolio_companies_inserted": inserted, "source": "crawl_records"}
