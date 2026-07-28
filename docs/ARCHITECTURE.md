# FundRaise AI – Architecture

## Overview

FundRaise AI follows **Clean Architecture** with clear dependency direction:

```
API (FastAPI routers)
        ↓
Application Services (use cases)
        ↓
Domain / DTOs
        ↓
Infrastructure (SQLAlchemy repos, Ollama, Crawler, Redis)
```

Dependencies point inward. Infrastructure implements interfaces used by application services.

## Layers

### Core (`app/core`)

- `config.py` — Pydantic Settings from environment
- `security.py` — bcrypt + JWT
- `logging.py` — structured JSON logging via structlog
- `exceptions.py` — typed application errors mapped to HTTP

### Domain & Persistence

ORM models live in `infrastructure/database/models.py` and map the knowledge graph:

| Entity | Relationships |
|--------|---------------|
| Startup | owned by User; has Matches, PipelineEntries |
| Investor | has Partners, Funds, PortfolioCompanies, CrawlRecords |
| Sector / Country / Stage | taxonomy nodes |
| KnowledgeEdge | generic typed edges with confidence + source URL |
| PipelineEntry | CRM card with Activities, StatusHistory, Outreach |
| Job | background work queue state |

Embeddings (`Vector(768)`) stored via **pgvector** on Startup, Investor, Partner, PortfolioCompany, Sector, Country for semantic search.

### Application Services

| Service | Responsibility |
|---------|----------------|
| AuthService | Register, login, token refresh |
| StartupService | Profile CRUD, file uploads, AI summary |
| DiscoveryService | Query gen + DuckDuckGo + domain dedupe |
| CrawlerService | Orchestrate plugin crawl pipeline |
| MatchingService | Deterministic weighted scoring + AI explain |
| PipelineService | Kanban CRM |
| OutreachService | Grounded editable message generation |
| RecommendationService | Next actions with explanations |
| DashboardService | Aggregates and timeline |
| SearchService | Keyword + vector search |
| AdminService | Jobs, blacklist, health, crawler stats |

### Crawler Plugin Architecture

```
Registry
  └── Domain plugins (default HTTP plugin)
        ├── Crawler   – fetch with robots.txt + rate limit
        ├── Extractor – partners, portfolio, thesis, contacts
        ├── Normalizer – canonicalize fields
        └── Validator – confidence gates, reject hallucinations
```

Every extracted field carries:

- `source_url`
- `timestamp`
- `confidence_score`

Unknown values remain `null` / empty — extractors never invent data.

### Matching Engine

Scores are **100% deterministic**:

| Component | Weight |
|-----------|--------|
| Sector | 25 |
| Stage | 20 |
| Country | 15 |
| Portfolio similarity | 15 |
| Business model | 10 |
| Thesis keyword overlap | 10 |
| Recent crawl / activity | 5 |

Ollama receives the score breakdown and produces reasoning / strengths / weaknesses / recommendations **without changing numbers**.

### Background Workers

APScheduler (Redis-backed coordination optional) runs:

1. Re-crawl outdated investor profiles
2. Refresh news URLs
3. Detect new portfolio companies
4. Update investment thesis text from crawl extracts
5. Recompute match scores for active startups

Jobs persist in the `jobs` table with status, attempts, payload, and errors.

## Security Model

- JWT bearer auth on all protected routes
- Roles: `founder`, `admin`, `viewer`
- RateLimitMiddleware + AuditMiddleware
- Upload allow-list by extension + size cap
- CSRF not required for bearer-token SPA; cookies not used for auth

## Deployment Topology

```
┌────────────┐     ┌────────────┐
│  Frontend  │────▶│    API     │
│  (nginx)   │     │  FastAPI   │
└────────────┘     └─────┬──────┘
                         │
          ┌──────────────┼──────────────┐
          ▼              ▼              ▼
     PostgreSQL       Redis         Ollama
     + pgvector                    (Gemma +
                                    nomic-embed)
          ▲
          │
     ┌────┴────┐
     │ Worker  │
     └─────────┘
```

## Extensibility

- **New crawler plugin**: register in `infrastructure/crawler/registry.py`
- **New match signal**: add weight in `MatchingService.WEIGHTS` and a scorer method
- **New outreach type**: extend `OutreachType` enum + prompt branch
- **New recommendation category**: extend `RecommendationService` rules

## OpenAPI

FastAPI auto-generates OpenAPI 3 at `/openapi.json`.  
Tagged route groups match the 12 product modules.  
See also [OPENAPI.md](OPENAPI.md).
