# FundRaise AI — all-in-one production image (API + SPA + Postgres + Redis)
# Build from repo root:
#   docker build -t fundraise-ai .
#   docker run -p 8000:8000 -e PORT=8000 fundraise-ai

FROM node:20-bookworm-slim AS frontend-build

WORKDIR /src/frontend

ARG VITE_API_URL=/api/v1
ENV VITE_API_URL=${VITE_API_URL}

COPY frontend/package*.json ./
RUN npm ci

COPY frontend/ ./
RUN npm run build


FROM python:3.12-slim-bookworm

ENV DEBIAN_FRONTEND=noninteractive \
    PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    APP_ENV=production \
    SECRET_KEY=change-me-in-production-please \
    POSTGRES_USER=fundraise \
    POSTGRES_PASSWORD=fundraise_secret \
    POSTGRES_DB=fundraise_ai \
    POSTGRES_HOST=127.0.0.1 \
    POSTGRES_PORT=5432 \
    DATABASE_URL=postgresql+asyncpg://fundraise:fundraise_secret@127.0.0.1:5432/fundraise_ai \
    DATABASE_URL_SYNC=postgresql://fundraise:fundraise_secret@127.0.0.1:5432/fundraise_ai \
    REDIS_URL=redis://127.0.0.1:6379/0 \
    CORS_ORIGINS=* \
    FRONTEND_DIST=/app/frontend/dist \
    UPLOAD_DIR=/data/uploads \
    OLLAMA_BASE_URL=http://127.0.0.1:11434 \
    OLLAMA_TIMEOUT=5 \
    PYTHONPATH=/app/backend \
    PORT=8000 \
    GMAIL_DEMO_MODE=true \
    PATH=/usr/lib/postgresql/15/bin:${PATH}

WORKDIR /app/backend

COPY backend/requirements.txt /tmp/requirements.txt

RUN set -eux; \
    apt-get update; \
    apt-get install -y --no-install-recommends \
        build-essential \
        ca-certificates \
        curl \
        git \
        libmagic1 \
        libpq-dev \
        libxml2-dev \
        libxslt1-dev \
        make \
        postgresql-15 \
        postgresql-contrib-15 \
        postgresql-server-dev-15 \
        redis-server; \
    git clone --depth 1 https://github.com/pgvector/pgvector.git /tmp/pgvector; \
    make -C /tmp/pgvector; \
    make -C /tmp/pgvector install; \
    pip install --no-cache-dir --upgrade pip; \
    pip install --no-cache-dir -r /tmp/requirements.txt; \
    rm -rf /tmp/pgvector /tmp/requirements.txt; \
    apt-get purge -y --auto-remove build-essential git make postgresql-server-dev-15; \
    rm -rf /var/lib/apt/lists/*

COPY backend/ /app/backend/
COPY --from=frontend-build /src/frontend/dist/ /app/frontend/dist/
COPY deploy/hf-space/start.sh /usr/local/bin/fundraise-space-start

RUN set -eux; \
    chmod +x /usr/local/bin/fundraise-space-start; \
    mkdir -p /data/postgres /data/redis /data/uploads /var/run/postgresql /tmp/fundraise-data; \
    chown -R postgres:postgres /data /data/postgres /var/run/postgresql /tmp/fundraise-data; \
    chmod 777 /data /tmp/fundraise-data

VOLUME ["/data"]

EXPOSE 8000

CMD ["/usr/local/bin/fundraise-space-start"]
