"""Investor and discovered-domain repository methods."""

from __future__ import annotations

from uuid import UUID

from sqlalchemy import func, or_, select
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import selectinload

from app.infrastructure.database.models import (
    DiscoveredDomain,
    DomainBlacklist,
    Fund,
    Investor,
    Partner,
    PortfolioCompany,
)
from app.infrastructure.repositories.base import AsyncRepository


class InvestorRepository(AsyncRepository[Investor]):
    model = Investor

    def __init__(self, session: AsyncSession) -> None:
        super().__init__(session, Investor)

    async def get_detail(self, investor_id: UUID) -> Investor | None:
        stmt = (
            select(Investor)
            .where(Investor.id == investor_id)
            .options(
                selectinload(Investor.partners),
                selectinload(Investor.funds),
                selectinload(Investor.portfolio_companies),
            )
        )
        return await self.first(stmt)

    async def get_by_domain(self, domain: str) -> Investor | None:
        stmt = select(Investor).where(Investor.domain == domain.lower())
        return await self.first(stmt)

    async def get_by_slug(self, slug: str) -> Investor | None:
        stmt = select(Investor).where(Investor.slug == slug)
        return await self.first(stmt)

    async def search(
        self,
        *,
        offset: int = 0,
        limit: int = 100,
        query: str | None = None,
        sector: str | None = None,
        stage: str | None = None,
        geography: str | None = None,
        include_blacklisted: bool = False,
    ) -> tuple[list[Investor], int]:
        stmt = select(Investor)
        if not include_blacklisted:
            stmt = stmt.where(Investor.is_blacklisted.is_(False))
        if query:
            pattern = f"%{query.strip()}%"
            stmt = stmt.where(
                or_(
                    Investor.name.ilike(pattern),
                    Investor.description.ilike(pattern),
                    Investor.investment_thesis.ilike(pattern),
                    Investor.domain.ilike(pattern),
                )
            )
        if sector:
            stmt = stmt.where(Investor.sectors.any(sector))
        if stage:
            stmt = stmt.where(Investor.stages.any(stage))
        if geography:
            stmt = stmt.where(Investor.geographies.any(geography))
        total = await self.count(stmt)
        rows = await self.scalar_list(
            stmt.order_by(Investor.confidence_score.desc(), Investor.name.asc())
            .offset(offset)
            .limit(limit)
        )
        return rows, total

    async def active_for_matching(self, *, limit: int = 500) -> list[Investor]:
        stmt = (
            select(Investor)
            .where(Investor.is_blacklisted.is_(False))
            .options(selectinload(Investor.portfolio_companies))
            .order_by(Investor.confidence_score.desc(), Investor.updated_at.desc())
            .limit(limit)
        )
        return await self.scalar_list(stmt)

    async def create_discovered_domain(self, data: dict) -> DiscoveredDomain:
        obj = DiscoveredDomain(**data)
        self.session.add(obj)
        await self.session.flush()
        await self.session.refresh(obj)
        return obj

    async def get_discovered_domain(self, domain: str) -> DiscoveredDomain | None:
        stmt = select(DiscoveredDomain).where(DiscoveredDomain.domain == domain.lower())
        return (await self.session.execute(stmt)).scalars().first()

    async def list_discovered_domains(
        self,
        *,
        offset: int = 0,
        limit: int = 100,
        status: str | None = None,
    ) -> tuple[list[DiscoveredDomain], int]:
        stmt = select(DiscoveredDomain)
        if status:
            stmt = stmt.where(DiscoveredDomain.status == status)
        total = await self.count(stmt)
        rows = list(
            (
                await self.session.execute(
                    stmt.order_by(DiscoveredDomain.created_at.desc())
                    .offset(offset)
                    .limit(limit)
                )
            )
            .scalars()
            .all()
        )
        return rows, total

    async def is_blacklisted_domain(self, domain: str) -> bool:
        stmt = select(func.count()).select_from(DomainBlacklist).where(
            DomainBlacklist.domain == domain.lower()
        )
        return int((await self.session.execute(stmt)).scalar_one()) > 0

    async def add_blacklist(
        self,
        *,
        domain: str,
        reason: str,
        created_by: UUID | None = None,
    ) -> DomainBlacklist:
        obj = DomainBlacklist(
            domain=domain.lower(),
            reason=reason,
            created_by=created_by,
        )
        self.session.add(obj)
        await self.session.flush()
        return obj


class PartnerRepository(AsyncRepository[Partner]):
    model = Partner

    def __init__(self, session: AsyncSession) -> None:
        super().__init__(session, Partner)


class FundRepository(AsyncRepository[Fund]):
    model = Fund

    def __init__(self, session: AsyncSession) -> None:
        super().__init__(session, Fund)


class PortfolioRepository(AsyncRepository[PortfolioCompany]):
    model = PortfolioCompany

    def __init__(self, session: AsyncSession) -> None:
        super().__init__(session, PortfolioCompany)
