"""Outreach DTOs."""

from __future__ import annotations

from datetime import datetime
from uuid import UUID

from pydantic import BaseModel, Field

from app.application.dto.common import ORMModel
from app.infrastructure.database.models import OutreachType


class OutreachGenerateRequest(BaseModel):
    pipeline_entry_id: UUID
    outreach_type: OutreachType = OutreachType.COLD_EMAIL
    partner_id: UUID | None = None
    tone: str = Field(default="concise and warm", max_length=100)


class OutreachUpdate(BaseModel):
    subject: str | None = Field(default=None, max_length=512)
    edited_body: str | None = None
    is_sent: bool | None = None


class OutreachRead(ORMModel):
    id: UUID
    pipeline_entry_id: UUID
    user_id: UUID
    outreach_type: OutreachType
    subject: str | None = None
    body: str
    edited_body: str | None = None
    citations: list[str]
    is_sent: bool
    sent_at: datetime | None = None
    created_at: datetime
    updated_at: datetime
