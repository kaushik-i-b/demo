"""Investor routes."""

from __future__ import annotations

import re
from uuid import UUID

from fastapi import APIRouter, Depends, Query, Response, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user
from app.application.dto.common import Page, PaginationParams
from app.application.dto.investor import InvestorCreate, InvestorDetail, InvestorRead, InvestorUpdate
from app.core.exceptions import NotFoundError
from app.infrastructure.database.models import User
from app.infrastructure.database.session import get_db
from app.infrastructure.repositories.investor_repo import InvestorRepository

router = APIRouter(prefix="/investors", tags=["investors"])


@router.get("", response_model=Page[InvestorRead])
async def list_investors(
    page: int = Query(1, ge=1),
    page_size: int = Query(20, ge=1, le=100),
    query: str | None = None,
    sector: str | None = None,
    stage: str | None = None,
    geography: str | None = None,
    _: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    pagination = PaginationParams(page=page, page_size=page_size)
    rows, total = await InvestorRepository(session).search(
        offset=pagination.offset,
        limit=pagination.limit,
        query=query,
        sector=sector,
        stage=stage,
        geography=geography,
    )
    return Page(items=rows, total=total, page=page, page_size=page_size)


@router.post("", response_model=InvestorRead, status_code=status.HTTP_201_CREATED)
async def create_investor(
    payload: InvestorCreate,
    _: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    repo = InvestorRepository(session)
    data = payload.model_dump()
    data["slug"] = data.get("slug") or await _unique_slug(session, data["name"])
    return await repo.create(data)


@router.get("/{investor_id}", response_model=InvestorDetail)
async def get_investor(
    investor_id: UUID,
    _: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    investor = await InvestorRepository(session).get_detail(investor_id)
    if investor is None:
        raise NotFoundError("Investor not found")
    return investor


@router.patch("/{investor_id}", response_model=InvestorRead)
async def update_investor(
    investor_id: UUID,
    payload: InvestorUpdate,
    _: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    repo = InvestorRepository(session)
    investor = await repo.get(investor_id)
    if investor is None:
        raise NotFoundError("Investor not found")
    data = payload.model_dump(exclude_unset=True)
    if data.get("slug") is None and data.get("name"):
        data["slug"] = await _unique_slug(session, data["name"])
    return await repo.update(investor, data)


@router.delete("/{investor_id}", status_code=status.HTTP_204_NO_CONTENT)
async def delete_investor(
    investor_id: UUID,
    _: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    repo = InvestorRepository(session)
    investor = await repo.get(investor_id)
    if investor is None:
        raise NotFoundError("Investor not found")
    await repo.delete(investor)
    return Response(status_code=status.HTTP_204_NO_CONTENT)


async def _unique_slug(session: AsyncSession, name: str) -> str:
    repo = InvestorRepository(session)
    base = re.sub(r"[^a-z0-9]+", "-", name.lower()).strip("-") or "investor"
    slug = base
    suffix = 2
    while await repo.get_by_slug(slug):
        slug = f"{base}-{suffix}"
        suffix += 1
    return slug
