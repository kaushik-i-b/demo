"""Approval-gated sourcing job engine for FundRaise AI V2."""

from __future__ import annotations

import asyncio
import logging
import re
from datetime import datetime, timezone
from uuid import UUID

from duckduckgo_search import DDGS
from sqlalchemy import func, select
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import selectinload

from app.application.dto.common import Page, PaginationParams
from app.application.dto.sourcing import SourcingJobRead, SourcingResultUpdate
from app.application.services.crawler_service import CrawlerService
from app.application.services.discovery_service import DiscoveryService
from app.application.services.matching_service import MatchingService
from app.application.services.search_profile_service import SearchProfileService
from app.application.services.sourcing_plan_service import SourcingPlanService
from app.core.exceptions import ConflictError, NotFoundError, ValidationAppError
from app.infrastructure.database.models import (
    DiscoveredDomain,
    Investor,
    InvestorType,
    SourcingJob,
    SourcingJobEvent,
    SourcingJobStatus,
    SourcingResult,
    SourcingResultAction,
    Startup,
    User,
    UserRole,
)
from app.infrastructure.database.session import AsyncSessionLocal
from app.infrastructure.discovery.seed_catalog import filter_seed_investors, get_seed_by_domain
from app.infrastructure.realtime.progress_hub import progress_hub

logger = logging.getLogger(__name__)

RUNNING_STATUSES = {
    SourcingJobStatus.QUEUED,
    SourcingJobStatus.DISCOVERING,
    SourcingJobStatus.CRAWLING,
    SourcingJobStatus.EXTRACTING,
    SourcingJobStatus.VERIFYING,
    SourcingJobStatus.MATCHING,
}
TERMINAL_STATUSES = {
    SourcingJobStatus.COMPLETED,
    SourcingJobStatus.FAILED,
    SourcingJobStatus.CANCELLED,
}


