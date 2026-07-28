---
title: FundRaise AI
emoji: 💰
colorFrom: green
colorTo: yellow
sdk: docker
app_port: 7860
pinned: false
short_description: AI fundraising copilot for founders
---

# FundRaise AI

FundRaise AI is an AI fundraising copilot demo for founders. It runs as an
all-in-one Docker Space with FastAPI, the Vite React frontend, PostgreSQL with
pgvector, and Redis on free `cpu-basic` hardware.

## Usage

1. Open the Space and register the first demo account.
2. After registering, use that account as the demo login for future sessions.
3. Create a startup profile and search profile.
4. Review the generated sourcing plan, then click **Start Sourcing** when you
   are ready. Public website scraping only begins after this explicit action.

No paid APIs are required. Ollama is not started by this Space; AI-assisted
features use the app's rule-based fallbacks when a local Ollama service is not
available.
