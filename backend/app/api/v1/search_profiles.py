"""Investor search profile routes."""

from __future__ import annotations

from uuid import UUID

from fastapi import APIRouter, Depends, Query, Response, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user
from app.application.dto.common import Page, PaginationParams
from app.application.dto.search_profile import (
    InvestorSearchProfileCreate,
    InvestorSearchProfileRead,
    InvestorSearchProfileUpdate,
)
from app.application.services.search_profile_service import SearchProfileService
from app.infrastructure.database.models import User
from app.infrastructure.database.session import get_db

router = APIRouter(prefix="/search-profiles", tags=["search-profiles"])


@router.post("", response_model=InvestorSearchProfileRead, status_code=status.HTTP_201_CREATED)
async def create_search_profile(
    payload: InvestorSearchProfileCreate,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await SearchProfileService(session).create(user, payload)


@router.get("", response_model=Page[InvestorSearchProfileRead])
async def list_search_profiles(
    page: int = Query(1, ge=1),
    page_size: int = Query(20, ge=1, le=100),
    startup_id: UUID | None = None,
    active_only: bool = Query(True),
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await SearchProfileService(session).list_for_user(
        user,
        PaginationParams(page=page, page_size=page_size),
        startup_id=startup_id,
        active_only=active_only,
    )


@router.get("/{profile_id}", response_model=InvestorSearchProfileRead)
async def get_search_profile(
    profile_id: UUID,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await SearchProfileService(session).get_for_user(user, profile_id)


@router.patch("/{profile_id}", response_model=InvestorSearchProfileRead)
async def update_search_profile(
    profile_id: UUID,
    payload: InvestorSearchProfileUpdate,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await SearchProfileService(session).update(user, profile_id, payload)


@router.delete("/{profile_id}", status_code=status.HTTP_204_NO_CONTENT)
async def delete_search_profile(
    profile_id: UUID,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    await SearchProfileService(session).delete(user, profile_id)
    return Response(status_code=status.HTTP_204_NO_CONTENT)
