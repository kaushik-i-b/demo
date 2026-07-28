"""DTOs for Gmail OAuth, drafts, and smart replies."""

from __future__ import annotations

from datetime import datetime
from uuid import UUID

from pydantic import BaseModel, EmailStr, Field, model_validator

from app.application.dto.common import ORMModel
from app.infrastructure.database.models import ReplyClassification


class GmailAuthorizationUrl(BaseModel):
    authorization_url: str
    authorize_url: str | None = None
    state: str
    scopes: list[str]

    @model_validator(mode="after")
    def fill_authorize_url_alias(self) -> "GmailAuthorizationUrl":
        if not self.authorize_url:
            self.authorize_url = self.authorization_url
        return self


class GmailExchangeCodeRequest(BaseModel):
    code: str = Field(min_length=1)
    state: str | None = None


class GmailConnectionStatus(BaseModel):
    connected: bool
    configured: bool = True
    demo_mode: bool = False
    email: EmailStr | None = None
    scopes: list[str] = Field(default_factory=list)
    token_expiry: datetime | None = None
    message: str | None = None
    redirect_uri: str | None = None


class GmailConnectionRead(ORMModel):
    id: UUID
    user_id: UUID
    email: EmailStr
    token_expiry: datetime | None = None
    scopes: list[str]
    is_active: bool
    created_at: datetime
    updated_at: datetime


class EmailDraftCreate(BaseModel):
    to_email: EmailStr
    subject: str = Field(min_length=1, max_length=512)
    body: str = Field(min_length=1)
    pipeline_entry_id: UUID | None = None
    outreach_message_id: UUID | None = None
    create_in_gmail: bool = True


class EmailDraftUpdate(BaseModel):
    to_email: EmailStr | None = None
    subject: str | None = Field(default=None, min_length=1, max_length=512)
    body: str | None = Field(default=None, min_length=1)


class EmailDraftRead(ORMModel):
    id: UUID
    user_id: UUID
    pipeline_entry_id: UUID | None = None
    outreach_message_id: UUID | None = None
    to_email: EmailStr
    subject: str
    body: str
    gmail_draft_id: str | None = None
    gmail_message_id: str | None = None
    status: str
    sent_at: datetime | None = None
    created_at: datetime
    updated_at: datetime


class SmartReplyCreate(BaseModel):
    inbound_snippet: str = Field(min_length=1)
    pipeline_entry_id: UUID | None = None
    inbound_message_id: str | None = Field(default=None, max_length=255)


class SmartReplyUpdate(BaseModel):
    edited_reply: str | None = None
    status: str | None = Field(default=None, max_length=50)


class SmartReplyRead(ORMModel):
    id: UUID
    user_id: UUID
    pipeline_entry_id: UUID | None = None
    inbound_message_id: str | None = None
    inbound_snippet: str
    classification: ReplyClassification
    suggested_reply: str
    edited_reply: str | None = None
    suggested_attachments: list[str]
    suggested_pipeline_status: str | None = None
    evidence: dict
    status: str
    sent_at: datetime | None = None
    created_at: datetime
    updated_at: datetime
