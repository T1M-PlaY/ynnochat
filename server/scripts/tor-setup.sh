#!/usr/bin/env bash
# Настраивает .onion-адрес для сервера Ynnochat в системном tor (Ubuntu/WSL2).
# Запуск: sudo bash /mnt/d/Ynnochat/server/scripts/tor-setup.sh
set -euo pipefail

TORRC=/etc/tor/torrc
HS_DIR=/var/lib/tor/ynnochat
BACKEND_PORT=8080

if [ "$(id -u)" -ne 0 ]; then
  echo "Нужны права root: sudo bash $0" >&2
  exit 1
fi

if ! systemctl is-enabled tor >/dev/null 2>&1; then
  systemctl enable tor >/dev/null 2>&1 || true
fi

if ! grep -q "^HiddenServiceDir $HS_DIR" "$TORRC" 2>/dev/null; then
  cp "$TORRC" "$TORRC.bak.$(date +%Y%m%d%H%M%S)"
  cat >> "$TORRC" <<EOF

## Ynnochat: скрытый сервис (.onion)
HiddenServiceDir $HS_DIR
HiddenServicePort 80 127.0.0.1:$BACKEND_PORT
EOF
  echo "Скрытый сервис добавлен в $TORRC"
else
  echo "Скрытый сервис уже настроен в $TORRC"
fi

systemctl restart tor

for _ in $(seq 1 30); do
  [ -f "$HS_DIR/hostname" ] && break
  sleep 1
done

if [ ! -f "$HS_DIR/hostname" ]; then
  echo "Не удалось получить .onion-адрес. Проверьте: journalctl -u tor -n 50" >&2
  exit 1
fi

ONION=$(cat "$HS_DIR/hostname")
echo
echo "Адрес сервера: http://$ONION"
echo "Проверка:      curl --socks5-hostname 127.0.0.1:9050 http://$ONION/api/v1/health"
