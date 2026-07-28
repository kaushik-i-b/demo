"""Pipeline CRM repositories."""

from __future__ import annotations

from uuid import UUID

from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import selectinload

from app.infrastructure.database.models import (
    OutreachMessage,
    PipelineActivity,
    PipelineEntry,
    PipelineStatus,
    StatusHistory,
)
from app.infrastructure.repositories.base import AsyncRepository


class PipelineRepository(AsyncRepository[PipelineEntry]):
    model = PipelineEntry

    def __init__(self, session: AsyncSession) -> None:
        super().__init__(session, PipelineEntry)

    async def get_by_startup_investor(
        self,
        startup_id: UUID,
        investor_id: UUID,
    ) -> PipelineEntry | None:
        stmt = select(PipelineEntry).where(
            PipelineEntry.startup_id == startup_id,
            PipelineEntry.investor_id == investor_id,
        )
        return await self.first(stmt)

    async def get_detail(self, entry_id: UUID) -> PipelineEntry | None:
        stmt = (
            select(PipelineEntry)
            .where(PipelineEntry.id == entry_id)
            .options(
                selectinload(PipelineEntry.investor),
                selectinload(PipelineEntry.activities),
                selectinload(PipelineEntry.status_history),
            )
        )
        return await self.first(stmt)

    async def list_for_startup(self, startup_id: UUID) -> list[PipelineEntry]:
        stmt = (
            select(PipelineEntry)
            .where(PipelineEntry.startup_id == startup_id)
            .options(selectinload(PipelineEntry.investor))
            .order_by(PipelineEntry.status.asc(), PipelineEntry.position.asc())
        )
        return await self.scalar_list(stmt)

    async def list_by_status(
        self,
        startup_id: UUID,
        status: PipelineStatus,
    ) -> list[PipelineEntry]:
        stmt = (
            select(PipelineEntry)
            .where(PipelineEntry.startup_id == startup_id, PipelineEntry.status == status)
            .options(selectinload(PipelineEntry.investor))
            .order_by(PipelineEntry.position.asc())
        )
        return await self.scalar_list(stmt)

    async def add_activity(self, data: dict) -> PipelineActivity:
        obj = PipelineActivity(**data)
        self.session.add(obj)
        await self.session.flush()
        await self.session.refresh(obj)
        return obj

    async def add_status_history(self, data: dict) -> StatusHistory:
        obj = StatusHistory(**data)
        self.session.add(obj)
        await self.session.flush()
        return obj

    async def list_activities(self, entry_id: UUID) -> list[PipelineActivity]:
        stmt = (
            select(PipelineActivity)
            .where(PipelineActivity.pipeline_entry_id == entry_id)
            .order_by(PipelineActivity.created_at.desc())
        )
        return list((await self.session.execute(stmt)).scalars().all())


class OutreachRepository(AsyncRepository[OutreachMessage]):
    model = OutreachMessage

    def __init__(self, session: AsyncSession) -> None:
        super().__init__(session, OutreachMessage)

    async def list_for_entry(self, entry_id: UUID) -> list[OutreachMessage]:
        stmt = (
            select(OutreachMessage)
            .where(OutreachMessage.pipeline_entry_id == entry_id)
            .order_by(OutreachMessage.created_at.desc())
        )
        return await self.scalar_list(stmt)
