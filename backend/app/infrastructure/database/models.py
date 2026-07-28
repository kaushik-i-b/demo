"""ORM models for FundRaise AI knowledge graph and CRM."""

from __future__ import annotations

import enum
from datetime import datetime
from typing import Optional
from uuid import UUID

from pgvector.sqlalchemy import Vector
from sqlalchemy import (
    Boolean,
    DateTime,
    Enum,
    Float,
    ForeignKey,
    Index,
    Integer,
    String,
    Text,
    UniqueConstraint,
    func,
)
from sqlalchemy.dialects.postgresql import ARRAY, JSONB, UUID as PGUUID
from sqlalchemy.orm import Mapped, mapped_column, relationship

from app.core.config import get_settings
from app.infrastructure.database.session import Base, TimestampMixin, UUIDPrimaryKeyMixin

EMBED_DIM = get_settings().embedding_dimensions


class UserRole(str, enum.Enum):
    FOUNDER = "founder"
    ADMIN = "admin"
    VIEWER = "viewer"


class StartupStage(str, enum.Enum):
    IDEA = "idea"
    PRE_SEED = "pre_seed"
    SEED = "seed"
    SERIES_A = "series_a"
    SERIES_B = "series_b"
    SERIES_C = "series_c"
    GROWTH = "growth"
    OTHER = "other"


class InvestorType(str, enum.Enum):
    VC = "vc"
    ANGEL = "angel"
    ANGEL_GROUP = "angel_group"
    ACCELERATOR = "accelerator"
    INCUBATOR = "incubator"
    FAMILY_OFFICE = "family_office"
    CORPORATE = "corporate"
    UNKNOWN = "unknown"


class PipelineStatus(str, enum.Enum):
    PROSPECT = "prospect"
    RESEARCH = "research"
    CONTACTED = "contacted"
    MEETING_SCHEDULED = "meeting_scheduled"
    DUE_DILIGENCE = "due_diligence"
    REJECTED = "rejected"
    INVESTED = "invested"


class JobStatus(str, enum.Enum):
    PENDING = "pending"
    RUNNING = "running"
    COMPLETED = "completed"
    FAILED = "failed"
    CANCELLED = "cancelled"


class JobType(str, enum.Enum):
    DISCOVER = "discover"
    CRAWL = "crawl"
    RECRAWL = "recrawl"
    EMBED = "embed"
    MATCH = "match"
    NEWS_REFRESH = "news_refresh"
    THESIS_UPDATE = "thesis_update"
    PORTFOLIO_DETECT = "portfolio_detect"


class OutreachType(str, enum.Enum):
    COLD_EMAIL = "cold_email"
    WARM_INTRO = "warm_intro"
    LINKEDIN = "linkedin"
    FOLLOW_UP = "follow_up"
    THANK_YOU = "thank_you"


class ActivityType(str, enum.Enum):
    NOTE = "note"
    EMAIL = "email"
    MEETING = "meeting"
    TASK = "task"
    STATUS_CHANGE = "status_change"
    ATTACHMENT = "attachment"
    SYSTEM = "system"


# ---------------------------------------------------------------------------
# Auth & audit
# ---------------------------------------------------------------------------


class User(Base, UUIDPrimaryKeyMixin, TimestampMixin):
    __tablename__ = "users"

    email: Mapped[str] = mapped_column(String(255), unique=True, index=True)
    hashed_password: Mapped[str] = mapped_column(String(255))
    full_name: Mapped[str] = mapped_column(String(255))
    role: Mapped[UserRole] = mapped_column(
        Enum(UserRole, name="user_role"), default=UserRole.FOUNDER
    )
    is_active: Mapped[bool] = mapped_column(Boolean, default=True)
    last_login_at: Mapped[Optional[datetime]] = mapped_column(
        DateTime(timezone=True), nullable=True
    )

    startups: Mapped[list["Startup"]] = relationship(back_populates="owner")
    audit_logs: Mapped[list["AuditLog"]] = relationship(back_populates="user")


