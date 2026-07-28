"""Tests for password hashing and JWT helpers."""

from __future__ import annotations

from datetime import timedelta
from uuid import uuid4

import pytest

from app.core.security import (
    create_access_token,
    create_refresh_token,
    decode_token,
    hash_password,
    verify_password,
)


def test_hash_and_verify_password_round_trip():
    password = "correct horse battery staple"

    hashed = hash_password(password)

    assert hashed != password
    assert verify_password(password, hashed)
    assert not verify_password("wrong password", hashed)


def test_create_and_decode_access_token_contains_expected_claims():
    user_id = uuid4()

    token = create_access_token(
        user_id,
        role="admin",
        expires_delta=timedelta(minutes=5),
        extra_claims={"tenant": "fundraise"},
    )
    payload = decode_token(token)

    assert payload["sub"] == str(user_id)
    assert payload["role"] == "admin"
    assert payload["type"] == "access"
    assert payload["tenant"] == "fundraise"
    assert "exp" in payload
    assert "iat" in payload


def test_create_and_decode_refresh_token_contains_refresh_type():
    user_id = uuid4()

    token = create_refresh_token(user_id)
    payload = decode_token(token)

    assert payload["sub"] == str(user_id)
    assert payload["type"] == "refresh"


def test_decode_token_rejects_invalid_token():
    with pytest.raises(ValueError, match="Invalid or expired token"):
        decode_token("not-a-jwt")
