# Tor для Ynnochat

Пользовательский Tor (не системная служба), чтобы сервер был доступен как
`.onion` без белого IP. Всё лежит внутри `tor/`:

```
tor/
├─ start.sh      сгенерировать torrc и запустить Tor
├─ stop.sh
├─ status.sh
├─ torrc         генерируется (не в git)
├─ bridges.txt   личные obfs4-мосты (не в git)
└─ data/
   ├─ storage/           состояние Tor
   ├─ hidden_service/    ключи и hostname .onion (не в git)
   ├─ tor.log
   └─ tor.pid
```

## Запуск

```bash
bash ~/Ynnochat/tor/start.sh
bash ~/Ynnochat/tor/status.sh
curl --socks5-hostname 127.0.0.1:9050 http://<адрес>.onion/api/v1/health
```

Остановка:

```bash
bash ~/Ynnochat/tor/stop.sh
```

Или через алиасы: `ynnochat-tor-start`, `ynnochat-tor-stop`, `ynnochat-onion`.

## Мосты

Если Tor в твоей сети блокируется, `start.sh` берёт мосты из профиля Tor
Browser (`TorBrowser/Data/Tor/torrc`) и транспорт `lyrebird` оттуда же.
Можно положить свои строки `Bridge obfs4 ...` в `bridges.txt` — файл в git не
попадает.

## Важно

- ключи `.onion` лежат в `data/hidden_service/`; при переносе сервера копируйте
  этот каталог, чтобы адрес не изменился;
- одновременно не запускайте два Tor с одним и тем же `hidden_service`;
- порт `9050` — SOCKS, наружу он не открывается;
- порт `8080` сервера Ynnochat должен быть запущен раньше проверки `.onion`.
