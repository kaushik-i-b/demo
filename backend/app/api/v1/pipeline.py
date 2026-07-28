"""Fundraising pipeline routes."""

from __future__ import annotations

from uuid import UUID

from fastapi import APIRouter, Depends, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user
from app.application.dto.pipeline import (
    PipelineActivityCreate,
    PipelineActivityRead,
    PipelineBoard,
    PipelineEntryCreate,
    PipelineEntryDetail,
    PipelineEntryRead,
    PipelineEntryUpdate,
)
from app.application.services.pipeline_service import PipelineService
from app.infrastructure.database.models import User
from app.infrastructure.database.session import get_db

router = APIRouter(prefix="/pipeline", tags=["pipeline"])


@router.post("", response_model=PipelineEntryRead, status_code=status.HTTP_201_CREATED)
async def create_entry(
    payload: PipelineEntryCreate,
    _: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await PipelineService(session).create_entry(payload)


@router.get("/{entry_id}", response_model=PipelineEntryDetail)
async def get_entry(
    entry_id: UUID,
    _: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await PipelineService(session).get_entry(entry_id)


@router.patch("/{entry_id}", response_model=PipelineEntryRead)
async def update_entry(
    entry_id: UUID,
    payload: PipelineEntryUpdate,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await PipelineService(session).update_entry(entry_id, payload, user=user)


@router.get("/startups/{startup_id}/board", response_model=PipelineBoard)
async def board(
    startup_id: UUID,
    _: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await PipelineService(session).board(startup_id)


@router.post("/{entry_id}/activities", response_model=PipelineActivityRead)
async def add_activity(
    entry_id: UUID,
    payload: PipelineActivityCreate,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await PipelineService(session).add_activity(entry_id, payload, user=user)


@router.get("/{entry_id}/activities", response_model=list[PipelineActivityRead])
async def list_activities(
    entry_id: UUID,
    _: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await PipelineService(session).list_activities(entry_id)
