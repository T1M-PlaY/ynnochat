#!/usr/bin/env bash
# Подготовка Ynnochat на Fedora: проверка Node.js, зависимости, подсказки.
# Запуск от обычного пользователя:
#   cd ~/Ynnochat/server && bash scripts/install-fedora.sh
# Затем служба (от root):
#   sudo bash scripts/install-service.sh
set -euo pipefail

if ! command -v dnf >/dev/null 2>&1; then
  echo "Этот скрипт рассчитан на Fedora (нет dnf)." >&2
  echo "Для Ubuntu используйте: bash scripts/setup.sh && sudo bash scripts/install-service.sh" >&2
  exit 1
fi

cd "$(dirname "$0")/.."

echo "Fedora: $(cat /etc/fedora-release 2>/dev/null || echo 'версия неизвестна')"

if ! command -v node >/dev/null 2>&1; then
  cat >&2 <<'EOF'
Node.js не найден. Установите одним из способов:

  sudo dnf install -y nodejs npm
  # или без root:
  bash scripts/install-node.sh

Требуется Node.js 22.5+ (нужен встроенный модуль node:sqlite).
EOF
  exit 1
fi

node - <<'EOF'
const [major, minor] = process.versions.node.split('.').map(Number);
if (major < 22 || (major === 22 && minor < 5)) {
  console.error(`Нужен Node.js 22.5+, сейчас ${process.version}.`);
  process.exit(1);
}
console.log(`Node.js: ${process.version}`);
EOF

echo "Устанавливаю зависимости сервера…"
npm install --no-audit --no-fund

node -e 'import("node:sqlite").then(() => console.log("node:sqlite: ok"))'

echo
echo "Дальше:"
echo "  sudo bash scripts/install-service.sh"
echo "  sudo systemctl status ynnochat"
echo "  sudo bash scripts/tor-setup.sh        # если нужен .onion"
echo
echo "Подробная инструкция: docs/FEDORA.md"
