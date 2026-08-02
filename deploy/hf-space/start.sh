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
# PGDATA / UPLOAD_DIR are resolved after we know which data root is writable.

DEFAULT_DATABASE_URL="postgresql+asyncpg://fundraise:fundraise_secret@127.0.0.1:5432/fundraise_ai"
DEFAULT_DATABASE_URL_SYNC="postgresql://fundraise:fundraise_secret@127.0.0.1:5432/fundraise_ai"
if [[ -z "${DATABASE_URL:-}" || "${DATABASE_URL}" == "${DEFAULT_DATABASE_URL}" ]]; then
  export DATABASE_URL="postgresql+asyncpg://${POSTGRES_USER}:${POSTGRES_PASSWORD}@${POSTGRES_HOST}:${POSTGRES_PORT}/${POSTGRES_DB}"
fi
if [[ -z "${DATABASE_URL_SYNC:-}" || "${DATABASE_URL_SYNC}" == "${DEFAULT_DATABASE_URL_SYNC}" ]]; then
  export DATABASE_URL_SYNC="postgresql://${POSTGRES_USER}:${POSTGRES_PASSWORD}@${POSTGRES_HOST}:${POSTGRES_PORT}/${POSTGRES_DB}"
fi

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

# Prefer /data when writable (persistent disk); otherwise fall back to /tmp for PaaS hosts
# that mount /data read-only or with root-only permissions.
DATA_ROOT="/data"
if ! mkdir -p "${DATA_ROOT}" 2>/dev/null || ! touch "${DATA_ROOT}/.writable" 2>/dev/null; then
  DATA_ROOT="/tmp/fundraise-data"
  log "/data is not writable; using ${DATA_ROOT}"
fi
rm -f "${DATA_ROOT}/.writable" 2>/dev/null || true

# Force data paths under the writable root (ignore baked-in /data defaults when unusable).
if [[ -z "${PGDATA:-}" || ( "${PGDATA}" == /data/* && "${DATA_ROOT}" != "/data" ) ]]; then
  export PGDATA="${DATA_ROOT}/postgres"
fi
if [[ -z "${UPLOAD_DIR:-}" || ( "${UPLOAD_DIR}" == /data/* && "${DATA_ROOT}" != "/data" ) ]]; then
  export UPLOAD_DIR="${DATA_ROOT}/uploads"
fi
REDIS_DIR="${DATA_ROOT}/redis"
PG_LOG="${PGDATA}/pgstartup.log"
log "using PGDATA=${PGDATA} UPLOAD_DIR=${UPLOAD_DIR} REDIS_DIR=${REDIS_DIR}"

mkdir -p "${PGDATA}" "${REDIS_DIR}" "${UPLOAD_DIR}" /var/run/postgresql /tmp
# Ensure the postgres OS user can write PGDATA and its startup log (must live inside PGDATA).
chown -R postgres:postgres "${PGDATA}" /var/run/postgresql || true
chmod 700 "${PGDATA}" || true
chmod 775 /var/run/postgresql || true
chmod -R a+rwX "${REDIS_DIR}" "${UPLOAD_DIR}" || true

if [[ ! -s "${PGDATA}/PG_VERSION" ]]; then
  log "initializing postgres data directory at ${PGDATA}"
  # Clear only contents; keep directory ownership.
  find "${PGDATA}" -mindepth 1 -maxdepth 1 -exec rm -rf {} +
  su -s /bin/sh postgres -c "initdb -D '${PGDATA}' --encoding=UTF8 --locale=C.UTF-8 --auth-local=trust --auth-host=scram-sha-256"
  {
    printf "\nlisten_addresses = '127.0.0.1'\n"
    printf "port = %s\n" "${POSTGRES_PORT}"
    printf "shared_buffers = 128MB\n"
    printf "max_connections = 50\n"
  } >> "${PGDATA}/postgresql.conf"
  chown postgres:postgres "${PGDATA}/postgresql.conf" || true
fi

# Pre-create log file as postgres so pg_ctl never tries to create under a non-writable parent.
su -s /bin/sh postgres -c "touch '${PG_LOG}' && chmod 600 '${PG_LOG}'"

log "starting postgres"
su -s /bin/sh postgres -c "pg_ctl -D '${PGDATA}' -l '${PG_LOG}' -o '-c listen_addresses=127.0.0.1 -p ${POSTGRES_PORT}' start"
POSTGRES_STARTED=1

for attempt in $(seq 1 60); do
  if pg_isready -h 127.0.0.1 -p "${POSTGRES_PORT}" -U postgres >/dev/null 2>&1; then
    break
  fi
  if [[ "${attempt}" == "60" ]]; then
    log "postgres did not become ready; last log lines:"
    tail -n 50 "${PG_LOG}" 2>/dev/null || true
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
su -s /bin/sh postgres -c "psql --username postgres --dbname '${POSTGRES_DB}' --set ON_ERROR_STOP=1 --command 'CREATE EXTENSION IF NOT EXISTS vector'"

log "starting redis"
redis-server \
  --daemonize yes \
  --bind 127.0.0.1 \
  --port 6379 \
  --dir "${REDIS_DIR}" \
  --appendonly yes \
  --protected-mode yes \
  --logfile "${REDIS_DIR}/redis.log"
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

cd /app/backend
log "running alembic migrations"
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

PORT="${PORT:-7860}"
log "starting FundRaise AI on 0.0.0.0:${PORT}"
uvicorn app.main:app --host 0.0.0.0 --port "${PORT}" --proxy-headers &
APP_PID=$!
wait "${APP_PID}"
