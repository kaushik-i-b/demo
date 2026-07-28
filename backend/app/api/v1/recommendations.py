"""Recommendation routes."""

from __future__ import annotations

from datetime import datetime
from uuid import UUID

from fastapi import APIRouter, Depends, Response, status
from pydantic import BaseModel, ConfigDict
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user
from app.application.services.recommendation_service import RecommendationService
from app.core.exceptions import NotFoundError
from app.infrastructure.database.models import User
from app.infrastructure.database.session import get_db

router = APIRouter(prefix="/recommendations", tags=["recommendations"])


class RecommendationRead(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: UUID
    startup_id: UUID
    category: str
    title: str
    explanation: str
    priority: float
    related_investor_id: UUID | None = None
    metadata_: dict
    is_dismissed: bool
    created_at: datetime


@router.post("/startups/{startup_id}/refresh", response_model=list[RecommendationRead])
async def refresh_recommendations(
    startup_id: UUID,
    _: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await RecommendationService(session).refresh_for_startup(startup_id)


@router.get("/startups/{startup_id}", response_model=list[RecommendationRead])
async def list_recommendations(
    startup_id: UUID,
    include_dismissed: bool = False,
    _: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await RecommendationService(session).list_for_startup(
        startup_id,
        include_dismissed=include_dismissed,
    )


@router.post("/{recommendation_id}/dismiss", status_code=status.HTTP_204_NO_CONTENT)
async def dismiss_recommendation(
    recommendation_id: UUID,
    _: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    item = await RecommendationService(session).dismiss(recommendation_id)
    if item is None:
        raise NotFoundError("Recommendation not found")
    return Response(status_code=status.HTTP_204_NO_CONTENT)
