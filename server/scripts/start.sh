#!/usr/bin/env bash
# Запуск сервера Ynnochat без systemd (Ubuntu / WSL2).
# Если служба ynnochat установлена, используйте: sudo systemctl start ynnochat
set -euo pipefail
cd "$(dirname "$0")/.."
export PATH="$HOME/.local/opt/node-v26.13.1-linux-x64/bin:$HOME/.local/bin:$PATH"

PORT="${PORT:-8080}"
mkdir -p data logs

if systemctl is-active --quiet ynnochat 2>/dev/null; then
  echo "Служба ynnochat уже запущена (systemd)."
  exit 0
fi

if [ -f data/server.pid ] && kill -0 "$(cat data/server.pid)" 2>/dev/null; then
  echo "Сервер уже запущен (PID $(cat data/server.pid))."
  exit 0
fi

if ! command -v node >/dev/null 2>&1; then
  echo "Node.js не найден. Запустите scripts/install-node.sh" >&2
  exit 1
fi

setsid nohup node src/index.js >> logs/server.log 2>&1 < /dev/null &
echo $! > data/server.pid

for _ in $(seq 1 25); do
  if curl -fsS "http://127.0.0.1:$PORT/api/v1/health" >/dev/null 2>&1; then
    echo "Ynnochat запущен на порту $PORT (PID $(cat data/server.pid))."
    echo "Лог: server/logs/server.log"
    exit 0
  fi
  sleep 0.4
done

echo "Сервер не ответил. Смотрите server/logs/server.log" >&2
tail -n 20 logs/server.log >&2 || true
exit 1