class SourcingJobService:
    def __init__(self, session: AsyncSession) -> None:
        self.session = session

    async def create_draft_job(self, user: User, search_profile_id: UUID) -> SourcingJob:
        profile = await SearchProfileService(self.session).get_for_user(user, search_profile_id)
        plan = await SourcingPlanService(self.session).build_for_profile(profile, user)
        job = SourcingJob(
            startup_id=profile.startup_id,
            search_profile_id=profile.id,
            created_by=user.id,
            status=SourcingJobStatus.WAITING_APPROVAL if plan else SourcingJobStatus.DRAFT,
            plan=plan,
            progress={"message": "Plan generated; waiting for founder approval."},
            current_phase="planning",
            current_task="Review sourcing plan",
        )
        self.session.add(job)
        await self.session.flush()
        await self._emit(job, "planning", "Sourcing plan created", {"status": job.status.value})
        await self.session.refresh(job)
        return job

    async def list_for_user(
        self,
        user: User,
        pagination: PaginationParams,
        *,
        startup_id: UUID | None = None,
        status: SourcingJobStatus | None = None,
    ) -> Page[SourcingJobRead]:
        stmt = select(SourcingJob)
        if user.role != UserRole.ADMIN:
            stmt = stmt.where(SourcingJob.created_by == user.id)
        if startup_id is not None:
            stmt = stmt.where(SourcingJob.startup_id == startup_id)
        if status is not None:
            stmt = stmt.where(SourcingJob.status == status)
        total = int(
            (await self.session.execute(select(func.count()).select_from(stmt.subquery()))).scalar_one()
        )
        rows = list(
            (
                await self.session.execute(
                    stmt.order_by(SourcingJob.created_at.desc())
                    .offset(pagination.offset)
                    .limit(pagination.limit)
                )
            )
            .scalars()
            .all()
        )
        return Page(
            items=[SourcingJobRead.model_validate(row) for row in rows],
            total=total,
            page=pagination.page,
            page_size=pagination.page_size,
        )

    async def get_for_user(self, user: User, job_id: UUID) -> SourcingJob:
        job = await self.session.get(SourcingJob, job_id)
        if job is None:
            raise NotFoundError("Sourcing job not found")
        if user.role != UserRole.ADMIN and job.created_by != user.id:
            from app.core.exceptions import ForbiddenError

            raise ForbiddenError("You do not have access to this sourcing job")
        return job

    async def save_plan(self, user: User, job_id: UUID, plan: dict) -> SourcingJob:
        job = await self.get_for_user(user, job_id)
        if job.status in RUNNING_STATUSES:
            raise ConflictError("Cannot update the plan while sourcing is running")
        if job.status in TERMINAL_STATUSES:
            raise ConflictError("Cannot update the plan after the job has ended")
        job.plan = plan
        job.status = SourcingJobStatus.WAITING_APPROVAL if plan else SourcingJobStatus.DRAFT
        job.current_phase = "planning"
        job.current_task = "Review sourcing plan"
        await self._emit(job, "planning", "Sourcing plan updated", {"status": job.status.value})
        await self.session.flush()
        await self.session.refresh(job)
        return job

    async def start_sourcing(
        self,
        user: User,
        job_id: UUID,
        *,
        schedule: bool = True,
    ) -> SourcingJob:
        job = await self.get_for_user(user, job_id)
        if job.status in RUNNING_STATUSES:
            raise ConflictError("Sourcing is already running")
        if job.status in TERMINAL_STATUSES:
            raise ConflictError("Cannot start a completed, failed, or cancelled job")
        if not job.plan:
            raise ValidationAppError("A reviewed sourcing plan is required before start")
        now = datetime.now(timezone.utc)
        job.status = SourcingJobStatus.QUEUED
        job.approved_at = job.approved_at or now
        job.started_at = job.started_at or now
        job.paused_at = None
        job.current_phase = SourcingJobStatus.QUEUED.value
        job.current_task = "Queued for sourcing"
        job.progress = {**(job.progress or {}), "started_by": str(user.id)}
        await self._emit(job, "queued", "Founder approved sourcing start", {})
        await self.session.flush()
        await self.session.refresh(job)
        if schedule:
            await self.session.commit()
            asyncio.create_task(self._run_job_task(job.id))
        return job

    async def pause(self, user: User, job_id: UUID) -> SourcingJob:
        job = await self.get_for_user(user, job_id)
        if job.status not in RUNNING_STATUSES:
            raise ConflictError("Only a running sourcing job can be paused")
        job.status = SourcingJobStatus.PAUSED
        job.paused_at = datetime.now(timezone.utc)
        job.current_phase = SourcingJobStatus.PAUSED.value
        job.current_task = "Paused by founder"
        await self._emit(job, "paused", "Sourcing paused", {})
        await self.session.flush()
        await self.session.refresh(job)
        return job

    async def resume(
        self,
        user: User,
        job_id: UUID,
        *,
        schedule: bool = True,
    ) -> SourcingJob:
        job = await self.get_for_user(user, job_id)
        if job.status != SourcingJobStatus.PAUSED:
            raise ConflictError("Only a paused sourcing job can be resumed")
        job.status = SourcingJobStatus.QUEUED
        job.paused_at = None
        job.current_phase = SourcingJobStatus.QUEUED.value
        job.current_task = "Queued to resume"
        await self._emit(job, "queued", "Sourcing resumed", {})
        await self.session.flush()
        await self.session.refresh(job)
        if schedule:
            await self.session.commit()
            asyncio.create_task(self._run_job_task(job.id))
        return job

    async def cancel(self, user: User, job_id: UUID) -> SourcingJob:
        job = await self.get_for_user(user, job_id)
        if job.status in TERMINAL_STATUSES:
            return job
        job.status = SourcingJobStatus.CANCELLED
        job.completed_at = datetime.now(timezone.utc)
        job.current_phase = SourcingJobStatus.CANCELLED.value
        job.current_task = "Cancelled by founder"
        await self._emit(job, "cancelled", "Sourcing cancelled", {})
        await self.session.flush()
        await self.session.refresh(job)
        return job

    async def exclude_domain(
        self,
        user: User,
        job_id: UUID,
        domain: str,
        *,
        reason: str | None = None,
    ) -> SourcingJob:
        job = await self.get_for_user(user, job_id)
        normalized = self._normalize_domain(domain)
        plan = dict(job.plan or {})
        excluded = list(plan.get("excluded_domains") or [])
        if normalized not in excluded:
            excluded.append(normalized)
        plan["excluded_domains"] = excluded
        job.plan = plan
        await self._emit(
            job,
            "domain_excluded",
            f"Excluded {normalized}",
            {"domain": normalized, "reason": reason},
        )
        await self.session.flush()
        await self.session.refresh(job)
        return job

    async def skip_domain(
        self,
        user: User,
        job_id: UUID,
        domain: str,
        *,
        reason: str | None = None,
    ) -> SourcingJob:
        job = await self.get_for_user(user, job_id)
        normalized = self._normalize_domain(domain)
        progress = dict(job.progress or {})
        skipped = list(progress.get("skipped_domains") or [])
        if normalized not in skipped:
            skipped.append(normalized)
        progress["skipped_domains"] = skipped
        job.progress = progress
        await self._emit(
            job,
            "domain_skipped",
            f"Skipped {normalized}",
            {"domain": normalized, "reason": reason},
        )
        await self.session.flush()
        await self.session.refresh(job)
        return job

    async def list_events(self, user: User, job_id: UUID) -> list[SourcingJobEvent]:
        job = await self.get_for_user(user, job_id)
        stmt = (
            select(SourcingJobEvent)
            .where(SourcingJobEvent.job_id == job.id)
            .order_by(SourcingJobEvent.created_at.asc())
        )
        return list((await self.session.execute(stmt)).scalars().all())

    async def list_results(self, user: User, job_id: UUID) -> list[SourcingResult]:
        job = await self.get_for_user(user, job_id)
        stmt = (
            select(SourcingResult)
            .where(SourcingResult.job_id == job.id)
            .options(selectinload(SourcingResult.investor))
            .order_by(SourcingResult.match_score.desc(), SourcingResult.created_at.asc())
        )
        return list((await self.session.execute(stmt)).scalars().unique().all())

    async def update_result(
        self,
        user: User,
        result_id: UUID,
        payload: SourcingResultUpdate,
    ) -> SourcingResult:
        stmt = (
            select(SourcingResult)
            .where(SourcingResult.id == result_id)
            .join(SourcingJob, SourcingJob.id == SourcingResult.job_id)
        )
        if user.role != UserRole.ADMIN:
            stmt = stmt.where(SourcingJob.created_by == user.id)
        result = (await self.session.execute(stmt)).scalars().first()
        if result is None:
            raise NotFoundError("Sourcing result not found")
        result.action = payload.action
        await self.session.flush()
        await self.session.refresh(result)
        return result

    async def execute_pipeline(self, job_id: UUID) -> None:
        job = await self._load_job(job_id)
        if job is None or job.status in TERMINAL_STATUSES:
            return
        try:
            startup = await self.session.get(Startup, job.startup_id)
            if startup is None:
                raise NotFoundError("Startup not found")
            await self._set_status(job, SourcingJobStatus.DISCOVERING, "Discovering investor domains")
            domains, discovery_meta = await self._discover_domains(job)
            job.domains_found = len(domains)
            job.progress = {
                **(job.progress or {}),
                "domains": domains,
                "discovery": discovery_meta,
            }
            await self._emit(
                job,
                "discovering",
                "Domain discovery completed",
                {"count": len(domains), **discovery_meta},
            )
            await self.session.commit()

            max_pages = max(
                1,
                int(
                    (job.search_profile.max_crawl_depth if job.search_profile else None)
                    or (job.plan or {}).get("search_profile", {}).get("max_crawl_depth")
                    or 2
                ),
            )

            for domain in domains:
                if not await self._continue_or_wait(job):
                    return
                if self._domain_is_skipped(job, domain) or self._domain_is_excluded(job, domain):
                    await self._emit(job, "skipped", f"Skipped {domain}", {"domain": domain})
                    await self.session.commit()
                    continue

                try:
                    job.current_website = domain
                    await self._set_status(job, SourcingJobStatus.CRAWLING, f"Crawling {domain}")
                    await self._set_status(
                        job, SourcingJobStatus.EXTRACTING, f"Extracting facts from {domain}"
                    )
                    crawl = await CrawlerService(self.session).crawl_url(
                        f"https://{domain}",
                        max_pages=max_pages,
                    )
                    job.domains_crawled += 1
                    await self._set_status(job, SourcingJobStatus.VERIFYING, f"Verifying {domain}")
                    investor = await self._verified_investor(crawl)
                    if investor is not None:
                        investor = await self._enrich_from_seed(investor, domain)
                    if investor is None:
                        investor = await self._upsert_seed_investor(domain)
                        if investor is not None:
                            await self._emit(
                                job,
                                "verifying",
                                f"Using curated seed profile for {domain}",
                                {"domain": domain, "source": "seed_catalog"},
                            )
                    if investor is None:
                        await self._emit(
                            job,
                            "verifying",
                            f"No verified investor profile for {domain}",
                            {"domain": domain, "errors": crawl.get("errors") or []},
                        )
                        await self.session.commit()
                        continue

                    job.profiles_created += 1
                    job.profiles_verified += 1
                    await self._set_status(job, SourcingJobStatus.MATCHING, f"Scoring {investor.name}")
                    result = await self._create_match_and_result(job, startup, investor)
                    job.matches_created += 1 if result.match_id else 0
                    await self._emit(
                        job,
                        "result",
                        f"Published {investor.name}",
                        {
                            "result_id": str(result.id),
                            "investor_id": str(investor.id),
                            "match_score": result.match_score,
                        },
                    )
                    await self.session.commit()
                except Exception as domain_exc:  # noqa: BLE001 - continue remaining domains
                    logger.exception("Sourcing domain failed for %s", domain)
                    await self.session.rollback()
                    job = await self._load_job(job_id)
                    if job is None or job.status == SourcingJobStatus.CANCELLED:
                        return
                    startup = await self.session.get(Startup, job.startup_id)
                    if startup is None:
                        raise NotFoundError("Startup not found") from domain_exc
                    await self._emit(
                        job,
                        "failed",
                        f"Domain processing failed for {domain}",
                        {"domain": domain, "error": str(domain_exc)},
                    )
                    await self.session.commit()
                    continue

            if job.status != SourcingJobStatus.CANCELLED:
                job.status = SourcingJobStatus.COMPLETED
                job.current_phase = SourcingJobStatus.COMPLETED.value
                job.current_website = None
                job.current_task = "Sourcing completed"
                job.completed_at = datetime.now(timezone.utc)
                await self._emit(job, "completed", "Sourcing completed", self._counter_details(job))
                await self.session.commit()
        except Exception as exc:
            await self.session.rollback()
            job = await self._load_job(job_id)
            if job is not None:
                job.status = SourcingJobStatus.FAILED
                job.error_message = str(exc)
                job.current_phase = SourcingJobStatus.FAILED.value
                job.current_task = "Sourcing failed"
                job.completed_at = datetime.now(timezone.utc)
                await self._emit(job, "failed", "Sourcing failed", {"error": str(exc)})
                await self.session.commit()

    async def _run_job_task(self, job_id: UUID) -> None:
        async with AsyncSessionLocal() as session:
            await SourcingJobService(session).execute_pipeline(job_id)

    async def _load_job(self, job_id: UUID) -> SourcingJob | None:
        stmt = (
            select(SourcingJob)
            .where(SourcingJob.id == job_id)
            .options(selectinload(SourcingJob.search_profile))
        )
        return (await self.session.execute(stmt)).scalars().first()

    async def _discover_domains(self, job: SourcingJob) -> tuple[list[str], dict]:
        plan = job.plan or {}
        queries = self._plan_queries(plan)
        profile = job.search_profile
        limit = max(
            1,
            int(
                (plan.get("search_profile") or {}).get("max_domains")
                or (profile.max_domains if profile else None)
                or 50
            ),
        )
        per_query = max(3, min(10, limit // max(len(queries), 1) + 1))
        domains: list[str] = []
        search_hits = 0
        search_errors: list[str] = []

        for query in queries:
            results, error = await self._search_duckduckgo(query, per_query)
            if error:
                search_errors.append(error)
            for item in results:
                url = item.get("href") or item.get("url")
                domain = DiscoveryService.normalized_domain(url)
                if not domain or domain in domains:
                    continue
                if self._domain_is_excluded(job, domain):
                    continue
                await self._record_discovery(
                    job,
                    domain,
                    url or f"https://{domain}",
                    query,
                    item,
                    source="duckduckgo",
                )
                domains.append(domain)
                search_hits += 1
                if len(domains) >= limit:
                    break
            if len(domains) >= limit:
                break

        source = "duckduckgo"
        if len(domains) < limit:
            existing = await self._domains_from_existing_investors(job, limit - len(domains))
            for domain in existing:
                if domain not in domains:
                    await self._record_discovery(
                        job,
                        domain,
                        f"https://{domain}",
                        "existing_investor_index",
                        {"title": domain},
                        source="existing_investors",
                    )
                    domains.append(domain)
            if existing:
                source = "duckduckgo+existing" if search_hits else "existing_investors"

        if len(domains) < max(5, min(limit, 12)) or not domains:
            needed = max(limit - len(domains), max(8, min(limit, 20)))
            seed_items = filter_seed_investors(
                sectors=list(profile.sectors or []) if profile else list((plan.get("startup") or {}).get("sectors") or []),
                stages=list(profile.funding_stages or []) if profile else [],
                geographies=list(profile.geographies or [])
                if profile
                else [str((plan.get("startup") or {}).get("geography") or "")],
                investor_types=list(profile.investor_types or []) if profile else [],
                exclude_domains=list((plan.get("excluded_domains") or [])),
                limit=needed + len(domains),
            )
            added = 0
            for item in seed_items:
                domain = str(item["domain"]).lower()
                if domain in domains or self._domain_is_excluded(job, domain):
                    continue
                await self._record_discovery(
                    job,
                    domain,
                    item.get("website") or f"https://{domain}",
                    "seed_catalog",
                    {"title": item.get("name"), "body": item.get("investment_thesis")},
                    source="seed_catalog",
                )
                domains.append(domain)
                added += 1
                if len(domains) >= limit:
                    break
            if added:
                source = "seed_catalog" if not search_hits else f"{source}+seed_catalog"
                await self._emit(
                    job,
                    "discovering",
                    "Live search returned few domains; using curated seed investors",
                    {
                        "seed_added": added,
                        "search_hits": search_hits,
                        "search_errors": search_errors[:5],
                    },
                )

        meta = {
            "source": source,
            "search_hits": search_hits,
            "search_errors": search_errors[:5],
            "queries_used": len(queries),
        }
        return domains[:limit], meta

    @staticmethod
    def _plan_queries(plan: dict) -> list[str]:
        queries: list[str] = []
        for item in plan.get("queries") or []:
            if isinstance(item, str) and item.strip():
                queries.append(item.strip())
            elif isinstance(item, dict):
                value = item.get("query") or item.get("text") or item.get("q")
                if isinstance(value, str) and value.strip():
                    queries.append(value.strip())
        return list(dict.fromkeys(queries))

    async def _domains_from_existing_investors(self, job: SourcingJob, limit: int) -> list[str]:
        if limit <= 0:
            return []
        stmt = (
            select(Investor.domain)
            .where(
                Investor.domain.is_not(None),
                Investor.is_blacklisted.is_(False),
            )
            .order_by(Investor.confidence_score.desc().nullslast(), Investor.updated_at.desc())
            .limit(limit * 3)
        )
        rows = (await self.session.execute(stmt)).scalars().all()
        domains: list[str] = []
        for domain in rows:
            cleaned = DiscoveryService.normalized_domain(domain) or str(domain).lower()
            if not cleaned or self._domain_is_excluded(job, cleaned):
                continue
            if cleaned not in domains:
                domains.append(cleaned)
            if len(domains) >= limit:
                break
        return domains

    async def _search_duckduckgo(self, query: str, max_results: int) -> tuple[list[dict], str | None]:
        def run() -> list[dict]:
            last_error: Exception | None = None
            for backend in ("api", "html", "lite"):
                try:
                    with DDGS() as ddgs:
                        return list(ddgs.text(query, max_results=max_results, backend=backend))
                except Exception as exc:  # noqa: BLE001 - probe alternate backends
                    last_error = exc
                    continue
            if last_error is not None:
                raise last_error
            return []

        try:
            results = await asyncio.to_thread(run)
            return results, None
        except Exception as exc:  # noqa: BLE001 - discovery must degrade gracefully
            logger.warning("DuckDuckGo search failed for %r: %s", query, exc)
            return [], f"{type(exc).__name__}: {exc}"

    async def _record_discovery(
        self,
        job: SourcingJob,
        domain: str,
        url: str,
        query: str,
        item: dict,
        *,
        source: str = "duckduckgo",
    ) -> None:
        existing = (
            await self.session.execute(select(DiscoveredDomain).where(DiscoveredDomain.domain == domain))
        ).scalars().first()
        if existing is not None:
            return
        self.session.add(
            DiscoveredDomain(
                domain=domain,
                url=url,
                title=item.get("title"),
                snippet=item.get("body") or item.get("snippet"),
                query_used=query,
                startup_id=job.startup_id,
                status="pending",
                source=source,
            )
        )
        await self.session.flush()

    async def _upsert_seed_investor(self, domain: str) -> Investor | None:
        seed = get_seed_by_domain(domain)
        if seed is None:
            return None
        investor = (
            await self.session.execute(select(Investor).where(Investor.domain == domain))
        ).scalars().first()
        if investor is None:
            investor = Investor(
                name=seed["name"],
                slug=await self._unique_investor_slug(seed["name"]),
                investor_type=self._investor_type(seed.get("investor_type")),
                domain=domain,
            )
            self.session.add(investor)
        investor.website = seed.get("website") or investor.website or f"https://{domain}"
        investor.description = investor.description or seed.get("investment_thesis")
        investor.investment_thesis = investor.investment_thesis or seed.get("investment_thesis")
        investor.sectors = investor.sectors or list(seed.get("sectors") or [])
        investor.stages = investor.stages or list(seed.get("stages") or [])
        investor.geographies = investor.geographies or list(seed.get("geographies") or [])
        investor.check_size_min = investor.check_size_min or seed.get("check_size_min")
        investor.check_size_max = investor.check_size_max or seed.get("check_size_max")
        investor.public_email = investor.public_email or seed.get("public_email")
        source_urls = investor.source_urls or []
        website = investor.website or f"https://{domain}"
        if website not in source_urls:
            source_urls = [*source_urls, website]
        investor.source_urls = source_urls
        investor.confidence_score = max(float(investor.confidence_score or 0.0), 0.72)
        investor.raw_data = {
            **(investor.raw_data or {}),
            "seed_catalog": True,
            "seed": {
                "name": seed["name"],
                "domain": domain,
                "source": "seed_catalog",
            },
        }
        await self.session.flush()
        await self.session.refresh(investor)
        return investor

    async def _unique_investor_slug(self, name: str) -> str:
        base = re.sub(r"[^a-z0-9]+", "-", name.lower()).strip("-") or "investor"
        candidate = base
        index = 2
        while True:
            existing = (
                await self.session.execute(select(Investor.id).where(Investor.slug == candidate))
            ).scalar_one_or_none()
            if existing is None:
                return candidate
            candidate = f"{base}-{index}"
            index += 1

    @staticmethod
    def _investor_type(value: object) -> InvestorType:
        cleaned = str(value or "unknown").lower()
        try:
            return InvestorType(cleaned)
        except ValueError:
            return InvestorType.UNKNOWN

    async def _verified_investor(self, crawl: dict) -> Investor | None:
        investor_id = crawl.get("investor_id")
        if not investor_id:
            return None
        stmt = (
            select(Investor)
            .where(Investor.id == UUID(str(investor_id)), Investor.is_blacklisted.is_(False))
            .options(selectinload(Investor.portfolio_companies))
        )
        investor = (await self.session.execute(stmt)).scalars().first()
        if investor is None:
            return None
        source_urls = investor.source_urls or []
        if not source_urls and investor.website:
            source_urls = [investor.website]
            investor.source_urls = source_urls
        return investor if source_urls else None

    async def _create_match_and_result(
        self,
        job: SourcingJob,
        startup: Startup,
        investor: Investor,
    ) -> SourcingResult:
        stmt = (
            select(Investor)
            .where(Investor.id == investor.id)
            .options(selectinload(Investor.portfolio_companies))
        )
        investor = (await self.session.execute(stmt)).scalars().first() or investor
        matching = MatchingService(self.session)
        _, breakdown = matching.score(startup, investor)
        match = await matching._upsert_match(
            startup,
            investor,
            breakdown,
            reasoning=None,
            strengths=[],
            weaknesses=[],
            recommendations=[],
        )
        missing = self._missing_information(investor)
        source_urls = investor.source_urls or ([investor.website] if investor.website else [])
        stmt = select(SourcingResult).where(
            SourcingResult.job_id == job.id,
            SourcingResult.investor_id == investor.id,
        )
        result = (await self.session.execute(stmt)).scalars().first()
        if result is None:
            result = SourcingResult(job_id=job.id, investor_id=investor.id)
            self.session.add(result)
        result.match_id = match.id
        result.match_score = float(breakdown["total"])
        result.confidence = float(investor.confidence_score or 0.0)
        result.verification_status = "verified"
        result.reason = match.reasoning
        result.evidence = {
            "source_urls": source_urls,
            "confidence": float(investor.confidence_score or 0.0),
            "timestamp": datetime.now(timezone.utc).isoformat(),
            "score_breakdown": breakdown,
        }
        result.source_urls = source_urls
        result.strengths = match.strengths or []
        result.weaknesses = match.weaknesses or []
        result.missing_information = missing
        await self.session.flush()
        await self.session.refresh(result)
        return result

    async def _enrich_from_seed(self, investor: Investor, domain: str) -> Investor:
        seed = get_seed_by_domain(domain)
        if seed is None:
            return investor
        # Prefer curated firm name when crawl captured a marketing page title.
        if seed.get("name") and (
            not investor.name
            or len(investor.name) > 48
            or "|" in investor.name
            or investor.name.lower() == domain
        ):
            investor.name = seed["name"]
        investor.sectors = investor.sectors or list(seed.get("sectors") or [])
        investor.stages = investor.stages or list(seed.get("stages") or [])
        investor.geographies = investor.geographies or list(seed.get("geographies") or [])
        investor.investment_thesis = investor.investment_thesis or seed.get("investment_thesis")
        investor.description = investor.description or seed.get("investment_thesis")
        investor.check_size_min = investor.check_size_min or seed.get("check_size_min")
        investor.check_size_max = investor.check_size_max or seed.get("check_size_max")
        if not investor.source_urls and investor.website:
            investor.source_urls = [investor.website]
        await self.session.flush()
        return investor

    async def _set_status(
        self,
        job: SourcingJob,
        status: SourcingJobStatus,
        task: str,
    ) -> None:
        job.status = status
        job.current_phase = status.value
        job.current_task = task
        await self._emit(job, status.value, task, self._counter_details(job))
        await self.session.flush()

    async def _continue_or_wait(self, job: SourcingJob) -> bool:
        while True:
            await self.session.refresh(job)
            if job.status == SourcingJobStatus.CANCELLED:
                return False
            if job.status != SourcingJobStatus.PAUSED:
                return True
            await asyncio.sleep(2)

    async def _emit(self, job: SourcingJob, phase: str, message: str, details: dict) -> None:
        event = SourcingJobEvent(job_id=job.id, phase=phase, message=message, details=details)
        self.session.add(event)
        await self.session.flush()
        payload = {
            "job_id": str(job.id),
            "phase": phase,
            "message": message,
            "details": details,
            "status": job.status.value if job.status else None,
            "created_at": datetime.now(timezone.utc).isoformat(),
        }
        await progress_hub.publish(job.id, payload)

    @staticmethod
    def _counter_details(job: SourcingJob) -> dict:
        return {
            "domains_found": job.domains_found,
            "domains_crawled": job.domains_crawled,
            "profiles_created": job.profiles_created,
            "profiles_verified": job.profiles_verified,
            "matches_created": job.matches_created,
        }

    @staticmethod
    def _missing_information(investor: Investor) -> list[str]:
        missing: list[str] = []
        checks = {
            "description": investor.description,
            "investment_thesis": investor.investment_thesis,
            "stages": investor.stages,
            "sectors": investor.sectors,
            "geographies": investor.geographies,
            "public_email": investor.public_email,
            "source_urls": investor.source_urls,
        }
        for key, value in checks.items():
            if not value:
                missing.append(key)
        return missing

    @staticmethod
    def _domain_is_excluded(job: SourcingJob, domain: str) -> bool:
        excluded = {str(item).lower() for item in (job.plan or {}).get("excluded_domains", [])}
        return domain.lower() in excluded

    @staticmethod
    def _domain_is_skipped(job: SourcingJob, domain: str) -> bool:
        skipped = {str(item).lower() for item in (job.progress or {}).get("skipped_domains", [])}
        return domain.lower() in skipped

    @staticmethod
    def _normalize_domain(domain: str) -> str:
        normalized = (domain or "").strip().lower()
        normalized = normalized.removeprefix("https://").removeprefix("http://")
        normalized = normalized.removeprefix("www.").split("/")[0]
        if "." not in normalized:
            raise ValidationAppError("A valid domain is required")
        return normalized
