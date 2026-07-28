"""Keyword and pgvector semantic search repository."""

from __future__ import annotations

import re
from typing import Any
from uuid import UUID

from sqlalchemy import case, func, literal, or_, select
from sqlalchemy.ext.asyncio import AsyncSession

from app.infrastructure.database.models import Investor, InvestorMatch, Startup

STOPWORDS = frozenset(
    {
        "a",
        "an",
        "and",
        "at",
        "back",
        "backing",
        "by",
        "capital",
        "companies",
        "company",
        "find",
        "firm",
        "firms",
        "for",
        "from",
        "fund",
        "funds",
        "in",
        "invest",
        "investing",
        "investor",
        "investors",
        "invests",
        "looking",
        "me",
        "of",
        "on",
        "or",
        "search",
        "show",
        "startup",
        "startups",
        "that",
        "the",
        "to",
        "vc",
        "vcs",
        "venture",
        "ventures",
        "who",
        "with",
    }
)

# Expand common geography/sector shorthand so NL queries hit seed data.
TOKEN_ALIASES: dict[str, tuple[str, ...]] = {
    "ai": ("ai", "artificial", "ml", "machine"),
    "india": ("india", "indian", "bharat"),
    "indian": ("india", "indian", "bharat"),
    "europe": ("europe", "european", "eu", "uk"),
    "european": ("europe", "european", "eu", "uk"),
    "us": ("us", "usa", "united", "states", "america"),
    "usa": ("us", "usa", "united", "states", "america"),
    "america": ("us", "usa", "united", "states", "america"),
    "saas": ("saas", "software", "b2b"),
    "fintech": ("fintech", "finance", "financial"),
    "health": ("health", "healthcare", "healthtech"),
    "healthcare": ("health", "healthcare", "healthtech"),
    "climate": ("climate", "cleantech", "energy"),
    "seed": ("seed", "pre_seed", "preseed", "early"),
    "early": ("seed", "pre_seed", "preseed", "early"),
}


def tokenize_query(query: str) -> list[str]:
    """Extract meaningful search tokens from a natural-language query."""
    raw = re.findall(r"[a-z0-9_]+", (query or "").lower())
    tokens: list[str] = []
    seen: set[str] = set()
    for token in raw:
        if token in STOPWORDS or len(token) < 2:
            continue
        if token not in seen:
            tokens.append(token)
            seen.add(token)
        for alias in TOKEN_ALIASES.get(token, ()):
            if alias not in seen and alias not in STOPWORDS:
                tokens.append(alias)
                seen.add(alias)
    return tokens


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
        tokens = tokenize_query(query)
        phrase = (query or "").strip()
        base = select(Investor).where(Investor.is_blacklisted.is_(False))

        if not tokens and not phrase:
            stmt = (
                base.order_by(Investor.confidence_score.desc(), Investor.name.asc())
                .offset(offset)
                .limit(limit)
            )
            return list((await self.session.execute(stmt)).scalars().unique().all())

        match_terms = tokens or [phrase.lower()]
        geos = func.coalesce(func.array_to_string(Investor.geographies, " "), "")
        sectors = func.coalesce(func.array_to_string(Investor.sectors, " "), "")
        stages = func.coalesce(func.array_to_string(Investor.stages, " "), "")
        haystack_parts = [
            func.coalesce(Investor.name, ""),
            func.coalesce(Investor.domain, ""),
            func.coalesce(Investor.description, ""),
            func.coalesce(Investor.investment_thesis, ""),
            geos,
            sectors,
            stages,
        ]
        haystack = func.lower(func.concat_ws(" ", *haystack_parts))

        token_score = literal(0)
        token_filters = []
        for term in match_terms:
            pattern = f"%{term}%"
            matched = haystack.like(pattern)
            token_filters.append(matched)
            token_score = token_score + case((matched, 1), else_=0)

        # Prefer rows that match at least one token; if phrase-only, keep phrase ILIKE.
        if tokens:
            where_clause = or_(*token_filters)
        else:
            pattern = f"%{phrase}%"
            where_clause = or_(
                Investor.name.ilike(pattern),
                Investor.domain.ilike(pattern),
                Investor.description.ilike(pattern),
                Investor.investment_thesis.ilike(pattern),
                geos.ilike(pattern),
                sectors.ilike(pattern),
                stages.ilike(pattern),
            )
            token_score = case((where_clause, 1), else_=0)

        stmt = (
            select(Investor)
            .where(Investor.is_blacklisted.is_(False), where_clause)
            .order_by(token_score.desc(), Investor.confidence_score.desc(), Investor.name.asc())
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
        tokens = tokenize_query(query)
        phrase = (query or "").strip()
        sectors = func.coalesce(func.array_to_string(Startup.sectors, " "), "")
        haystack = func.lower(
            func.concat_ws(
                " ",
                func.coalesce(Startup.name, ""),
                func.coalesce(Startup.product_description, ""),
                func.coalesce(Startup.geography, ""),
                sectors,
            )
        )

        stmt = select(Startup)
        if owner_id is not None:
            stmt = stmt.where(Startup.owner_id == owner_id)

        if tokens:
            token_filters = [haystack.like(f"%{term}%") for term in tokens]
            token_score = literal(0)
            for term in tokens:
                token_score = token_score + case((haystack.like(f"%{term}%"), 1), else_=0)
            stmt = (
                stmt.where(or_(*token_filters))
                .order_by(token_score.desc(), Startup.updated_at.desc())
                .offset(offset)
                .limit(limit)
            )
        elif phrase:
            pattern = f"%{phrase}%"
            stmt = (
                stmt.where(
                    or_(
                        Startup.name.ilike(pattern),
                        Startup.product_description.ilike(pattern),
                        Startup.geography.ilike(pattern),
                        sectors.ilike(pattern),
                    )
                )
                .order_by(Startup.updated_at.desc())
                .offset(offset)
                .limit(limit)
            )
        else:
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
