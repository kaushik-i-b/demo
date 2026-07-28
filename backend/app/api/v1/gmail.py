"""Gmail OAuth and explicit email draft/send routes."""

from __future__ import annotations

from uuid import UUID

from fastapi import APIRouter, Depends, Response, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user
from app.application.dto.gmail import (
    EmailDraftCreate,
    EmailDraftRead,
    EmailDraftUpdate,
    GmailAuthorizationUrl,
    GmailConnectionRead,
    GmailConnectionStatus,
    GmailExchangeCodeRequest,
)
from app.application.services.gmail_service import GmailService
from app.infrastructure.database.models import User
from app.infrastructure.database.session import get_db

router = APIRouter(prefix="/gmail", tags=["gmail"])


@router.get("/authorization-url", response_model=GmailAuthorizationUrl)
async def authorization_url(
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return GmailService(session).authorization_url(user)


@router.get("/authorize-url", response_model=GmailAuthorizationUrl, include_in_schema=False)
async def authorize_url_alias(
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return GmailService(session).authorization_url(user)


@router.post("/exchange", response_model=GmailConnectionRead)
async def exchange_code(
    payload: GmailExchangeCodeRequest,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await GmailService(session).exchange_code(user, payload.code, state=payload.state)


@router.post("/callback", response_model=GmailConnectionRead, include_in_schema=False)
async def callback_alias(
    payload: GmailExchangeCodeRequest,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await GmailService(session).exchange_code(user, payload.code, state=payload.state)


@router.get("/status", response_model=GmailConnectionStatus)
async def gmail_status(
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await GmailService(session).status(user)


@router.post("/demo-connect", response_model=GmailConnectionStatus)
async def demo_connect(
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    """Connect a local demo Gmail workspace without Google OAuth."""
    service = GmailService(session)
    await service.connect_demo(user)
    return await service.status(user)


@router.delete("/disconnect", status_code=status.HTTP_204_NO_CONTENT)
async def disconnect(
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    await GmailService(session).disconnect(user)
    return Response(status_code=status.HTTP_204_NO_CONTENT)


@router.post("/drafts", response_model=EmailDraftRead, status_code=status.HTTP_201_CREATED)
async def create_draft(
    payload: EmailDraftCreate,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await GmailService(session).create_draft(user, payload)


@router.get("/drafts", response_model=list[EmailDraftRead])
async def list_drafts(
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await GmailService(session).list_drafts(user)


@router.patch("/drafts/{draft_id}", response_model=EmailDraftRead)
async def update_draft(
    draft_id: UUID,
    payload: EmailDraftUpdate,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await GmailService(session).update_draft(user, draft_id, payload)


@router.post("/drafts/{draft_id}/approve-send", response_model=EmailDraftRead)
async def approve_and_send(
    draft_id: UUID,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await GmailService(session).approve_and_send(user, draft_id)
