"""Outreach generation routes."""

from __future__ import annotations

from uuid import UUID

from fastapi import APIRouter, Depends, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user
from app.application.dto.outreach import OutreachGenerateRequest, OutreachRead, OutreachUpdate
from app.application.services.outreach_service import OutreachService
from app.infrastructure.database.models import User
from app.infrastructure.database.session import get_db

router = APIRouter(prefix="/outreach", tags=["outreach"])


@router.post("/generate", response_model=OutreachRead, status_code=status.HTTP_201_CREATED)
async def generate_outreach(
    payload: OutreachGenerateRequest,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await OutreachService(session).generate(payload, user=user)


@router.get("/pipeline/{entry_id}", response_model=list[OutreachRead])
async def list_outreach(
    entry_id: UUID,
    _: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await OutreachService(session).list_for_entry(entry_id)


@router.patch("/{message_id}", response_model=OutreachRead)
async def update_outreach(
    message_id: UUID,
    payload: OutreachUpdate,
    _: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await OutreachService(session).update(message_id, payload)
