# Module guide – FundRaise AI

This document maps product modules to code paths.

## Module 1 – Startup Profile
- API: `backend/app/api/v1/startups.py`
- Service: `backend/app/application/services/startup_service.py`
- UI: `frontend/src/pages/StartupProfilePage.tsx`

## Module 2 – Investor Discovery
- API: `backend/app/api/v1/discovery.py`
- Service: `backend/app/application/services/discovery_service.py`
- UI: `frontend/src/pages/DiscoveryPage.tsx`

## Module 3 – Crawler Engine
- API: `backend/app/api/v1/crawler.py`
- Pipeline: `backend/app/infrastructure/crawler/`
- Service: `backend/app/application/services/crawler_service.py`

## Module 4 – Knowledge Graph
- Models: `backend/app/infrastructure/database/models.py`
- Repos: `investor_repo.py`, `search_repo.py`
- UI: `InvestorsPage.tsx`, `InvestorDetailPage.tsx`

## Module 5 – Matching Engine
- API: `backend/app/api/v1/matches.py`
- Service: `matching_service.py` (deterministic weights)
- UI: `MatchesPage.tsx`

## Module 6 – Fundraising CRM
- API: `backend/app/api/v1/pipeline.py`
- Service: `pipeline_service.py`
- UI: `PipelinePage.tsx`, `PipelineDetailPage.tsx`

## Module 7 – AI Outreach
- API: `backend/app/api/v1/outreach.py`
- Service: `outreach_service.py`
- UI: `OutreachPage.tsx`

## Module 8 – Recommendations
- API: `backend/app/api/v1/recommendations.py`
- Service: `recommendation_service.py`
- UI: `RecommendationsPage.tsx`

## Module 9 – Dashboard
- API: `backend/app/api/v1/dashboard.py`
- Service: `dashboard_service.py`
- UI: `DashboardPage.tsx`

## Module 10 – Background Workers
- `backend/app/workers/scheduler.py`
- `backend/app/workers/tasks.py`

## Module 11 – Search
- API: `backend/app/api/v1/search.py`
- Service: `search_service.py`
- UI: `SearchPage.tsx`

## Module 12 – Admin
- API: `backend/app/api/v1/admin.py`
- Service: `admin_service.py`
- UI: `AdminPage.tsx`
