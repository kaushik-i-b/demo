"""FastAPI dependencies for auth, authorization, rate limiting, and sessions."""

from __future__ import annotations

import time
from collections import defaultdict, deque
from uuid import UUID

from fastapi import Depends, Request
from fastapi.security import OAuth2PasswordBearer
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.config import get_settings
from app.core.exceptions import ForbiddenError, RateLimitError, UnauthorizedError
from app.core.security import decode_token
from app.infrastructure.database.models import User, UserRole
from app.infrastructure.database.session import get_db
from app.infrastructure.repositories.user_repo import UserRepository

oauth2_scheme = OAuth2PasswordBearer(tokenUrl="/api/v1/auth/login")
_rate_buckets: dict[str, deque[float]] = defaultdict(deque)


async def get_current_user(
    token: str = Depends(oauth2_scheme),
    session: AsyncSession = Depends(get_db),
) -> User:
    try:
        payload = decode_token(token)
    except ValueError as exc:
        raise UnauthorizedError("Invalid or expired token") from exc
    if payload.get("type") != "access" or not payload.get("sub"):
        raise UnauthorizedError("Invalid access token")
    try:
        user_id = UUID(str(payload["sub"]))
    except ValueError as exc:
        raise UnauthorizedError("Invalid token subject") from exc
    user = await UserRepository(session).get(user_id)
    if user is None or not user.is_active:
        raise UnauthorizedError("User account is unavailable")
    return user


async def require_admin(user: User = Depends(get_current_user)) -> User:
    if user.role != UserRole.ADMIN:
        raise ForbiddenError("Administrator access required")
    return user


def client_identifier(request: Request) -> str:
    forwarded_for = request.headers.get("x-forwarded-for")
    if forwarded_for:
        return forwarded_for.split(",")[0].strip()
    return request.client.host if request.client else "unknown"


def rate_limit_key(request: Request, user: User | None = None) -> str:
    if user is not None:
        return f"user:{user.id}"
    return f"ip:{client_identifier(request)}"


def check_rate_limit(key: str, *, limit: int | None = None, window_seconds: int = 60) -> None:
    settings = get_settings()
    max_requests = limit or settings.rate_limit_per_minute
    now = time.monotonic()
    bucket = _rate_buckets[key]
    while bucket and now - bucket[0] > window_seconds:
        bucket.popleft()
    if len(bucket) >= max_requests:
        raise RateLimitError("Rate limit exceeded")
    bucket.append(now)
