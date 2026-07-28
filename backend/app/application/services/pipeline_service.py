"""Kanban-style fundraising CRM service."""

from __future__ import annotations

from uuid import UUID

from sqlalchemy.ext.asyncio import AsyncSession

from app.application.dto.pipeline import (
    PipelineActivityCreate,
    PipelineBoard,
    PipelineEntryCreate,
    PipelineEntryRead,
    PipelineEntryUpdate,
)
from app.core.exceptions import ConflictError, NotFoundError
from app.infrastructure.database.models import ActivityType, PipelineEntry, PipelineStatus, User
from app.infrastructure.repositories.investor_repo import InvestorRepository
from app.infrastructure.repositories.pipeline_repo import PipelineRepository
from app.infrastructure.repositories.startup_repo import StartupRepository


class PipelineService:
    def __init__(self, session: AsyncSession) -> None:
        self.session = session
        self.pipeline = PipelineRepository(session)
        self.startups = StartupRepository(session)
        self.investors = InvestorRepository(session)

    async def create_entry(self, payload: PipelineEntryCreate) -> PipelineEntry:
        if await self.startups.get(payload.startup_id) is None:
            raise NotFoundError("Startup not found")
        if await self.investors.get(payload.investor_id) is None:
            raise NotFoundError("Investor not found")
        existing = await self.pipeline.get_by_startup_investor(
            payload.startup_id,
            payload.investor_id,
        )
        if existing is not None:
            raise ConflictError("Investor is already in this pipeline")
        entry = await self.pipeline.create(payload.model_dump())
        await self.pipeline.add_status_history(
            {
                "pipeline_entry_id": entry.id,
                "from_status": None,
                "to_status": entry.status.value,
                "note": "Pipeline entry created",
            }
        )
        detailed = await self.pipeline.get_detail(entry.id)
        return detailed or entry

    async def get_entry(self, entry_id: UUID) -> PipelineEntry:
        entry = await self.pipeline.get_detail(entry_id)
        if entry is None:
            raise NotFoundError("Pipeline entry not found")
        return entry

    async def update_entry(
        self,
        entry_id: UUID,
        payload: PipelineEntryUpdate,
        *,
        user: User,
    ) -> PipelineEntry:
        entry = await self.get_entry(entry_id)
        data = payload.model_dump(exclude_unset=True)
        old_status = entry.status
        note = data.pop("note", None)
        updated = await self.pipeline.update(entry, data)
        if "status" in data and data["status"] != old_status:
            await self.pipeline.add_status_history(
                {
                    "pipeline_entry_id": entry.id,
                    "from_status": old_status.value,
                    "to_status": entry.status.value,
                    "changed_by": user.id,
                    "note": note,
                }
            )
            await self.add_activity(
                entry.id,
                PipelineActivityCreate(
                    activity_type=ActivityType.STATUS_CHANGE,
                    title=f"Moved to {entry.status.value}",
                    body=note,
                ),
                user=user,
            )
        detailed = await self.pipeline.get_detail(entry.id)
        return detailed or updated

    async def board(self, startup_id: UUID) -> PipelineBoard:
        entries = await self.pipeline.list_for_startup(startup_id)
        columns: dict[PipelineStatus, list[PipelineEntryRead]] = {
            status: [] for status in PipelineStatus
        }
        for entry in entries:
            columns[entry.status].append(PipelineEntryRead.model_validate(entry))
        return PipelineBoard(startup_id=startup_id, columns=columns)

    async def add_activity(
        self,
        entry_id: UUID,
        payload: PipelineActivityCreate,
        *,
        user: User,
    ):
        if await self.pipeline.get(entry_id) is None:
            raise NotFoundError("Pipeline entry not found")
        data = payload.model_dump()
        data["pipeline_entry_id"] = entry_id
        data["user_id"] = user.id
        if "metadata" in data:
            data["metadata_"] = data.pop("metadata")
        return await self.pipeline.add_activity(data)

    async def list_activities(self, entry_id: UUID):
        if await self.pipeline.get(entry_id) is None:
            raise NotFoundError("Pipeline entry not found")
        return await self.pipeline.list_activities(entry_id)
