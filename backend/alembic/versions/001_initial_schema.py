"""Initial FundRaise AI schema.

Revision ID: 001_initial_schema
Revises:
Create Date: 2026-07-28 06:13:00

"""

from __future__ import annotations

from alembic import op
import sqlalchemy as sa
from pgvector.sqlalchemy import Vector
from sqlalchemy.dialects import postgresql


# revision identifiers, used by Alembic.
revision = "001_initial_schema"
down_revision = None
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.execute("CREATE EXTENSION IF NOT EXISTS vector")

    user_role = sa.Enum("FOUNDER", "ADMIN", "VIEWER", name="user_role")
    startup_stage = sa.Enum(
        "IDEA",
        "PRE_SEED",
        "SEED",
        "SERIES_A",
        "SERIES_B",
        "SERIES_C",
        "GROWTH",
        "OTHER",
        name="startup_stage",
    )
    investor_type = sa.Enum(
        "VC",
        "ANGEL",
        "ANGEL_GROUP",
        "ACCELERATOR",
        "INCUBATOR",
        "FAMILY_OFFICE",
        "CORPORATE",
        "UNKNOWN",
        name="investor_type",
    )
    pipeline_status = sa.Enum(
        "PROSPECT",
        "RESEARCH",
        "CONTACTED",
        "MEETING_SCHEDULED",
        "DUE_DILIGENCE",
        "REJECTED",
        "INVESTED",
        name="pipeline_status",
    )
    activity_type = sa.Enum(
        "NOTE",
        "EMAIL",
        "MEETING",
        "TASK",
        "STATUS_CHANGE",
        "ATTACHMENT",
        "SYSTEM",
        name="activity_type",
    )
    outreach_type = sa.Enum(
        "COLD_EMAIL",
        "WARM_INTRO",
        "LINKEDIN",
        "FOLLOW_UP",
        "THANK_YOU",
        name="outreach_type",
    )
    job_type = sa.Enum(
        "DISCOVER",
        "CRAWL",
        "RECRAWL",
        "EMBED",
        "MATCH",
        "NEWS_REFRESH",
        "THESIS_UPDATE",
        "PORTFOLIO_DETECT",
        name="job_type",
    )
    job_status = sa.Enum(
        "PENDING",
        "RUNNING",
        "COMPLETED",
        "FAILED",
        "CANCELLED",
        name="job_status",
    )

    op.create_table(
        "countries",
        sa.Column("name", sa.String(length=255), nullable=False),
        sa.Column("code", sa.String(length=8), nullable=False),
        sa.Column("embedding", Vector(768), nullable=True),
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.PrimaryKeyConstraint("id", name=op.f("pk_countries")),
        sa.UniqueConstraint("code", name=op.f("uq_countries_code")),
    )
    op.create_index(op.f("ix_countries_name"), "countries", ["name"], unique=True)

    op.create_table(
        "investors",
        sa.Column("name", sa.String(length=255), nullable=False),
        sa.Column("slug", sa.String(length=255), nullable=False),
        sa.Column("investor_type", investor_type, nullable=False),
        sa.Column("website", sa.String(length=512), nullable=True),
        sa.Column("domain", sa.String(length=255), nullable=True),
        sa.Column("description", sa.Text(), nullable=True),
        sa.Column("investment_thesis", sa.Text(), nullable=True),
        sa.Column("stages", postgresql.ARRAY(sa.String()), nullable=False),
        sa.Column("sectors", postgresql.ARRAY(sa.String()), nullable=False),
        sa.Column("geographies", postgresql.ARRAY(sa.String()), nullable=False),
        sa.Column("check_size_min", sa.Float(), nullable=True),
        sa.Column("check_size_max", sa.Float(), nullable=True),
        sa.Column("application_process", sa.Text(), nullable=True),
        sa.Column("public_email", sa.String(length=255), nullable=True),
        sa.Column("social_links", postgresql.JSONB(astext_type=sa.Text()), nullable=False),
        sa.Column("blog_url", sa.String(length=512), nullable=True),
        sa.Column("news_urls", postgresql.ARRAY(sa.String()), nullable=False),
        sa.Column("source_urls", postgresql.ARRAY(sa.String()), nullable=False),
        sa.Column("confidence_score", sa.Float(), nullable=False),
        sa.Column("last_crawled_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("is_blacklisted", sa.Boolean(), nullable=False),
        sa.Column("raw_data", postgresql.JSONB(astext_type=sa.Text()), nullable=False),
        sa.Column("embedding", Vector(768), nullable=True),
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.PrimaryKeyConstraint("id", name=op.f("pk_investors")),
    )
    op.create_index(op.f("ix_investors_domain"), "investors", ["domain"], unique=True)
    op.create_index(op.f("ix_investors_name"), "investors", ["name"], unique=False)
    op.create_index(op.f("ix_investors_slug"), "investors", ["slug"], unique=True)

    op.create_table(
        "knowledge_edges",
        sa.Column("from_type", sa.String(length=50), nullable=False),
        sa.Column("from_id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("to_type", sa.String(length=50), nullable=False),
        sa.Column("to_id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("relation", sa.String(length=100), nullable=False),
        sa.Column("weight", sa.Float(), nullable=False),
        sa.Column("metadata", postgresql.JSONB(astext_type=sa.Text()), nullable=False),
        sa.Column("source_url", sa.String(length=1024), nullable=True),
        sa.Column("confidence_score", sa.Float(), nullable=False),
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.PrimaryKeyConstraint("id", name=op.f("pk_knowledge_edges")),
    )
    op.create_index(
        "ix_knowledge_edges_from",
        "knowledge_edges",
        ["from_type", "from_id"],
        unique=False,
    )
    op.create_index(
        "ix_knowledge_edges_to",
        "knowledge_edges",
        ["to_type", "to_id"],
        unique=False,
    )

    op.create_table(
        "sectors",
        sa.Column("name", sa.String(length=255), nullable=False),
        sa.Column("slug", sa.String(length=255), nullable=False),
        sa.Column("description", sa.Text(), nullable=True),
        sa.Column("embedding", Vector(768), nullable=True),
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.PrimaryKeyConstraint("id", name=op.f("pk_sectors")),
        sa.UniqueConstraint("slug", name=op.f("uq_sectors_slug")),
    )
    op.create_index(op.f("ix_sectors_name"), "sectors", ["name"], unique=True)

    op.create_table(
        "stages",
        sa.Column("name", sa.String(length=100), nullable=False),
        sa.Column("slug", sa.String(length=100), nullable=False),
        sa.Column("order", sa.Integer(), nullable=False),
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.PrimaryKeyConstraint("id", name=op.f("pk_stages")),
        sa.UniqueConstraint("name", name=op.f("uq_stages_name")),
        sa.UniqueConstraint("slug", name=op.f("uq_stages_slug")),
    )

    op.create_table(
        "users",
        sa.Column("email", sa.String(length=255), nullable=False),
        sa.Column("hashed_password", sa.String(length=255), nullable=False),
        sa.Column("full_name", sa.String(length=255), nullable=False),
        sa.Column("role", user_role, nullable=False),
        sa.Column("is_active", sa.Boolean(), nullable=False),
        sa.Column("last_login_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.PrimaryKeyConstraint("id", name=op.f("pk_users")),
    )
    op.create_index(op.f("ix_users_email"), "users", ["email"], unique=True)

    op.create_table(
        "audit_logs",
        sa.Column("user_id", postgresql.UUID(as_uuid=True), nullable=True),
        sa.Column("action", sa.String(length=100), nullable=False),
        sa.Column("resource_type", sa.String(length=100), nullable=False),
        sa.Column("resource_id", sa.String(length=100), nullable=True),
        sa.Column("ip_address", sa.String(length=64), nullable=True),
        sa.Column("details", postgresql.JSONB(astext_type=sa.Text()), nullable=False),
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.ForeignKeyConstraint(
            ["user_id"],
            ["users.id"],
            name=op.f("fk_audit_logs_user_id_users"),
        ),
        sa.PrimaryKeyConstraint("id", name=op.f("pk_audit_logs")),
    )
    op.create_index(op.f("ix_audit_logs_action"), "audit_logs", ["action"], unique=False)

    op.create_table(
        "domain_blacklist",
        sa.Column("domain", sa.String(length=255), nullable=False),
        sa.Column("reason", sa.Text(), nullable=False),
        sa.Column("created_by", postgresql.UUID(as_uuid=True), nullable=True),
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.ForeignKeyConstraint(
            ["created_by"],
            ["users.id"],
            name=op.f("fk_domain_blacklist_created_by_users"),
        ),
        sa.PrimaryKeyConstraint("id", name=op.f("pk_domain_blacklist")),
    )
    op.create_index(
        op.f("ix_domain_blacklist_domain"),
        "domain_blacklist",
        ["domain"],
        unique=True,
    )

    op.create_table(
        "jobs",
        sa.Column("job_type", job_type, nullable=False),
        sa.Column("status", job_status, nullable=False),
        sa.Column("payload", postgresql.JSONB(astext_type=sa.Text()), nullable=False),
        sa.Column("result", postgresql.JSONB(astext_type=sa.Text()), nullable=False),
        sa.Column("error_message", sa.Text(), nullable=True),
        sa.Column("attempts", sa.Integer(), nullable=False),
        sa.Column("max_attempts", sa.Integer(), nullable=False),
        sa.Column("scheduled_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("started_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("completed_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("created_by", postgresql.UUID(as_uuid=True), nullable=True),
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.ForeignKeyConstraint(
            ["created_by"],
            ["users.id"],
            name=op.f("fk_jobs_created_by_users"),
        ),
        sa.PrimaryKeyConstraint("id", name=op.f("pk_jobs")),
    )
    op.create_index(op.f("ix_jobs_job_type"), "jobs", ["job_type"], unique=False)
    op.create_index(op.f("ix_jobs_status"), "jobs", ["status"], unique=False)

    op.create_table(
        "startups",
        sa.Column("owner_id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("name", sa.String(length=255), nullable=False),
        sa.Column("founder", sa.String(length=255), nullable=False),
        sa.Column("website", sa.String(length=512), nullable=True),
        sa.Column("product_description", sa.Text(), nullable=False),
        sa.Column("stage", startup_stage, nullable=False),
        sa.Column("geography", sa.String(length=255), nullable=False),
        sa.Column("sectors", postgresql.ARRAY(sa.String()), nullable=False),
        sa.Column("funding_amount", sa.Float(), nullable=True),
        sa.Column("funding_currency", sa.String(length=8), nullable=False),
        sa.Column("business_model", sa.Text(), nullable=True),
        sa.Column("traction", sa.Text(), nullable=True),
        sa.Column("team", sa.Text(), nullable=True),
        sa.Column("competitors", sa.Text(), nullable=True),
        sa.Column("pitch_deck_path", sa.String(length=1024), nullable=True),
        sa.Column("one_pager_path", sa.String(length=1024), nullable=True),
        sa.Column("ai_summary", postgresql.JSONB(astext_type=sa.Text()), nullable=True),
        sa.Column("embedding", Vector(768), nullable=True),
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.ForeignKeyConstraint(
            ["owner_id"],
            ["users.id"],
            name=op.f("fk_startups_owner_id_users"),
        ),
        sa.PrimaryKeyConstraint("id", name=op.f("pk_startups")),
    )
    op.create_index(op.f("ix_startups_name"), "startups", ["name"], unique=False)
    op.create_index(op.f("ix_startups_owner_id"), "startups", ["owner_id"], unique=False)

    op.create_table(
        "crawl_records",
        sa.Column("investor_id", postgresql.UUID(as_uuid=True), nullable=True),
        sa.Column("domain", sa.String(length=255), nullable=False),
        sa.Column("url", sa.String(length=1024), nullable=False),
        sa.Column("page_type", sa.String(length=50), nullable=False),
        sa.Column("status_code", sa.Integer(), nullable=True),
        sa.Column("success", sa.Boolean(), nullable=False),
        sa.Column("extracted_data", postgresql.JSONB(astext_type=sa.Text()), nullable=False),
        sa.Column("confidence_score", sa.Float(), nullable=False),
        sa.Column("error_message", sa.Text(), nullable=True),
        sa.Column(
            "crawled_at",
            sa.DateTime(timezone=True),
            server_default=sa.text("now()"),
            nullable=False,
        ),
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.ForeignKeyConstraint(
            ["investor_id"],
            ["investors.id"],
            name=op.f("fk_crawl_records_investor_id_investors"),
        ),
        sa.PrimaryKeyConstraint("id", name=op.f("pk_crawl_records")),
    )
    op.create_index(op.f("ix_crawl_records_domain"), "crawl_records", ["domain"], unique=False)
    op.create_index(
        op.f("ix_crawl_records_investor_id"),
        "crawl_records",
        ["investor_id"],
        unique=False,
    )

    op.create_table(
        "discovered_domains",
        sa.Column("domain", sa.String(length=255), nullable=False),
        sa.Column("url", sa.String(length=1024), nullable=False),
        sa.Column("title", sa.String(length=512), nullable=True),
        sa.Column("snippet", sa.Text(), nullable=True),
        sa.Column("query_used", sa.String(length=512), nullable=False),
        sa.Column("startup_id", postgresql.UUID(as_uuid=True), nullable=True),
        sa.Column("investor_id", postgresql.UUID(as_uuid=True), nullable=True),
        sa.Column("status", sa.String(length=50), nullable=False),
        sa.Column("source", sa.String(length=100), nullable=False),
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.ForeignKeyConstraint(
            ["investor_id"],
            ["investors.id"],
            name=op.f("fk_discovered_domains_investor_id_investors"),
        ),
        sa.ForeignKeyConstraint(
            ["startup_id"],
            ["startups.id"],
            name=op.f("fk_discovered_domains_startup_id_startups"),
        ),
        sa.PrimaryKeyConstraint("id", name=op.f("pk_discovered_domains")),
        sa.UniqueConstraint("domain", name="uq_discovered_domain"),
    )
    op.create_index(
        op.f("ix_discovered_domains_domain"),
        "discovered_domains",
        ["domain"],
        unique=False,
    )

    op.create_table(
        "funds",
        sa.Column("investor_id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("name", sa.String(length=255), nullable=False),
        sa.Column("size", sa.Float(), nullable=True),
        sa.Column("currency", sa.String(length=8), nullable=False),
        sa.Column("vintage_year", sa.Integer(), nullable=True),
        sa.Column("focus", sa.Text(), nullable=True),
        sa.Column("source_url", sa.String(length=1024), nullable=True),
        sa.Column("confidence_score", sa.Float(), nullable=False),
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.ForeignKeyConstraint(
            ["investor_id"],
            ["investors.id"],
            name=op.f("fk_funds_investor_id_investors"),
        ),
        sa.PrimaryKeyConstraint("id", name=op.f("pk_funds")),
    )
    op.create_index(op.f("ix_funds_investor_id"), "funds", ["investor_id"], unique=False)

    op.create_table(
        "partners",
        sa.Column("investor_id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("name", sa.String(length=255), nullable=False),
        sa.Column("title", sa.String(length=255), nullable=True),
        sa.Column("bio", sa.Text(), nullable=True),
        sa.Column("email", sa.String(length=255), nullable=True),
        sa.Column("linkedin_url", sa.String(length=512), nullable=True),
        sa.Column("focus_areas", postgresql.ARRAY(sa.String()), nullable=False),
        sa.Column("source_url", sa.String(length=1024), nullable=True),
        sa.Column("confidence_score", sa.Float(), nullable=False),
        sa.Column("embedding", Vector(768), nullable=True),
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.ForeignKeyConstraint(
            ["investor_id"],
            ["investors.id"],
            name=op.f("fk_partners_investor_id_investors"),
        ),
        sa.PrimaryKeyConstraint("id", name=op.f("pk_partners")),
    )
    op.create_index(op.f("ix_partners_investor_id"), "partners", ["investor_id"], unique=False)
    op.create_index(op.f("ix_partners_name"), "partners", ["name"], unique=False)

    op.create_table(
        "portfolio_companies",
        sa.Column("investor_id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("name", sa.String(length=255), nullable=False),
        sa.Column("website", sa.String(length=512), nullable=True),
        sa.Column("sector", sa.String(length=255), nullable=True),
        sa.Column("stage_at_investment", sa.String(length=100), nullable=True),
        sa.Column("description", sa.Text(), nullable=True),
        sa.Column("investment_date", sa.String(length=50), nullable=True),
        sa.Column("source_url", sa.String(length=1024), nullable=True),
        sa.Column("confidence_score", sa.Float(), nullable=False),
        sa.Column("embedding", Vector(768), nullable=True),
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.ForeignKeyConstraint(
            ["investor_id"],
            ["investors.id"],
            name=op.f("fk_portfolio_companies_investor_id_investors"),
        ),
        sa.PrimaryKeyConstraint("id", name=op.f("pk_portfolio_companies")),
        sa.UniqueConstraint(
            "investor_id",
            "name",
            name="uq_portfolio_investor_name",
        ),
    )
    op.create_index(
        op.f("ix_portfolio_companies_investor_id"),
        "portfolio_companies",
        ["investor_id"],
        unique=False,
    )
    op.create_index(
        op.f("ix_portfolio_companies_name"),
        "portfolio_companies",
        ["name"],
        unique=False,
    )

    op.create_table(
        "investor_matches",
        sa.Column("startup_id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("investor_id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("score", sa.Float(), nullable=False),
        sa.Column("score_breakdown", postgresql.JSONB(astext_type=sa.Text()), nullable=False),
        sa.Column("reasoning", sa.Text(), nullable=True),
        sa.Column("strengths", postgresql.ARRAY(sa.String()), nullable=False),
        sa.Column("weaknesses", postgresql.ARRAY(sa.String()), nullable=False),
        sa.Column("recommendations", postgresql.ARRAY(sa.String()), nullable=False),
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.ForeignKeyConstraint(
            ["investor_id"],
            ["investors.id"],
            name=op.f("fk_investor_matches_investor_id_investors"),
        ),
        sa.ForeignKeyConstraint(
            ["startup_id"],
            ["startups.id"],
            name=op.f("fk_investor_matches_startup_id_startups"),
        ),
        sa.PrimaryKeyConstraint("id", name=op.f("pk_investor_matches")),
        sa.UniqueConstraint(
            "startup_id",
            "investor_id",
            name="uq_startup_investor_match",
        ),
    )
    op.create_index(
        op.f("ix_investor_matches_investor_id"),
        "investor_matches",
        ["investor_id"],
        unique=False,
    )
    op.create_index(
        op.f("ix_investor_matches_startup_id"),
        "investor_matches",
        ["startup_id"],
        unique=False,
    )

    op.create_table(
        "pipeline_entries",
        sa.Column("startup_id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("investor_id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("status", pipeline_status, nullable=False),
        sa.Column("position", sa.Integer(), nullable=False),
        sa.Column("priority", sa.Integer(), nullable=False),
        sa.Column("next_follow_up_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.ForeignKeyConstraint(
            ["investor_id"],
            ["investors.id"],
            name=op.f("fk_pipeline_entries_investor_id_investors"),
        ),
        sa.ForeignKeyConstraint(
            ["startup_id"],
            ["startups.id"],
            name=op.f("fk_pipeline_entries_startup_id_startups"),
        ),
        sa.PrimaryKeyConstraint("id", name=op.f("pk_pipeline_entries")),
        sa.UniqueConstraint(
            "startup_id",
            "investor_id",
            name="uq_pipeline_startup_investor",
        ),
    )
    op.create_index(
        op.f("ix_pipeline_entries_investor_id"),
        "pipeline_entries",
        ["investor_id"],
        unique=False,
    )
    op.create_index(
        op.f("ix_pipeline_entries_startup_id"),
        "pipeline_entries",
        ["startup_id"],
        unique=False,
    )
    op.create_index(op.f("ix_pipeline_entries_status"), "pipeline_entries", ["status"], unique=False)

    op.create_table(
        "recommendations",
        sa.Column("startup_id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("category", sa.String(length=100), nullable=False),
        sa.Column("title", sa.String(length=512), nullable=False),
        sa.Column("explanation", sa.Text(), nullable=False),
        sa.Column("priority", sa.Float(), nullable=False),
        sa.Column("related_investor_id", postgresql.UUID(as_uuid=True), nullable=True),
        sa.Column("metadata", postgresql.JSONB(astext_type=sa.Text()), nullable=False),
        sa.Column("is_dismissed", sa.Boolean(), nullable=False),
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.ForeignKeyConstraint(
            ["related_investor_id"],
            ["investors.id"],
            name=op.f("fk_recommendations_related_investor_id_investors"),
        ),
        sa.ForeignKeyConstraint(
            ["startup_id"],
            ["startups.id"],
            name=op.f("fk_recommendations_startup_id_startups"),
        ),
        sa.PrimaryKeyConstraint("id", name=op.f("pk_recommendations")),
    )
    op.create_index(
        op.f("ix_recommendations_category"),
        "recommendations",
        ["category"],
        unique=False,
    )
    op.create_index(
        op.f("ix_recommendations_startup_id"),
        "recommendations",
        ["startup_id"],
        unique=False,
    )

    op.create_table(
        "outreach_messages",
        sa.Column("pipeline_entry_id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("user_id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("outreach_type", outreach_type, nullable=False),
        sa.Column("subject", sa.String(length=512), nullable=True),
        sa.Column("body", sa.Text(), nullable=False),
        sa.Column("edited_body", sa.Text(), nullable=True),
        sa.Column("citations", postgresql.ARRAY(sa.String()), nullable=False),
        sa.Column("is_sent", sa.Boolean(), nullable=False),
        sa.Column("sent_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.ForeignKeyConstraint(
            ["pipeline_entry_id"],
            ["pipeline_entries.id"],
            name=op.f("fk_outreach_messages_pipeline_entry_id_pipeline_entries"),
        ),
        sa.ForeignKeyConstraint(
            ["user_id"],
            ["users.id"],
            name=op.f("fk_outreach_messages_user_id_users"),
        ),
        sa.PrimaryKeyConstraint("id", name=op.f("pk_outreach_messages")),
    )
    op.create_index(
        op.f("ix_outreach_messages_pipeline_entry_id"),
        "outreach_messages",
        ["pipeline_entry_id"],
        unique=False,
    )

    op.create_table(
        "pipeline_activities",
        sa.Column("pipeline_entry_id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("user_id", postgresql.UUID(as_uuid=True), nullable=True),
        sa.Column("activity_type", activity_type, nullable=False),
        sa.Column("title", sa.String(length=255), nullable=False),
        sa.Column("body", sa.Text(), nullable=True),
        sa.Column("metadata", postgresql.JSONB(astext_type=sa.Text()), nullable=False),
        sa.Column("attachment_path", sa.String(length=1024), nullable=True),
        sa.Column("due_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("completed_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.ForeignKeyConstraint(
            ["pipeline_entry_id"],
            ["pipeline_entries.id"],
            name=op.f("fk_pipeline_activities_pipeline_entry_id_pipeline_entries"),
        ),
        sa.ForeignKeyConstraint(
            ["user_id"],
            ["users.id"],
            name=op.f("fk_pipeline_activities_user_id_users"),
        ),
        sa.PrimaryKeyConstraint("id", name=op.f("pk_pipeline_activities")),
    )
    op.create_index(
        op.f("ix_pipeline_activities_pipeline_entry_id"),
        "pipeline_activities",
        ["pipeline_entry_id"],
        unique=False,
    )

    op.create_table(
        "status_history",
        sa.Column("pipeline_entry_id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("from_status", sa.String(length=50), nullable=True),
        sa.Column("to_status", sa.String(length=50), nullable=False),
        sa.Column("changed_by", postgresql.UUID(as_uuid=True), nullable=True),
        sa.Column("note", sa.Text(), nullable=True),
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.ForeignKeyConstraint(
            ["changed_by"],
            ["users.id"],
            name=op.f("fk_status_history_changed_by_users"),
        ),
        sa.ForeignKeyConstraint(
            ["pipeline_entry_id"],
            ["pipeline_entries.id"],
            name=op.f("fk_status_history_pipeline_entry_id_pipeline_entries"),
        ),
        sa.PrimaryKeyConstraint("id", name=op.f("pk_status_history")),
    )
    op.create_index(
        op.f("ix_status_history_pipeline_entry_id"),
        "status_history",
        ["pipeline_entry_id"],
        unique=False,
    )


def downgrade() -> None:
    op.drop_table("status_history")
    op.drop_table("pipeline_activities")
    op.drop_table("outreach_messages")
    op.drop_table("recommendations")
    op.drop_table("pipeline_entries")
    op.drop_table("investor_matches")
    op.drop_table("portfolio_companies")
    op.drop_table("partners")
    op.drop_table("funds")
    op.drop_table("discovered_domains")
    op.drop_table("crawl_records")
    op.drop_table("startups")
    op.drop_table("jobs")
    op.drop_table("domain_blacklist")
    op.drop_table("audit_logs")
    op.drop_table("users")
    op.drop_table("stages")
    op.drop_table("sectors")
    op.drop_table("knowledge_edges")
    op.drop_table("investors")
    op.drop_table("countries")

    bind = op.get_bind()
    sa.Enum(name="job_status").drop(bind, checkfirst=True)
    sa.Enum(name="job_type").drop(bind, checkfirst=True)
    sa.Enum(name="outreach_type").drop(bind, checkfirst=True)
    sa.Enum(name="activity_type").drop(bind, checkfirst=True)
    sa.Enum(name="pipeline_status").drop(bind, checkfirst=True)
    sa.Enum(name="investor_type").drop(bind, checkfirst=True)
    sa.Enum(name="startup_stage").drop(bind, checkfirst=True)
    sa.Enum(name="user_role").drop(bind, checkfirst=True)
    op.execute("DROP EXTENSION IF EXISTS vector")
