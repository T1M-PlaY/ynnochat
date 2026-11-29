#!/usr/bin/env bash
# Устанавливает Node.js LTS в ~/.local (без sudo) и добавляет его в PATH.
set -euo pipefail

VERSION="$(curl -fsSL https://nodejs.org/dist/index.json | python3 -c 'import sys,json;d=json.load(sys.stdin);print(next(x["version"] for x in d if x.get("lts")))')"
DEST="$HOME/.local/opt/node-$VERSION-linux-x64"

if [ ! -x "$DEST/bin/node" ]; then
  echo "Скачиваю Node.js $VERSION…"
  mkdir -p "$HOME/.local/opt"
  cd "$HOME/.local/opt"
  curl -fsSL -o node.tar.xz "https://nodejs.org/dist/$VERSION/node-$VERSION-linux-x64.tar.xz"
  tar -xf node.tar.xz
  rm -f node.tar.xz
fi

mkdir -p "$HOME/.local/bin"
ln -sf "$DEST/bin/node" "$HOME/.local/bin/node"
ln -sf "$DEST/bin/npm" "$HOME/.local/bin/npm"
ln -sf "$DEST/bin/npx" "$HOME/.local/bin/npx"

if ! grep -q 'HOME/.local/bin' "$HOME/.bashrc" 2>/dev/null; then
  printf '\nexport PATH="$HOME/.local/bin:$PATH"\n' >> "$HOME/.bashrc"
fi

echo "Node.js установлен:"
"$DEST/bin/node" -v
"$DEST/bin/npm" -v
