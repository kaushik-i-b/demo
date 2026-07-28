"""Pipeline CRM DTOs."""

from __future__ import annotations

from datetime import datetime
from uuid import UUID

from pydantic import BaseModel, Field

from app.application.dto.common import ORMModel
from app.application.dto.investor import InvestorRead
from app.infrastructure.database.models import ActivityType, PipelineStatus


class PipelineEntryCreate(BaseModel):
    startup_id: UUID
    investor_id: UUID
    status: PipelineStatus = PipelineStatus.PROSPECT
    position: int = Field(default=0, ge=0)
    priority: int = Field(default=0, ge=0, le=5)
    next_follow_up_at: datetime | None = None


class PipelineEntryUpdate(BaseModel):
    status: PipelineStatus | None = None
    position: int | None = Field(default=None, ge=0)
    priority: int | None = Field(default=None, ge=0, le=5)
    next_follow_up_at: datetime | None = None
    note: str | None = None


class PipelineActivityCreate(BaseModel):
    activity_type: ActivityType
    title: str = Field(min_length=1, max_length=255)
    body: str | None = None
    metadata: dict = Field(default_factory=dict)
    attachment_path: str | None = None
    due_at: datetime | None = None


class PipelineActivityRead(ORMModel):
    id: UUID
    pipeline_entry_id: UUID
    user_id: UUID | None = None
    activity_type: ActivityType
    title: str
    body: str | None = None
    metadata_: dict = Field(default_factory=dict)
    attachment_path: str | None = None
    due_at: datetime | None = None
    completed_at: datetime | None = None
    created_at: datetime


class StatusHistoryRead(ORMModel):
    id: UUID
    pipeline_entry_id: UUID
    from_status: str | None = None
    to_status: str
    changed_by: UUID | None = None
    note: str | None = None
    created_at: datetime


class PipelineEntryRead(ORMModel):
    id: UUID
    startup_id: UUID
    investor_id: UUID
    status: PipelineStatus
    position: int
    priority: int
    next_follow_up_at: datetime | None = None
    investor: InvestorRead | None = None
    created_at: datetime
    updated_at: datetime


class PipelineEntryDetail(PipelineEntryRead):
    activities: list[PipelineActivityRead] = Field(default_factory=list)
    status_history: list[StatusHistoryRead] = Field(default_factory=list)


class PipelineBoard(BaseModel):
    startup_id: UUID
    columns: dict[PipelineStatus, list[PipelineEntryRead]]
