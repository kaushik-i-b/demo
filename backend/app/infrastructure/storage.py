"""Secure file upload utilities."""

from __future__ import annotations

import re
import uuid
from pathlib import Path

import aiofiles
from fastapi import UploadFile

from app.core.config import get_settings
from app.core.exceptions import ValidationAppError
from app.core.logging import get_logger

logger = get_logger(__name__)

SAFE_NAME = re.compile(r"[^a-zA-Z0-9._-]+")


async def save_upload(file: UploadFile, *, subdirectory: str = "startups") -> str:
    """Save an uploaded file with extension allow-list and size checks."""
    settings = get_settings()
    if not file.filename:
        raise ValidationAppError("Filename is required")

    suffix = Path(file.filename).suffix.lower()
    if suffix not in settings.allowed_extensions:
        raise ValidationAppError(
            f"File type {suffix or '(none)'} not allowed",
            details={"allowed": settings.allowed_extensions},
        )

    content = await file.read()
    if len(content) > settings.max_upload_bytes:
        raise ValidationAppError(
            f"File exceeds {settings.max_upload_size_mb}MB limit",
            details={"size": len(content)},
        )
    if len(content) == 0:
        raise ValidationAppError("Empty file")

    safe_stem = SAFE_NAME.sub("_", Path(file.filename).stem)[:80] or "file"
    filename = f"{uuid.uuid4().hex}_{safe_stem}{suffix}"
    dest_dir = Path(settings.upload_dir) / subdirectory
    dest_dir.mkdir(parents=True, exist_ok=True)
    dest = dest_dir / filename

    async with aiofiles.open(dest, "wb") as out:
        await out.write(content)

    relative = str(Path(subdirectory) / filename)
    logger.info("file_uploaded", path=relative, size=len(content), content_type=file.content_type)
    return relative
