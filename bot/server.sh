#!/usr/bin/env bash
# Управление локальным ботом Ynnochat (без systemd).
set -euo pipefail

BOT_DIR="$HOME/Ynnochat/bot"
DATA="$BOT_DIR/data"
PIDFILE="$DATA/server.pid"
LOGFILE="$DATA/server.log"
HOST="${BOT_HOST:-127.0.0.1}"
PORT="${BOT_PORT:-8090}"

mkdir -p "$DATA"

usage() {
  cat <<EOF
Бот Ynnochat (порт $PORT, только localhost)

  bot start        запустить бота в фоне
  bot stop         остановить
  bot restart      перезапустить
  bot status       статус, индекс и доступность модели
  bot log          смотреть лог
  bot reindex      переиндексировать документацию
  bot ask "..."    задать вопрос из терминала
EOF
}

is_running() {
  [ -f "$PIDFILE" ] && kill -0 "$(cat "$PIDFILE")" 2>/dev/null
}

wait_health() {
  for _ in $(seq 1 90); do
    if curl -fsS --max-time 2 "http://$HOST:$PORT/health" >/dev/null 2>&1; then
      return 0
    fi
    if ! is_running; then
      return 1
    fi
    sleep 1
  done
  return 1
}

cmd="${1:-start}"

case "$cmd" in
  -h|--help|help)
    usage
    exit 0
    ;;
  start)
    if is_running; then
      echo "Уже запущен (PID $(cat "$PIDFILE"))."
      exit 0
    fi
    if ! command -v node >/dev/null 2>&1; then
      echo "Node.js не найден." >&2
      exit 1
    fi
    echo "Запускаю бота…"
    nohup node "$BOT_DIR/src/server.js" >> "$LOGFILE" 2>&1 &
    echo $! > "$PIDFILE"
    if wait_health; then
      echo "Готово: http://$HOST:$PORT"
      echo "Лог: $LOGFILE"
    else
      echo "Бот не поднялся. Хвост лога:" >&2
      tail -n 30 "$LOGFILE" >&2 || true
      rm -f "$PIDFILE"
      exit 1
    fi
    ;;
  stop)
    if is_running; then
      pid="$(cat "$PIDFILE")"
      kill "$pid" 2>/dev/null || true
      for _ in $(seq 1 20); do
        kill -0 "$pid" 2>/dev/null || break
        sleep 0.5
      done
      kill -9 "$pid" 2>/dev/null || true
      echo "Остановлен (PID $pid)."
    else
      echo "Не запущен."
    fi
    rm -f "$PIDFILE"
    ;;
  restart)
    "$0" stop
    "$0" start
    ;;
  status)
    if is_running; then
      echo "PID: $(cat "$PIDFILE")"
      echo -n "Health: "
      curl -fsS --max-time 3 "http://$HOST:$PORT/health" || echo "нет ответа"
      echo
    else
      echo "Не запущен."
    fi
    ;;
  log)
    tail -n 50 -f "$LOGFILE"
    ;;
  reindex)
    node "$BOT_DIR/src/ingest.js"
    ;;
  ask)
    shift
    node "$BOT_DIR/src/ask.js" "$@"
    ;;
  *)
    echo "Неизвестная команда: $cmd" >&2
    usage >&2
    exit 1
    ;;
esac
