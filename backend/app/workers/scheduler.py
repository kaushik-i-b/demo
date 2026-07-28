"""APScheduler setup for FundRaise AI background workers."""

from __future__ import annotations

import asyncio

from apscheduler.schedulers.asyncio import AsyncIOScheduler

from app.core.config import get_settings
from app.core.logging import get_logger, setup_logging
from app.workers.tasks import (
    enqueue_recrawls,
    process_pending_jobs,
    refresh_all_matches,
    refresh_news_metadata,
)

logger = get_logger(__name__)


def build_scheduler() -> AsyncIOScheduler:
    settings = get_settings()
    scheduler = AsyncIOScheduler(timezone="UTC")
    scheduler.add_job(process_pending_jobs, "interval", seconds=30, id="process-jobs")
    scheduler.add_job(
        enqueue_recrawls,
        "interval",
        hours=settings.worker_recrawl_interval_hours,
        id="enqueue-recrawls",
        coalesce=True,
        max_instances=1,
    )
    scheduler.add_job(
        refresh_all_matches,
        "interval",
        hours=settings.worker_match_refresh_interval_hours,
        id="refresh-matches",
        coalesce=True,
        max_instances=1,
    )
    scheduler.add_job(
        refresh_news_metadata,
        "interval",
        hours=settings.worker_news_refresh_interval_hours,
        id="refresh-news",
        coalesce=True,
        max_instances=1,
    )
    return scheduler


async def run_scheduler() -> None:
    setup_logging()
    scheduler = build_scheduler()
    scheduler.start()
    logger.info("worker_scheduler_started")
    try:
        while True:
            await asyncio.sleep(3600)
    finally:
        scheduler.shutdown(wait=False)
