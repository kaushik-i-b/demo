.PHONY: up down build logs api worker frontend test lint migrate setup

up:
	docker compose up --build -d

down:
	docker compose down

build:
	docker compose build

logs:
	docker compose logs -f

api:
	cd backend && uvicorn app.main:app --reload --host 0.0.0.0 --port 8000

worker:
	cd backend && python -m app.workers

frontend:
	cd frontend && npm run dev

test:
	cd backend && python -m pytest tests/unit -q

lint:
	cd backend && ruff check app tests
	cd frontend && npm run lint

migrate:
	cd backend && alembic upgrade head

setup:
	chmod +x scripts/dev-setup.sh && ./scripts/dev-setup.sh
