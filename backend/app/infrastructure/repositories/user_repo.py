"""User repository."""

from __future__ import annotations

from uuid import UUID

from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.infrastructure.database.models import User, UserRole
from app.infrastructure.repositories.base import AsyncRepository


class UserRepository(AsyncRepository[User]):
    model = User

    def __init__(self, session: AsyncSession) -> None:
        super().__init__(session, User)

    async def get_by_email(self, email: str) -> User | None:
        stmt = select(User).where(User.email == email.lower())
        return await self.first(stmt)

    async def list_active(self, *, offset: int = 0, limit: int = 100) -> list[User]:
        stmt = (
            select(User)
            .where(User.is_active.is_(True))
            .order_by(User.created_at.desc())
            .offset(offset)
            .limit(limit)
        )
        return await self.scalar_list(stmt)

    async def set_active(self, user_id: UUID, is_active: bool) -> User | None:
        user = await self.get(user_id)
        if user is None:
            return None
        user.is_active = is_active
        await self.session.flush()
        await self.session.refresh(user)
        return user

    async def admins(self) -> list[User]:
        stmt = select(User).where(User.role == UserRole.ADMIN, User.is_active.is_(True))
        return await self.scalar_list(stmt)
