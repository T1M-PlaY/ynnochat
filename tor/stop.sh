#!/usr/bin/env bash
# Остановка пользовательского Tor из tor/start.sh.
set -euo pipefail

PIDFILE="$HOME/Ynnochat/tor/data/tor.pid"

if [ -f "$PIDFILE" ] && kill -0 "$(cat "$PIDFILE")" 2>/dev/null; then
  pid="$(cat "$PIDFILE")"
  kill "$pid" 2>/dev/null || true
  for _ in $(seq 1 20); do
    kill -0 "$pid" 2>/dev/null || break
    sleep 0.5
  done
  kill -9 "$pid" 2>/dev/null || true
  rm -f "$PIDFILE"
  echo "Tor остановлен (PID $pid)."
else
  rm -f "$PIDFILE"
  echo "Tor не запущен."
fi
