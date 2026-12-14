#!/usr/bin/env bash
# Пользовательский Tor для .onion, без systemd.
# Конфиг генерируется из путей репозитория; мосты берутся из Tor Browser.
set -euo pipefail

TOR_DIR="$HOME/Ynnochat/tor"
DATA="$TOR_DIR/data"
STORAGE="$DATA/storage"
HS="$DATA/hidden_service"
TORRC="$TOR_DIR/torrc"
BRIDGES="$TOR_DIR/bridges.txt"
PIDFILE="$DATA/tor.pid"
LOGFILE="$DATA/tor.log"
ONION_FILE="$HS/hostname"

mkdir -p "$STORAGE" "$HS"
chmod 700 "$DATA" "$STORAGE" "$HS"

# Если мостов ещё нет — забрать их из профиля Tor Browser (они личные, в git не идут).
TOR_BROWSER_TORRC="$(find "$HOME" -maxdepth 7 -path '*/TorBrowser/Data/Tor/torrc' -type f 2>/dev/null | head -n 1 || true)"
if [ ! -s "$BRIDGES" ] && [ -n "$TOR_BROWSER_TORRC" ] && [ -f "$TOR_BROWSER_TORRC" ]; then
  if grep -q '^Bridge ' "$TOR_BROWSER_TORRC"; then
    grep '^Bridge ' "$TOR_BROWSER_TORRC" > "$BRIDGES"
    chmod 600 "$BRIDGES"
  fi
fi

LYREBIRD="$(find "$HOME" -maxdepth 8 -path '*/TorBrowser/Tor/PluggableTransports/lyrebird' -type f 2>/dev/null | head -n 1 || true)"

{
  echo "SocksPort 9050"
  echo "DataDirectory $STORAGE"
  echo "PidFile $PIDFILE"
  echo "HiddenServiceDir $HS"
  echo "HiddenServicePort 80 127.0.0.1:8080"
  echo "Log notice file $LOGFILE"
  echo "RunAsDaemon 1"
  if [ -s "$BRIDGES" ] && [ -n "$LYREBIRD" ] && [ -x "$LYREBIRD" ]; then
    echo "UseBridges 1"
    echo "ClientTransportPlugin obfs4 exec $LYREBIRD"
    cat "$BRIDGES"
  fi
} > "$TORRC"
chmod 600 "$TORRC"

if [ -f "$PIDFILE" ] && kill -0 "$(cat "$PIDFILE")" 2>/dev/null; then
  echo "Tor уже запущен (PID $(cat "$PIDFILE"))."
  [ -f "$ONION_FILE" ] && echo "Onion: $(cat "$ONION_FILE")"
  exit 0
fi
rm -f "$PIDFILE"

tor -f "$TORRC"

for _ in $(seq 1 90); do
  [ -f "$ONION_FILE" ] && break
  sleep 1
done

if [ ! -f "$ONION_FILE" ]; then
  echo "Не удалось получить .onion. Хвост лога:" >&2
  tail -n 30 "$LOGFILE" >&2 || true
  exit 1
fi

echo "Tor запущен."
echo "Onion: http://$(cat "$ONION_FILE")"
echo "Проверка: curl --socks5-hostname 127.0.0.1:9050 http://$(cat "$ONION_FILE")/api/v1/health"
