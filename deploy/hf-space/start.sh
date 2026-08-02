#!/usr/bin/env bash
set -Eeuo pipefail

log() {
  printf '[fundraise-space] %s\n' "$*"
}

sql_literal() {
  python -c 'import sys; print(sys.argv[1].replace("'"'"'", "'"'"''"'"'"))' "$1"
}

sql_identifier() {
  python -c 'import sys; print(sys.argv[1].replace("\"", "\"\""))' "$1"
}

export POSTGRES_USER="${POSTGRES_USER:-fundraise}"
export POSTGRES_PASSWORD="${POSTGRES_PASSWORD:-fundraise_secret}"
export POSTGRES_DB="${POSTGRES_DB:-fundraise_ai}"
export POSTGRES_HOST="${POSTGRES_HOST:-127.0.0.1}"
export POSTGRES_PORT="${POSTGRES_PORT:-5432}"
export REDIS_URL="${REDIS_URL:-redis://127.0.0.1:6379/0}"
export CORS_ORIGINS="${CORS_ORIGINS:-*}"
export FRONTEND_DIST="${FRONTEND_DIST:-/app/frontend/dist}"
export OLLAMA_TIMEOUT="${OLLAMA_TIMEOUT:-5}"

DEFAULT_DATABASE_URL="postgresql+asyncpg://fundraise:fundraise_secret@127.0.0.1:5432/fundraise_ai"
DEFAULT_DATABASE_URL_SYNC="postgresql://fundraise:fundraise_secret@127.0.0.1:5432/fundraise_ai"

normalize_database_urls() {
  # Render / Heroku often provide postgres://… — normalize to sync + async SQLAlchemy URLs.
  local raw="${DATABASE_URL:-}"
  if [[ -z "${raw}" || "${raw}" == "${DEFAULT_DATABASE_URL}" ]]; then
    export DATABASE_URL="postgresql+asyncpg://${POSTGRES_USER}:${POSTGRES_PASSWORD}@${POSTGRES_HOST}:${POSTGRES_PORT}/${POSTGRES_DB}"
    export DATABASE_URL_SYNC="postgresql://${POSTGRES_USER}:${POSTGRES_PASSWORD}@${POSTGRES_HOST}:${POSTGRES_PORT}/${POSTGRES_DB}"
    return
  fi
  raw="${raw/#postgres:\/\//postgresql:\/\/}"
  raw="${raw/#postgresql+asyncpg:\/\//postgresql:\/\/}"
  export DATABASE_URL_SYNC="${DATABASE_URL_SYNC:-$raw}"
  export DATABASE_URL_SYNC="${DATABASE_URL_SYNC/#postgres:\/\//postgresql:\/\/}"
  export DATABASE_URL_SYNC="${DATABASE_URL_SYNC/#postgresql+asyncpg:\/\//postgresql:\/\/}"
  export DATABASE_URL="postgresql+asyncpg://${DATABASE_URL_SYNC#postgresql://}"
}

normalize_database_urls

use_embedded_postgres() {
  case "${DATABASE_URL_SYNC}" in
    *://*@127.0.0.1:*|*://*@localhost:*|*://127.0.0.1:*|*://localhost:*) return 0 ;;
    *) return 1 ;;
  esac
}

use_embedded_redis() {
  case "${REDIS_URL}" in
    redis://127.0.0.1:*|redis://localhost:*|redis://127.0.0.1/*|redis://localhost/*) return 0 ;;
    *) return 1 ;;
  esac
}

POSTGRES_STARTED=0
REDIS_STARTED=0
APP_PID=""

cleanup() {
  local exit_code=$?
  trap - EXIT INT TERM
  if [[ -n "${APP_PID}" ]] && kill -0 "${APP_PID}" 2>/dev/null; then
    log "stopping uvicorn"
    kill "${APP_PID}" 2>/dev/null || true
    wait "${APP_PID}" 2>/dev/null || true
  fi
  if [[ "${REDIS_STARTED}" == "1" ]]; then
    log "stopping redis"
    redis-cli -h 127.0.0.1 -p 6379 shutdown nosave >/dev/null 2>&1 || true
  fi
  if [[ "${POSTGRES_STARTED}" == "1" ]]; then
    log "stopping postgres"
    su -s /bin/sh postgres -c "pg_ctl -D '${PGDATA}' -m fast stop" >/dev/null 2>&1 || true
  fi
  exit "${exit_code}"
}

trap cleanup EXIT INT TERM

