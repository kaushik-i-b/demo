"""Integration coverage for auth routes with mocked service behavior."""

from __future__ import annotations

from datetime import datetime, timezone
from uuid import uuid4

from fastapi.testclient import TestClient


async def _fake_db():
    yield object()


def _auth_payload(email: str):
    now = datetime.now(timezone.utc).isoformat()
    return {
        "user": {
            "id": str(uuid4()),
            "email": email,
            "full_name": "Ada Founder",
            "role": "founder",
            "is_active": True,
            "last_login_at": None,
            "created_at": now,
            "updated_at": now,
        },
        "tokens": {
            "access_token": "access-token",
            "refresh_token": "refresh-token",
            "token_type": "bearer",
        },
    }


def test_register_and_login_routes_with_mocked_auth_service(require_db, monkeypatch):
    from app.main import app
    from app.api.v1 import auth as auth_routes

    async def fake_register(self, payload):
        return _auth_payload(str(payload.email))

    async def fake_login(self, payload):
        return _auth_payload(str(payload.email))

    monkeypatch.setattr(auth_routes.AuthService, "register", fake_register)
    monkeypatch.setattr(auth_routes.AuthService, "login", fake_login)
    app.dependency_overrides[auth_routes.get_db] = _fake_db

    try:
        client = TestClient(app)
        register = client.post(
            "/api/v1/auth/register",
            json={
                "email": "ada@example.com",
                "password": "long-enough-password",
                "full_name": "Ada Founder",
            },
        )
        login = client.post(
            "/api/v1/auth/login",
            json={"email": "ada@example.com", "password": "long-enough-password"},
        )
    finally:
        app.dependency_overrides.pop(auth_routes.get_db, None)

    assert register.status_code == 200
    assert register.json()["tokens"]["token_type"] == "bearer"
    assert login.status_code == 200
    assert login.json()["user"]["email"] == "ada@example.com"
