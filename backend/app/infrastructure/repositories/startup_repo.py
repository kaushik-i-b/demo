"""Startup repository."""

from __future__ import annotations

from uuid import UUID

from sqlalchemy import func, or_, select
from sqlalchemy.ext.asyncio import AsyncSession

from app.infrastructure.database.models import Startup
from app.infrastructure.repositories.base import AsyncRepository


class StartupRepository(AsyncRepository[Startup]):
    model = Startup

    def __init__(self, session: AsyncSession) -> None:
        super().__init__(session, Startup)

    async def get_for_owner(self, startup_id: UUID, owner_id: UUID) -> Startup | None:
        stmt = select(Startup).where(
            Startup.id == startup_id,
            Startup.owner_id == owner_id,
        )
        return await self.first(stmt)

    async def list_for_owner(
        self,
        owner_id: UUID,
        *,
        offset: int = 0,
        limit: int = 100,
        search: str | None = None,
    ) -> tuple[list[Startup], int]:
        stmt = select(Startup).where(Startup.owner_id == owner_id)
        if search:
            pattern = f"%{search.strip()}%"
            stmt = stmt.where(
                or_(
                    Startup.name.ilike(pattern),
                    Startup.product_description.ilike(pattern),
                    Startup.geography.ilike(pattern),
                )
            )
        total = await self.count(stmt)
        rows = await self.scalar_list(
            stmt.order_by(Startup.updated_at.desc()).offset(offset).limit(limit)
        )
        return rows, total

    async def list_all(
        self,
        *,
        offset: int = 0,
        limit: int = 100,
    ) -> tuple[list[Startup], int]:
        stmt = select(Startup)
        total = await self.count(stmt)
        rows = await self.scalar_list(
            stmt.order_by(Startup.updated_at.desc()).offset(offset).limit(limit)
        )
        return rows, total

    async def count_by_owner(self, owner_id: UUID) -> int:
        stmt = select(func.count()).select_from(Startup).where(Startup.owner_id == owner_id)
        return int((await self.session.execute(stmt)).scalar_one())
