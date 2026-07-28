"""Aggregate API v1 router."""

from fastapi import APIRouter

from app.api.v1 import (
    admin,
    auth,
    crawler,
    dashboard,
    discovery,
    gmail,
    investors,
    matches,
    outreach,
    pipeline,
    recommendations,
    search,
    search_profiles,
    smart_replies,
    sourcing,
    startups,
    workspace,
    ws_sourcing,
)

api_router = APIRouter()
api_router.include_router(auth.router)
api_router.include_router(startups.router)
api_router.include_router(discovery.router)
api_router.include_router(investors.router)
api_router.include_router(matches.router)
api_router.include_router(pipeline.router)
api_router.include_router(outreach.router)
api_router.include_router(recommendations.router)
api_router.include_router(dashboard.router)
api_router.include_router(search.router)
api_router.include_router(admin.router)
api_router.include_router(crawler.router)
api_router.include_router(workspace.router)
api_router.include_router(search_profiles.router)
api_router.include_router(sourcing.router)
api_router.include_router(gmail.router)
api_router.include_router(smart_replies.router)
api_router.include_router(ws_sourcing.router)
