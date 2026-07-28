"""Background job repository."""

from __future__ import annotations

from datetime import datetime, timezone
from uuid import UUID

from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.infrastructure.database.models import Job, JobStatus, JobType
from app.infrastructure.repositories.base import AsyncRepository


class JobRepository(AsyncRepository[Job]):
    model = Job

    def __init__(self, session: AsyncSession) -> None:
        super().__init__(session, Job)

    async def enqueue(
        self,
        job_type: JobType,
        payload: dict,
        *,
        created_by: UUID | None = None,
        scheduled_at: datetime | None = None,
        max_attempts: int = 3,
    ) -> Job:
        return await self.create(
            {
                "job_type": job_type,
                "payload": payload,
                "created_by": created_by,
                "scheduled_at": scheduled_at,
                "max_attempts": max_attempts,
            }
        )

    async def next_pending(self, *, limit: int = 10) -> list[Job]:
        now = datetime.now(timezone.utc)
        stmt = (
            select(Job)
            .where(
                Job.status == JobStatus.PENDING,
                (Job.scheduled_at.is_(None)) | (Job.scheduled_at <= now),
            )
            .order_by(Job.scheduled_at.asc().nulls_first(), Job.created_at.asc())
            .limit(limit)
        )
        return await self.scalar_list(stmt)

    async def mark_running(self, job: Job) -> Job:
        job.status = JobStatus.RUNNING
        job.started_at = datetime.now(timezone.utc)
        job.attempts += 1
        await self.session.flush()
        return job

    async def mark_completed(self, job: Job, result: dict | None = None) -> Job:
        job.status = JobStatus.COMPLETED
        job.result = result or {}
        job.completed_at = datetime.now(timezone.utc)
        await self.session.flush()
        return job

    async def mark_failed(self, job: Job, error: str) -> Job:
        job.error_message = error
        job.completed_at = datetime.now(timezone.utc)
        job.status = (
            JobStatus.PENDING if job.attempts < job.max_attempts else JobStatus.FAILED
        )
        await self.session.flush()
        return job

    async def list_jobs(
        self,
        *,
        status: JobStatus | None = None,
        job_type: JobType | None = None,
        offset: int = 0,
        limit: int = 100,
    ) -> tuple[list[Job], int]:
        stmt = select(Job)
        if status is not None:
            stmt = stmt.where(Job.status == status)
        if job_type is not None:
            stmt = stmt.where(Job.job_type == job_type)
        total = await self.count(stmt)
        rows = await self.scalar_list(
            stmt.order_by(Job.created_at.desc()).offset(offset).limit(limit)
        )
        return rows, total
