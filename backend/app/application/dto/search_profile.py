"""DTOs for V2 investor search profiles."""

from __future__ import annotations

from datetime import datetime
from uuid import UUID

from pydantic import BaseModel, Field, model_validator

from app.application.dto.common import ORMModel


class InvestorSearchProfileBase(BaseModel):
    startup_id: UUID | None = None
    name: str = Field(min_length=1, max_length=255)
    investor_types: list[str] = Field(default_factory=list)
    funding_stages: list[str] = Field(default_factory=list)
    geographies: list[str] = Field(default_factory=list)
    sectors: list[str] = Field(default_factory=list)
    cheque_size_min: float | None = Field(default=None, ge=0)
    cheque_size_max: float | None = Field(default=None, ge=0)
    recent_activity_days: int | None = Field(default=None, ge=1)
    accept_cold_applications: bool | None = None
    lead_investor: bool | None = None
    follow_on_investor: bool | None = None
    portfolio_similarity: str | None = None
    preferred_thesis: str | None = None
    keywords: list[str] = Field(default_factory=list)
    exclude_keywords: list[str] = Field(default_factory=list)
    exclude_domains: list[str] = Field(default_factory=list)
    max_crawl_depth: int = Field(default=2, ge=1, le=5)
    max_domains: int = Field(default=50, ge=1, le=500)
    is_active: bool = True

    @model_validator(mode="after")
    def validate_cheque_range(self) -> "InvestorSearchProfileBase":
        if (
            self.cheque_size_min is not None
            and self.cheque_size_max is not None
            and self.cheque_size_min > self.cheque_size_max
        ):
            raise ValueError("cheque_size_min cannot exceed cheque_size_max")
        return self


class InvestorSearchProfileCreate(InvestorSearchProfileBase):
    pass


class InvestorSearchProfileUpdate(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=255)
    investor_types: list[str] | None = None
    funding_stages: list[str] | None = None
    geographies: list[str] | None = None
    sectors: list[str] | None = None
    cheque_size_min: float | None = Field(default=None, ge=0)
    cheque_size_max: float | None = Field(default=None, ge=0)
    recent_activity_days: int | None = Field(default=None, ge=1)
    accept_cold_applications: bool | None = None
    lead_investor: bool | None = None
    follow_on_investor: bool | None = None
    portfolio_similarity: str | None = None
    preferred_thesis: str | None = None
    keywords: list[str] | None = None
    exclude_keywords: list[str] | None = None
    exclude_domains: list[str] | None = None
    max_crawl_depth: int | None = Field(default=None, ge=1, le=5)
    max_domains: int | None = Field(default=None, ge=1, le=500)
    is_active: bool | None = None

    @model_validator(mode="after")
    def validate_cheque_range(self) -> "InvestorSearchProfileUpdate":
        if (
            self.cheque_size_min is not None
            and self.cheque_size_max is not None
            and self.cheque_size_min > self.cheque_size_max
        ):
            raise ValueError("cheque_size_min cannot exceed cheque_size_max")
        return self


class InvestorSearchProfileRead(ORMModel):
    id: UUID
    startup_id: UUID
    owner_id: UUID
    name: str
    investor_types: list[str]
    funding_stages: list[str]
    geographies: list[str]
    sectors: list[str]
    cheque_size_min: float | None = None
    cheque_size_max: float | None = None
    recent_activity_days: int | None = None
    accept_cold_applications: bool | None = None
    lead_investor: bool | None = None
    follow_on_investor: bool | None = None
    portfolio_similarity: str | None = None
    preferred_thesis: str | None = None
    keywords: list[str]
    exclude_keywords: list[str]
    exclude_domains: list[str]
    max_crawl_depth: int
    max_domains: int
    is_active: bool
    created_at: datetime
    updated_at: datetime
