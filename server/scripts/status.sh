#!/usr/bin/env bash
# Диагностика: версия, статус, health, локальный IP.
set -euo pipefail
cd "$(dirname "$0")/.."
export PATH="$HOME/.local/opt/node-v26.13.1-linux-x64/bin:$HOME/.local/bin:$PATH"
PORT="${PORT:-8080}"

echo "Node: $(node --version 2>/dev/null || echo 'не найден')"

if systemctl is-active --quiet ynnochat 2>/dev/null; then
  echo "Служба: запущена (systemd, автозапуск: $(systemctl is-enabled ynnochat 2>/dev/null || echo '?'))"
  systemctl show ynnochat -p MainPID --value 2>/dev/null | sed 's/^/PID: /'
elif [ -f data/server.pid ] && kill -0 "$(cat data/server.pid)" 2>/dev/null; then
  echo "Процесс: запущен без systemd (PID $(cat data/server.pid))"
else
  echo "Процесс: не запущен"
fi

echo -n "Health: "
curl -fsS "http://127.0.0.1:$PORT/api/v1/health" || echo "нет ответа"
echo
echo "IP в WSL: $(hostname -I 2>/dev/null | awk '{print $1}')"
echo "База: $(du -h data/ynnochat.db 2>/dev/null | cut -f1 || echo 'нет')"
