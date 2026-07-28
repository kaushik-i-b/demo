"""Investor discovery routes."""

from __future__ import annotations

from uuid import UUID

from fastapi import APIRouter, Depends, Query
from pydantic import BaseModel, Field
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user
from app.application.dto.common import Page, PaginationParams
from app.application.dto.investor import DiscoveredDomainRead
from app.application.services.discovery_service import DiscoveryService
from app.infrastructure.database.models import User
from app.infrastructure.database.session import get_db

router = APIRouter(prefix="/discovery", tags=["discovery"])


class DiscoveryRequest(BaseModel):
    startup_id: UUID
    max_results_per_query: int = Field(default=10, ge=1, le=25)


@router.post("/run", response_model=list[DiscoveredDomainRead])
async def run_discovery(
    payload: DiscoveryRequest,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await DiscoveryService(session).discover_for_startup(
        payload.startup_id,
        user,
        max_results_per_query=payload.max_results_per_query,
    )


@router.get("/domains", response_model=Page[DiscoveredDomainRead])
async def list_domains(
    page: int = Query(1, ge=1),
    page_size: int = Query(20, ge=1, le=100),
    status: str | None = None,
    _: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    pagination = PaginationParams(page=page, page_size=page_size)
    rows, total = await DiscoveryService(session).list_discovered(
        offset=pagination.offset,
        limit=pagination.limit,
        status=status,
    )
    return Page(items=rows, total=total, page=page, page_size=page_size)
