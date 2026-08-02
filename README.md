# FundRaise AI

**AI-powered investor discovery platform for founders.**  
Discover relevant investors from public sources, score fit with explainable rules, generate grounded outreach, and manage your fundraising pipeline — fully self-hosted, no paid APIs.

![License](https://img.shields.io/badge/license-MIT-green)
![Stack](https://img.shields.io/badge/stack-FastAPI%20%7C%20React%20%7C%20PostgreSQL%20%7C%20Ollama-0B3D2E)

---

## Mission

Help founders find the most relevant investors using **only publicly available information**, analyze fit with local AI, generate personalized outreach, and manage the fundraising CRM.

## Principles

- Production-quality, modular Clean Architecture
- Deterministic match scores (AI explains — never invents scores)
- Never fabricate facts; preserve citations and confidence
- Self-hosted only: Ollama, DuckDuckGo, Scrapy/BeautifulSoup
- No ContactOut, Crunchbase API, Tavily, Exa, or OpenAI

## Architecture (12 modules)

| # | Module | Description |
|---|--------|-------------|
| 1 | Startup Profile | Full founder/startup profile + AI structured summary |
| 2 | Investor Discovery | Query generation + DuckDuckGo public search |
| 3 | Crawler Engine | Plugin-based crawl → extract → normalize → validate |
| 4 | Knowledge Graph | Investors, partners, funds, portfolio + pgvector |
| 5 | Matching Engine | Weighted deterministic scoring + AI explanation |
| 6 | Fundraising CRM | Kanban pipeline with notes, emails, meetings, tasks |
| 7 | AI Outreach | Cold email, warm intro, LinkedIn, follow-up, thank-you |
| 8 | Recommendations | Next investor, follow-ups, pitch tips, avoid list |
| 9 | Dashboard | Pipeline, distributions, rates, activity timeline |
| 10 | Background Workers | Re-crawl, news, thesis, portfolio, rematch |
| 11 | Search | Global semantic + keyword search |
| 12 | Admin | Crawler, jobs, blacklist, stats, DB health |

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for deep dive.

## Tech Stack

| Layer | Technology |
|-------|------------|
| Frontend | React, Vite, TypeScript, Tailwind, shadcn-style UI |
| Backend | FastAPI, SQLAlchemy, Alembic, Pydantic |
| Database | PostgreSQL + pgvector |
| AI | Ollama (`gemma2:2b`, `nomic-embed-text`) |
| Crawler | Scrapy, BeautifulSoup, Trafilatura |
| Jobs | Redis + APScheduler |
| Auth | JWT (email/password) |
| Deploy | Docker Compose |

## Version 2 – Fundraising Copilot

V2 adds an approval-gated sourcing workflow on top of V1:

1. Create startup profile (no scraping)
2. Build & save investor search profiles
3. Preview sourcing plan
4. **Start Sourcing** only after explicit click
5. Live progress + progressive explainable results
6. Outreach / Gmail drafts / smart replies — founder approves every send

See [docs/V2_COPILOT.md](docs/V2_COPILOT.md).

## Deploy with GitHub

This repo includes GitHub Actions + a Render Blueprint for hosting from GitHub.

### 1) Automatic image builds (GHCR)

On every push to `main` or `cursor/**`, [`.github/workflows/deploy.yml`](.github/workflows/deploy.yml) builds the all-in-one Docker image and pushes it to:

`ghcr.io/<owner>/<repo>:<branch>`

Manual run: **Actions → Deploy → Run workflow**.

### 2) Frontend on GitHub Pages

[`.github/workflows/pages.yml`](.github/workflows/pages.yml) builds the React SPA and publishes it to the `gh-pages` branch.

**Site URL (after Pages is enabled):**  
`https://kaushik-i-b.github.io/demo/`

**One-time enable (repo admin):**

1. Make the repo **public** (or use GitHub Pro for private Pages).
2. Open **Settings → Pages**.
3. Set **Source** to **Deploy from a branch**, branch `gh-pages` / `/ (root)`  
   — or **GitHub Actions** if you prefer the Actions deployer.
4. Save, then open `https://kaushik-i-b.github.io/demo/`.

The SPA calls the backend API URL from (in order):

1. `workflow_dispatch` input `api_url`
2. repository variable `VITE_API_URL`
3. [`deploy/github-pages-api-url.txt`](deploy/github-pages-api-url.txt)

Demo login: `demo@fundraise.ai` / `DemoPass123!`

### 3) Live hosting on Render (recommended for full stack)

1. Open [Render Blueprints](https://dashboard.render.com/blueprints) and connect the GitHub repo `kaushik-i-b/demo`.
2. Render reads [`render.yaml`](render.yaml) and deploys the free web service from the root [`Dockerfile`](Dockerfile).
3. After the service is live, copy its **Deploy Hook** URL into the GitHub repo secret `RENDER_DEPLOY_HOOK` so future pushes redeploy automatically.

> Hugging Face Docker Spaces require PRO. The free static Space portal can still link to your Render URL.

## Quick Start (Docker)

```bash
cp .env.example .env
docker compose up --build
```

All-in-one image (API + SPA + Postgres + Redis):

```bash
docker build -t fundraise-ai .
docker run --rm -p 8000:8000 -e PORT=8000 -e SECRET_KEY=change-me-in-production-please fundraise-ai
```

Services:

| Service | URL |
|---------|-----|
| Frontend | http://localhost:3000 |
| API | http://localhost:8000 |
| OpenAPI docs | http://localhost:8000/docs |
| Ollama | http://localhost:11434 |

First boot pulls Ollama models (`gemma2:2b`, `nomic-embed-text`) — this can take several minutes.

Default admin is created via register at `/register`. First user can be promoted to admin in the database or via seed script.

## Local Development

```bash
chmod +x scripts/dev-setup.sh
./scripts/dev-setup.sh

# Terminal 1 – API
cd backend && uvicorn app.main:app --reload --port 8000

# Terminal 2 – Workers
cd backend && python -m app.workers

# Terminal 3 – Frontend
cd frontend && npm run dev
```

Frontend: http://localhost:5173  
API: http://localhost:8000

## Matching Scores (Deterministic)

| Signal | Weight |
|--------|--------|
| Sector overlap | 25% |
| Stage fit | 20% |
| Country / geography | 15% |
| Portfolio similarity | 15% |
| Business model | 10% |
| Investment thesis | 10% |
| Recent activity | 5% |

Scores come from rules. Local Ollama only explains the breakdown.

## Project Structure

```
├── backend/                 # FastAPI Clean Architecture
│   ├── app/
│   │   ├── api/             # REST routers + middleware
│   │   ├── application/     # Services + DTOs
│   │   ├── core/            # Config, security, logging
│   │   ├── domain/          # Domain layer
│   │   ├── infrastructure/  # DB, AI, crawler, repos
│   │   └── workers/         # Background scheduler
│   ├── alembic/             # Migrations
│   └── tests/
├── frontend/                # React + Vite SPA
├── docs/                    # Architecture & OpenAPI notes
├── scripts/                 # Dev bootstrap
├── docker-compose.yml
└── .github/workflows/ci.yml
```

## API Overview

Interactive docs: `/docs` (Swagger) and `/redoc`.

Key route groups under `/api/v1`:

- `POST /auth/register`, `POST /auth/login`
- `CRUD /startups`, `POST /startups/{id}/summarize`
- `POST /discovery/run`
- `GET /investors`, `GET /investors/{id}`
- `POST /matches/refresh`, `GET /matches`
- `CRUD /pipeline`, Kanban status moves
- `POST /outreach/generate`
- `GET /recommendations`
- `GET /dashboard`
- `GET /search`
- `GET/POST /admin/*`, `/crawler/*`

## Tests

```bash
cd backend
python3 -m pytest tests/unit -q
python3 -m pytest tests/integration -q   # skips without DB
```

```bash
cd frontend
npm run build
```

## Security

- JWT access + refresh tokens
- Password hashing (bcrypt)
- Role-based access (`founder`, `admin`, `viewer`)
- Rate limiting middleware
- Audit logs
- Validated file uploads
- SQLAlchemy parameterization (SQL injection protection)
- XSS-safe React rendering

## AI Rules

1. Never fabricate facts, contacts, or scores  
2. Always preserve source URLs when available  
3. Mark confidence; unknown stays unknown  
4. Use local Ollama models only  

## License

MIT — open-source friendly and self-hostable.
