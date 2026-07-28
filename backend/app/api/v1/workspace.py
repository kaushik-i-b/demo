"""Workspace guided-flow routes."""

from __future__ import annotations

from uuid import UUID

from fastapi import APIRouter, Depends
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user
from app.application.dto.sourcing import WorkspaceStatus
from app.application.services.workspace_service import WorkspaceService
from app.infrastructure.database.models import User
from app.infrastructure.database.session import get_db

router = APIRouter(prefix="/workspace", tags=["workspace"])


@router.get("/status", response_model=WorkspaceStatus)
async def workspace_status(
    startup_id: UUID | None = None,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await WorkspaceService(session).status(user, startup_id=startup_id)
