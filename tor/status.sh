#!/usr/bin/env bash
# Статус пользовательского Tor и .onion.
set -euo pipefail

DATA="$HOME/Ynnochat/tor/data"
PIDFILE="$DATA/tor.pid"
LOGFILE="$DATA/tor.log"
ONION_FILE="$DATA/hidden_service/hostname"

if [ -f "$PIDFILE" ] && kill -0 "$(cat "$PIDFILE")" 2>/dev/null; then
  echo "Tor: запущен (PID $(cat "$PIDFILE"))"
else
  echo "Tor: не запущен"
  exit 0
fi

echo "Bootstrap: $(grep -o 'Bootstrapped [0-9]*%' "$LOGFILE" | tail -1)"
if [ -f "$ONION_FILE" ]; then
  echo "Onion: http://$(cat "$ONION_FILE")"
  echo -n "Health через Tor: "
  curl -fsS --max-time 15 --socks5-hostname 127.0.0.1:9050 \
    "http://$(cat "$ONION_FILE")/api/v1/health" 2>/dev/null || echo "нет ответа"
  echo
fi
