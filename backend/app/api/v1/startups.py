"""Startup profile routes."""

from __future__ import annotations

from uuid import UUID

from fastapi import APIRouter, Depends, File, Form, Query, Response, UploadFile, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user
from app.application.dto.common import Page, PaginationParams
from app.application.dto.startup import (
    StartupCreate,
    StartupRead,
    StartupSummaryRequest,
    StartupSummaryResponse,
    StartupUpdate,
)
from app.application.services.startup_service import StartupService
from app.core.exceptions import ValidationAppError
from app.infrastructure.database.models import User
from app.infrastructure.database.session import get_db

router = APIRouter(prefix="/startups", tags=["startups"])


@router.post("", response_model=StartupRead, status_code=status.HTTP_201_CREATED)
async def create_startup(
    payload: StartupCreate,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await StartupService(session).create(user, payload)


@router.get("", response_model=Page[StartupRead])
async def list_startups(
    page: int = Query(1, ge=1),
    page_size: int = Query(20, ge=1, le=100),
    search: str | None = None,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await StartupService(session).list_for_user(
        user,
        PaginationParams(page=page, page_size=page_size),
        search=search,
    )


@router.get("/{startup_id}", response_model=StartupRead)
async def get_startup(
    startup_id: UUID,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await StartupService(session).get_for_user(user, startup_id)


@router.patch("/{startup_id}", response_model=StartupRead)
async def update_startup(
    startup_id: UUID,
    payload: StartupUpdate,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await StartupService(session).update(user, startup_id, payload)


@router.delete("/{startup_id}", status_code=status.HTTP_204_NO_CONTENT)
async def delete_startup(
    startup_id: UUID,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    await StartupService(session).delete(user, startup_id)
    return Response(status_code=status.HTTP_204_NO_CONTENT)


@router.post("/{startup_id}/summarize", response_model=StartupSummaryResponse)
async def summarize_startup(
    startup_id: UUID,
    payload: StartupSummaryRequest,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    summary = await StartupService(session).summarize(
        user,
        startup_id,
        refresh_embedding=payload.refresh_embedding,
    )
    return StartupSummaryResponse(startup_id=startup_id, summary=summary)


@router.post("/{startup_id}/upload", response_model=StartupRead)
async def upload_startup_document(
    startup_id: UUID,
    kind: str = Form(..., description="pitch_deck or one_pager"),
    file: UploadFile = File(...),
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    if kind not in {"pitch_deck", "one_pager"}:
        raise ValidationAppError("kind must be pitch_deck or one_pager")
    return await StartupService(session).upload_document(
        user, startup_id, kind=kind, file=file
    )
