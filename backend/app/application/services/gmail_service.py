"""Gmail OAuth, encrypted token storage, drafts, and explicit sends."""

from __future__ import annotations

import base64
import hashlib
from datetime import datetime, timedelta, timezone
from email.message import EmailMessage
from urllib.parse import urlencode
from uuid import UUID

import httpx
from cryptography.fernet import Fernet
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.application.dto.gmail import EmailDraftCreate, EmailDraftUpdate
from app.core.config import get_settings
from app.core.exceptions import AppError, ConflictError, NotFoundError
from app.infrastructure.database.models import EmailDraft, GmailConnection, User
from app.infrastructure.repositories.base import AsyncRepository

GMAIL_SCOPES = [
    "openid",
    "email",
    "https://www.googleapis.com/auth/gmail.compose",
    "https://www.googleapis.com/auth/gmail.send",
]
GOOGLE_AUTH_URL = "https://accounts.google.com/o/oauth2/v2/auth"
GOOGLE_TOKEN_URL = "https://oauth2.googleapis.com/token"
GOOGLE_USERINFO_URL = "https://openidconnect.googleapis.com/v1/userinfo"
GMAIL_API_BASE = "https://gmail.googleapis.com/gmail/v1/users/me"


class GmailService:
    def __init__(self, session: AsyncSession) -> None:
        self.session = session
        self.drafts = AsyncRepository[EmailDraft](session, EmailDraft)
        self.connections = AsyncRepository[GmailConnection](session, GmailConnection)

    def authorization_url(self, user: User) -> dict:
        if self._demo_enabled():
            # Frontend should call /gmail/demo-connect instead; keep a friendly error.
            raise AppError(
                "Gmail is running in demo mode — use Connect Demo Gmail",
                code="gmail_demo_mode",
                status_code=400,
            )
        settings = self._require_settings()
        state = self._state_for_user(user)
        params = {
            "client_id": settings.gmail_client_id,
            "redirect_uri": settings.gmail_redirect_uri,
            "response_type": "code",
            "scope": " ".join(GMAIL_SCOPES),
            "access_type": "offline",
            "prompt": "consent",
            "state": state,
        }
        url = f"{GOOGLE_AUTH_URL}?{urlencode(params)}"
        return {
            "authorization_url": url,
            "authorize_url": url,
            "state": state,
            "scopes": GMAIL_SCOPES,
        }

    async def connect_demo(self, user: User) -> GmailConnection:
        """Create a local demo Gmail connection without Google OAuth."""
        if not self._demo_enabled():
            raise AppError(
                "Gmail demo mode is disabled",
                code="gmail_demo_disabled",
                status_code=400,
            )
        settings = get_settings()
        email = settings.gmail_demo_email or user.email
        token_data = {
            "access_token": f"demo-access-{user.id}",
            "refresh_token": f"demo-refresh-{user.id}",
            "expires_in": 60 * 60 * 24 * 30,
            "scope": " ".join(GMAIL_SCOPES) + " demo",
        }
        return await self._upsert_connection(user, email, token_data)

    async def exchange_code(
        self,
        user: User,
        code: str,
        *,
        state: str | None = None,
    ) -> GmailConnection:
        if self._demo_enabled() and (code or "").startswith("demo"):
            return await self.connect_demo(user)
        settings = self._require_settings()
        if state and state != self._state_for_user(user):
            raise AppError("Invalid Gmail OAuth state", code="gmail_oauth_state", status_code=400)
        async with httpx.AsyncClient(timeout=30) as client:
            token_response = await client.post(
                GOOGLE_TOKEN_URL,
                data={
                    "client_id": settings.gmail_client_id,
                    "client_secret": settings.gmail_client_secret,
                    "code": code,
                    "grant_type": "authorization_code",
                    "redirect_uri": settings.gmail_redirect_uri,
                },
            )
            if token_response.status_code >= 400:
                raise AppError(
                    "Gmail OAuth code exchange failed",
                    code="gmail_oauth_failed",
                    status_code=400,
                    details={"status_code": token_response.status_code},
                )
            token_data = token_response.json()
            email = await self._gmail_email(client, token_data.get("access_token")) or user.email
        return await self._upsert_connection(user, email, token_data)

    async def status(self, user: User) -> dict:
        settings = get_settings()
        demo = self._demo_enabled()
        oauth_configured = bool(
            settings.gmail_client_id
            and settings.gmail_client_secret
            and settings.gmail_redirect_uri
        )
        configured = demo or oauth_configured
        connection = await self._active_connection(user.id)
        if not configured:
            return {
                "connected": False,
                "configured": False,
                "demo_mode": False,
                "email": None,
                "scopes": [],
                "token_expiry": None,
                "redirect_uri": settings.gmail_redirect_uri,
                "message": (
                    "Gmail OAuth is not configured. Set GMAIL_CLIENT_ID, "
                    "GMAIL_CLIENT_SECRET, and GMAIL_REDIRECT_URI, then restart the API."
                ),
            }
        if connection is None:
            return {
                "connected": False,
                "configured": True,
                "demo_mode": demo,
                "email": None,
                "scopes": [],
                "token_expiry": None,
                "redirect_uri": settings.gmail_redirect_uri,
                "message": (
                    "Demo mode is on — connect a local Gmail workspace without Google OAuth."
                    if demo
                    else "Connect Gmail to create drafts and approve sends."
                ),
            }
        return {
            "connected": True,
            "configured": True,
            "demo_mode": demo or self._is_demo_connection(connection),
            "email": connection.email,
            "scopes": connection.scopes or [],
            "token_expiry": connection.token_expiry,
            "redirect_uri": settings.gmail_redirect_uri,
            "message": (
                "Demo Gmail connected. Drafts and sends stay local — no real email is delivered."
                if demo or self._is_demo_connection(connection)
                else None
            ),
        }

    async def disconnect(self, user: User) -> None:
        connection = await self._active_connection(user.id)
        if connection is None:
            return
        await self.session.delete(connection)
        await self.session.flush()

    async def create_draft(self, user: User, payload: EmailDraftCreate) -> EmailDraft:
        draft = EmailDraft(
            user_id=user.id,
            pipeline_entry_id=payload.pipeline_entry_id,
            outreach_message_id=payload.outreach_message_id,
            to_email=str(payload.to_email),
            subject=payload.subject,
            body=payload.body,
            status="draft",
        )
        self.session.add(draft)
        await self.session.flush()
        connection = await self._active_connection(user.id)
        if payload.create_in_gmail and connection is not None:
            if self._demo_enabled() or self._is_demo_connection(connection):
                draft.gmail_draft_id = f"demo-draft-{draft.id}"
            else:
                self._require_settings()
                gmail_draft_id = await self._create_gmail_draft(connection, draft)
                draft.gmail_draft_id = gmail_draft_id
        await self.session.flush()
        await self.session.refresh(draft)
        return draft

    async def update_draft(
        self,
        user: User,
        draft_id: UUID,
        payload: EmailDraftUpdate,
    ) -> EmailDraft:
        draft = await self._draft_for_user(user, draft_id)
        if draft.status != "draft":
            raise ConflictError("Only unsent drafts can be edited")
        data = payload.model_dump(exclude_unset=True)
        for key, value in data.items():
            if value is not None:
                setattr(draft, key, str(value) if key == "to_email" else value)
        await self.session.flush()
        await self.session.refresh(draft)
        return draft

    async def approve_and_send(self, user: User, draft_id: UUID) -> EmailDraft:
        draft = await self._draft_for_user(user, draft_id)
        if draft.status == "sent":
            return draft
        if draft.status != "draft":
            raise ConflictError("Only draft emails can be approved and sent")
        connection = await self._active_connection(user.id)
        if connection is None:
            raise AppError(
                "Connect Gmail before approving and sending",
                code="gmail_not_connected",
                status_code=400,
            )
        if self._demo_enabled() or self._is_demo_connection(connection):
            draft.gmail_message_id = f"demo-msg-{draft.id}"
            if not draft.gmail_draft_id:
                draft.gmail_draft_id = f"demo-draft-{draft.id}"
        else:
            self._require_settings()
            message_id = await self._send_gmail_message(connection, draft)
            draft.gmail_message_id = message_id
        draft.status = "sent"
        draft.sent_at = datetime.now(timezone.utc)
        await self.session.flush()
        await self.session.refresh(draft)
        return draft

    async def list_drafts(self, user: User) -> list[EmailDraft]:
        stmt = (
            select(EmailDraft)
            .where(EmailDraft.user_id == user.id)
            .order_by(EmailDraft.created_at.desc())
        )
        return list((await self.session.execute(stmt)).scalars().all())

    async def _draft_for_user(self, user: User, draft_id: UUID) -> EmailDraft:
        stmt = select(EmailDraft).where(EmailDraft.id == draft_id, EmailDraft.user_id == user.id)
        draft = (await self.session.execute(stmt)).scalars().first()
        if draft is None:
            raise NotFoundError("Email draft not found")
        return draft

    async def _active_connection(self, user_id: UUID) -> GmailConnection | None:
        stmt = select(GmailConnection).where(
            GmailConnection.user_id == user_id,
            GmailConnection.is_active.is_(True),
        )
        return (await self.session.execute(stmt)).scalars().first()

    async def _upsert_connection(
        self,
        user: User,
        email: str,
        token_data: dict,
    ) -> GmailConnection:
        connection = await self._active_connection(user.id)
        if connection is None:
            connection = GmailConnection(
                user_id=user.id,
                email=email,
                access_token_encrypted="",
                is_active=True,
            )
            self.session.add(connection)
        connection.email = email
        connection.access_token_encrypted = self._encrypt(token_data["access_token"])
        refresh_token = token_data.get("refresh_token")
        if refresh_token:
            connection.refresh_token_encrypted = self._encrypt(refresh_token)
        connection.token_expiry = self._expiry(token_data.get("expires_in"))
        connection.scopes = (token_data.get("scope") or " ".join(GMAIL_SCOPES)).split()
        connection.is_active = True
        await self.session.flush()
        await self.session.refresh(connection)
        return connection

    async def _create_gmail_draft(
        self,
        connection: GmailConnection,
        draft: EmailDraft,
    ) -> str | None:
        token = await self._access_token(connection)
        async with httpx.AsyncClient(timeout=30) as client:
            response = await client.post(
                f"{GMAIL_API_BASE}/drafts",
                headers={"Authorization": f"Bearer {token}"},
                json={"message": {"raw": self._raw_message(draft)}},
            )
        if response.status_code >= 400:
            raise AppError(
                "Gmail draft creation failed",
                code="gmail_draft_failed",
                status_code=502,
                details={"status_code": response.status_code},
            )
        return response.json().get("id")

    async def _send_gmail_message(
        self,
        connection: GmailConnection,
        draft: EmailDraft,
    ) -> str | None:
        token = await self._access_token(connection)
        async with httpx.AsyncClient(timeout=30) as client:
            if draft.gmail_draft_id:
                response = await client.post(
                    f"{GMAIL_API_BASE}/drafts/send",
                    headers={"Authorization": f"Bearer {token}"},
                    json={"id": draft.gmail_draft_id},
                )
            else:
                response = await client.post(
                    f"{GMAIL_API_BASE}/messages/send",
                    headers={"Authorization": f"Bearer {token}"},
                    json={"raw": self._raw_message(draft)},
                )
        if response.status_code >= 400:
            raise AppError(
                "Gmail send failed",
                code="gmail_send_failed",
                status_code=502,
                details={"status_code": response.status_code},
            )
        data = response.json()
        return data.get("message", {}).get("id") or data.get("id")

    async def _access_token(self, connection: GmailConnection) -> str:
        now = datetime.now(timezone.utc)
        expiry = connection.token_expiry
        if expiry and expiry.tzinfo is None:
            expiry = expiry.replace(tzinfo=timezone.utc)
        if expiry is None or expiry > now + timedelta(seconds=60):
            return self._decrypt(connection.access_token_encrypted)
        if not connection.refresh_token_encrypted:
            return self._decrypt(connection.access_token_encrypted)
        settings = self._require_settings()
        async with httpx.AsyncClient(timeout=30) as client:
            response = await client.post(
                GOOGLE_TOKEN_URL,
                data={
                    "client_id": settings.gmail_client_id,
                    "client_secret": settings.gmail_client_secret,
                    "refresh_token": self._decrypt(connection.refresh_token_encrypted),
                    "grant_type": "refresh_token",
                },
            )
        if response.status_code >= 400:
            raise AppError(
                "Gmail token refresh failed",
                code="gmail_refresh_failed",
                status_code=400,
            )
        data = response.json()
        connection.access_token_encrypted = self._encrypt(data["access_token"])
        connection.token_expiry = self._expiry(data.get("expires_in"))
        await self.session.flush()
        return data["access_token"]

    async def _gmail_email(self, client: httpx.AsyncClient, access_token: str | None) -> str | None:
        if not access_token:
            return None
        response = await client.get(
            GOOGLE_USERINFO_URL,
            headers={"Authorization": f"Bearer {access_token}"},
        )
        if response.status_code >= 400:
            return None
        return response.json().get("email")

    def _encrypt(self, value: str) -> str:
        return self._fernet().encrypt(value.encode("utf-8")).decode("utf-8")

    def _decrypt(self, value: str) -> str:
        return self._fernet().decrypt(value.encode("utf-8")).decode("utf-8")

    @staticmethod
    def _raw_message(draft: EmailDraft) -> str:
        message = EmailMessage()
        message["To"] = draft.to_email
        message["Subject"] = draft.subject
        message.set_content(draft.body)
        encoded = base64.urlsafe_b64encode(message.as_bytes()).decode("utf-8")
        return encoded.rstrip("=")

    @staticmethod
    def _expiry(expires_in: int | str | None) -> datetime | None:
        if expires_in is None:
            return None
        return datetime.now(timezone.utc) + timedelta(seconds=int(expires_in))

    @staticmethod
    def _state_for_user(user: User) -> str:
        digest = hashlib.sha256(f"gmail:{user.id}:{get_settings().secret_key}".encode()).hexdigest()
        return f"gmail:{user.id}:{digest[:24]}"

    @staticmethod
    def _fernet() -> Fernet:
        digest = hashlib.sha256(get_settings().secret_key.encode("utf-8")).digest()
        return Fernet(base64.urlsafe_b64encode(digest))

    @staticmethod
    def _demo_enabled() -> bool:
        settings = get_settings()
        if settings.gmail_demo_mode:
            return True
        # Auto-demo when OAuth credentials are missing.
        return not (
            settings.gmail_client_id
            and settings.gmail_client_secret
            and settings.gmail_redirect_uri
        )

    @staticmethod
    def _is_demo_connection(connection: GmailConnection) -> bool:
        return "demo" in (connection.scopes or [])

    @staticmethod
    def _require_settings():
        settings = get_settings()
        if GmailService._demo_enabled():
            return settings
        if not (
            settings.gmail_client_id
            and settings.gmail_client_secret
            and settings.gmail_redirect_uri
        ):
            raise AppError(
                "Gmail OAuth credentials are not configured",
                code="gmail_not_configured",
                status_code=503,
            )
        return settings
