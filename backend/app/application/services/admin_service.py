"""Administrative service operations."""

from __future__ import annotations

from uuid import UUID

from sqlalchemy import func, select
from sqlalchemy.ext.asyncio import AsyncSession

from app.infrastructure.database.models import (
    CrawlRecord,
    DomainBlacklist,
    Investor,
    Job,
    JobStatus,
    Startup,
    User,
)
from app.infrastructure.repositories.investor_repo import InvestorRepository
from app.infrastructure.repositories.job_repo import JobRepository
from app.infrastructure.repositories.user_repo import UserRepository


class AdminService:
    def __init__(self, session: AsyncSession) -> None:
        self.session = session
        self.users = UserRepository(session)
        self.jobs = JobRepository(session)
        self.investors = InvestorRepository(session)

    async def stats(self) -> dict:
        return {
            "users": await self._count(User),
            "startups": await self._count(Startup),
            "investors": await self._count(Investor),
            "crawl_records": await self._count(CrawlRecord),
            "jobs": {
                status.value: await self._job_count(status) for status in JobStatus
            },
        }

    async def list_users(self, *, offset: int = 0, limit: int = 100) -> list[User]:
        return await self.users.list(offset=offset, limit=limit, order_by=User.created_at.desc())

    async def set_user_active(self, user_id: UUID, is_active: bool) -> User | None:
        return await self.users.set_active(user_id, is_active)

    async def list_jobs(
        self,
        *,
        offset: int = 0,
        limit: int = 100,
        status: JobStatus | None = None,
    ) -> tuple[list[Job], int]:
        return await self.jobs.list_jobs(status=status, offset=offset, limit=limit)

    async def blacklist_domain(
        self,
        domain: str,
        reason: str,
        *,
        user_id: UUID | None = None,
    ) -> DomainBlacklist:
        existing = (
            await self.session.execute(
                select(DomainBlacklist).where(DomainBlacklist.domain == domain.lower())
            )
        ).scalars().first()
        if existing is not None:
            existing.reason = reason
            await self.session.flush()
            return existing
        return await self.investors.add_blacklist(
            domain=domain,
            reason=reason,
            created_by=user_id,
        )

    async def _count(self, model: type) -> int:
        stmt = select(func.count()).select_from(model)
        return int((await self.session.execute(stmt)).scalar_one())

    async def _job_count(self, status: JobStatus) -> int:
        stmt = select(func.count()).select_from(Job).where(Job.status == status)
        return int((await self.session.execute(stmt)).scalar_one())
