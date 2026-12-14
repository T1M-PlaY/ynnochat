#!/usr/bin/env bash
# Замер потребления ноутбука в режиме сервера Ynnochat.
# Работает без root: считает энергию по разряду батареи.
#
# Использование:
#   bash ~/Ynnochat/tools/power-test.sh [секунд_на_фазу] [секунд_ждать_отключения]
# Пример: bash ~/Ynnochat/tools/power-test.sh 300 300
#
# Фаза 1: сервер + Tor. Фаза 2: только Tor (сервер остановлен).
# Разница = вклад самого сервера Ynnochat.

set -uo pipefail

BAT="/sys/class/power_supply/BAT0"
SERVER_DIR="$HOME/Ynnochat/server"
DURATION="${1:-300}"
WAIT="${2:-300}"
RESULT="$HOME/Ynnochat/tools/ynnochat-power-last.txt"

status() { cat "$BAT/status" 2>/dev/null; }
energy() { cat "$BAT/energy_now" 2>/dev/null; }
cap() { cat "$BAT/capacity" 2>/dev/null; }

if [ ! -r "$BAT/energy_now" ]; then
  echo "Батарея не найдена ($BAT)." >&2
  exit 1
fi

if [ "$(status)" != "Discharging" ]; then
  echo "Ноутбук на зарядке. Отключи блок питания — жду до ${WAIT} с…"
  end=$(( $(date +%s) + WAIT ))
  while [ "$(date +%s)" -lt "$end" ]; do
    [ "$(status)" = "Discharging" ] && break
    sleep 5
  done
fi

if [ "$(status)" != "Discharging" ]; then
  echo "Зарядка так и не отключена — замер отменён." >&2
  exit 2
fi

if [ "$(cap)" -lt 20 ]; then
  echo "Заряд батареи $(cap)% — слишком мало для замера." >&2
  exit 3
fi

# Страховка: вернуть сервер в работу, что бы ни случилось.
was_running=0
if [ -f "$SERVER_DIR/data/server.pid" ] && kill -0 "$(cat "$SERVER_DIR/data/server.pid")" 2>/dev/null; then
  was_running=1
fi
restore() {
  if [ "$was_running" = "1" ]; then
    bash "$SERVER_DIR/scripts/start.sh" >/dev/null 2>&1 || true
  fi
}
trap restore EXIT

measure() {
  local label="$1" dur="$2"
  sleep 30
  local e0 t0 e1 t1
  e0=$(energy); t0=$(date +%s)
  while :; do
    local now; now=$(date +%s)
    [ $((now - t0)) -ge "$dur" ] && break
    if [ "$(status)" != "Discharging" ]; then
      echo "Зарядку включили — замер '$label' прерван." >&2
      return 1
    fi
    sleep 10
  done
  e1=$(energy); t1=$(date +%s)
  # При разряде energy_now убывает, поэтому берём e0 - e1.
  awk -v d=$((e0 - e1)) -v t=$((t1 - t0)) -v c="$(cap)" \
    'BEGIN { if (d < 0) d = -d; printf "%.2f Вт (ΔE=%d мкВт·ч за %d с, заряд %s%%)\n", d*0.0036/t, d, t, c }'
}

echo "=== Фаза 1/2: сервер Ynnochat + Tor, ${DURATION} с ==="
A=$(measure "сервер+Tor" "$DURATION") || { echo "Прервано."; exit 4; }
echo "  $A"

echo "=== Останавливаю сервер, оставляю Tor ==="
bash "$SERVER_DIR/scripts/stop.sh" >/dev/null 2>&1 || true

echo "=== Фаза 2/2: только Tor, ${DURATION} с ==="
B=$(measure "только Tor" "$DURATION") || { echo "Прервано."; exit 4; }
echo "  $B"

AW=$(awk '{print $1}' <<<"$A"); BW=$(awk '{print $1}' <<<"$B")

{
  echo "Дата: $(date '+%F %T')"
  echo "Сервер + Tor: $A"
  echo "Только Tor:   $B"
  awk -v a="$AW" -v b="$BW" 'BEGIN { printf "Вклад сервера Ynnochat: %.2f Вт\n", a-b }'
} | tee "$RESULT"

echo
echo "Сервер снова запущен. Результат сохранён: $RESULT"
