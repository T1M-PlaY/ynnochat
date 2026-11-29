#!/usr/bin/env bash
# Обёртка для админ-CLI из Windows/WSL.
set -euo pipefail
cd "$(dirname "$0")/.."
export PATH="$HOME/.local/opt/node-v26.13.1-linux-x64/bin:$HOME/.local/bin:$PATH"
exec node scripts/admin.js "$@"
