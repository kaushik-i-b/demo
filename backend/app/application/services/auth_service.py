"""Authentication service."""

from __future__ import annotations

from datetime import datetime, timezone
from uuid import UUID

from sqlalchemy.ext.asyncio import AsyncSession

from app.application.dto.auth import AuthResponse, TokenResponse, UserCreate, UserLogin
from app.core.exceptions import ConflictError, UnauthorizedError
from app.core.security import (
    create_access_token,
    create_refresh_token,
    decode_token,
    hash_password,
    verify_password,
)
from app.infrastructure.database.models import User
from app.infrastructure.repositories.user_repo import UserRepository


class AuthService:
    def __init__(self, session: AsyncSession) -> None:
        self.session = session
        self.users = UserRepository(session)

    async def register(self, payload: UserCreate) -> AuthResponse:
        existing = await self.users.get_by_email(payload.email)
        if existing is not None:
            raise ConflictError("A user with this email already exists")
        user = await self.users.create(
            {
                "email": payload.email.lower(),
                "hashed_password": hash_password(payload.password),
                "full_name": payload.full_name,
                "role": payload.role,
            }
        )
        return AuthResponse(user=user, tokens=self._tokens_for_user(user))

    async def login(self, payload: UserLogin) -> AuthResponse:
        user = await self.users.get_by_email(payload.email)
        if user is None or not verify_password(payload.password, user.hashed_password):
            raise UnauthorizedError("Invalid email or password")
        if not user.is_active:
            raise UnauthorizedError("User account is disabled")
        user.last_login_at = datetime.now(timezone.utc)
        await self.session.flush()
        return AuthResponse(user=user, tokens=self._tokens_for_user(user))

    async def refresh(self, refresh_token: str) -> TokenResponse:
        try:
            payload = decode_token(refresh_token)
        except ValueError as exc:
            raise UnauthorizedError("Invalid refresh token") from exc
        if payload.get("type") != "refresh" or not payload.get("sub"):
            raise UnauthorizedError("Invalid refresh token")
        try:
            user_id = UUID(str(payload["sub"]))
        except ValueError as exc:
            raise UnauthorizedError("Invalid refresh token subject") from exc
        user = await self.users.get(user_id)
        if user is None or not user.is_active:
            raise UnauthorizedError("User account is unavailable")
        return self._tokens_for_user(user)

    @staticmethod
    def _tokens_for_user(user: User) -> TokenResponse:
        return TokenResponse(
            access_token=create_access_token(user.id, role=user.role.value),
            refresh_token=create_refresh_token(user.id),
        )
