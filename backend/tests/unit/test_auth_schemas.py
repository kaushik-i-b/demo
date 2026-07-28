"""Tests for authentication DTO validation."""

from __future__ import annotations

from datetime import datetime, timezone
from uuid import uuid4

import pytest
from pydantic import ValidationError

from app.application.dto.auth import TokenResponse, UserCreate, UserLogin, UserRead
from app.infrastructure.database.models import UserRole


def test_user_create_accepts_valid_payload_and_defaults_role():
    payload = UserCreate(
        email="FOUNDER@example.com",
        password="long-enough-password",
        full_name="Ada Founder",
    )

    assert str(payload.email) == "FOUNDER@example.com"
    assert payload.role == UserRole.FOUNDER


@pytest.mark.parametrize(
    "payload",
    [
        {"email": "not-an-email", "password": "long-enough", "full_name": "Ada"},
        {"email": "ada@example.com", "password": "short", "full_name": "Ada"},
        {"email": "ada@example.com", "password": "long-enough", "full_name": ""},
    ],
)
def test_user_create_rejects_invalid_payloads(payload):
    with pytest.raises(ValidationError):
        UserCreate(**payload)


def test_user_login_requires_valid_email():
    with pytest.raises(ValidationError):
        UserLogin(email="bad", password="any")

    login = UserLogin(email="ada@example.com", password="any")

    assert str(login.email) == "ada@example.com"
    assert login.password == "any"


def test_token_response_defaults_bearer_type():
    response = TokenResponse(access_token="access", refresh_token="refresh")

    assert response.token_type == "bearer"


def test_user_read_validates_from_attributes_shape():
    response = UserRead(
        id=uuid4(),
        email="ada@example.com",
        full_name="Ada Founder",
        role=UserRole.ADMIN,
        is_active=True,
        last_login_at=None,
        created_at=datetime.now(timezone.utc),
        updated_at=datetime.now(timezone.utc),
    )

    assert response.role == UserRole.ADMIN
    assert response.is_active is True
