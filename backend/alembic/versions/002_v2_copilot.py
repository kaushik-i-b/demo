"""V2 fundraising copilot tables.

Revision ID: 002_v2_copilot
Revises: 001_initial_schema
Create Date: 2026-07-28 06:50:00

"""

from __future__ import annotations

from alembic import op
import sqlalchemy as sa
from sqlalchemy.dialects import postgresql

revision = "002_v2_copilot"
down_revision = "001_initial_schema"
branch_labels = None
depends_on = None


def upgrade() -> None:
    sourcing_job_status = postgresql.ENUM(
        "DRAFT",
        "WAITING_APPROVAL",
        "QUEUED",
        "DISCOVERING",
        "CRAWLING",
        "EXTRACTING",
        "VERIFYING",
        "MATCHING",
        "PAUSED",
        "COMPLETED",
        "FAILED",
        "CANCELLED",
        name="sourcing_job_status",
        create_type=False,
    )
    sourcing_result_action = postgresql.ENUM(
        "NONE",
        "SHORTLISTED",
        "EXCLUDED",
        name="sourcing_result_action",
        create_type=False,
    )
    reply_classification = postgresql.ENUM(
        "INTERESTED",
        "MEETING",
        "NEED_MORE_INFO",
        "REJECTED",
        "REFERRAL",
        "FOLLOW_LATER",
        "UNKNOWN",
        name="reply_classification",
        create_type=False,
    )
    sourcing_job_status.create(op.get_bind(), checkfirst=True)
    sourcing_result_action.create(op.get_bind(), checkfirst=True)
    reply_classification.create(op.get_bind(), checkfirst=True)

    op.create_table(
        "investor_search_profiles",
        sa.Column("id", postgresql.UUID(as_uuid=True), primary_key=True),
        sa.Column("startup_id", postgresql.UUID(as_uuid=True), sa.ForeignKey("startups.id"), nullable=False),
        sa.Column("owner_id", postgresql.UUID(as_uuid=True), sa.ForeignKey("users.id"), nullable=False),
        sa.Column("name", sa.String(255), nullable=False),
        sa.Column("investor_types", postgresql.ARRAY(sa.String()), nullable=False, server_default="{}"),
        sa.Column("funding_stages", postgresql.ARRAY(sa.String()), nullable=False, server_default="{}"),
        sa.Column("geographies", postgresql.ARRAY(sa.String()), nullable=False, server_default="{}"),
        sa.Column("sectors", postgresql.ARRAY(sa.String()), nullable=False, server_default="{}"),
        sa.Column("cheque_size_min", sa.Float(), nullable=True),
        sa.Column("cheque_size_max", sa.Float(), nullable=True),
        sa.Column("recent_activity_days", sa.Integer(), nullable=True),
        sa.Column("accept_cold_applications", sa.Boolean(), nullable=True),
        sa.Column("lead_investor", sa.Boolean(), nullable=True),
        sa.Column("follow_on_investor", sa.Boolean(), nullable=True),
        sa.Column("portfolio_similarity", sa.Text(), nullable=True),
        sa.Column("preferred_thesis", sa.Text(), nullable=True),
        sa.Column("keywords", postgresql.ARRAY(sa.String()), nullable=False, server_default="{}"),
        sa.Column("exclude_keywords", postgresql.ARRAY(sa.String()), nullable=False, server_default="{}"),
        sa.Column("exclude_domains", postgresql.ARRAY(sa.String()), nullable=False, server_default="{}"),
        sa.Column("max_crawl_depth", sa.Integer(), nullable=False, server_default="2"),
        sa.Column("max_domains", sa.Integer(), nullable=False, server_default="50"),
        sa.Column("is_active", sa.Boolean(), nullable=False, server_default=sa.text("true")),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False, server_default=sa.text("now()")),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False, server_default=sa.text("now()")),
    )
    op.create_index("ix_investor_search_profiles_startup_id", "investor_search_profiles", ["startup_id"])
    op.create_index("ix_investor_search_profiles_owner_id", "investor_search_profiles", ["owner_id"])

    op.create_table(
        "sourcing_jobs",
        sa.Column("id", postgresql.UUID(as_uuid=True), primary_key=True),
        sa.Column("startup_id", postgresql.UUID(as_uuid=True), sa.ForeignKey("startups.id"), nullable=False),
        sa.Column("search_profile_id", postgresql.UUID(as_uuid=True), sa.ForeignKey("investor_search_profiles.id"), nullable=False),
        sa.Column("created_by", postgresql.UUID(as_uuid=True), sa.ForeignKey("users.id"), nullable=False),
        sa.Column("status", sourcing_job_status, nullable=False, server_default="DRAFT"),
        sa.Column("plan", postgresql.JSONB(), nullable=False, server_default=sa.text("'{}'::jsonb")),
        sa.Column("progress", postgresql.JSONB(), nullable=False, server_default=sa.text("'{}'::jsonb")),
        sa.Column("current_phase", sa.String(50), nullable=True),
        sa.Column("current_website", sa.String(512), nullable=True),
        sa.Column("current_task", sa.Text(), nullable=True),
        sa.Column("domains_found", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("domains_crawled", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("profiles_created", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("profiles_verified", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("matches_created", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("error_message", sa.Text(), nullable=True),
        sa.Column("approved_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("started_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("completed_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("paused_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False, server_default=sa.text("now()")),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False, server_default=sa.text("now()")),
    )
    op.create_index("ix_sourcing_jobs_startup_id", "sourcing_jobs", ["startup_id"])
    op.create_index("ix_sourcing_jobs_search_profile_id", "sourcing_jobs", ["search_profile_id"])
    op.create_index("ix_sourcing_jobs_created_by", "sourcing_jobs", ["created_by"])
    op.create_index("ix_sourcing_jobs_status", "sourcing_jobs", ["status"])

    op.create_table(
        "sourcing_job_events",
        sa.Column("id", postgresql.UUID(as_uuid=True), primary_key=True),
        sa.Column("job_id", postgresql.UUID(as_uuid=True), sa.ForeignKey("sourcing_jobs.id"), nullable=False),
        sa.Column("phase", sa.String(50), nullable=False),
        sa.Column("message", sa.Text(), nullable=False),
        sa.Column("details", postgresql.JSONB(), nullable=False, server_default=sa.text("'{}'::jsonb")),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False, server_default=sa.text("now()")),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False, server_default=sa.text("now()")),
    )
    op.create_index("ix_sourcing_job_events_job_id", "sourcing_job_events", ["job_id"])

    op.create_table(
        "sourcing_results",
        sa.Column("id", postgresql.UUID(as_uuid=True), primary_key=True),
        sa.Column("job_id", postgresql.UUID(as_uuid=True), sa.ForeignKey("sourcing_jobs.id"), nullable=False),
        sa.Column("investor_id", postgresql.UUID(as_uuid=True), sa.ForeignKey("investors.id"), nullable=False),
        sa.Column("match_id", postgresql.UUID(as_uuid=True), sa.ForeignKey("investor_matches.id"), nullable=True),
        sa.Column("match_score", sa.Float(), nullable=False, server_default="0"),
        sa.Column("confidence", sa.Float(), nullable=False, server_default="0"),
        sa.Column("verification_status", sa.String(50), nullable=False, server_default="verified"),
        sa.Column("reason", sa.Text(), nullable=True),
        sa.Column("evidence", postgresql.JSONB(), nullable=False, server_default=sa.text("'{}'::jsonb")),
        sa.Column("source_urls", postgresql.ARRAY(sa.String()), nullable=False, server_default="{}"),
        sa.Column("strengths", postgresql.ARRAY(sa.String()), nullable=False, server_default="{}"),
        sa.Column("weaknesses", postgresql.ARRAY(sa.String()), nullable=False, server_default="{}"),
        sa.Column("missing_information", postgresql.ARRAY(sa.String()), nullable=False, server_default="{}"),
        sa.Column("action", sourcing_result_action, nullable=False, server_default="NONE"),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False, server_default=sa.text("now()")),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False, server_default=sa.text("now()")),
        sa.UniqueConstraint("job_id", "investor_id", name="uq_sourcing_result_job_investor"),
    )
    op.create_index("ix_sourcing_results_job_id", "sourcing_results", ["job_id"])
    op.create_index("ix_sourcing_results_investor_id", "sourcing_results", ["investor_id"])

    op.create_table(
        "gmail_connections",
        sa.Column("id", postgresql.UUID(as_uuid=True), primary_key=True),
        sa.Column("user_id", postgresql.UUID(as_uuid=True), sa.ForeignKey("users.id"), nullable=False),
        sa.Column("email", sa.String(255), nullable=False),
        sa.Column("access_token_encrypted", sa.Text(), nullable=False),
        sa.Column("refresh_token_encrypted", sa.Text(), nullable=True),
        sa.Column("token_expiry", sa.DateTime(timezone=True), nullable=True),
        sa.Column("scopes", postgresql.ARRAY(sa.String()), nullable=False, server_default="{}"),
        sa.Column("is_active", sa.Boolean(), nullable=False, server_default=sa.text("true")),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False, server_default=sa.text("now()")),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False, server_default=sa.text("now()")),
        sa.UniqueConstraint("user_id", name="uq_gmail_connection_user"),
    )
    op.create_index("ix_gmail_connections_user_id", "gmail_connections", ["user_id"])

    op.create_table(
        "email_drafts",
        sa.Column("id", postgresql.UUID(as_uuid=True), primary_key=True),
        sa.Column("user_id", postgresql.UUID(as_uuid=True), sa.ForeignKey("users.id"), nullable=False),
        sa.Column("pipeline_entry_id", postgresql.UUID(as_uuid=True), sa.ForeignKey("pipeline_entries.id"), nullable=True),
        sa.Column("outreach_message_id", postgresql.UUID(as_uuid=True), sa.ForeignKey("outreach_messages.id"), nullable=True),
        sa.Column("to_email", sa.String(255), nullable=False),
        sa.Column("subject", sa.String(512), nullable=False),
        sa.Column("body", sa.Text(), nullable=False),
        sa.Column("gmail_draft_id", sa.String(255), nullable=True),
        sa.Column("gmail_message_id", sa.String(255), nullable=True),
        sa.Column("status", sa.String(50), nullable=False, server_default="draft"),
        sa.Column("sent_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False, server_default=sa.text("now()")),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False, server_default=sa.text("now()")),
    )
    op.create_index("ix_email_drafts_user_id", "email_drafts", ["user_id"])

    op.create_table(
        "smart_replies",
        sa.Column("id", postgresql.UUID(as_uuid=True), primary_key=True),
        sa.Column("user_id", postgresql.UUID(as_uuid=True), sa.ForeignKey("users.id"), nullable=False),
        sa.Column("pipeline_entry_id", postgresql.UUID(as_uuid=True), sa.ForeignKey("pipeline_entries.id"), nullable=True),
        sa.Column("inbound_message_id", sa.String(255), nullable=True),
        sa.Column("inbound_snippet", sa.Text(), nullable=False),
        sa.Column("classification", reply_classification, nullable=False, server_default="UNKNOWN"),
        sa.Column("suggested_reply", sa.Text(), nullable=False),
        sa.Column("edited_reply", sa.Text(), nullable=True),
        sa.Column("suggested_attachments", postgresql.ARRAY(sa.String()), nullable=False, server_default="{}"),
        sa.Column("suggested_pipeline_status", sa.String(50), nullable=True),
        sa.Column("evidence", postgresql.JSONB(), nullable=False, server_default=sa.text("'{}'::jsonb")),
        sa.Column("status", sa.String(50), nullable=False, server_default="pending"),
        sa.Column("sent_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False, server_default=sa.text("now()")),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False, server_default=sa.text("now()")),
    )
    op.create_index("ix_smart_replies_user_id", "smart_replies", ["user_id"])


def downgrade() -> None:
    op.drop_table("smart_replies")
    op.drop_table("email_drafts")
    op.drop_table("gmail_connections")
    op.drop_table("sourcing_results")
    op.drop_table("sourcing_job_events")
    op.drop_table("sourcing_jobs")
    op.drop_table("investor_search_profiles")
    sa.Enum(name="reply_classification").drop(op.get_bind(), checkfirst=True)
    sa.Enum(name="sourcing_result_action").drop(op.get_bind(), checkfirst=True)
    sa.Enum(name="sourcing_job_status").drop(op.get_bind(), checkfirst=True)
