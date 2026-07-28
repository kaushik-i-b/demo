#!/usr/bin/env bash
# Keep a public tunnel alive for 10 hours.
# Cloudflare quick tunnels cannot set a custom TTL; we keep the process alive instead.
set -uo pipefail

URL_FILE=/workspace/DEMO_URL.txt
META_FILE=/workspace/DEMO_META.txt
LOG=/workspace/logs/tunnel.log
mkdir -p /workspace/logs

END=$(( $(date +%s) + 10*60*60 ))
END_ISO=$(date -u -d "@$END" +%Y-%m-%dT%H:%M:%SZ)
echo "[$(date -u +%Y-%m-%dT%H:%M:%SZ)] 10h tunnel keeper until $END_ISO" | tee -a "$LOG"

pick_url() {
  local f="$1"
  grep -oE 'https://[a-zA-Z0-9.-]+\.trycloudflare\.com' "$f" 2>/dev/null | head -1 || true
}

while (( $(date +%s) < END )); do
  rm -f /tmp/cf-tunnel.log
  /tmp/cloudflared tunnel --url http://127.0.0.1:8000 --no-autoupdate > /tmp/cf-tunnel.log 2>&1 &
  PID=$!
  echo "[$(date -u +%H:%M:%SZ)] cloudflared pid=$PID" | tee -a "$LOG"

  URL=""
  for _ in $(seq 1 60); do
    kill -0 "$PID" 2>/dev/null || break
    URL=$(pick_url /tmp/cf-tunnel.log)
    if [[ -n "$URL" ]]; then
      echo "$URL" > "$URL_FILE"
      {
        echo "$URL"
        echo "kept_alive_until_utc=$END_ISO"
        echo "started_utc=$(date -u +%Y-%m-%dT%H:%M:%SZ)"
      } > "$META_FILE"
      echo "[$(date -u +%H:%M:%SZ)] PUBLIC_URL=$URL" | tee -a "$LOG"
      break
    fi
    sleep 1
  done

  while kill -0 "$PID" 2>/dev/null; do
    if (( $(date +%s) >= END )); then
      kill "$PID" 2>/dev/null || true
      wait "$PID" 2>/dev/null || true
      echo "[$(date -u +%H:%M:%SZ)] 10h window complete" | tee -a "$LOG"
      exit 0
    fi
    # Keep local API warm; also helps detect silent failures
    curl -fsS -o /dev/null http://127.0.0.1:8000/health || true
    sleep 20
  done

  wait "$PID" 2>/dev/null || true
  echo "[$(date -u +%H:%M:%SZ)] cloudflared exited; restarting in 5s" | tee -a "$LOG"
  sleep 5
done
