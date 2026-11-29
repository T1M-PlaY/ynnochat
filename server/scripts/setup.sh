#!/usr/bin/env bash
# Установка зависимостей сервера и проверка рантайма.
set -euo pipefail
export PATH="$HOME/.local/bin:$PATH"
cd "$(dirname "$0")/.."
npm install --no-audit --no-fund
node -e 'import("node:sqlite").then(() => console.log("sqlite: ok"))'
node --version
