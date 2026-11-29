#!/usr/bin/env bash
# Запускает временный сервер и проверяет real-time события.
set -euo pipefail
export PATH="$HOME/.local/bin:$PATH"
cd "$(dirname "$0")/.."

PORT="${PORT:-8098}"
DB_PATH="/tmp/ynnochat-ws-$$.db"
LOG="/tmp/ynnochat-ws-$$.log"
rm -f "$DB_PATH" "$DB_PATH-wal" "$DB_PATH-shm"

PORT="$PORT" DB_PATH="$DB_PATH" node src/index.js >"$LOG" 2>&1 &
PID=$!
trap 'kill $PID 2>/dev/null || true; rm -f "$DB_PATH" "$DB_PATH-wal" "$DB_PATH-shm" "$LOG"' EXIT
sleep 1.5

BASE="http://127.0.0.1:$PORT/api/v1" node scripts/ws-test.mjs
