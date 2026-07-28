"""Startup profile DTOs."""

from __future__ import annotations

from datetime import datetime
from uuid import UUID

from pydantic import BaseModel, Field

from app.application.dto.common import ORMModel
from app.infrastructure.database.models import StartupStage


class StartupBase(BaseModel):
    name: str = Field(min_length=1, max_length=255)
    founder: str = Field(min_length=1, max_length=255)
    website: str | None = Field(default=None, max_length=512)
    product_description: str = Field(min_length=1)
    stage: StartupStage
    geography: str = Field(min_length=1, max_length=255)
    sectors: list[str] = Field(default_factory=list)
    funding_amount: float | None = Field(default=None, ge=0)
    funding_currency: str = Field(default="USD", min_length=3, max_length=8)
    business_model: str | None = None
    traction: str | None = None
    team: str | None = None
    competitors: str | None = None
    pitch_deck_path: str | None = None
    one_pager_path: str | None = None


class StartupCreate(StartupBase):
    pass


class StartupUpdate(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=255)
    founder: str | None = Field(default=None, min_length=1, max_length=255)
    website: str | None = Field(default=None, max_length=512)
    product_description: str | None = Field(default=None, min_length=1)
    stage: StartupStage | None = None
    geography: str | None = Field(default=None, min_length=1, max_length=255)
    sectors: list[str] | None = None
    funding_amount: float | None = Field(default=None, ge=0)
    funding_currency: str | None = Field(default=None, min_length=3, max_length=8)
    business_model: str | None = None
    traction: str | None = None
    team: str | None = None
    competitors: str | None = None
    pitch_deck_path: str | None = None
    one_pager_path: str | None = None


class StartupRead(ORMModel):
    id: UUID
    owner_id: UUID
    name: str
    founder: str
    website: str | None = None
    product_description: str
    stage: StartupStage
    geography: str
    sectors: list[str]
    funding_amount: float | None = None
    funding_currency: str
    business_model: str | None = None
    traction: str | None = None
    team: str | None = None
    competitors: str | None = None
    pitch_deck_path: str | None = None
    one_pager_path: str | None = None
    ai_summary: dict | None = None
    created_at: datetime
    updated_at: datetime


class StartupSummaryRequest(BaseModel):
    refresh_embedding: bool = True


class StartupSummaryResponse(BaseModel):
    startup_id: UUID
    summary: dict
