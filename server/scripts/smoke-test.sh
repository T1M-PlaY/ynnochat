#!/usr/bin/env bash
# Быстрый smoke-тест API: регистрация, вход, чат, сообщение, история.
set -euo pipefail
export PATH="$HOME/.local/bin:$PATH"
cd "$(dirname "$0")/.."

PORT="${PORT:-8099}"
DB_PATH="/tmp/ynnochat-test-$$.db"
LOG="/tmp/ynnochat-test-$$.log"
rm -f "$DB_PATH" "$DB_PATH-wal" "$DB_PATH-shm"

PORT="$PORT" DB_PATH="$DB_PATH" node src/index.js >"$LOG" 2>&1 &
PID=$!
trap 'kill $PID 2>/dev/null || true; rm -f "$DB_PATH" "$DB_PATH-wal" "$DB_PATH-shm" "$LOG"' EXIT
sleep 1.5

B="http://127.0.0.1:$PORT/api/v1"
j() { node -e "const d=JSON.parse(process.argv[1]); console.log(eval(process.argv[2]))" "$1" "$3"; }
echo "health: $(curl -fsS "$B/health")"

A=$(curl -fsS -X POST "$B/auth/register" -H 'Content-Type: application/json' \
  -d '{"username":"alice","password":"password123","displayName":"Алиса"}')
TOKEN_A=$(j "$A" '' 'd.token')
ID_A=$(j "$A" '' 'd.user.id')
echo "alice: id=$ID_A token=${TOKEN_A:0:8}…"

C=$(curl -fsS -X POST "$B/auth/register" -H 'Content-Type: application/json' \
  -d '{"username":"bob","password":"password123","displayName":"Боб"}')
TOKEN_B=$(j "$C" '' 'd.token')
ID_B=$(j "$C" '' 'd.user.id')
echo "bob: id=$ID_B"

CHAT=$(curl -fsS -X POST "$B/chats" -H "Authorization: Bearer $TOKEN_A" -H 'Content-Type: application/json' \
  -d "{\"userId\":\"$ID_B\"}")
CHAT_ID=$(j "$CHAT" '' 'd.chat.id')
echo "chat: $CHAT_ID"

MSG=$(curl -fsS -X POST "$B/chats/$CHAT_ID/messages" -H "Authorization: Bearer $TOKEN_A" \
  -H 'Content-Type: application/json' -d '{"text":"Привет, Боб!","clientId":"test-1"}')
echo "message: $(j "$MSG" '' 'd.message.text')"

DUP=$(curl -fsS -X POST "$B/chats/$CHAT_ID/messages" -H "Authorization: Bearer $TOKEN_A" \
  -H 'Content-Type: application/json' -d '{"text":"Привет, Боб!","clientId":"test-1"}')
echo "dedupe: $(j "$DUP" '' 'd.duplicate')"

LIST=$(curl -fsS "$B/chats" -H "Authorization: Bearer $TOKEN_B")
echo "bob unread: $(j "$LIST" '' 'd.chats[0].unread')"
echo "bob peer: $(j "$LIST" '' 'd.chats[0].peer.username')"

HIST=$(curl -fsS "$B/chats/$CHAT_ID/messages" -H "Authorization: Bearer $TOKEN_B")
echo "history: $(j "$HIST" '' 'd.messages.length') message(s)"

SEARCH=$(curl -fsS "$B/users/search?q=ali" -H "Authorization: Bearer $TOKEN_B")
echo "search: $(j "$SEARCH" '' 'd.users[0].username')"

echo "SMOKE: OK"
