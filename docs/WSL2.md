# Ynnochat на Windows через WSL2

Этот гайд — для случая «сервер живёт на домашнем Windows-ПК, а телефон
подключается по Wi-Fi». WSL2 запускает настоящий Linux внутри Windows, поэтому
сервер Ynnochat работает так же, как на Fedora или Ubuntu.

> Коротко: один раз установите WSL2 и Ubuntu, затем запускайте
> `start-server.cmd`. Скрипт сам проверит Node.js, поставит зависимости,
> поднимет сервер и настроит проброс порта.

---

## 1. Что такое WSL2 и зачем он нужен

- **WSL2** — виртуальная машина с Linux, встроенная в Windows. Ей не нужен
  отдельный гипервизор и ручная настройка сети.
- Внутри WSL2 есть **systemd**, поэтому Ynnochat может работать как обычная
  служба: автозапуск, перезапуск после падения, логи через `journalctl`.
- Windows и WSL2 — разные сетевые пространства. Сервер слушает порт `8080`
  внутри Linux, а Windows пробрасывает этот порт наружу. Этим занимается
  `setup-lan.ps1`.
- Файлы диска `D:` видны в WSL как `/mnt/d/...`. Проект остаётся на Windows,
  но команды выполняются в Linux.

WSL2 требует:

- Windows 10 версии 2004+ или Windows 11;
- включённую виртуализацию в BIOS/UEFI (Intel VT-x / AMD-V);
- права администратора для первой установки.

Проверить версию Windows:

```powershell
winver
```

---

## 2. Установка WSL2 (один раз)

Откройте **PowerShell от имени администратора**:

```powershell
wsl --install -d Ubuntu
```

Если WSL уже установлен, обновите его:

```powershell
wsl --update
wsl --set-default-version 2
```

После установки перезагрузите ПК. Ubuntu попросит придумать имя пользователя
и пароль Linux — это не аккаунт Ynnochat, а обычный пользователь системы.
Пароль может быть любым, но запомните его: он нужен для `sudo`.

Проверка:

```powershell
wsl --status
wsl -l -v
```

В списке должно быть `Ubuntu` с версией `2`.

Если WSL1 остался с прошлой установки:

```powershell
wsl --set-version Ubuntu 2
```

### Включить systemd

Без systemd сервер всё равно запустится, но не будет автозапуска и
`systemctl`. Создайте файл `/etc/wsl.conf` внутри Ubuntu:

```bash
sudo tee /etc/wsl.conf >/dev/null <<'EOF'
[boot]
systemd=true
EOF
```

Затем в PowerShell:

```powershell
wsl --shutdown
```

Запустите Ubuntu снова и проверьте:

```bash
systemctl is-system-running
```

Должно быть `running` или `degraded`.

---

## 3. Первый запуск сервера

В проводнике откройте папку проекта и запустите **`start-server.cmd`**
двойным щелчком. Windows спросит права администратора — это нужно для
проброса порта с телефона.

Что делает скрипт:

1. проверяет WSL2 и Ubuntu;
2. находит проект внутри WSL (`/mnt/d/Ynnochat`);
3. если Node.js нет — ставит его в `~/.local` без `sudo`;
4. если нет `node_modules` — выполняет `npm install`;
5. запускает службу `ynnochat` или обычный процесс;
6. ждёт ответа `/api/v1/health`;
7. настраивает `netsh portproxy` и правило Windows Firewall;
8. печатает адрес для телефона и ссылку на APK.

Если всё хорошо, в окне будет примерно так:

```
Сервер отвечает: http://127.0.0.1:8080 (версия 1.4.0)
Адрес для телефона: http://192.168.1.10:8080
APK: http://192.168.1.10:8080/download/Ynnochat.apk
```

Телефон должен быть в той же Wi-Fi сети. Мобильный интернет без проброса
порта или Tor не подойдёт.

### Если не хотите каждый раз UAC

Запустите один раз от администратора:

```powershell
powershell -ExecutionPolicy Bypass -File .\setup-lan.ps1
```

Дальше можно запускать `start-server.cmd -NoElevate`: сервер поднимется, но
проброс порта не обновится. После перезагрузки WSL IP может измениться —
тогда снова запустите `setup-lan.ps1` от администратора.

### Запуск без проброса порта

Только для проверки на этом же ПК:

```powershell
powershell -ExecutionPolicy Bypass -File .\start-server.ps1
```

Будет доступно `http://127.0.0.1:8080`.

---

## 4. Установка приложения на телефон

1. Откройте на телефоне `http://<IP-ПК>:8080/download/Ynnochat.apk`.
2. Разрешите установку из неизвестного источника.
3. В приложении укажите адрес `http://<IP-ПК>:8080`.
4. Зарегистрируйтесь и сохраните 8-значный ID.

Если APK ещё не собран, на ПК выполните:

```powershell
.\build-apk.cmd
```

Готовый файл: `android\app\build\outputs\apk\release\app-release.apk`.

---

## 5. Как это работает с сетью

