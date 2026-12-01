#!/usr/bin/env bash
# Запускает временный сервер и проверяет загрузку/скачивание медиа.
set -euo pipefail
export PATH="$HOME/.local/opt/node-v26.13.1-linux-x64/bin:$HOME/.local/bin:$PATH"
cd "$(dirname "$0")/.."

PORT="${PORT:-8098}"
DB_PATH="/tmp/ynnochat-media-$$.db"
MEDIA_DIR="/tmp/ynnochat-media-$$"
LOG="/tmp/ynnochat-media-$$.log"
rm -f "$DB_PATH" "$DB_PATH-wal" "$DB_PATH-shm"
rm -rf "$MEDIA_DIR"

PORT="$PORT" DB_PATH="$DB_PATH" MEDIA_DIR="$MEDIA_DIR" node src/index.js >"$LOG" 2>&1 &
PID=$!
trap 'kill $PID 2>/dev/null || true; rm -f "$DB_PATH" "$DB_PATH-wal" "$DB_PATH-shm" "$LOG"; rm -rf "$MEDIA_DIR"' EXIT
sleep 1.5

BASE="http://127.0.0.1:$PORT/api/v1" node scripts/media-test.mjs
