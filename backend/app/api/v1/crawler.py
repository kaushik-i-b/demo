"""Crawler routes."""

from __future__ import annotations

from fastapi import APIRouter, Depends, status
from pydantic import BaseModel, Field
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user
from app.application.services.crawler_service import CrawlerService
from app.infrastructure.database.models import User
from app.infrastructure.database.session import get_db

router = APIRouter(prefix="/crawler", tags=["crawler"])


class CrawlRequest(BaseModel):
    url: str
    max_pages: int | None = Field(default=None, ge=1, le=100)


class CrawlEnqueueRequest(BaseModel):
    urls: list[str] = Field(min_length=1, max_length=100)


@router.post("/crawl")
async def crawl_now(
    payload: CrawlRequest,
    _: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    return await CrawlerService(session).crawl_url(
        payload.url,
        max_pages=payload.max_pages,
    )


@router.post("/enqueue", status_code=status.HTTP_202_ACCEPTED)
async def enqueue_crawl(
    payload: CrawlEnqueueRequest,
    user: User = Depends(get_current_user),
    session: AsyncSession = Depends(get_db),
):
    job = await CrawlerService(session).enqueue_crawl(payload.urls, user=user)
    return {"job_id": str(job.id), "status": job.status.value}
