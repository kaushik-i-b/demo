"""Dashboard aggregate service."""

from __future__ import annotations

from datetime import datetime, timezone
from uuid import UUID

from sqlalchemy import func, select
from sqlalchemy.ext.asyncio import AsyncSession

from app.infrastructure.database.models import (
    Investor,
    InvestorMatch,
    PipelineEntry,
    PipelineStatus,
    Recommendation,
    Startup,
    User,
    UserRole,
)


class DashboardService:
    def __init__(self, session: AsyncSession) -> None:
        self.session = session

    async def overview(self, user: User, startup_id: UUID | None = None) -> dict:
        startup_filter = []
        if startup_id is not None:
            startup_filter.append(Startup.id == startup_id)
        elif user.role != UserRole.ADMIN:
            startup_filter.append(Startup.owner_id == user.id)

        startup_ids = await self._startup_ids(startup_filter)
        return {
            "startups": len(startup_ids),
            "investors": await self._count(select(func.count()).select_from(Investor)),
            "matches": await self._count(
                select(func.count()).select_from(InvestorMatch).where(
                    InvestorMatch.startup_id.in_(startup_ids)
                )
            )
            if startup_ids
            else 0,
            "pipeline": await self.pipeline_summary(startup_ids),
            "recommendations": await self._recommendation_count(startup_ids),
            "upcoming_followups": await self.upcoming_followups(startup_ids),
        }

    async def pipeline_summary(self, startup_ids: list[UUID]) -> dict[str, int]:
        if not startup_ids:
            return {status.value: 0 for status in PipelineStatus}
        stmt = (
            select(PipelineEntry.status, func.count())
            .where(PipelineEntry.startup_id.in_(startup_ids))
            .group_by(PipelineEntry.status)
        )
        counts = {status.value: 0 for status in PipelineStatus}
        for status, count in (await self.session.execute(stmt)).all():
            counts[status.value] = int(count)
        return counts

    async def upcoming_followups(self, startup_ids: list[UUID]) -> list[dict]:
        if not startup_ids:
            return []
        stmt = (
            select(PipelineEntry)
            .where(
                PipelineEntry.startup_id.in_(startup_ids),
                PipelineEntry.next_follow_up_at.is_not(None),
                PipelineEntry.next_follow_up_at >= datetime.now(timezone.utc),
            )
            .order_by(PipelineEntry.next_follow_up_at.asc())
            .limit(10)
        )
        entries = list((await self.session.execute(stmt)).scalars().all())
        return [
            {
                "pipeline_entry_id": str(entry.id),
                "startup_id": str(entry.startup_id),
                "investor_id": str(entry.investor_id),
                "status": entry.status.value,
                "next_follow_up_at": entry.next_follow_up_at,
            }
            for entry in entries
        ]

    async def _startup_ids(self, filters: list) -> list[UUID]:
        stmt = select(Startup.id)
        for filter_ in filters:
            stmt = stmt.where(filter_)
        return list((await self.session.execute(stmt)).scalars().all())

    async def _recommendation_count(self, startup_ids: list[UUID]) -> int:
        if not startup_ids:
            return 0
        return await self._count(
            select(func.count())
            .select_from(Recommendation)
            .where(
                Recommendation.startup_id.in_(startup_ids),
                Recommendation.is_dismissed.is_(False),
            )
        )

    async def _count(self, stmt) -> int:
        return int((await self.session.execute(stmt)).scalar_one())
