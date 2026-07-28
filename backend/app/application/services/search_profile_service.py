"""CRUD service for investor search profiles with founder ownership checks."""

from __future__ import annotations

from uuid import UUID

from sqlalchemy import func, select
from sqlalchemy.ext.asyncio import AsyncSession

from app.application.dto.common import Page, PaginationParams
from app.application.dto.search_profile import (
    InvestorSearchProfileCreate,
    InvestorSearchProfileRead,
    InvestorSearchProfileUpdate,
)
from app.application.services.startup_service import StartupService
from app.core.exceptions import ForbiddenError, NotFoundError, ValidationAppError
from app.infrastructure.database.models import InvestorSearchProfile, User, UserRole
from app.infrastructure.repositories.base import AsyncRepository


class SearchProfileService:
    def __init__(self, session: AsyncSession) -> None:
        self.session = session
        self.repo = AsyncRepository[InvestorSearchProfile](session, InvestorSearchProfile)

    async def create(
        self,
        user: User,
        payload: InvestorSearchProfileCreate,
    ) -> InvestorSearchProfile:
        startup_id = payload.startup_id
        if startup_id is None:
            startups = await StartupService(self.session).list_for_user(
                user,
                PaginationParams(page=1, page_size=1),
            )
            if not startups.items:
                raise ValidationAppError("Create a startup profile before saving an investor search")
            startup_id = startups.items[0].id
        startup = await StartupService(self.session).get_for_user(user, startup_id)
        data = payload.model_dump()
        data["startup_id"] = startup.id
        data["owner_id"] = user.id
        data["exclude_domains"] = self._normalize_domains(data.get("exclude_domains") or [])
        return await self.repo.create(data)

    async def list_for_user(
        self,
        user: User,
        pagination: PaginationParams,
        *,
        startup_id: UUID | None = None,
        active_only: bool = False,
    ) -> Page[InvestorSearchProfileRead]:
        stmt = select(InvestorSearchProfile)
        if user.role != UserRole.ADMIN:
            stmt = stmt.where(InvestorSearchProfile.owner_id == user.id)
        if startup_id is not None:
            stmt = stmt.where(InvestorSearchProfile.startup_id == startup_id)
        if active_only:
            stmt = stmt.where(InvestorSearchProfile.is_active.is_(True))
        total = int(
            (await self.session.execute(select(func.count()).select_from(stmt.subquery()))).scalar_one()
        )
        rows = list(
            (
                await self.session.execute(
                    stmt.order_by(InvestorSearchProfile.updated_at.desc())
                    .offset(pagination.offset)
                    .limit(pagination.limit)
                )
            )
            .scalars()
            .all()
        )
        return Page(
            items=[InvestorSearchProfileRead.model_validate(row) for row in rows],
            total=total,
            page=pagination.page,
            page_size=pagination.page_size,
        )

    async def get_for_user(self, user: User, profile_id: UUID) -> InvestorSearchProfile:
        profile = await self.repo.get(profile_id)
        if profile is None:
            raise NotFoundError("Search profile not found")
        if user.role != UserRole.ADMIN and profile.owner_id != user.id:
            raise ForbiddenError("You do not have access to this search profile")
        return profile

    async def update(
        self,
        user: User,
        profile_id: UUID,
        payload: InvestorSearchProfileUpdate,
    ) -> InvestorSearchProfile:
        profile = await self.get_for_user(user, profile_id)
        data = payload.model_dump(exclude_unset=True)
        if "exclude_domains" in data and data["exclude_domains"] is not None:
            data["exclude_domains"] = self._normalize_domains(data["exclude_domains"])
        if (
            data.get("cheque_size_min") is not None
            and data.get("cheque_size_max") is None
            and profile.cheque_size_max is not None
            and data["cheque_size_min"] > profile.cheque_size_max
        ):
            from app.core.exceptions import ValidationAppError

            raise ValidationAppError("cheque_size_min cannot exceed cheque_size_max")
        if (
            data.get("cheque_size_max") is not None
            and data.get("cheque_size_min") is None
            and profile.cheque_size_min is not None
            and profile.cheque_size_min > data["cheque_size_max"]
        ):
            from app.core.exceptions import ValidationAppError

            raise ValidationAppError("cheque_size_min cannot exceed cheque_size_max")
        return await self.repo.update(profile, data)

    async def delete(self, user: User, profile_id: UUID) -> None:
        """Archive a search profile.

        Hard deletes break when sourcing_jobs still reference the profile
        (search_profile_id is NOT NULL). Soft-archive keeps history intact.
        """
        profile = await self.get_for_user(user, profile_id)
        if not profile.is_active:
            return
        await self.repo.update(profile, {"is_active": False})

    @staticmethod
    def _normalize_domains(domains: list[str]) -> list[str]:
        normalized: list[str] = []
        for domain in domains:
            value = (domain or "").strip().lower()
            value = value.removeprefix("https://").removeprefix("http://").removeprefix("www.")
            value = value.split("/")[0]
            if value and value not in normalized:
                normalized.append(value)
        return normalized