class AuditLog(Base, UUIDPrimaryKeyMixin, TimestampMixin):
    __tablename__ = "audit_logs"

    user_id: Mapped[Optional[UUID]] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("users.id"), nullable=True
    )
    action: Mapped[str] = mapped_column(String(100), index=True)
    resource_type: Mapped[str] = mapped_column(String(100))
    resource_id: Mapped[Optional[str]] = mapped_column(String(100), nullable=True)
    ip_address: Mapped[Optional[str]] = mapped_column(String(64), nullable=True)
    details: Mapped[dict] = mapped_column(JSONB, default=dict)

    user: Mapped[Optional[User]] = relationship(back_populates="audit_logs")


# ---------------------------------------------------------------------------
# Module 1 – Startup Profile
# ---------------------------------------------------------------------------


class Startup(Base, UUIDPrimaryKeyMixin, TimestampMixin):
    __tablename__ = "startups"

    owner_id: Mapped[UUID] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("users.id"), index=True
    )
    name: Mapped[str] = mapped_column(String(255), index=True)
    founder: Mapped[str] = mapped_column(String(255))
    website: Mapped[Optional[str]] = mapped_column(String(512), nullable=True)
    product_description: Mapped[str] = mapped_column(Text)
    stage: Mapped[StartupStage] = mapped_column(Enum(StartupStage, name="startup_stage"))
    geography: Mapped[str] = mapped_column(String(255))
    sectors: Mapped[list] = mapped_column(ARRAY(String), default=list)
    funding_amount: Mapped[Optional[float]] = mapped_column(Float, nullable=True)
    funding_currency: Mapped[str] = mapped_column(String(8), default="USD")
    business_model: Mapped[Optional[str]] = mapped_column(Text, nullable=True)
    traction: Mapped[Optional[str]] = mapped_column(Text, nullable=True)
    team: Mapped[Optional[str]] = mapped_column(Text, nullable=True)
    competitors: Mapped[Optional[str]] = mapped_column(Text, nullable=True)
    pitch_deck_path: Mapped[Optional[str]] = mapped_column(String(1024), nullable=True)
    one_pager_path: Mapped[Optional[str]] = mapped_column(String(1024), nullable=True)
    ai_summary: Mapped[Optional[dict]] = mapped_column(JSONB, nullable=True)
    embedding: Mapped[Optional[list]] = mapped_column(Vector(EMBED_DIM), nullable=True)

    owner: Mapped[User] = relationship(back_populates="startups")
    pipeline_entries: Mapped[list["PipelineEntry"]] = relationship(
        back_populates="startup", cascade="all, delete-orphan"
    )
    matches: Mapped[list["InvestorMatch"]] = relationship(
        back_populates="startup", cascade="all, delete-orphan"
    )


# ---------------------------------------------------------------------------
# Module 2–4 – Investors & Knowledge Graph
# ---------------------------------------------------------------------------


class Sector(Base, UUIDPrimaryKeyMixin, TimestampMixin):
    __tablename__ = "sectors"

    name: Mapped[str] = mapped_column(String(255), unique=True, index=True)
    slug: Mapped[str] = mapped_column(String(255), unique=True)
    description: Mapped[Optional[str]] = mapped_column(Text, nullable=True)
    embedding: Mapped[Optional[list]] = mapped_column(Vector(EMBED_DIM), nullable=True)


class Country(Base, UUIDPrimaryKeyMixin, TimestampMixin):
    __tablename__ = "countries"

    name: Mapped[str] = mapped_column(String(255), unique=True, index=True)
    code: Mapped[str] = mapped_column(String(8), unique=True)
    embedding: Mapped[Optional[list]] = mapped_column(Vector(EMBED_DIM), nullable=True)


class StageEntity(Base, UUIDPrimaryKeyMixin, TimestampMixin):
    __tablename__ = "stages"

    name: Mapped[str] = mapped_column(String(100), unique=True)
    slug: Mapped[str] = mapped_column(String(100), unique=True)
    order: Mapped[int] = mapped_column(Integer, default=0)


