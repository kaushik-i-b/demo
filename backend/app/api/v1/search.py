"""Search routes."""

from __future__ import annotations

from fastapi import APIRouter, Depends, Query
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user
from app.application.services.search_service import SearchService
from app.infrastructure.database.models import Investor, Startup, User, UserRole
from app.infrastructure.database.session import get_db

router = APIRouter(prefix="/search", tags=["search"])


@router.get("")
async def search(
    q: str = Query(min_length=1),
    kinds: list[str] | None = Query(default=None),
    limit: int = Query(20, ge=1, le=100),
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    owner_id = None if user.role == UserRole.ADMIN else user.id
    results = await SearchService(session).search(
        q,
        owner_id=owner_id,
        kinds=kinds,
        limit=limit,
    )
    return {key: [_serialize(item) for item in value] for key, value in results.items()}


@router.get("/investors/semantic")
async def semantic_investors(
    q: str = Query(min_length=1),
    limit: int = Query(20, ge=1, le=100),
    _: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    rows = await SearchService(session).semantic_investors(q, limit=limit)
    return [
        {"score": row["score"], "item": _serialize(row["item"])}
        for row in rows
    ]


def _serialize(item):
    if isinstance(item, Investor):
        return {
            "id": str(item.id),
            "name": item.name,
            "domain": item.domain,
            "description": item.description,
            "sectors": item.sectors,
            "stages": item.stages,
            "geographies": item.geographies,
            "confidence_score": item.confidence_score,
        }
    if isinstance(item, Startup):
        return {
            "id": str(item.id),
            "name": item.name,
            "stage": item.stage.value,
            "geography": item.geography,
            "sectors": item.sectors,
        }
    return item
