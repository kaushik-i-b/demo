"""Smart reply classification and suggestion routes."""

from __future__ import annotations

from uuid import UUID

from fastapi import APIRouter, Depends, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user
from app.application.dto.gmail import SmartReplyCreate, SmartReplyRead, SmartReplyUpdate
from app.application.services.smart_reply_service import SmartReplyService
from app.infrastructure.database.models import User
from app.infrastructure.database.session import get_db

router = APIRouter(prefix="/smart-replies", tags=["smart-replies"])


@router.post("", response_model=SmartReplyRead, status_code=status.HTTP_201_CREATED)
async def create_smart_reply(
    payload: SmartReplyCreate,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await SmartReplyService(session).create(user, payload)


@router.get("", response_model=list[SmartReplyRead])
async def list_smart_replies(
    status: str | None = None,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await SmartReplyService(session).list_for_user(user, status=status)


@router.get("/{reply_id}", response_model=SmartReplyRead)
async def get_smart_reply(
    reply_id: UUID,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await SmartReplyService(session).get_for_user(user, reply_id)


@router.patch("/{reply_id}", response_model=SmartReplyRead)
async def update_smart_reply(
    reply_id: UUID,
    payload: SmartReplyUpdate,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await SmartReplyService(session).update(user, reply_id, payload)
