#!/usr/bin/env bash
# Установка Ynnochat как systemd-службы (Fedora, Ubuntu, Debian, WSL2 с systemd).
# Обычно: sudo bash scripts/install-service.sh
# В WSL без пароля: wsl -u root -e bash scripts/install-service.sh
set -euo pipefail

APP_DIR="$(cd "$(dirname "$0")/.." && pwd)"
RUN_USER="${RUN_USER:-${SUDO_USER:-$(id -un)}}"
if [ "$RUN_USER" = "root" ] && [ -n "${SUDO_USER:-}" ]; then
  RUN_USER="$SUDO_USER"
fi

NODE_BIN="${NODE_BIN:-}"
if [ -z "$NODE_BIN" ]; then
  if [ "$(id -u)" -eq 0 ] && [ "$RUN_USER" != "root" ]; then
    NODE_BIN="$(sudo -u "$RUN_USER" bash -lc 'command -v node' 2>/dev/null || true)"
  else
    NODE_BIN="$(command -v node 2>/dev/null || true)"
  fi
fi
if [ -z "$NODE_BIN" ]; then
  for candidate in /home/*/.local/opt/node-*/bin/node /home/*/.local/bin/node /usr/local/bin/node /usr/bin/node; do
    if [ -x "$candidate" ]; then
      NODE_BIN="$candidate"
      break
    fi
  done
fi
if [ -z "$NODE_BIN" ]; then
  echo "Node.js не найден. Сначала выполните: bash scripts/install-node.sh" >&2
  exit 1
fi

if ! command -v systemctl >/dev/null 2>&1 || ! systemctl is-system-running >/dev/null 2>&1; then
  echo "systemd не запущен. В WSL включите его в /etc/wsl.conf: [boot] systemd=true" >&2
  exit 1
fi

echo "Пользователь: $RUN_USER"
echo "Node:         $NODE_BIN"
echo "Каталог:      $APP_DIR"

mkdir -p "$APP_DIR/data" "$APP_DIR/logs"
if [ "$(id -u)" -eq 0 ] && [ "$RUN_USER" != "root" ]; then
  chown -R "$RUN_USER":"$RUN_USER" "$APP_DIR/data" "$APP_DIR/logs" 2>/dev/null || true
fi

cat >/etc/systemd/system/ynnochat.service <<EOF
[Unit]
Description=Ynnochat server
After=network-online.target
Wants=network-online.target

[Service]
Type=simple
User=$RUN_USER
WorkingDirectory=$APP_DIR
Environment=NODE_ENV=production
Environment=PORT=8080
Environment=HOME=/home/$RUN_USER
EnvironmentFile=-$APP_DIR/.env
ExecStart=$NODE_BIN $APP_DIR/src/index.js
Restart=on-failure
RestartSec=3
UMask=0077
NoNewPrivileges=true
PrivateTmp=true
PrivateDevices=true
ProtectSystem=full
ProtectHome=read-only
ProtectKernelTunables=true
ProtectKernelModules=true
ProtectControlGroups=true
RestrictSUIDSGID=true
RestrictAddressFamilies=AF_INET AF_INET6 AF_UNIX
LockPersonality=true
ReadWritePaths=$APP_DIR/data $APP_DIR/logs
StandardOutput=journal
StandardError=journal

[Install]
WantedBy=multi-user.target
EOF

systemctl daemon-reload
systemctl enable ynnochat >/dev/null
systemctl restart ynnochat
sleep 1.5
systemctl --no-pager --lines=8 status ynnochat || true
echo
echo "Готово. Логи: journalctl -u ynnochat -f"
echo "Служба включена в автозапуск и переживает перезапуск WSL."