class Investor(Base, UUIDPrimaryKeyMixin, TimestampMixin):
    __tablename__ = "investors"

    name: Mapped[str] = mapped_column(String(255), index=True)
    slug: Mapped[str] = mapped_column(String(255), unique=True, index=True)
    investor_type: Mapped[InvestorType] = mapped_column(
        Enum(InvestorType, name="investor_type"), default=InvestorType.UNKNOWN
    )
    website: Mapped[Optional[str]] = mapped_column(String(512), nullable=True)
    domain: Mapped[Optional[str]] = mapped_column(String(255), unique=True, index=True)
    description: Mapped[Optional[str]] = mapped_column(Text, nullable=True)
    investment_thesis: Mapped[Optional[str]] = mapped_column(Text, nullable=True)
    stages: Mapped[list] = mapped_column(ARRAY(String), default=list)
    sectors: Mapped[list] = mapped_column(ARRAY(String), default=list)
    geographies: Mapped[list] = mapped_column(ARRAY(String), default=list)
    check_size_min: Mapped[Optional[float]] = mapped_column(Float, nullable=True)
    check_size_max: Mapped[Optional[float]] = mapped_column(Float, nullable=True)
    application_process: Mapped[Optional[str]] = mapped_column(Text, nullable=True)
    public_email: Mapped[Optional[str]] = mapped_column(String(255), nullable=True)
    social_links: Mapped[dict] = mapped_column(JSONB, default=dict)
    blog_url: Mapped[Optional[str]] = mapped_column(String(512), nullable=True)
    news_urls: Mapped[list] = mapped_column(ARRAY(String), default=list)
    source_urls: Mapped[list] = mapped_column(ARRAY(String), default=list)
    confidence_score: Mapped[float] = mapped_column(Float, default=0.0)
    last_crawled_at: Mapped[Optional[datetime]] = mapped_column(
        DateTime(timezone=True), nullable=True
    )
    is_blacklisted: Mapped[bool] = mapped_column(Boolean, default=False)
    raw_data: Mapped[dict] = mapped_column(JSONB, default=dict)
    embedding: Mapped[Optional[list]] = mapped_column(Vector(EMBED_DIM), nullable=True)

    partners: Mapped[list["Partner"]] = relationship(
        back_populates="investor", cascade="all, delete-orphan"
    )
    funds: Mapped[list["Fund"]] = relationship(
        back_populates="investor", cascade="all, delete-orphan"
    )
    portfolio_companies: Mapped[list["PortfolioCompany"]] = relationship(
        back_populates="investor", cascade="all, delete-orphan"
    )
    crawl_records: Mapped[list["CrawlRecord"]] = relationship(
        back_populates="investor", cascade="all, delete-orphan"
    )


class Partner(Base, UUIDPrimaryKeyMixin, TimestampMixin):
    __tablename__ = "partners"

    investor_id: Mapped[UUID] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("investors.id"), index=True
    )
    name: Mapped[str] = mapped_column(String(255), index=True)
    title: Mapped[Optional[str]] = mapped_column(String(255), nullable=True)
    bio: Mapped[Optional[str]] = mapped_column(Text, nullable=True)
    email: Mapped[Optional[str]] = mapped_column(String(255), nullable=True)
    linkedin_url: Mapped[Optional[str]] = mapped_column(String(512), nullable=True)
    focus_areas: Mapped[list] = mapped_column(ARRAY(String), default=list)
    source_url: Mapped[Optional[str]] = mapped_column(String(1024), nullable=True)
    confidence_score: Mapped[float] = mapped_column(Float, default=0.0)
    embedding: Mapped[Optional[list]] = mapped_column(Vector(EMBED_DIM), nullable=True)

    investor: Mapped[Investor] = relationship(back_populates="partners")


class Fund(Base, UUIDPrimaryKeyMixin, TimestampMixin):
    __tablename__ = "funds"

    investor_id: Mapped[UUID] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("investors.id"), index=True
    )
    name: Mapped[str] = mapped_column(String(255))
    size: Mapped[Optional[float]] = mapped_column(Float, nullable=True)
    currency: Mapped[str] = mapped_column(String(8), default="USD")
    vintage_year: Mapped[Optional[int]] = mapped_column(Integer, nullable=True)
    focus: Mapped[Optional[str]] = mapped_column(Text, nullable=True)
    source_url: Mapped[Optional[str]] = mapped_column(String(1024), nullable=True)
    confidence_score: Mapped[float] = mapped_column(Float, default=0.0)

    investor: Mapped[Investor] = relationship(back_populates="funds")


