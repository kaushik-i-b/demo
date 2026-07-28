"""WebSocket progress stream for sourcing jobs."""

from __future__ import annotations

import asyncio
from uuid import UUID

from fastapi import APIRouter, WebSocket, WebSocketDisconnect
from sqlalchemy import select

from app.core.security import decode_token
from app.infrastructure.database.models import SourcingJob, User, UserRole
from app.infrastructure.database.session import AsyncSessionLocal
from app.infrastructure.realtime.progress_hub import progress_hub
from app.infrastructure.repositories.user_repo import UserRepository

router = APIRouter(tags=["sourcing"])


@router.websocket("/ws/sourcing/{job_id}")
async def sourcing_progress_ws(websocket: WebSocket, job_id: UUID):
    token = websocket.query_params.get("token")
    if not token:
        await websocket.close(code=1008)
        return
    user = await _user_from_token(token)
    if user is None or not await _can_access_job(user, job_id):
        await websocket.close(code=1008)
        return

    await websocket.accept()
    queue = await progress_hub.subscribe(job_id)
    try:
        await websocket.send_json(
            {"job_id": str(job_id), "phase": "connected", "message": "Connected"}
        )
        while True:
            try:
                event = await asyncio.wait_for(queue.get(), timeout=30)
                await websocket.send_json(event)
            except asyncio.TimeoutError:
                await websocket.send_json({"type": "ping", "job_id": str(job_id)})
    except WebSocketDisconnect:
        pass
    finally:
        await progress_hub.unsubscribe(job_id, queue)


async def _user_from_token(token: str) -> User | None:
    try:
        payload = decode_token(token)
        if payload.get("type") != "access" or not payload.get("sub"):
            return None
        user_id = UUID(str(payload["sub"]))
    except Exception:
        return None
    async with AsyncSessionLocal() as session:
        user = await UserRepository(session).get(user_id)
        if user is None or not user.is_active:
            return None
        return user


async def _can_access_job(user: User, job_id: UUID) -> bool:
    async with AsyncSessionLocal() as session:
        stmt = select(SourcingJob).where(SourcingJob.id == job_id)
        if user.role != UserRole.ADMIN:
            stmt = stmt.where(SourcingJob.created_by == user.id)
        return (await session.execute(stmt)).scalars().first() is not None
