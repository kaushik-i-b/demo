"""Investor and knowledge graph DTOs."""

from __future__ import annotations

from datetime import datetime
from uuid import UUID

from pydantic import BaseModel, Field

from app.application.dto.common import ORMModel
from app.infrastructure.database.models import InvestorType


class PartnerRead(ORMModel):
    id: UUID
    name: str
    title: str | None = None
    bio: str | None = None
    email: str | None = None
    linkedin_url: str | None = None
    focus_areas: list[str]
    source_url: str | None = None
    confidence_score: float


class FundRead(ORMModel):
    id: UUID
    name: str
    size: float | None = None
    currency: str
    vintage_year: int | None = None
    focus: str | None = None
    source_url: str | None = None
    confidence_score: float


class PortfolioCompanyRead(ORMModel):
    id: UUID
    name: str
    website: str | None = None
    sector: str | None = None
    stage_at_investment: str | None = None
    description: str | None = None
    investment_date: str | None = None
    source_url: str | None = None
    confidence_score: float


class InvestorBase(BaseModel):
    name: str = Field(min_length=1, max_length=255)
    slug: str | None = Field(default=None, max_length=255)
    investor_type: InvestorType = InvestorType.UNKNOWN
    website: str | None = Field(default=None, max_length=512)
    domain: str | None = Field(default=None, max_length=255)
    description: str | None = None
    investment_thesis: str | None = None
    stages: list[str] = Field(default_factory=list)
    sectors: list[str] = Field(default_factory=list)
    geographies: list[str] = Field(default_factory=list)
    check_size_min: float | None = Field(default=None, ge=0)
    check_size_max: float | None = Field(default=None, ge=0)
    application_process: str | None = None
    public_email: str | None = None
    social_links: dict = Field(default_factory=dict)
    blog_url: str | None = None
    news_urls: list[str] = Field(default_factory=list)
    source_urls: list[str] = Field(default_factory=list)
    confidence_score: float = Field(default=0.0, ge=0.0, le=1.0)
    is_blacklisted: bool = False
    raw_data: dict = Field(default_factory=dict)


class InvestorCreate(InvestorBase):
    pass


class InvestorUpdate(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=255)
    slug: str | None = Field(default=None, max_length=255)
    investor_type: InvestorType | None = None
    website: str | None = Field(default=None, max_length=512)
    domain: str | None = Field(default=None, max_length=255)
    description: str | None = None
    investment_thesis: str | None = None
    stages: list[str] | None = None
    sectors: list[str] | None = None
    geographies: list[str] | None = None
    check_size_min: float | None = Field(default=None, ge=0)
    check_size_max: float | None = Field(default=None, ge=0)
    application_process: str | None = None
    public_email: str | None = None
    social_links: dict | None = None
    blog_url: str | None = None
    news_urls: list[str] | None = None
    source_urls: list[str] | None = None
    confidence_score: float | None = Field(default=None, ge=0.0, le=1.0)
    is_blacklisted: bool | None = None
    raw_data: dict | None = None


class InvestorRead(ORMModel):
    id: UUID
    name: str
    slug: str
    investor_type: InvestorType
    website: str | None = None
    domain: str | None = None
    description: str | None = None
    investment_thesis: str | None = None
    stages: list[str]
    sectors: list[str]
    geographies: list[str]
    check_size_min: float | None = None
    check_size_max: float | None = None
    application_process: str | None = None
    public_email: str | None = None
    social_links: dict
    blog_url: str | None = None
    news_urls: list[str]
    source_urls: list[str]
    confidence_score: float
    last_crawled_at: datetime | None = None
    is_blacklisted: bool
    raw_data: dict
    created_at: datetime
    updated_at: datetime


class InvestorDetail(InvestorRead):
    partners: list[PartnerRead] = Field(default_factory=list)
    funds: list[FundRead] = Field(default_factory=list)
    portfolio_companies: list[PortfolioCompanyRead] = Field(default_factory=list)


class DiscoveredDomainRead(ORMModel):
    id: UUID
    domain: str
    url: str
    title: str | None = None
    snippet: str | None = None
    query_used: str
    startup_id: UUID | None = None
    investor_id: UUID | None = None
    status: str
    source: str
    created_at: datetime
