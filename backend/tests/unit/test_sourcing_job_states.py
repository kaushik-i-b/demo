"""Tests for V2 sourcing job state transitions and start gate."""

from __future__ import annotations

from uuid import uuid4

import pytest

from app.application.services.sourcing_job_service import SourcingJobService
from app.core.exceptions import ConflictError, ValidationAppError
from app.infrastructure.database.models import (
    SourcingJob,
    SourcingJobStatus,
    User,
    UserRole,
)


class FakeSession:
    def __init__(self) -> None:
        self.added = []
        self.commits = 0

    def add(self, obj) -> None:
        self.added.append(obj)

    async def flush(self) -> None:
        return None

    async def refresh(self, obj, *args, **kwargs) -> None:
        return None

    async def commit(self) -> None:
        self.commits += 1


@pytest.fixture
def user():
    return User(
        id=uuid4(),
        email="founder@example.com",
        hashed_password="hash",
        full_name="Founder",
        role=UserRole.FOUNDER,
        is_active=True,
    )


def _job(user, *, status=SourcingJobStatus.WAITING_APPROVAL, plan=None):
    return SourcingJob(
        id=uuid4(),
        startup_id=uuid4(),
        search_profile_id=uuid4(),
        created_by=user.id,
        status=status,
        plan=plan if plan is not None else {"queries": ["seed ai investors"]},
        progress={},
    )


async def test_start_sourcing_requires_reviewed_plan(user):
    service = SourcingJobService(FakeSession())
    job = _job(user, plan={})

    async def get_for_user(_user, _job_id):
        return job

    service.get_for_user = get_for_user

    with pytest.raises(ValidationAppError):
        await service.start_sourcing(user, job.id, schedule=False)

    assert job.status == SourcingJobStatus.WAITING_APPROVAL


async def test_start_sourcing_sets_queued_without_running_pipeline(user):
    session = FakeSession()
    service = SourcingJobService(session)
    job = _job(user)

    async def get_for_user(_user, _job_id):
        return job

    service.get_for_user = get_for_user

    updated = await service.start_sourcing(user, job.id, schedule=False)

    assert updated is job
    assert job.status == SourcingJobStatus.QUEUED
    assert job.approved_at is not None
    assert job.started_at is not None
    assert job.current_phase == SourcingJobStatus.QUEUED.value
    assert session.commits == 0
    assert len(session.added) == 1


async def test_start_sourcing_rejects_running_or_terminal_jobs(user):
    service = SourcingJobService(FakeSession())
    job = _job(user, status=SourcingJobStatus.DISCOVERING)

    async def get_for_user(_user, _job_id):
        return job

    service.get_for_user = get_for_user

    with pytest.raises(ConflictError):
        await service.start_sourcing(user, job.id, schedule=False)

    job.status = SourcingJobStatus.COMPLETED
    with pytest.raises(ConflictError):
        await service.start_sourcing(user, job.id, schedule=False)


async def test_pause_resume_cancel_transitions(user):
    session = FakeSession()
    service = SourcingJobService(session)
    job = _job(user, status=SourcingJobStatus.CRAWLING)

    async def get_for_user(_user, _job_id):
        return job

    service.get_for_user = get_for_user

    await service.pause(user, job.id)
    assert job.status == SourcingJobStatus.PAUSED
    assert job.paused_at is not None

    await service.resume(user, job.id, schedule=False)
    assert job.status == SourcingJobStatus.QUEUED
    assert job.paused_at is None

    await service.cancel(user, job.id)
    assert job.status == SourcingJobStatus.CANCELLED
    assert job.completed_at is not None
