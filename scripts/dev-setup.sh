#!/usr/bin/env bash
# Bootstrap local development (without full Docker for frontend hot-reload)
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

echo "==> Copying .env if missing"
if [[ ! -f .env ]]; then
  cp .env.example .env
  echo "Created .env from .env.example"
fi

echo "==> Starting infra (postgres, redis, ollama)"
docker compose up -d postgres redis ollama

echo "==> Waiting for postgres..."
until docker compose exec -T postgres pg_isready -U fundraise >/dev/null 2>&1; do
  sleep 1
done

echo "==> Pulling Ollama models (may take a while)"
docker compose run --rm ollama-init || true

echo "==> Installing backend deps"
python3 -m pip install -q -r backend/requirements.txt

echo "==> Running migrations"
cd backend
export DATABASE_URL_SYNC="${DATABASE_URL_SYNC:-postgresql://fundraise:fundraise_secret@localhost:5432/fundraise_ai}"
export DATABASE_URL="${DATABASE_URL:-postgresql+asyncpg://fundraise:fundraise_secret@localhost:5432/fundraise_ai}"
alembic upgrade head
cd "$ROOT"

echo "==> Installing frontend deps"
(cd frontend && npm install)

echo ""
echo "Ready. Run in separate terminals:"
echo "  cd backend && uvicorn app.main:app --reload --port 8000"
echo "  cd backend && python -m app.workers"
echo "  cd frontend && npm run dev"
echo ""
echo "Or full stack: docker compose up --build"