class PortfolioCompany(Base, UUIDPrimaryKeyMixin, TimestampMixin):
    __tablename__ = "portfolio_companies"
    __table_args__ = (
        UniqueConstraint("investor_id", "name", name="uq_portfolio_investor_name"),
    )

    investor_id: Mapped[UUID] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("investors.id"), index=True
    )
    name: Mapped[str] = mapped_column(String(255), index=True)
    website: Mapped[Optional[str]] = mapped_column(String(512), nullable=True)
    sector: Mapped[Optional[str]] = mapped_column(String(255), nullable=True)
    stage_at_investment: Mapped[Optional[str]] = mapped_column(String(100), nullable=True)
    description: Mapped[Optional[str]] = mapped_column(Text, nullable=True)
    investment_date: Mapped[Optional[str]] = mapped_column(String(50), nullable=True)
    source_url: Mapped[Optional[str]] = mapped_column(String(1024), nullable=True)
    confidence_score: Mapped[float] = mapped_column(Float, default=0.0)
    embedding: Mapped[Optional[list]] = mapped_column(Vector(EMBED_DIM), nullable=True)

    investor: Mapped[Investor] = relationship(back_populates="portfolio_companies")


class KnowledgeEdge(Base, UUIDPrimaryKeyMixin, TimestampMixin):
    """Generic relationship edge for the knowledge graph."""

    __tablename__ = "knowledge_edges"
    __table_args__ = (
        Index("ix_knowledge_edges_from", "from_type", "from_id"),
        Index("ix_knowledge_edges_to", "to_type", "to_id"),
    )

    from_type: Mapped[str] = mapped_column(String(50))
    from_id: Mapped[UUID] = mapped_column(PGUUID(as_uuid=True))
    to_type: Mapped[str] = mapped_column(String(50))
    to_id: Mapped[UUID] = mapped_column(PGUUID(as_uuid=True))
    relation: Mapped[str] = mapped_column(String(100))
    weight: Mapped[float] = mapped_column(Float, default=1.0)
    metadata_: Mapped[dict] = mapped_column("metadata", JSONB, default=dict)
    source_url: Mapped[Optional[str]] = mapped_column(String(1024), nullable=True)
    confidence_score: Mapped[float] = mapped_column(Float, default=0.0)


# ---------------------------------------------------------------------------
# Module 2 – Discovery domains
# ---------------------------------------------------------------------------


class DiscoveredDomain(Base, UUIDPrimaryKeyMixin, TimestampMixin):
    __tablename__ = "discovered_domains"
    __table_args__ = (UniqueConstraint("domain", name="uq_discovered_domain"),)

    domain: Mapped[str] = mapped_column(String(255), index=True)
    url: Mapped[str] = mapped_column(String(1024))
    title: Mapped[Optional[str]] = mapped_column(String(512), nullable=True)
    snippet: Mapped[Optional[str]] = mapped_column(Text, nullable=True)
    query_used: Mapped[str] = mapped_column(String(512))
    startup_id: Mapped[Optional[UUID]] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("startups.id"), nullable=True
    )
    investor_id: Mapped[Optional[UUID]] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("investors.id"), nullable=True
    )
    status: Mapped[str] = mapped_column(String(50), default="pending")
    source: Mapped[str] = mapped_column(String(100), default="duckduckgo")


# ---------------------------------------------------------------------------
# Module 3 – Crawler
# ---------------------------------------------------------------------------


class CrawlRecord(Base, UUIDPrimaryKeyMixin, TimestampMixin):
    __tablename__ = "crawl_records"

    investor_id: Mapped[Optional[UUID]] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("investors.id"), nullable=True, index=True
    )
    domain: Mapped[str] = mapped_column(String(255), index=True)
    url: Mapped[str] = mapped_column(String(1024))
    page_type: Mapped[str] = mapped_column(String(50), default="unknown")
    status_code: Mapped[Optional[int]] = mapped_column(Integer, nullable=True)
    success: Mapped[bool] = mapped_column(Boolean, default=False)
    extracted_data: Mapped[dict] = mapped_column(JSONB, default=dict)
    confidence_score: Mapped[float] = mapped_column(Float, default=0.0)
    error_message: Mapped[Optional[str]] = mapped_column(Text, nullable=True)
    crawled_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), server_default=func.now()
    )

    investor: Mapped[Optional[Investor]] = relationship(back_populates="crawl_records")


