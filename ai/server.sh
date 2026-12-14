#!/usr/bin/env bash
# Локальный LLM через llama.cpp (Vulkan/CPU), без systemd.
set -euo pipefail

AI_DIR="$HOME/Ynnochat/ai"
LLAMA="$AI_DIR/runtime/llama-server"
MODELS="$AI_DIR/models"
RUNDIR="$AI_DIR/data"
PIDFILE="$RUNDIR/server.pid"
LOGFILE="$RUNDIR/server.log"

HOST="${AI_HOST:-127.0.0.1}"
PORT="${AI_PORT:-8081}"
CTX="${AI_CTX:-2048}"
THREADS="${AI_THREADS:-4}"
NGL="${AI_NGL:-99}"
ALIAS="${AI_ALIAS:-local}"

mkdir -p "$RUNDIR" "$MODELS"

usage() {
  cat <<EOF
Локальный LLM-сервер llama.cpp (порт $PORT, только localhost)

  ai <модель.gguf>   запустить модель из ~/Ynnochat/ai/models или по полному пути
  ai models          список моделей
  ai stop            остановить
  ai status          статус + список моделей API
  ai log             хвост лога

Примеры:
  ai qwen3.5-4b.q5_k_s.gguf
  AI_CTX=4096 ai model.gguf        # больше контекста = больше RAM
  AI_NGL=0 ai model.gguf           # только CPU, без Vulkan
EOF
}

is_running() {
  [ -f "$PIDFILE" ] && kill -0 "$(cat "$PIDFILE")" 2>/dev/null
}

cmd="${1:-}"
case "$cmd" in
  ""|-h|--help|help)
    usage
    exit 0
    ;;
  models)
    if compgen -G "$MODELS/*.gguf" >/dev/null; then
      ls -lh "$MODELS"/*.gguf
    else
      echo "В $MODELS пока нет моделей."
    fi
    exit 0
    ;;
  stop)
    if is_running; then
      pid="$(cat "$PIDFILE")"
      kill "$pid" 2>/dev/null || true
      for _ in $(seq 1 30); do
        kill -0 "$pid" 2>/dev/null || break
        sleep 0.5
      done
      if kill -0 "$pid" 2>/dev/null; then kill -9 "$pid" 2>/dev/null || true; fi
      echo "Остановлен (PID $pid)."
    else
      echo "Не запущен."
    fi
    rm -f "$PIDFILE"
    exit 0
    ;;
  status)
    if is_running; then
      echo "PID: $(cat "$PIDFILE")"
      echo -n "Health: "
      curl -fsS --max-time 3 "http://$HOST:$PORT/health" || echo "нет ответа"
      echo
      echo -n "API: "
      curl -fsS --max-time 3 "http://$HOST:$PORT/v1/models" 2>/dev/null | head -c 400 || true
      echo
    else
      echo "Не запущен."
    fi
    exit 0
    ;;
  log)
    tail -n 50 -f "$LOGFILE"
    exit 0
    ;;
esac

MODEL="$cmd"
if [ ! -f "$MODEL" ] && [ -f "$MODELS/$MODEL" ]; then
  MODEL="$MODELS/$MODEL"
fi
if [ ! -f "$MODEL" ]; then
  echo "Модель не найдена: $cmd" >&2
  echo "Положи GGUF-файл в $MODELS или укажи полный путь." >&2
  exit 1
fi
shift

if is_running; then
  echo "Уже запущен (PID $(cat "$PIDFILE")). Сначала: ai stop" >&2
  exit 0
fi

model_size=$(stat -c%s "$MODEL")
mem_free=$(awk '/MemAvailable/ {print $2 * 1024}' /proc/meminfo)
if [ "$model_size" -gt $((mem_free * 80 / 100)) ]; then
  echo "Внимание: модель $(numfmt --to=iec "$model_size") при свободных $(numfmt --to=iec "$mem_free")." >&2
  echo "Возможен уход в swap и сильное замедление." >&2
fi

echo "Запускаю $(basename "$MODEL") (ctx=$CTX, threads=$THREADS, ngl=$NGL)…"
nohup "$LLAMA" \
  --model "$MODEL" \
  --alias "$ALIAS" \
  --host "$HOST" \
  --port "$PORT" \
  --ctx-size "$CTX" \
  --threads "$THREADS" \
  --n-gpu-layers "$NGL" \
  --jinja \
  "$@" >>"$LOGFILE" 2>&1 &
pid=$!
echo "$pid" > "$PIDFILE"

for _ in $(seq 1 240); do
  if ! kill -0 "$pid" 2>/dev/null; then
    echo "Сервер завершился с ошибкой. Хвост лога:" >&2
    tail -n 40 "$LOGFILE" >&2
    rm -f "$PIDFILE"
    exit 1
  fi
  if curl -fsS --max-time 2 "http://$HOST:$PORT/health" >/dev/null 2>&1; then
    echo "Готово: http://$HOST:$PORT"
    echo "API:    http://$HOST:$PORT/v1/chat/completions"
    echo "Модель: $ALIAS"
    echo "Лог:    $LOGFILE"
    exit 0
  fi
  sleep 1
done

echo "Не дождался готовности за 240 с. Смотри лог: $LOGFILE" >&2
exit 1
