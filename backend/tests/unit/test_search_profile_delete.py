"""Tests for search profile archive/delete behavior."""

from __future__ import annotations

from uuid import uuid4

import pytest

from app.application.services.search_profile_service import SearchProfileService
from app.infrastructure.database.models import InvestorSearchProfile, User, UserRole


class FakeSession:
    def __init__(self) -> None:
        self.flushes = 0

    async def flush(self) -> None:
        self.flushes += 1


class FakeRepo:
    def __init__(self, profile: InvestorSearchProfile) -> None:
        self.profile = profile
        self.updated = None
        self.deleted = False

    async def get(self, _profile_id):
        return self.profile

    async def update(self, profile, data):
        for key, value in data.items():
            setattr(profile, key, value)
        self.updated = data
        return profile

    async def delete(self, _profile):
        self.deleted = True


@pytest.mark.asyncio
async def test_delete_archives_instead_of_hard_delete():
    profile = InvestorSearchProfile(
        id=uuid4(),
        startup_id=uuid4(),
        owner_id=uuid4(),
        name="Keep history",
        is_active=True,
    )
    user = User(
        id=profile.owner_id,
        email="founder@example.com",
        hashed_password="x",
        full_name="Founder",
        role=UserRole.FOUNDER,
        is_active=True,
    )
    service = SearchProfileService(FakeSession())
    service.repo = FakeRepo(profile)

    await service.delete(user, profile.id)

    assert profile.is_active is False
    assert service.repo.updated == {"is_active": False}
    assert service.repo.deleted is False
