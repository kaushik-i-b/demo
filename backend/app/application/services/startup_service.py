"""Startup CRUD and AI summarization service."""

from __future__ import annotations

from uuid import UUID

from sqlalchemy.ext.asyncio import AsyncSession

from app.application.dto.common import Page, PaginationParams
from app.application.dto.startup import StartupCreate, StartupRead, StartupUpdate
from app.core.exceptions import ForbiddenError, NotFoundError
from app.infrastructure.ai.ollama_client import get_ollama_client
from app.infrastructure.ai.prompts import STARTUP_SUMMARY_SYSTEM, startup_summary_prompt
from app.infrastructure.database.models import Startup, User, UserRole
from app.infrastructure.repositories.startup_repo import StartupRepository


class StartupService:
    def __init__(self, session: AsyncSession) -> None:
        self.session = session
        self.repo = StartupRepository(session)
        self.ollama = get_ollama_client()

    async def create(self, owner: User, payload: StartupCreate) -> Startup:
        data = payload.model_dump()
        data["owner_id"] = owner.id
        data["embedding"] = await self._embed_startup_data(data)
        return await self.repo.create(data)

    async def list_for_user(
        self,
        user: User,
        pagination: PaginationParams,
        *,
        search: str | None = None,
    ) -> Page[StartupRead]:
        if user.role == UserRole.ADMIN:
            rows, total = await self.repo.list_all(
                offset=pagination.offset,
                limit=pagination.limit,
            )
        else:
            rows, total = await self.repo.list_for_owner(
                user.id,
                offset=pagination.offset,
                limit=pagination.limit,
                search=search,
            )
        return Page(
            items=[StartupRead.model_validate(row) for row in rows],
            total=total,
            page=pagination.page,
            page_size=pagination.page_size,
        )

    async def get_for_user(self, user: User, startup_id: UUID) -> Startup:
        startup = await self.repo.get(startup_id)
        if startup is None:
            raise NotFoundError("Startup not found")
        if user.role != UserRole.ADMIN and startup.owner_id != user.id:
            raise ForbiddenError("You do not have access to this startup")
        return startup

    async def update(
        self,
        user: User,
        startup_id: UUID,
        payload: StartupUpdate,
    ) -> Startup:
        startup = await self.get_for_user(user, startup_id)
        data = payload.model_dump(exclude_unset=True)
        if data:
            merged = {**self.to_profile_dict(startup), **data}
            data["embedding"] = await self._embed_startup_data(merged)
        return await self.repo.update(startup, data)

    async def delete(self, user: User, startup_id: UUID) -> None:
        startup = await self.get_for_user(user, startup_id)
        await self.repo.delete(startup)

    async def upload_document(
        self,
        user: User,
        startup_id: UUID,
        *,
        kind: str,
        file,
    ) -> Startup:
        """Attach pitch deck or one-pager upload to a startup profile."""
        from app.infrastructure.storage import save_upload

        if kind not in {"pitch_deck", "one_pager"}:
            from app.core.exceptions import ValidationAppError

            raise ValidationAppError("kind must be pitch_deck or one_pager")

        startup = await self.get_for_user(user, startup_id)
        relative = await save_upload(file, subdirectory=f"startups/{startup_id}")
        if kind == "pitch_deck":
            startup.pitch_deck_path = relative
        else:
            startup.one_pager_path = relative
        await self.session.flush()
        await self.session.refresh(startup)
        return startup

    async def summarize(
        self,
        user: User,
        startup_id: UUID,
        *,
        refresh_embedding: bool = True,
    ) -> dict:
        startup = await self.get_for_user(user, startup_id)
        profile = self.to_profile_dict(startup)
        fallback = self._rules_summary(profile)
        summary = await self.ollama.chat_json_safe(
            startup_summary_prompt(profile),
            system=STARTUP_SUMMARY_SYSTEM,
            temperature=0.1,
            fallback=fallback,
        )
        startup.ai_summary = summary
        if refresh_embedding:
            startup.embedding = await self._embed_startup(startup)
        await self.session.flush()
        await self.session.refresh(startup)
        return summary

    async def _embed_startup(self, startup: Startup) -> list[float]:
        return await self._embed_startup_data(self.to_profile_dict(startup))

    async def _embed_startup_data(self, data: dict) -> list[float] | None:
        text = " ".join(
            str(data.get(key) or "")
            for key in (
                "name",
                "product_description",
                "stage",
                "geography",
                "sectors",
                "business_model",
                "traction",
                "team",
            )
        )
        return await self.ollama.embed_safe(text)

    @staticmethod
    def to_profile_dict(startup: Startup) -> dict:
        return {
            "id": str(startup.id),
            "name": startup.name,
            "founder": startup.founder,
            "website": startup.website,
            "product_description": startup.product_description,
            "stage": startup.stage.value if hasattr(startup.stage, "value") else startup.stage,
            "geography": startup.geography,
            "sectors": startup.sectors or [],
            "funding_amount": startup.funding_amount,
            "funding_currency": startup.funding_currency,
            "business_model": startup.business_model,
            "traction": startup.traction,
            "team": startup.team,
            "competitors": startup.competitors,
        }

    @staticmethod
    def _rules_summary(profile: dict) -> dict:
        unknowns = [
            key
            for key in ("traction", "team", "business_model", "competitors")
            if not profile.get(key)
        ]
        return {
            "summary": profile.get("product_description", ""),
            "investment_thesis_fit": "Not assessed by AI; local Ollama unavailable.",
            "key_strengths": [s for s in profile.get("sectors", [])][:3],
            "key_risks": unknowns,
            "target_investor_profile": {
                "stage": profile.get("stage"),
                "geography": profile.get("geography"),
                "sectors": profile.get("sectors", []),
            },
            "sectors_normalized": profile.get("sectors", []),
            "stage_normalized": profile.get("stage"),
            "geography_normalized": profile.get("geography"),
            "confidence": 0.5 if unknowns else 0.8,
            "unknowns": unknowns,
            "available": False,
        }