# Prefer /data when writable; otherwise /tmp (Render ephemeral disks / odd mounts).
DATA_ROOT="/data"
if ! mkdir -p "${DATA_ROOT}" 2>/dev/null || ! touch "${DATA_ROOT}/.writable" 2>/dev/null; then
  DATA_ROOT="/tmp/fundraise-data"
  log "/data is not writable; using ${DATA_ROOT}"
fi
rm -f "${DATA_ROOT}/.writable" 2>/dev/null || true

if [[ -z "${PGDATA:-}" || ( "${PGDATA}" == /data/* && "${DATA_ROOT}" != "/data" ) ]]; then
  export PGDATA="${DATA_ROOT}/postgres"
fi
if [[ -z "${UPLOAD_DIR:-}" || ( "${UPLOAD_DIR}" == /data/* && "${DATA_ROOT}" != "/data" ) ]]; then
  export UPLOAD_DIR="${DATA_ROOT}/uploads"
fi
REDIS_DIR="${DATA_ROOT}/redis"
PG_LOG="${PGDATA}/pgstartup.log"
mkdir -p "${UPLOAD_DIR}" "${REDIS_DIR}" /tmp
chmod -R a+rwX "${UPLOAD_DIR}" "${REDIS_DIR}" 2>/dev/null || true

if use_embedded_postgres; then
  log "using embedded Postgres at ${PGDATA}"
  mkdir -p "${PGDATA}" /var/run/postgresql
  chown -R postgres:postgres "${PGDATA}" /var/run/postgresql || true
  chmod 700 "${PGDATA}" || true
  chmod 775 /var/run/postgresql || true

  if [[ ! -s "${PGDATA}/PG_VERSION" ]]; then
    log "initializing postgres data directory"
    find "${PGDATA}" -mindepth 1 -maxdepth 1 -exec rm -rf {} +
    su -s /bin/sh postgres -c "initdb -D '${PGDATA}' --encoding=UTF8 --locale=C.UTF-8 --auth-local=trust --auth-host=scram-sha-256"
  fi

  # Apply low-memory profile on every boot (idempotent) so bad prior settings are repaired.
  # min_wal_size must be >= 2 * wal_segment_size (default segment is 16MB → min 32MB).
  python - <<'PY'
from pathlib import Path
conf = Path(__import__("os").environ["PGDATA"]) / "postgresql.conf"
text = conf.read_text() if conf.exists() else ""
marker = "# fundraise-ai low-memory profile"
body = f"""
{marker}
listen_addresses = '127.0.0.1'
port = {__import__("os").environ.get("POSTGRES_PORT", "5432")}
shared_buffers = 16MB
work_mem = 1MB
maintenance_work_mem = 16MB
effective_cache_size = 64MB
max_connections = 20
dynamic_shared_memory_type = mmap
min_wal_size = 32MB
max_wal_size = 128MB
wal_level = minimal
max_wal_senders = 0
fsync = off
synchronous_commit = off
full_page_writes = off
"""
if marker in text:
    pre, _sep, _rest = text.partition(marker)
    # Drop any previous profile tail.
    text = pre.rstrip() + "\n" + body.lstrip()
else:
    text = text.rstrip() + "\n" + body
conf.write_text(text)
print(f"wrote {conf}")
PY
  chown postgres:postgres "${PGDATA}/postgresql.conf" || true

  su -s /bin/sh postgres -c "touch '${PG_LOG}' && chmod 600 '${PG_LOG}'"
  log "starting postgres"
  if ! su -s /bin/sh postgres -c "pg_ctl -D '${PGDATA}' -l '${PG_LOG}' -o '-c listen_addresses=127.0.0.1 -p ${POSTGRES_PORT} -c min_wal_size=32MB -c max_wal_size=128MB' start"; then
    log "postgres failed to start; log follows:"
    tail -n 80 "${PG_LOG}" 2>/dev/null || true
    exit 1
  fi
  POSTGRES_STARTED=1

  for attempt in $(seq 1 60); do
    if pg_isready -h 127.0.0.1 -p "${POSTGRES_PORT}" -U postgres >/dev/null 2>&1; then
      break
    fi
    if [[ "${attempt}" == "60" ]]; then
      log "postgres did not become ready; log follows:"
      tail -n 80 "${PG_LOG}" 2>/dev/null || true
      exit 1
    fi
    sleep 1
  done

  APP_USER_SQL="$(sql_literal "${POSTGRES_USER}")"
  APP_PASSWORD_SQL="$(sql_literal "${POSTGRES_PASSWORD}")"
  APP_DB_SQL="$(sql_literal "${POSTGRES_DB}")"
  APP_USER_IDENT="$(sql_identifier "${POSTGRES_USER}")"
  APP_DB_IDENT="$(sql_identifier "${POSTGRES_DB}")"

  log "ensuring postgres role and database"
  su -s /bin/sh postgres -c "psql --username postgres --dbname postgres --set ON_ERROR_STOP=1" <<SQL
DO \$\$
DECLARE
  app_user text := '${APP_USER_SQL}';
  app_password text := '${APP_PASSWORD_SQL}';
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = app_user) THEN
    EXECUTE format('CREATE ROLE %I LOGIN PASSWORD %L', app_user, app_password);
  ELSE
    EXECUTE format('ALTER ROLE %I LOGIN PASSWORD %L', app_user, app_password);
  END IF;
END;
\$\$;
SQL

  DB_EXISTS="$(su -s /bin/sh postgres -c "psql --username postgres --dbname postgres --tuples-only --no-align --command \"SELECT 1 FROM pg_database WHERE datname = '${APP_DB_SQL}'\"")"
  if [[ "${DB_EXISTS}" != "1" ]]; then
    su -s /bin/sh postgres -c "psql --username postgres --dbname postgres --set ON_ERROR_STOP=1 --command 'CREATE DATABASE \"${APP_DB_IDENT}\" OWNER \"${APP_USER_IDENT}\"'"
  fi

  log "ensuring pgvector extension"
  su -s /bin/sh postgres -c "psql --username postgres --dbname '${POSTGRES_DB}' --set ON_ERROR_STOP=1 --command 'CREATE EXTENSION IF NOT EXISTS vector'" \
    || log "pgvector extension unavailable; continuing"
else
  log "using external DATABASE_URL (skipping embedded Postgres)"
fi

if use_embedded_redis; then
  log "starting embedded redis in ${REDIS_DIR}"
  redis-server \
    --daemonize yes \
    --bind 127.0.0.1 \
    --port 6379 \
    --dir "${REDIS_DIR}" \
    --save "" \
    --appendonly no \
    --protected-mode yes \
    --logfile "${REDIS_DIR}/redis.log" \
    --maxmemory 32mb \
    --maxmemory-policy allkeys-lru
  REDIS_STARTED=1
  for attempt in $(seq 1 30); do
    if redis-cli -h 127.0.0.1 -p 6379 ping >/dev/null 2>&1; then
      break
    fi
    if [[ "${attempt}" == "30" ]]; then
      log "redis did not become ready"
      exit 1
    fi
    sleep 1
  done
else
  log "using external REDIS_URL (skipping embedded Redis)"
fi

cd /app/backend
log "DATABASE_URL host check + alembic migrations"
python - <<'PY'
import os
import re
from urllib.parse import urlparse

u = os.environ.get("DATABASE_URL_SYNC") or os.environ.get("DATABASE_URL") or ""
if not u:
    print("db=(empty)")
else:
    parsed = urlparse(u)
    host = parsed.hostname or "?"
    port = parsed.port or "?"
    db = (parsed.path or "/").lstrip("/") or "?"
    # Redact credentials without using ParseResult._replace(password=...), which is invalid.
    safe = re.sub(r"://([^:/@]+):([^@]+)@", "://***:***@", u)
    print(f"db_host={host}:{port}/{db}")
    print(f"db_url={safe}")
PY

alembic upgrade head

if [[ "${SEED_DEMO_USER:-true}" == "true" ]]; then
  log "ensuring demo user exists"
  python - <<'PY' || log "demo user seed skipped"
import asyncio
from sqlalchemy import select
from app.core.security import hash_password
from app.infrastructure.database.models import User, UserRole
from app.infrastructure.database.session import AsyncSessionLocal

async def main() -> None:
    async with AsyncSessionLocal() as session:
        email = "demo@fundraise.ai"
        existing = (await session.execute(select(User).where(User.email == email))).scalars().first()
        if existing is None:
            session.add(
                User(
                    email=email,
                    full_name="Demo Founder",
                    hashed_password=hash_password("DemoPass123!"),
                    role=UserRole.FOUNDER,
                    is_active=True,
                )
            )
            await session.commit()
            print("created demo user")
        else:
            print("demo user already present")

asyncio.run(main())
PY
fi

PORT="${PORT:-8000}"
log "starting FundRaise AI on 0.0.0.0:${PORT}"
uvicorn app.main:app --host 0.0.0.0 --port "${PORT}" --proxy-headers &
APP_PID=$!
wait "${APP_PID}"
