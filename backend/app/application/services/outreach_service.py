"""AI-assisted editable outreach generation."""

from __future__ import annotations

from datetime import datetime, timezone
from uuid import UUID

from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import selectinload

from app.application.dto.outreach import OutreachGenerateRequest, OutreachUpdate
from app.application.services.matching_service import MatchingService
from app.application.services.startup_service import StartupService
from app.core.exceptions import NotFoundError
from app.infrastructure.ai.ollama_client import get_ollama_client
from app.infrastructure.ai.prompts import OUTREACH_SYSTEM, outreach_prompt
from app.infrastructure.database.models import (
    Investor,
    OutreachMessage,
    Partner,
    PipelineEntry,
    User,
)
from app.infrastructure.repositories.pipeline_repo import OutreachRepository


class OutreachService:
    def __init__(self, session: AsyncSession) -> None:
        self.session = session
        self.outreach = OutreachRepository(session)
        self.ollama = get_ollama_client()

    async def generate(
        self,
        payload: OutreachGenerateRequest,
        *,
        user: User,
    ) -> OutreachMessage:
        entry = await self._load_entry(payload.pipeline_entry_id)
        partner = await self._load_partner(payload.partner_id) if payload.partner_id else None
        startup_profile = StartupService.to_profile_dict(entry.startup)
        investor_profile = MatchingService._investor_profile(entry.investor)
        partner_profile = (
            {
                "name": partner.name,
                "title": partner.title,
                "bio": partner.bio,
                "focus_areas": partner.focus_areas,
                "source_url": partner.source_url,
            }
            if partner
            else None
        )
        fallback = self._fallback_message(
            payload.outreach_type.value,
            startup_profile,
            investor_profile,
        )
        generated = await self.ollama.chat_json_safe(
            outreach_prompt(
                payload.outreach_type.value,
                startup_profile,
                investor_profile,
                partner_profile,
            )
            + f"\nTone: {payload.tone}",
            system=OUTREACH_SYSTEM,
            temperature=0.2,
            fallback=fallback,
        )
        return await self.outreach.create(
            {
                "pipeline_entry_id": entry.id,
                "user_id": user.id,
                "outreach_type": payload.outreach_type,
                "subject": generated.get("subject"),
                "body": generated.get("body") or fallback["body"],
                "citations": generated.get("citations") or [],
            }
        )

    async def list_for_entry(self, entry_id: UUID) -> list[OutreachMessage]:
        return await self.outreach.list_for_entry(entry_id)

    async def update(self, message_id: UUID, payload: OutreachUpdate) -> OutreachMessage:
        message = await self.outreach.get(message_id)
        if message is None:
            raise NotFoundError("Outreach message not found")
        data = payload.model_dump(exclude_unset=True)
        if data.get("is_sent") and not message.sent_at:
            data["sent_at"] = datetime.now(timezone.utc)
        return await self.outreach.update(message, data)

    async def _load_entry(self, entry_id: UUID) -> PipelineEntry:
        stmt = (
            select(PipelineEntry)
            .where(PipelineEntry.id == entry_id)
            .options(
                selectinload(PipelineEntry.startup),
                selectinload(PipelineEntry.investor).selectinload(
                    Investor.portfolio_companies
                ),
            )
        )
        entry = (await self.session.execute(stmt)).scalars().first()
        if entry is None:
            raise NotFoundError("Pipeline entry not found")
        return entry

    async def _load_partner(self, partner_id: UUID) -> Partner:
        partner = await self.session.get(Partner, partner_id)
        if partner is None:
            raise NotFoundError("Partner not found")
        return partner

    @staticmethod
    def _fallback_message(
        outreach_type: str,
        startup: dict,
        investor: dict,
    ) -> dict:
        subject = f"{startup['name']} x {investor['name']}"
        body = (
            f"Hi {investor['name']} team,\n\n"
            f"I am reaching out about {startup['name']}. "
            f"{startup.get('product_description') or ''}\n\n"
            "Based on your publicly available investment focus, I thought there "
            "may be a relevant fit. I would be grateful to share more if this "
            "is aligned with your current mandate.\n\n"
            "Best,\n"
            f"{startup.get('founder') or 'Founder'}"
        )
        return {"subject": subject, "body": body, "citations": [], "assumptions": []}
