"""Integration coverage for API health endpoint."""

from __future__ import annotations

from fastapi.testclient import TestClient


def test_health_endpoint_returns_status_when_database_is_available(require_db):
    from app.main import app

    client = TestClient(app)
    response = client.get("/health")

    assert response.status_code == 200
    payload = response.json()
    assert payload["status"] == "healthy"
    assert payload["database"] == "ok"
    assert "timestamp" in payload
