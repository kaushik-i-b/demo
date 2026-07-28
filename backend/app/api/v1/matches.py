"""Investor matching routes."""

from __future__ import annotations

from uuid import UUID

from fastapi import APIRouter, Depends, Query
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user
from app.application.dto.match import InvestorMatchRead, MatchRefreshRequest, MatchRefreshResponse
from app.application.services.matching_service import MatchingService
from app.infrastructure.database.models import User
from app.infrastructure.database.session import get_db

router = APIRouter(prefix="/matches", tags=["matches"])


@router.post("/refresh", response_model=MatchRefreshResponse)
async def refresh_matches(
    payload: MatchRefreshRequest,
    _: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    matches = await MatchingService(session).refresh_matches(
        payload.startup_id,
        limit=payload.limit,
        explain=payload.explain,
    )
    return MatchRefreshResponse(startup_id=payload.startup_id, matches=matches)


@router.get("/startups/{startup_id}", response_model=list[InvestorMatchRead])
async def list_matches(
    startup_id: UUID,
    limit: int = Query(50, ge=1, le=500),
    _: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await MatchingService(session).list_matches(startup_id, limit=limit)
