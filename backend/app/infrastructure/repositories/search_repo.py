"""Keyword and pgvector semantic search repository."""

from __future__ import annotations

from typing import Any
from uuid import UUID

from sqlalchemy import or_, select
from sqlalchemy.ext.asyncio import AsyncSession

from app.infrastructure.database.models import Investor, InvestorMatch, Startup


class SearchRepository:
    """Search across startups, investors, and persisted match results."""

    def __init__(self, session: AsyncSession) -> None:
        self.session = session

    async def investors_keyword(
        self,
        query: str,
        *,
        limit: int = 20,
        offset: int = 0,
    ) -> list[Investor]:
        pattern = f"%{query.strip()}%"
        stmt = (
            select(Investor)
            .where(
                Investor.is_blacklisted.is_(False),
                or_(
                    Investor.name.ilike(pattern),
                    Investor.domain.ilike(pattern),
                    Investor.description.ilike(pattern),
                    Investor.investment_thesis.ilike(pattern),
                ),
            )
            .order_by(Investor.confidence_score.desc(), Investor.name.asc())
            .offset(offset)
            .limit(limit)
        )
        return list((await self.session.execute(stmt)).scalars().unique().all())

    async def startups_keyword(
        self,
        query: str,
        *,
        owner_id: UUID | None = None,
        limit: int = 20,
        offset: int = 0,
    ) -> list[Startup]:
        pattern = f"%{query.strip()}%"
        stmt = select(Startup).where(
            or_(
                Startup.name.ilike(pattern),
                Startup.product_description.ilike(pattern),
                Startup.geography.ilike(pattern),
            )
        )
        if owner_id is not None:
            stmt = stmt.where(Startup.owner_id == owner_id)
        stmt = stmt.order_by(Startup.updated_at.desc()).offset(offset).limit(limit)
        return list((await self.session.execute(stmt)).scalars().unique().all())

    async def semantic_investors(
        self,
        embedding: list[float],
        *,
        limit: int = 20,
        min_score: float = 0.0,
    ) -> list[tuple[Investor, float]]:
        distance = Investor.embedding.cosine_distance(embedding)
        stmt = (
            select(Investor, (1 - distance).label("score"))
            .where(Investor.embedding.is_not(None), Investor.is_blacklisted.is_(False))
            .order_by(distance.asc())
            .limit(limit)
        )
        rows = (await self.session.execute(stmt)).all()
        return [(row[0], float(row[1] or 0.0)) for row in rows if float(row[1] or 0.0) >= min_score]

    async def semantic_startups(
        self,
        embedding: list[float],
        *,
        owner_id: UUID | None = None,
        limit: int = 20,
        min_score: float = 0.0,
    ) -> list[tuple[Startup, float]]:
        distance = Startup.embedding.cosine_distance(embedding)
        stmt = select(Startup, (1 - distance).label("score")).where(
            Startup.embedding.is_not(None)
        )
        if owner_id is not None:
            stmt = stmt.where(Startup.owner_id == owner_id)
        stmt = stmt.order_by(distance.asc()).limit(limit)
        rows = (await self.session.execute(stmt)).all()
        return [(row[0], float(row[1] or 0.0)) for row in rows if float(row[1] or 0.0) >= min_score]

    async def top_matches(
        self,
        startup_id: UUID,
        *,
        limit: int = 20,
    ) -> list[InvestorMatch]:
        stmt = (
            select(InvestorMatch)
            .where(InvestorMatch.startup_id == startup_id)
            .order_by(InvestorMatch.score.desc())
            .limit(limit)
        )
        return list((await self.session.execute(stmt)).scalars().unique().all())

    @staticmethod
    def serialize_result(kind: str, item: Any, score: float | None = None) -> dict:
        return {
            "type": kind,
            "id": str(item.id),
            "name": getattr(item, "name", None),
            "score": score,
            "data": item,
        }
