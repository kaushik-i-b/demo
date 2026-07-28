"""Smart reply classification and suggestion service."""

from __future__ import annotations

from uuid import UUID

from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import selectinload

from app.application.dto.gmail import SmartReplyCreate, SmartReplyUpdate
from app.core.exceptions import ForbiddenError, NotFoundError, ValidationAppError
from app.infrastructure.ai.ollama_client import get_ollama_client
from app.infrastructure.database.models import (
    PipelineEntry,
    ReplyClassification,
    SmartReply,
    Startup,
    User,
    UserRole,
)
from app.infrastructure.repositories.base import AsyncRepository


class SmartReplyService:
    def __init__(self, session: AsyncSession) -> None:
        self.session = session
        self.repo = AsyncRepository[SmartReply](session, SmartReply)
        self.ollama = get_ollama_client()

    async def create(self, user: User, payload: SmartReplyCreate) -> SmartReply:
        entry = None
        if payload.pipeline_entry_id:
            entry = await self._entry_for_user(user, payload.pipeline_entry_id)
        fallback = self._rules_suggestion(payload.inbound_snippet)
        generated = await self.ollama.chat_json_safe(
            self._prompt(payload.inbound_snippet, entry),
            system=(
                "Classify investor replies and suggest concise founder responses. "
                "Do not claim facts that are not present in the inbound text."
            ),
            temperature=0.1,
            fallback=fallback,
        )
        classification = self._classification(generated.get("classification"))
        reply = SmartReply(
            user_id=user.id,
            pipeline_entry_id=payload.pipeline_entry_id,
            inbound_message_id=payload.inbound_message_id,
            inbound_snippet=payload.inbound_snippet,
            classification=classification,
            suggested_reply=generated.get("suggested_reply") or fallback["suggested_reply"],
            suggested_attachments=generated.get("suggested_attachments") or [],
            suggested_pipeline_status=(
                generated.get("suggested_pipeline_status")
                or fallback.get("suggested_pipeline_status")
            ),
            evidence={
                "source": "ollama_or_rules",
                "classification_reason": generated.get("reason")
                or fallback.get("reason")
                or "rules fallback",
            },
            status="pending",
        )
        self.session.add(reply)
        await self.session.flush()
        await self.session.refresh(reply)
        return reply

    async def list_for_user(
        self,
        user: User,
        *,
        status: str | None = None,
    ) -> list[SmartReply]:
        stmt = select(SmartReply).where(SmartReply.user_id == user.id)
        if status:
            stmt = stmt.where(SmartReply.status == status)
        stmt = stmt.order_by(SmartReply.created_at.desc())
        return list((await self.session.execute(stmt)).scalars().all())

    async def get_for_user(self, user: User, reply_id: UUID) -> SmartReply:
        reply = await self.repo.get(reply_id)
        if reply is None:
            raise NotFoundError("Smart reply not found")
        if user.role != UserRole.ADMIN and reply.user_id != user.id:
            raise ForbiddenError("You do not have access to this smart reply")
        return reply

    async def update(
        self,
        user: User,
        reply_id: UUID,
        payload: SmartReplyUpdate,
    ) -> SmartReply:
        reply = await self.get_for_user(user, reply_id)
        data = payload.model_dump(exclude_unset=True)
        if "status" in data and data["status"] not in {"pending", "approved", "dismissed"}:
            raise ValidationAppError("status must be pending, approved, or dismissed")
        return await self.repo.update(reply, data)

    async def _entry_for_user(self, user: User, entry_id: UUID) -> PipelineEntry:
        stmt = (
            select(PipelineEntry)
            .where(PipelineEntry.id == entry_id)
            .options(selectinload(PipelineEntry.startup), selectinload(PipelineEntry.investor))
        )
        entry = (await self.session.execute(stmt)).scalars().first()
        if entry is None:
            raise NotFoundError("Pipeline entry not found")
        startup = entry.startup
        if user.role != UserRole.ADMIN and isinstance(startup, Startup) and startup.owner_id != user.id:
            raise ForbiddenError("You do not have access to this pipeline entry")
        return entry

    @classmethod
    def _rules_suggestion(cls, snippet: str) -> dict:
        lower = snippet.lower()
        if any(term in lower for term in ("meet", "calendar", "call", "schedule")):
            return {
                "classification": ReplyClassification.MEETING.value,
                "suggested_reply": (
                    "Thanks for the note. I would be happy to find time for a call. "
                    "Please share a few windows that work for you, or I can send times."
                ),
                "suggested_attachments": [],
                "suggested_pipeline_status": "meeting_scheduled",
                "reason": "meeting intent terms found",
            }
        if any(term in lower for term in ("interested", "sounds good", "learn more")):
            return {
                "classification": ReplyClassification.INTERESTED.value,
                "suggested_reply": (
                    "Thanks for your interest. I would be glad to share more context "
                    "and answer any questions about the business."
                ),
                "suggested_attachments": ["pitch_deck"],
                "suggested_pipeline_status": "contacted",
                "reason": "positive interest terms found",
            }
        if any(term in lower for term in ("not a fit", "pass", "decline", "no thanks")):
            return {
                "classification": ReplyClassification.REJECTED.value,
                "suggested_reply": (
                    "Thank you for taking a look and for the quick response. "
                    "I appreciate the consideration."
                ),
                "suggested_attachments": [],
                "suggested_pipeline_status": "rejected",
                "reason": "rejection terms found",
            }
        if any(term in lower for term in ("later", "next quarter", "circle back", "follow up")):
            return {
                "classification": ReplyClassification.FOLLOW_LATER.value,
                "suggested_reply": (
                    "Thanks for the guidance. I will follow up closer to that timing "
                    "with an update on our progress."
                ),
                "suggested_attachments": [],
                "suggested_pipeline_status": "contacted",
                "reason": "follow-later terms found",
            }
        if any(term in lower for term in ("intro", "refer", "colleague", "partner")):
            return {
                "classification": ReplyClassification.REFERRAL.value,
                "suggested_reply": (
                    "Thank you for offering to point me in the right direction. "
                    "I would appreciate the introduction."
                ),
                "suggested_attachments": [],
                "suggested_pipeline_status": "contacted",
                "reason": "referral terms found",
            }
        if any(term in lower for term in ("deck", "more info", "details", "metrics")):
            return {
                "classification": ReplyClassification.NEED_MORE_INFO.value,
                "suggested_reply": (
                    "Thanks for the reply. I can share the additional context and "
                    "materials you requested."
                ),
                "suggested_attachments": ["pitch_deck"],
                "suggested_pipeline_status": "contacted",
                "reason": "information request terms found",
            }
        return {
            "classification": ReplyClassification.UNKNOWN.value,
            "suggested_reply": (
                "Thanks for getting back to me. I appreciate the response and am "
                "happy to provide any helpful context."
            ),
            "suggested_attachments": [],
            "suggested_pipeline_status": None,
            "reason": "no specific intent matched",
        }

    @staticmethod
    def _classification(value: object) -> ReplyClassification:
        if isinstance(value, ReplyClassification):
            return value
        normalized = str(value or ReplyClassification.UNKNOWN.value).lower()
        for classification in ReplyClassification:
            if classification.value == normalized:
                return classification
        return ReplyClassification.UNKNOWN

    @staticmethod
    def _prompt(snippet: str, entry: PipelineEntry | None) -> str:
        context = ""
        if entry is not None:
            context = (
                f"\nInvestor: {entry.investor.name if entry.investor else 'unknown'}"
                f"\nStartup: {entry.startup.name if entry.startup else 'unknown'}"
            )
        return (
            "Classify this inbound investor email and propose a reply as JSON with "
            "classification, suggested_reply, suggested_attachments, "
            f"suggested_pipeline_status, and reason.{context}\nInbound:\n{snippet}"
        )
