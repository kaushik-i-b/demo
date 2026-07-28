"""Workspace guided-flow status for FundRaise AI V2."""

from __future__ import annotations

from datetime import datetime, time, timezone
from uuid import UUID

from sqlalchemy import func, or_, select
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import selectinload

from app.application.dto.sourcing import SourcingJobRead, WorkspaceStatus
from app.core.exceptions import NotFoundError
from app.infrastructure.database.models import (
    DiscoveredDomain,
    EmailDraft,
    InvestorMatch,
    InvestorSearchProfile,
    PipelineEntry,
    SmartReply,
    SourcingJob,
    SourcingJobEvent,
    SourcingJobStatus,
    SourcingResult,
    SourcingResultAction,
    Startup,
    User,
    UserRole,
)

RUNNING_OR_PAUSED = {
    SourcingJobStatus.QUEUED,
    SourcingJobStatus.DISCOVERING,
    SourcingJobStatus.CRAWLING,
    SourcingJobStatus.EXTRACTING,
    SourcingJobStatus.VERIFYING,
    SourcingJobStatus.MATCHING,
    SourcingJobStatus.PAUSED,
}


class WorkspaceService:
    def __init__(self, session: AsyncSession) -> None:
        self.session = session

    async def status(self, user: User, startup_id: UUID | None = None) -> WorkspaceStatus:
        startup = await self._startup(user, startup_id)
        today = datetime.now(timezone.utc).date()
        if startup is None:
            return WorkspaceStatus(
                state="no_startup",
                today=today,
                todays_progress={},
            )

        profile = await self._latest_profile(user, startup.id)
        running_jobs = await self._running_jobs(user, startup.id)
        waiting_job = await self._waiting_job(user, startup.id)
        completed_job = await self._latest_completed_job(user, startup.id)
        state = self.determine_state(
            has_startup=True,
            has_search_profile=profile is not None,
            has_plan_waiting=waiting_job is not None,
            has_running_job=bool(running_jobs),
            has_completed_job=completed_job is not None,
        )
        return WorkspaceStatus(
            state=state,
            startup_id=startup.id,
            search_profile_id=profile.id if profile else None,
            today=today,
            todays_progress=await self._todays_progress(user, startup.id),
            running_jobs=[SourcingJobRead.model_validate(job) for job in running_jobs],
            strongest_matches=await self._strongest_matches(startup.id),
            investors_ready=await self._investors_ready(user, startup.id),
            replies_waiting=await self._replies_waiting(user),
            followups_due=await self._followups_due(startup.id),
            recent_discoveries=await self._recent_discoveries(startup.id),
        )

    @staticmethod
    def determine_state(
        *,
        has_startup: bool,
        has_search_profile: bool,
        has_plan_waiting: bool,
        has_running_job: bool,
        has_completed_job: bool,
    ) -> str:
        if not has_startup:
            return "no_startup"
        if not has_search_profile:
            return "needs_search"
        if has_running_job:
            return "sourcing_running"
        if has_plan_waiting:
            return "needs_plan_review"
        if has_completed_job:
            return "sourcing_completed"
        return "active"

    async def _startup(self, user: User, startup_id: UUID | None) -> Startup | None:
        stmt = select(Startup).order_by(Startup.updated_at.desc())
        if startup_id is not None:
            stmt = stmt.where(Startup.id == startup_id)
        if user.role != UserRole.ADMIN:
            stmt = stmt.where(Startup.owner_id == user.id)
        startup = (await self.session.execute(stmt.limit(1))).scalars().first()
        if startup_id is not None and startup is None:
            raise NotFoundError("Startup not found")
        return startup

    async def _latest_profile(
        self,
        user: User,
        startup_id: UUID,
    ) -> InvestorSearchProfile | None:
        stmt = (
            select(InvestorSearchProfile)
            .where(
                InvestorSearchProfile.startup_id == startup_id,
                InvestorSearchProfile.is_active.is_(True),
            )
            .order_by(InvestorSearchProfile.updated_at.desc())
        )
        if user.role != UserRole.ADMIN:
            stmt = stmt.where(InvestorSearchProfile.owner_id == user.id)
        return (await self.session.execute(stmt.limit(1))).scalars().first()

    async def _running_jobs(self, user: User, startup_id: UUID) -> list[SourcingJob]:
        stmt = (
            select(SourcingJob)
            .where(SourcingJob.startup_id == startup_id, SourcingJob.status.in_(RUNNING_OR_PAUSED))
            .order_by(SourcingJob.updated_at.desc())
        )
        if user.role != UserRole.ADMIN:
            stmt = stmt.where(SourcingJob.created_by == user.id)
        return list((await self.session.execute(stmt)).scalars().all())

    async def _waiting_job(self, user: User, startup_id: UUID) -> SourcingJob | None:
        stmt = (
            select(SourcingJob)
            .where(
                SourcingJob.startup_id == startup_id,
                SourcingJob.status.in_(
                    [SourcingJobStatus.DRAFT, SourcingJobStatus.WAITING_APPROVAL]
                ),
            )
            .order_by(SourcingJob.updated_at.desc())
        )
        if user.role != UserRole.ADMIN:
            stmt = stmt.where(SourcingJob.created_by == user.id)
        return (await self.session.execute(stmt.limit(1))).scalars().first()

    async def _latest_completed_job(self, user: User, startup_id: UUID) -> SourcingJob | None:
        stmt = (
            select(SourcingJob)
            .where(
                SourcingJob.startup_id == startup_id,
                SourcingJob.status == SourcingJobStatus.COMPLETED,
            )
            .order_by(SourcingJob.completed_at.desc().nullslast())
        )
        if user.role != UserRole.ADMIN:
            stmt = stmt.where(SourcingJob.created_by == user.id)
        return (await self.session.execute(stmt.limit(1))).scalars().first()

    async def _todays_progress(self, user: User, startup_id: UUID) -> dict:
        start = datetime.combine(datetime.now(timezone.utc).date(), time.min, tzinfo=timezone.utc)
        jobs_stmt = select(SourcingJob.id).where(SourcingJob.startup_id == startup_id)
        if user.role != UserRole.ADMIN:
            jobs_stmt = jobs_stmt.where(SourcingJob.created_by == user.id)
        job_ids = list((await self.session.execute(jobs_stmt)).scalars().all())
        if not job_ids:
            return {"events": 0, "results": 0, "emails_drafted": 0}
        events = await self._count(
            select(func.count()).select_from(SourcingJobEvent).where(
                SourcingJobEvent.job_id.in_(job_ids),
                SourcingJobEvent.created_at >= start,
            )
        )
        results = await self._count(
            select(func.count()).select_from(SourcingResult).where(
                SourcingResult.job_id.in_(job_ids),
                SourcingResult.created_at >= start,
            )
        )
        drafts = await self._count(
            select(func.count()).select_from(EmailDraft).where(
                EmailDraft.user_id == user.id,
                EmailDraft.created_at >= start,
            )
        )
        return {"events": events, "results": results, "emails_drafted": drafts}

    async def _strongest_matches(self, startup_id: UUID) -> list[dict]:
        stmt = (
            select(InvestorMatch)
            .where(InvestorMatch.startup_id == startup_id)
            .options(selectinload(InvestorMatch.investor))
            .order_by(InvestorMatch.score.desc())
            .limit(5)
        )
        rows = list((await self.session.execute(stmt)).scalars().unique().all())
        return [
            {
                "match_id": str(row.id),
                "investor_id": str(row.investor_id),
                "investor_name": row.investor.name if row.investor else None,
                "score": row.score,
            }
            for row in rows
        ]

    async def _investors_ready(self, user: User, startup_id: UUID) -> int:
        stmt = (
            select(func.count())
            .select_from(SourcingResult)
            .join(SourcingJob, SourcingJob.id == SourcingResult.job_id)
            .where(
                SourcingJob.startup_id == startup_id,
                SourcingResult.action != SourcingResultAction.EXCLUDED,
            )
        )
        if user.role != UserRole.ADMIN:
            stmt = stmt.where(SourcingJob.created_by == user.id)
        return await self._count(stmt)

    async def _replies_waiting(self, user: User) -> int:
        return await self._count(
            select(func.count()).select_from(SmartReply).where(
                SmartReply.user_id == user.id,
                SmartReply.status == "pending",
            )
        )

    async def _followups_due(self, startup_id: UUID) -> int:
        now = datetime.now(timezone.utc)
        return await self._count(
            select(func.count()).select_from(PipelineEntry).where(
                PipelineEntry.startup_id == startup_id,
                PipelineEntry.next_follow_up_at.is_not(None),
                PipelineEntry.next_follow_up_at <= now,
            )
        )

    async def _recent_discoveries(self, startup_id: UUID) -> list[dict]:
        stmt = (
            select(DiscoveredDomain)
            .where(
                or_(
                    DiscoveredDomain.startup_id == startup_id,
                    DiscoveredDomain.startup_id.is_(None),
                )
            )
            .order_by(DiscoveredDomain.created_at.desc())
            .limit(10)
        )
        rows = list((await self.session.execute(stmt)).scalars().all())
        return [
            {
                "domain": row.domain,
                "url": row.url,
                "title": row.title,
                "status": row.status,
                "source": row.source,
                "created_at": row.created_at.isoformat(),
            }
            for row in rows
        ]

    async def _count(self, stmt) -> int:
        return int((await self.session.execute(stmt)).scalar_one() or 0)
