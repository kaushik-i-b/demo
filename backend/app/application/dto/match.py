"""Investor matching DTOs."""

from __future__ import annotations

from datetime import datetime
from uuid import UUID

from pydantic import BaseModel, Field

from app.application.dto.common import ORMModel
from app.application.dto.investor import InvestorRead


class MatchRefreshRequest(BaseModel):
    startup_id: UUID
    limit: int = Field(default=50, ge=1, le=500)
    explain: bool = True


class MatchScoreBreakdown(BaseModel):
    sector: float
    stage: float
    country: float
    business_model: float
    portfolio_similarity: float
    thesis: float
    recent: float
    total: float
    evidence: dict = Field(default_factory=dict)


class InvestorMatchRead(ORMModel):
    id: UUID
    startup_id: UUID
    investor_id: UUID
    score: float
    score_breakdown: dict
    reasoning: str | None = None
    strengths: list[str]
    weaknesses: list[str]
    recommendations: list[str]
    investor: InvestorRead | None = None
    created_at: datetime
    updated_at: datetime


class MatchRefreshResponse(BaseModel):
    startup_id: UUID
    matches: list[InvestorMatchRead]