class DomainBlacklist(Base, UUIDPrimaryKeyMixin, TimestampMixin):
    __tablename__ = "domain_blacklist"

    domain: Mapped[str] = mapped_column(String(255), unique=True, index=True)
    reason: Mapped[str] = mapped_column(Text)
    created_by: Mapped[Optional[UUID]] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("users.id"), nullable=True
    )


# ---------------------------------------------------------------------------
# Module 5 – Matching
# ---------------------------------------------------------------------------


class InvestorMatch(Base, UUIDPrimaryKeyMixin, TimestampMixin):
    __tablename__ = "investor_matches"
    __table_args__ = (
        UniqueConstraint("startup_id", "investor_id", name="uq_startup_investor_match"),
    )

    startup_id: Mapped[UUID] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("startups.id"), index=True
    )
    investor_id: Mapped[UUID] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("investors.id"), index=True
    )
    score: Mapped[float] = mapped_column(Float, default=0.0)
    score_breakdown: Mapped[dict] = mapped_column(JSONB, default=dict)
    reasoning: Mapped[Optional[str]] = mapped_column(Text, nullable=True)
    strengths: Mapped[list] = mapped_column(ARRAY(String), default=list)
    weaknesses: Mapped[list] = mapped_column(ARRAY(String), default=list)
    recommendations: Mapped[list] = mapped_column(ARRAY(String), default=list)

    startup: Mapped[Startup] = relationship(back_populates="matches")
    investor: Mapped[Investor] = relationship()


# ---------------------------------------------------------------------------
# Module 6 – Fundraising CRM
# ---------------------------------------------------------------------------


class PipelineEntry(Base, UUIDPrimaryKeyMixin, TimestampMixin):
    __tablename__ = "pipeline_entries"
    __table_args__ = (
        UniqueConstraint(
            "startup_id", "investor_id", name="uq_pipeline_startup_investor"
        ),
    )

    startup_id: Mapped[UUID] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("startups.id"), index=True
    )
    investor_id: Mapped[UUID] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("investors.id"), index=True
    )
    status: Mapped[PipelineStatus] = mapped_column(
        Enum(PipelineStatus, name="pipeline_status"),
        default=PipelineStatus.PROSPECT,
        index=True,
    )
    position: Mapped[int] = mapped_column(Integer, default=0)
    priority: Mapped[int] = mapped_column(Integer, default=0)
    next_follow_up_at: Mapped[Optional[datetime]] = mapped_column(
        DateTime(timezone=True), nullable=True
    )

    startup: Mapped[Startup] = relationship(back_populates="pipeline_entries")
    investor: Mapped[Investor] = relationship()
    activities: Mapped[list["PipelineActivity"]] = relationship(
        back_populates="pipeline_entry", cascade="all, delete-orphan"
    )
    status_history: Mapped[list["StatusHistory"]] = relationship(
        back_populates="pipeline_entry", cascade="all, delete-orphan"
    )
    outreach_messages: Mapped[list["OutreachMessage"]] = relationship(
        back_populates="pipeline_entry", cascade="all, delete-orphan"
    )


class PipelineActivity(Base, UUIDPrimaryKeyMixin, TimestampMixin):
    __tablename__ = "pipeline_activities"

    pipeline_entry_id: Mapped[UUID] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("pipeline_entries.id"), index=True
    )
    user_id: Mapped[Optional[UUID]] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("users.id"), nullable=True
    )
    activity_type: Mapped[ActivityType] = mapped_column(
        Enum(ActivityType, name="activity_type")
    )
    title: Mapped[str] = mapped_column(String(255))
    body: Mapped[Optional[str]] = mapped_column(Text, nullable=True)
    metadata_: Mapped[dict] = mapped_column("metadata", JSONB, default=dict)
    attachment_path: Mapped[Optional[str]] = mapped_column(String(1024), nullable=True)
    due_at: Mapped[Optional[datetime]] = mapped_column(
        DateTime(timezone=True), nullable=True
    )
    completed_at: Mapped[Optional[datetime]] = mapped_column(
        DateTime(timezone=True), nullable=True
    )

    pipeline_entry: Mapped[PipelineEntry] = relationship(back_populates="activities")


