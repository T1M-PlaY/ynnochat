#!/usr/bin/env bash
# Запускает временный сервер и проверяет серверную часть E2EE.
set -euo pipefail
export PATH="$HOME/.local/opt/node-v26.13.1-linux-x64/bin:$HOME/.local/bin:$PATH"
cd "$(dirname "$0")/.."

PORT="${PORT:-8099}"
DB_PATH="/tmp/ynnochat-e2e-$$.db"
LOG="/tmp/ynnochat-e2e-$$.log"
rm -f "$DB_PATH" "$DB_PATH-wal" "$DB_PATH-shm"

PORT="$PORT" DB_PATH="$DB_PATH" node src/index.js >"$LOG" 2>&1 &
PID=$!
trap 'kill $PID 2>/dev/null || true; rm -f "$DB_PATH" "$DB_PATH-wal" "$DB_PATH-shm" "$LOG"' EXIT
sleep 1.5

BASE="http://127.0.0.1:$PORT/api/v1" node scripts/crypto-test.mjs
