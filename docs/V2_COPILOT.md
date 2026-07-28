# FundRaise AI V2 – Fundraising Copilot

V2 extends V1 without replacing existing modules. The product is an **AI Fundraising Copilot**: the founder stays in control, research starts only after explicit approval, and emails are never sent automatically.

## Guided workspace states

| State | Meaning | Primary CTA |
|-------|---------|-------------|
| `no_startup` | No startup profile | Create startup profile |
| `needs_search` | Startup exists, no search profile | Create investor search |
| `needs_plan_review` | Search exists, sourcing not started | Review sourcing plan |
| `sourcing_running` | Job in progress | Live progress |
| `sourcing_completed` / `active` | Results available | Matches / outreach |

Endpoint: `GET /api/v1/workspace/status`

## New modules

1. **Investor Search Profiles** – saved ideal-investor criteria (`/api/v1/search-profiles`)
2. **Sourcing Plan** – preview queries, estimates, exclusions, crawler rules (`POST /api/v1/sourcing/plan`) — **no crawl**
3. **Sourcing Job Engine** – states: draft → waiting_approval → queued → discovering → crawling → extracting → verifying → matching → completed (also paused / failed / cancelled)
4. **Start gate** – crawl begins **only** on `POST /api/v1/sourcing/jobs/{id}/start`
5. **Live progress** – WebSocket `/api/v1/ws/sourcing/{job_id}?token=...` + REST events/results
6. **Progressive results** – verified investors appear immediately with score, confidence, evidence, sources
7. **Gmail** – OAuth, drafts, approve-to-send (never auto-send)
8. **Smart replies** – classify inbound, suggest reply, founder approves before send

## Frontend routes (added)

- `/searches`, `/searches/new`, `/searches/:id`
- `/sourcing/:jobId`, `/sourcing/:jobId/plan`
- `/gmail`, `/smart-replies`

Existing routes remain unchanged.

## Safety rules

- Never fabricate investor facts
- Never scrape when robots.txt disallows
- Never auto-start sourcing
- Never auto-send email or replies
- Deterministic match scores; AI explains only
