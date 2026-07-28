"""DTOs for V2 sourcing plans, jobs, events, and results."""

from __future__ import annotations

from datetime import date, datetime
from uuid import UUID

from pydantic import BaseModel, Field

from app.application.dto.common import ORMModel
from app.application.dto.investor import InvestorRead
from app.infrastructure.database.models import SourcingJobStatus, SourcingResultAction


class SourcingPlanRequest(BaseModel):
    search_profile_id: UUID


class SourcingPlanResponse(BaseModel):
    search_profile_id: UUID
    startup_id: UUID
    plan: dict


class SourcingJobCreate(BaseModel):
    search_profile_id: UUID


class SourcingPlanUpdate(BaseModel):
    plan: dict = Field(default_factory=dict)


class DomainActionRequest(BaseModel):
    domain: str = Field(min_length=3, max_length=255)
    reason: str | None = Field(default=None, max_length=1000)


class SourcingResultUpdate(BaseModel):
    action: SourcingResultAction


class SourcingJobRead(ORMModel):
    id: UUID
    startup_id: UUID
    search_profile_id: UUID
    created_by: UUID
    status: SourcingJobStatus
    plan: dict
    progress: dict
    current_phase: str | None = None
    current_website: str | None = None
    current_task: str | None = None
    domains_found: int
    domains_crawled: int
    profiles_created: int
    profiles_verified: int
    matches_created: int
    error_message: str | None = None
    approved_at: datetime | None = None
    started_at: datetime | None = None
    completed_at: datetime | None = None
    paused_at: datetime | None = None
    created_at: datetime
    updated_at: datetime


class SourcingJobEventRead(ORMModel):
    id: UUID
    job_id: UUID
    phase: str
    message: str
    details: dict
    created_at: datetime
    updated_at: datetime


class SourcingResultRead(ORMModel):
    id: UUID
    job_id: UUID
    investor_id: UUID
    match_id: UUID | None = None
    match_score: float
    confidence: float
    verification_status: str
    reason: str | None = None
    evidence: dict
    source_urls: list[str]
    strengths: list[str]
    weaknesses: list[str]
    missing_information: list[str]
    action: SourcingResultAction
    investor: InvestorRead | None = None
    created_at: datetime
    updated_at: datetime


class WorkspaceStatus(BaseModel):
    state: str
    startup_id: UUID | None = None
    search_profile_id: UUID | None = None
    today: date
    todays_progress: dict = Field(default_factory=dict)
    running_jobs: list[SourcingJobRead] = Field(default_factory=list)
    strongest_matches: list[dict] = Field(default_factory=list)
    investors_ready: int = 0
    replies_waiting: int = 0
    followups_due: int = 0
    recent_discoveries: list[dict] = Field(default_factory=list)
