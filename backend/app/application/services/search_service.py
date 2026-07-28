"""Application search service."""

from __future__ import annotations

from uuid import UUID

from sqlalchemy.ext.asyncio import AsyncSession

from app.infrastructure.ai.ollama_client import get_ollama_client
from app.infrastructure.repositories.search_repo import SearchRepository


class SearchService:
    def __init__(self, session: AsyncSession) -> None:
        self.repo = SearchRepository(session)
        self.ollama = get_ollama_client()

    async def search(
        self,
        query: str,
        *,
        owner_id: UUID | None = None,
        kinds: list[str] | None = None,
        limit: int = 20,
    ) -> dict:
        kinds = kinds or ["investors", "startups"]
        results: dict[str, list] = {}
        if "investors" in kinds:
            results["investors"] = await self.repo.investors_keyword(query, limit=limit)
        if "startups" in kinds:
            results["startups"] = await self.repo.startups_keyword(
                query,
                owner_id=owner_id,
                limit=limit,
            )
        return results

    async def semantic_investors(self, query: str, *, limit: int = 20) -> list[dict]:
        embedding = await self.ollama.embed_safe(query)
        if embedding:
            rows = await self.repo.semantic_investors(embedding, limit=limit)
            if rows:
                return [{"item": investor, "score": score} for investor, score in rows]
        investors = await self.repo.investors_keyword(query, limit=limit)
        return [{"item": investor, "score": None} for investor in investors]
