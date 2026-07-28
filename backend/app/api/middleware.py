"""API middleware and exception handlers."""

from __future__ import annotations

import time
from collections.abc import Awaitable, Callable

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError, ResponseValidationError
from fastapi.responses import JSONResponse
from starlette.middleware.base import BaseHTTPMiddleware
from starlette.responses import Response

from app.api.deps import check_rate_limit, client_identifier
from app.core.config import get_settings
from app.core.exceptions import AppError, RateLimitError
from app.core.logging import get_logger
from app.infrastructure.database.models import AuditLog
from app.infrastructure.database.session import AsyncSessionLocal

logger = get_logger(__name__)

_RATE_LIMIT_EXEMPT_PREFIXES = (
    "/health",
    "/docs",
    "/openapi.json",
    "/redoc",
    "/assets/",
    "/favicon",
)


class RateLimitMiddleware(BaseHTTPMiddleware):
    async def dispatch(
        self,
        request: Request,
        call_next: Callable[[Request], Awaitable[Response]],
    ) -> Response:
        path = request.url.path
        if any(path == prefix or path.startswith(prefix) for prefix in _RATE_LIMIT_EXEMPT_PREFIXES):
            return await call_next(request)

        settings = get_settings()
        authenticated = bool(request.headers.get("authorization"))
        limit = (
            settings.rate_limit_authenticated_per_minute
            if authenticated
            else settings.rate_limit_per_minute
        )
        key = f"ip:{client_identifier(request)}"
        if authenticated:
            # Prefer per-IP+auth bucket so polling UIs share headroom without
            # colliding with anonymous traffic.
            key = f"auth:{client_identifier(request)}"

        try:
            check_rate_limit(key, limit=limit)
        except RateLimitError as exc:
            # Return directly — raising inside BaseHTTPMiddleware becomes an
            # ExceptionGroup and leaks HTML tracebacks to the SPA.
            return JSONResponse(
                status_code=exc.status_code,
                content={
                    "code": exc.code,
                    "message": exc.message,
                    "details": exc.details,
                },
                headers={"Retry-After": "15"},
            )
        return await call_next(request)


class AuditMiddleware(BaseHTTPMiddleware):
    async def dispatch(
        self,
        request: Request,
        call_next: Callable[[Request], Awaitable[Response]],
    ) -> Response:
        start = time.monotonic()
        response = await call_next(request)
        duration_ms = round((time.monotonic() - start) * 1000, 2)
        logger.info(
            "request_completed",
            method=request.method,
            path=request.url.path,
            status_code=response.status_code,
            duration_ms=duration_ms,
        )
        if request.method not in {"GET", "HEAD", "OPTIONS"}:
            await self._write_audit(request, response.status_code, duration_ms)
        return response

    async def _write_audit(
        self,
        request: Request,
        status_code: int,
        duration_ms: float,
    ) -> None:
        try:
            async with AsyncSessionLocal() as session:
                session.add(
                    AuditLog(
                        action=f"{request.method} {request.url.path}",
                        resource_type="http_request",
                        ip_address=client_identifier(request),
                        details={
                            "status_code": status_code,
                            "duration_ms": duration_ms,
                            "query": str(request.url.query),
                        },
                    )
                )
                await session.commit()
        except Exception as exc:
            logger.warning("audit_log_failed", error=str(exc))


def setup_exception_handlers(app: FastAPI) -> None:
    @app.exception_handler(AppError)
    async def app_error_handler(_: Request, exc: AppError) -> JSONResponse:
        return JSONResponse(
            status_code=exc.status_code,
            content={
                "code": exc.code,
                "message": exc.message,
                "details": exc.details,
            },
        )

    @app.exception_handler(RequestValidationError)
    async def validation_error_handler(
        _: Request,
        exc: RequestValidationError,
    ) -> JSONResponse:
        return JSONResponse(
            status_code=422,
            content={
                "code": "validation_error",
                "message": "Request validation failed",
                "details": {"errors": exc.errors()},
            },
        )

    @app.exception_handler(ResponseValidationError)
    async def response_validation_error_handler(
        request: Request,
        exc: ResponseValidationError,
    ) -> JSONResponse:
        logger.exception("response_validation_error", path=request.url.path, error=str(exc))
        return JSONResponse(
            status_code=500,
            content={
                "code": "response_validation_error",
                "message": "Server failed to serialize the response",
                "details": {},
            },
        )

    @app.exception_handler(Exception)
    async def unhandled_error_handler(request: Request, exc: Exception) -> JSONResponse:
        logger.exception("unhandled_error", path=request.url.path, error=str(exc))
        return JSONResponse(
            status_code=500,
            content={
                "code": "internal_error",
                "message": "Internal server error",
                "details": {},
            },
        )
