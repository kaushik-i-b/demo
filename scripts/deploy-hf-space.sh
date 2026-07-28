#!/usr/bin/env bash
set -Eeuo pipefail

log() {
  printf '[deploy-hf-space] %s\n' "$*"
}

if [[ -z "${HF_TOKEN:-}" ]]; then
  printf 'HF_TOKEN is required. Create a token at https://huggingface.co/settings/tokens and run:\n' >&2
  printf '  HF_TOKEN=hf_... %s\n' "$0" >&2
  exit 1
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
SPACE_SLUG="${HF_SPACE_SLUG:-fundraise-ai}"
PYTHON_BIN="${PYTHON_BIN:-}"

if [[ -z "${PYTHON_BIN}" ]]; then
  if command -v python3 >/dev/null 2>&1; then
    PYTHON_BIN="$(command -v python3)"
  elif command -v python >/dev/null 2>&1; then
    PYTHON_BIN="$(command -v python)"
  else
    printf 'python3 or python is required to parse hf CLI output and generate SECRET_KEY.\n' >&2
    exit 1
  fi
fi

copy_tree() {
  local src="$1"
  local dst="$2"
  shift 2
  "${PYTHON_BIN}" - "${src}" "${dst}" "$@" <<'PY'
import fnmatch
import shutil
import sys
from pathlib import Path

src = Path(sys.argv[1])
dst = Path(sys.argv[2])
patterns = sys.argv[3:]

def ignore(current_dir: str, names: list[str]) -> set[str]:
    ignored: set[str] = set()
    current = Path(current_dir)
    for name in names:
        path = current / name
        rel = path.relative_to(src).as_posix()
        if any(fnmatch.fnmatch(name, pattern) or fnmatch.fnmatch(rel, pattern) for pattern in patterns):
            ignored.add(name)
    return ignored

shutil.copytree(src, dst, dirs_exist_ok=True, ignore=ignore if patterns else None)
PY
}

copy_file() {
  local src="$1"
  local dst="${CONTEXT_DIR}/${src}"
  mkdir -p "$(dirname "${dst}")"
  cp "${src}" "${dst}"
}

cd "${REPO_ROOT}"

if [[ -n "${HF_SPACE_ID:-}" ]]; then
  SPACE_ID="${HF_SPACE_ID}"
elif [[ -n "${HF_NAMESPACE:-}" ]]; then
  SPACE_ID="${HF_NAMESPACE}/${SPACE_SLUG}"
else
  log "discovering Hugging Face username from HF_TOKEN"
  WHOAMI_JSON="$(HF_TOKEN="${HF_TOKEN}" hf auth whoami --format json)"
  HF_USERNAME="$(
    "${PYTHON_BIN}" -c 'import json, sys; data=json.load(sys.stdin); print(data.get("name") or data.get("username") or data.get("user") or "")' \
      <<<"${WHOAMI_JSON}"
  )"
  if [[ -z "${HF_USERNAME}" ]]; then
    printf 'Could not determine Hugging Face username from HF_TOKEN. Set HF_NAMESPACE or HF_SPACE_ID.\n' >&2
    exit 1
  fi
  SPACE_ID="${HF_USERNAME}/${SPACE_SLUG}"
fi

CONTEXT_DIR="${HF_SPACE_CONTEXT_DIR:-/tmp/fundraise-space}"
log "building clean Space context at ${CONTEXT_DIR}"
rm -rf "${CONTEXT_DIR}"
mkdir -p "${CONTEXT_DIR}/backend" "${CONTEXT_DIR}/frontend"

copy_tree deploy/hf-space "${CONTEXT_DIR}"

copy_tree backend "${CONTEXT_DIR}/backend" \
  '.env' \
  '.env.*' \
  '.mypy_cache' \
  '.pytest_cache' \
  '.ruff_cache' \
  '.venv' \
  '__pycache__' \
  'uploads'

copy_tree frontend/src "${CONTEXT_DIR}/frontend/src"
copy_file frontend/package.json
copy_file frontend/package-lock.json
copy_file frontend/index.html
copy_file frontend/vite.config.ts
copy_file frontend/tsconfig.json
copy_file frontend/tsconfig.app.json
copy_file frontend/tsconfig.node.json
copy_file frontend/tailwind.config.js
copy_file frontend/postcss.config.js

if [[ -d frontend/public ]]; then
  copy_tree frontend/public "${CONTEXT_DIR}/frontend/public"
fi

chmod +x "${CONTEXT_DIR}/start.sh"

SECRET_KEY_VALUE="${SECRET_KEY:-}"
if [[ -z "${SECRET_KEY_VALUE}" ]]; then
  SECRET_KEY_VALUE="$("${PYTHON_BIN}" -c 'import secrets; print(secrets.token_urlsafe(48))')"
fi

log "creating or updating Space ${SPACE_ID}"
hf repos create "${SPACE_ID}" \
  --type space \
  --space-sdk docker \
  --public \
  --exist-ok \
  --flavor cpu-basic \
  --token "${HF_TOKEN}"

log "setting SECRET_KEY secret"
hf spaces secrets add "${SPACE_ID}" \
  --secrets "SECRET_KEY=${SECRET_KEY_VALUE}" \
  --token "${HF_TOKEN}"

log "uploading Docker Space files"
hf upload "${SPACE_ID}" "${CONTEXT_DIR}" . \
  --type space \
  --token "${HF_TOKEN}" \
  --commit-message "Deploy FundRaise AI Docker Space"

printf '\nSpace URL: https://huggingface.co/spaces/%s\n' "${SPACE_ID}"
printf 'The Space will build from the uploaded Dockerfile at the repository root.\n'
