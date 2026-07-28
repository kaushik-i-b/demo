"""Administrative routes."""

from __future__ import annotations

from datetime import datetime
from uuid import UUID

from fastapi import APIRouter, Depends, Query
from pydantic import BaseModel, ConfigDict, Field
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import require_admin
from app.application.dto.auth import UserRead
from app.application.dto.common import Page, PaginationParams
from app.application.services.admin_service import AdminService
from app.core.exceptions import NotFoundError
from app.infrastructure.database.models import JobStatus, JobType, User
from app.infrastructure.database.session import get_db

router = APIRouter(prefix="/admin", tags=["admin"])


class UserActiveUpdate(BaseModel):
    is_active: bool


class DomainBlacklistCreate(BaseModel):
    domain: str = Field(min_length=3, max_length=255)
    reason: str = Field(min_length=1)


class JobRead(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: UUID
    job_type: JobType
    status: JobStatus
    payload: dict
    result: dict
    error_message: str | None = None
    attempts: int
    max_attempts: int
    scheduled_at: datetime | None = None
    started_at: datetime | None = None
    completed_at: datetime | None = None
    created_by: UUID | None = None
    created_at: datetime


@router.get("/stats")
async def stats(
    _: User = Depends(require_admin),
    session: AsyncSession = Depends(get_db),
):
    return await AdminService(session).stats()


@router.get("/users", response_model=list[UserRead])
async def list_users(
    offset: int = Query(0, ge=0),
    limit: int = Query(100, ge=1, le=500),
    _: User = Depends(require_admin),
    session: AsyncSession = Depends(get_db),
):
    return await AdminService(session).list_users(offset=offset, limit=limit)


@router.patch("/users/{user_id}", response_model=UserRead)
async def set_user_active(
    user_id: UUID,
    payload: UserActiveUpdate,
    _: User = Depends(require_admin),
    session: AsyncSession = Depends(get_db),
):
    user = await AdminService(session).set_user_active(user_id, payload.is_active)
    if user is None:
        raise NotFoundError("User not found")
    return user


@router.get("/jobs", response_model=Page[JobRead])
async def list_jobs(
    page: int = Query(1, ge=1),
    page_size: int = Query(20, ge=1, le=100),
    status: JobStatus | None = None,
    _: User = Depends(require_admin),
    session: AsyncSession = Depends(get_db),
):
    pagination = PaginationParams(page=page, page_size=page_size)
    jobs, total = await AdminService(session).list_jobs(
        offset=pagination.offset,
        limit=pagination.limit,
        status=status,
    )
    return Page(items=jobs, total=total, page=page, page_size=page_size)


@router.post("/blacklist")
async def blacklist_domain(
    payload: DomainBlacklistCreate,
    user: User = Depends(require_admin),
    session: AsyncSession = Depends(get_db),
):
    item = await AdminService(session).blacklist_domain(
        payload.domain,
        payload.reason,
        user_id=user.id,
    )
    return {"id": str(item.id), "domain": item.domain, "reason": item.reason}
