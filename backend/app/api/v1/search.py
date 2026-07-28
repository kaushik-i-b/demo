"""Search routes."""

from __future__ import annotations

from fastapi import APIRouter, Depends, Query
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user
from app.application.services.search_service import SearchService
from app.infrastructure.database.models import Investor, Startup, User, UserRole
from app.infrastructure.database.session import get_db

router = APIRouter(prefix="/search", tags=["search"])

_KIND_ALIASES = {
    "investor": "investors",
    "investors": "investors",
    "startup": "startups",
    "startups": "startups",
}


@router.get("")
async def search(
    q: str = Query(min_length=1),
    kinds: list[str] | None = Query(default=None),
    entity_type: str | None = Query(default=None),
    limit: int = Query(20, ge=1, le=100),
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    owner_id = None if user.role == UserRole.ADMIN else user.id
    resolved_kinds = _resolve_kinds(kinds=kinds, entity_type=entity_type)
    results = await SearchService(session).search(
        q,
        owner_id=owner_id,
        kinds=resolved_kinds,
        limit=limit,
    )
    investors = [_serialize_investor(item) for item in results.get("investors", [])]
    startups = [_serialize_startup(item) for item in results.get("startups", [])]
    flat = [
        *[_to_search_result("investor", item) for item in investors],
        *[_to_search_result("startup", item) for item in startups],
    ]
    return {
        "investors": investors,
        "startups": startups,
        "results": flat,
        "items": flat,
        "total": len(flat),
        "query": q,
    }


@router.get("/investors/semantic")
async def semantic_investors(
    q: str = Query(min_length=1),
    limit: int = Query(20, ge=1, le=100),
    _: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    rows = await SearchService(session).semantic_investors(q, limit=limit)
    return [
        {"score": row["score"], "item": _serialize_investor(row["item"])}
        for row in rows
    ]


def _resolve_kinds(*, kinds: list[str] | None, entity_type: str | None) -> list[str]:
    resolved: list[str] = []
    for value in kinds or []:
        mapped = _KIND_ALIASES.get(value.lower().strip())
        if mapped and mapped not in resolved:
            resolved.append(mapped)
    if entity_type:
        mapped = _KIND_ALIASES.get(entity_type.lower().strip())
        if mapped and mapped not in resolved:
            resolved.append(mapped)
    return resolved or ["investors", "startups"]


def _serialize_investor(item: Investor) -> dict:
    return {
        "id": str(item.id),
        "name": item.name,
        "domain": item.domain,
        "description": item.description,
        "sectors": item.sectors or [],
        "stages": item.stages or [],
        "geographies": item.geographies or [],
        "confidence_score": item.confidence_score,
    }


def _serialize_startup(item: Startup) -> dict:
    return {
        "id": str(item.id),
        "name": item.name,
        "stage": item.stage.value if item.stage is not None else None,
        "geography": item.geography,
        "sectors": item.sectors or [],
    }


def _to_search_result(kind: str, item: dict) -> dict:
    if kind == "investor":
        subtitle_bits = []
        if item.get("geographies"):
            subtitle_bits.append(", ".join(item["geographies"][:3]))
        if item.get("sectors"):
            subtitle_bits.append(", ".join(item["sectors"][:3]))
        snippet = (item.get("description") or "").strip()
        if len(snippet) > 280:
            snippet = snippet[:277].rstrip() + "..."
        return {
            "id": item["id"],
            "type": "investor",
            "title": item.get("name") or "Investor",
            "subtitle": " · ".join(subtitle_bits) if subtitle_bits else item.get("domain"),
            "snippet": snippet or None,
            "score": item.get("confidence_score"),
            "url": f"/investors/{item['id']}",
        }
    sectors = item.get("sectors") or []
    return {
        "id": item["id"],
        "type": "startup",
        "title": item.get("name") or "Startup",
        "subtitle": " · ".join(
            part for part in [item.get("stage"), item.get("geography"), ", ".join(sectors[:3])] if part
        )
        or None,
        "snippet": None,
        "score": None,
        "url": "/startup",
    }
