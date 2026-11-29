#!/usr/bin/env bash
# Остановка фонового сервера Ynnochat.
set -euo pipefail
cd "$(dirname "$0")/.."

if systemctl is-active --quiet ynnochat 2>/dev/null; then
  echo "Служба запущена через systemd. Остановите: sudo systemctl stop ynnochat"
  exit 0
fi

if [ -f data/server.pid ]; then
  PID="$(cat data/server.pid)"
  if kill -0 "$PID" 2>/dev/null; then
    kill "$PID"
    echo "Сервер остановлен (PID $PID)."
  else
    echo "Процесс уже не работает."
  fi
  rm -f data/server.pid
else
  echo "PID-файл не найден. Сервер не запущен?"
fi