class StatusHistory(Base, UUIDPrimaryKeyMixin, TimestampMixin):
    __tablename__ = "status_history"

    pipeline_entry_id: Mapped[UUID] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("pipeline_entries.id"), index=True
    )
    from_status: Mapped[Optional[str]] = mapped_column(String(50), nullable=True)
    to_status: Mapped[str] = mapped_column(String(50))
    changed_by: Mapped[Optional[UUID]] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("users.id"), nullable=True
    )
    note: Mapped[Optional[str]] = mapped_column(Text, nullable=True)

    pipeline_entry: Mapped[PipelineEntry] = relationship(back_populates="status_history")


# ---------------------------------------------------------------------------
# Module 7 – AI Outreach
# ---------------------------------------------------------------------------


class OutreachMessage(Base, UUIDPrimaryKeyMixin, TimestampMixin):
    __tablename__ = "outreach_messages"

    pipeline_entry_id: Mapped[UUID] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("pipeline_entries.id"), index=True
    )
    user_id: Mapped[UUID] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("users.id")
    )
    outreach_type: Mapped[OutreachType] = mapped_column(
        Enum(OutreachType, name="outreach_type")
    )
    subject: Mapped[Optional[str]] = mapped_column(String(512), nullable=True)
    body: Mapped[str] = mapped_column(Text)
    edited_body: Mapped[Optional[str]] = mapped_column(Text, nullable=True)
    citations: Mapped[list] = mapped_column(ARRAY(String), default=list)
    is_sent: Mapped[bool] = mapped_column(Boolean, default=False)
    sent_at: Mapped[Optional[datetime]] = mapped_column(
        DateTime(timezone=True), nullable=True
    )

    pipeline_entry: Mapped[PipelineEntry] = relationship(
        back_populates="outreach_messages"
    )


# ---------------------------------------------------------------------------
# Module 8 – Recommendations
# ---------------------------------------------------------------------------


class Recommendation(Base, UUIDPrimaryKeyMixin, TimestampMixin):
    __tablename__ = "recommendations"

    startup_id: Mapped[UUID] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("startups.id"), index=True
    )
    category: Mapped[str] = mapped_column(String(100), index=True)
    title: Mapped[str] = mapped_column(String(512))
    explanation: Mapped[str] = mapped_column(Text)
    priority: Mapped[float] = mapped_column(Float, default=0.0)
    related_investor_id: Mapped[Optional[UUID]] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("investors.id"), nullable=True
    )
    metadata_: Mapped[dict] = mapped_column("metadata", JSONB, default=dict)
    is_dismissed: Mapped[bool] = mapped_column(Boolean, default=False)


# ---------------------------------------------------------------------------
# Module 10 – Background jobs
# ---------------------------------------------------------------------------


class Job(Base, UUIDPrimaryKeyMixin, TimestampMixin):
    __tablename__ = "jobs"

    job_type: Mapped[JobType] = mapped_column(
        Enum(JobType, name="job_type"), index=True
    )
    status: Mapped[JobStatus] = mapped_column(
        Enum(JobStatus, name="job_status"),
        default=JobStatus.PENDING,
        index=True,
    )
    payload: Mapped[dict] = mapped_column(JSONB, default=dict)
    result: Mapped[dict] = mapped_column(JSONB, default=dict)
    error_message: Mapped[Optional[str]] = mapped_column(Text, nullable=True)
    attempts: Mapped[int] = mapped_column(Integer, default=0)
    max_attempts: Mapped[int] = mapped_column(Integer, default=3)
    scheduled_at: Mapped[Optional[datetime]] = mapped_column(
        DateTime(timezone=True), nullable=True
    )
    started_at: Mapped[Optional[datetime]] = mapped_column(
        DateTime(timezone=True), nullable=True
    )
    completed_at: Mapped[Optional[datetime]] = mapped_column(
        DateTime(timezone=True), nullable=True
    )
    created_by: Mapped[Optional[UUID]] = mapped_column(
        PGUUID(as_uuid=True), ForeignKey("users.id"), nullable=True
    )