```
Телефон ──Wi-Fi──> Windows 192.168.1.10:8080
                         │ netsh portproxy
                         ▼
                    WSL2 172.x.x.x:8080
                         │
                    Ynnochat (Node.js)
```

- `127.0.0.1:8080` внутри Windows обычно работает сразу благодаря
  localhost-пробросу WSL2.
- Для телефона нужен именно `portproxy` на адрес `0.0.0.0`.
- IP WSL2 меняется после перезапуска Windows/WSL. Поэтому `start-server.cmd`
  каждый раз заново настраивает проброс.
- Windows Firewall должен разрешать входящий TCP на порт `8080`. Скрипт
  создаёт правило `Ynnochat 8080`.

Проверить проброс:

```powershell
netsh interface portproxy show v4tov4
Get-NetFirewallRule -DisplayName "Ynnochat 8080"
```

Проверить, что сервер слушает внутри WSL:

```powershell
wsl -e bash -lc "curl -s http://127.0.0.1:8080/api/v1/health"
```

---

## 6. Автозапуск и управление

Если служба установлена, она включается в автозапуск systemd:

```powershell
wsl -u root -e systemctl status ynnochat
wsl -u root -e journalctl -u ynnochat -f
wsl -u root -e systemctl restart ynnochat
```

Остановить:

```powershell
.\stop-server.cmd
```

Или вручную:

```powershell
wsl -u root -e systemctl stop ynnochat
```

Если systemd не включён, используются скрипты `start.sh` / `stop.sh` и файл
`server/data/server.pid`.

---

## 7. Tor и доступ не из домашней сети

Если телефон не в той же Wi-Fi или провайдер не даёт белый IP, используйте
Tor:

```bash
wsl -e bash /mnt/d/Ynnochat/server/scripts/tor-setup.sh
```

Скрипт напечатает `.onion`-адрес. На телефоне установите **Orbot**, включите
его и в Ynnochat включите «Подключение через Tor». Подробно:
[TOR.md](TOR.md).

Для обычного интернета без Tor нужен HTTPS-домен и reverse-proxy (Caddy).
HTTP в локальной сети не шифрует токены и метаданные, хотя текст сообщений
защищён E2EE. Подробнее: [SECURITY.md](SECURITY.md).

---

## 8. Где лежат данные

- База: `server/data/ynnochat.db`
- Медиа: `server/data/media/`
- Логи: `server/logs/server.log` или `journalctl -u ynnochat`
- Настройки: `server/.env` (не коммитится в git)

Резервная копия — остановить сервер и скопировать папку `server/data`.
Не храните резервные копии в открытом виде: в них метаданные и шифротекст.

---

## 9. Частые проблемы

### `wsl --install` пишет, что виртуализация выключена

Включите Intel VT-x / AMD-V в BIOS/UEFI. На некоторых ноутбуках нужно
дополнительно отключить Hyper-V-конфликт в настройках безопасности Windows.

### `wsl -e hostname -I` пустой

WSL2 не запущен или сломан дистрибутив:

```powershell
wsl --shutdown
wsl -d Ubuntu -e hostname -I
```

### Сервер работает, но телефон не открывает страницу

1. Проверьте, что телефон в той же Wi-Fi сети.
2. Запустите `start-server.cmd` от администратора.
3. Проверьте `netsh interface portproxy show v4tov4` — адрес должен совпадать
   с текущим IP WSL.
4. Проверьте firewall: `Get-NetFirewallRule -DisplayName "Ynnochat 8080"`.
5. Временно проверьте с другого ПК: `curl http://<IP-ПК>:8080/api/v1/health`.
6. Роутер может включать «изоляцию клиентов» (AP isolation) — отключите её.

### `systemctl` пишет `System has not been booted with systemd`

Добавьте `systemd=true` в `/etc/wsl.conf`, затем `wsl --shutdown` и запустите
Ubuntu снова.

### `EADDRINUSE: address already in use :8080`

Порт занят другим процессом. Найдите его:

```powershell
Get-NetTCPConnection -LocalPort 8080
```

Остановите старый сервер через `stop-server.cmd` или смените `PORT` в
`server/.env`.

### После перезагрузки Windows телефон снова не подключается

Это нормально для WSL2: IP меняется. Запустите `start-server.cmd` от
администратора — проброс обновится.

### Медленная работа с базой на `/mnt/d`

Диск `D:` подключён в WSL через сетевой слой, SQLite на нём медленнее, чем
на Linux-диске. Для домашнего сервера это обычно незаметно. Если хочется
максимальной скорости, перенесите проект в `~/Ynnochat` внутри WSL, но тогда
Windows-скрипты нужно запускать с другим путём.

---

## 10. Чек-лист

- [ ] `wsl -l -v` показывает Ubuntu версии 2.
- [ ] `systemctl is-system-running` не ругается.
- [ ] `start-server.cmd` печатает версию и адрес.
- [ ] `http://127.0.0.1:8080/api/v1/health` отвечает `ok: true`.
- [ ] Телефон открывает страницу по LAN-адресу.
- [ ] APK устанавливается, вход/регистрация работают.
- [ ] Оба собеседника на одной версии приложения.
