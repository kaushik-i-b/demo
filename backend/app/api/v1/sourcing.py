"""V2 sourcing plan and job routes."""

from __future__ import annotations

from uuid import UUID

from fastapi import APIRouter, Depends, Query, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user
from app.application.dto.common import Page
from app.application.dto.sourcing import (
    DomainActionRequest,
    SourcingJobCreate,
    SourcingJobEventRead,
    SourcingJobRead,
    SourcingPlanRequest,
    SourcingPlanResponse,
    SourcingPlanUpdate,
    SourcingResultRead,
    SourcingResultUpdate,
)
from app.application.dto.common import PaginationParams
from app.application.services.search_profile_service import SearchProfileService
from app.application.services.sourcing_job_service import SourcingJobService
from app.application.services.sourcing_plan_service import SourcingPlanService
from app.infrastructure.database.models import SourcingJobStatus, User
from app.infrastructure.database.session import get_db

router = APIRouter(prefix="/sourcing", tags=["sourcing"])


@router.post("/plan", response_model=SourcingPlanResponse)
async def preview_plan(
    payload: SourcingPlanRequest,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    profile = await SearchProfileService(session).get_for_user(user, payload.search_profile_id)
    plan = await SourcingPlanService(session).preview(user, payload.search_profile_id)
    return SourcingPlanResponse(
        search_profile_id=profile.id,
        startup_id=profile.startup_id,
        plan=plan,
    )


@router.post("/jobs", response_model=SourcingJobRead, status_code=status.HTTP_201_CREATED)
async def create_job(
    payload: SourcingJobCreate,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await SourcingJobService(session).create_draft_job(user, payload.search_profile_id)


@router.get("/jobs", response_model=Page[SourcingJobRead])
async def list_jobs(
    page: int = Query(1, ge=1),
    page_size: int = Query(20, ge=1, le=100),
    startup_id: UUID | None = None,
    status: SourcingJobStatus | None = None,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await SourcingJobService(session).list_for_user(
        user,
        PaginationParams(page=page, page_size=page_size),
        startup_id=startup_id,
        status=status,
    )


@router.get("/jobs/{job_id}", response_model=SourcingJobRead)
async def get_job(
    job_id: UUID,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await SourcingJobService(session).get_for_user(user, job_id)


@router.patch("/jobs/{job_id}/plan", response_model=SourcingJobRead)
async def update_job_plan(
    job_id: UUID,
    payload: SourcingPlanUpdate,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await SourcingJobService(session).save_plan(user, job_id, payload.plan)


@router.post("/jobs/{job_id}/start", response_model=SourcingJobRead)
async def start_job(
    job_id: UUID,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await SourcingJobService(session).start_sourcing(user, job_id)


@router.post("/jobs/{job_id}/pause", response_model=SourcingJobRead)
async def pause_job(
    job_id: UUID,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await SourcingJobService(session).pause(user, job_id)


@router.post("/jobs/{job_id}/resume", response_model=SourcingJobRead)
async def resume_job(
    job_id: UUID,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await SourcingJobService(session).resume(user, job_id)


@router.post("/jobs/{job_id}/cancel", response_model=SourcingJobRead)
async def cancel_job(
    job_id: UUID,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await SourcingJobService(session).cancel(user, job_id)


@router.post("/jobs/{job_id}/exclude-domain", response_model=SourcingJobRead)
async def exclude_domain(
    job_id: UUID,
    payload: DomainActionRequest,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await SourcingJobService(session).exclude_domain(
        user,
        job_id,
        payload.domain,
        reason=payload.reason,
    )


@router.post("/jobs/{job_id}/skip-domain", response_model=SourcingJobRead)
async def skip_domain(
    job_id: UUID,
    payload: DomainActionRequest,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await SourcingJobService(session).skip_domain(
        user,
        job_id,
        payload.domain,
        reason=payload.reason,
    )


@router.get("/jobs/{job_id}/events", response_model=list[SourcingJobEventRead])
async def list_events(
    job_id: UUID,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await SourcingJobService(session).list_events(user, job_id)


@router.get("/jobs/{job_id}/results", response_model=list[SourcingResultRead])
async def list_results(
    job_id: UUID,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await SourcingJobService(session).list_results(user, job_id)


@router.patch("/results/{result_id}", response_model=SourcingResultRead)
async def update_result(
    result_id: UUID,
    payload: SourcingResultUpdate,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await SourcingJobService(session).update_result(user, result_id, payload)
