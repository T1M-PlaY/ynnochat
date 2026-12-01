# Ynnochat на Fedora 45 (ноутбук как домашний сервер)

Инструкция для переноса сервера с Windows/WSL на ноутбук с Fedora 45.
Сервер работает как обычная systemd-служба, без WSL и без Windows.
Доступ с телефона — по локальной сети или через Tor (`.onion`).

> Проверено на Fedora-подобной схеме: `dnf`, `systemd`, `firewalld`,
> SELinux в режиме Enforcing. Для Ubuntu отличия только в пакетах и firewall.

---

## 1. Что понадобится

- Ноутбук с Fedora 45 (Fresh Install или Workstation).
- Node.js **22.5+** (лучше 24+): в нём есть встроенный `node:sqlite`.
- Свободный порт **8080**.
- Для Tor — пакет `tor`; для локальной сети — открытый порт в firewalld.

Проверьте версию:

```bash
node -v
```

Если Node.js нет:

```bash
sudo dnf install -y nodejs npm
```

Если в репозитории Fedora версия старше 22.5 — поставьте LTS без root:

```bash
cd ~/Ynnochat/server
bash scripts/install-node.sh
source ~/.bashrc
node -v
```

---

## 2. Перенос проекта

Скопируйте папку `Ynnochat` на ноутбук, например в `~/Ynnochat`.
Можно клонировать репозиторий:

```bash
git clone git@github.com:T1M-PlaY/ynnochat.git ~/Ynnochat
```

Секреты и данные **не в git** — перенесите отдельно:

- `server/.env` (если использовали);
- `server/data/` — база `ynnochat.db` и папка `media/`;
- ключ подписи APK, если будете собирать на ноутбуке.

Если хотите сохранить ту же историю и те же чаты — переносите всю
`server/data` при остановленном сервере.

---

## 3. Установка зависимостей и службы

```bash
cd ~/Ynnochat/server
bash scripts/install-fedora.sh
sudo bash scripts/install-service.sh
```

`install-fedora.sh` проверяет версию Node.js, ставит npm-зависимости и
проверяет `node:sqlite`. `install-service.sh` создаёт
`/etc/systemd/system/ynnochat.service`, включает автозапуск и запускает сервер.

Проверка:

```bash
systemctl status ynnochat
curl http://127.0.0.1:8080/api/v1/health
journalctl -u ynnochat -f
```

Служба перезапускается при падении и стартует после перезагрузки.

### Если служба не стартует из-за SELinux

Посмотрите, что именно запрещено:

```bash
sudo ausearch -m avc -ts recent
journalctl -u ynnochat -n 50
```

Типовое решение — пометить каталог проекта как исполняемый/читаемый для
службы (без отключения SELinux):

```bash
sudo dnf install -y policycoreutils-python-utils
sudo semanage fcontext -a -t bin_t '/home/ПОЛЬЗОВАТЕЛЬ/Ynnochat(/.*)?'
sudo restorecon -Rv /home/ПОЛЬЗОВАТЕЛЬ/Ynnochat
sudo systemctl restart ynnochat
```

Если проект лежит в `/opt/ynnochat`, замените путь соответственно.
**Не** отключайте SELinux глобально (`setenforce 0`) — это снижает защиту
всей системы.

---

## 4. Локальная сеть

Ноутбук и телефон должны быть в одной Wi-Fi-сети.

```bash
ip -4 addr show | grep 'inet '
```

Откройте порт только для своей подсети (пример `192.168.0.0/24`):

```bash
sudo firewall-cmd --permanent --add-rich-rule='rule family="ipv4" source address="192.168.0.0/24" port port="8080" protocol="tcp" accept'
sudo firewall-cmd --reload
sudo firewall-cmd --list-all
```

Проверка с телефона: `http://<IP-ноутбука>:8080`.

> Для Tor открывать порт в firewall **не нужно**: скрытый сервис ходит на
> `127.0.0.1:8080` внутри машины.

---

## 5. Tor (`.onion`) на Fedora

```bash
sudo dnf install -y tor
sudo systemctl enable --now tor
sudo bash ~/Ynnochat/server/scripts/tor-setup.sh
```

Скрипт печатает адрес `http://<...>.onion`. Проверка с ноутбука:

```bash
curl --socks5-hostname 127.0.0.1:9050 http://<адрес>.onion/api/v1/health
```

На телефоне: Orbot включён, в Ynnochat — переключатель «Подключение через Tor»,
адрес `.onion`. Подробности: [TOR.md](TOR.md).

### Перенести старый `.onion` на ноутбук

Адрес `.onion` — это идентичность скрытого сервиса, она лежит в
`/var/lib/tor/ynnochat/`. Чтобы сохранить старый адрес:

1. Остановите Tor на старом сервере (не запускайте два сервера с одним
   ключом одновременно — будет конфликт).
2. Скопируйте каталог `/var/lib/tor/ynnochat` на ноутбук.
3. Выставьте владельца: на Fedora это пользователь `toranon`:

   ```bash
   sudo chown -R toranon:toranon /var/lib/tor/ynnochat
   sudo chmod 700 /var/lib/tor/ynnochat
   sudo systemctl restart tor
   ```

4. Убедитесь, что в `/etc/tor/torrc` есть:

   ```
   HiddenServiceDir /var/lib/tor/ynnochat
   HiddenServicePort 80 127.0.0.1:8080
   ```

Тогда в приложении ничего менять не нужно — адрес останется прежним.
Если оставить оба сервера (старый и новый) с разными ключами, у каждого будет
свой `.onion`; приложение хранит один активный адрес, поэтому переключение
между ними — через «Сменить сервер» в профиле (с повторным входом).

---

## 6. Чтобы ноутбук не засыпал

Домашний сервер должен отвечать, когда ноутбук закрыт или простаивает.
В Fedora:

```bash
sudo systemctl mask sleep.target suspend.target hibernate.target hybrid-sleep.target
```

Либо настройте `/etc/systemd/logind.conf`:

```ini
HandleLidSwitch=ignore
HandleLidSwitchExternalPower=ignore
HandleSuspendKey=ignore
```

и примените:

```bash
sudo systemctl restart systemd-logind
```

Учтите нагрев и питание: ноутбук должен стоять на зарядке, в закрытом
состоянии нужна нормальная вентиляция. Для экономии энергии можно ограничить
частоту CPU, но не отключайте Wi-Fi.

---

## 7. Обновление сервера

```bash
cd ~/Ynnochat
git pull
cd server
npm install --no-audit --no-fund
sudo systemctl restart ynnochat
curl http://127.0.0.1:8080/api/v1/health
```

Перед обновлением полезно сделать резервную копию.

---

## 8. Резервная копия

Остановите службу и скопируйте `server/data` целиком (база, WAL и медиа):

```bash
sudo systemctl stop ynnochat
tar -czf ~/ynnochat-backup-$(date +%F).tar.gz -C ~/Ynnochat/server data
sudo systemctl start ynnochat
```

Или без остановки:

```bash
sqlite3 ~/Ynnochat/server/data/ynnochat.db ".backup '/tmp/ynnochat.db'"
```

Медиафайлы в `data/media/` зашифрованы ключами чатов, но всё равно
резервируйте их вместе с базой. Храните копию на зашифрованном диске.

---

## 9. Проверка после переноса

```bash
cd ~/Ynnochat/server
bash scripts/smoke-test.sh
bash scripts/crypto-test.sh
bash scripts/media-test.sh
```

Все три должны завершиться `OK`. Затем проверьте с телефона:

- локальный адрес;
- `.onion` через Orbot;
- отправку текста, фото и видео;
- «код безопасности» в профиле собеседника.

---

## 10. Частые проблемы Fedora

| Проблема | Решение |
|---|---|
| `node:sqlite` не найден | Node.js старше 22.5 — поставьте LTS через `install-node.sh` |
| Служба падает с `status=203/EXEC` | Неверный путь к `node` в unit; перезапустите `install-service.sh` из-под того же пользователя |
| SELinux `denied` в `ausearch` | См. раздел 3, `semanage fcontext` + `restorecon` |
| Телефон не подключается по Wi-Fi | Проверьте firewalld, IP ноутбука и что сервер слушает `0.0.0.0:8080` |
| `.onion` не открывается | `systemctl status tor`, `journalctl -u tor -n 50`, проверьте `HiddenServiceDir` и права `toranon` |
| После сна ноутбука связь пропала | Отключите suspend (раздел 6), проверьте Wi-Fi |
| Не хватает места | Медиа лежат в `server/data/media`; старые можно удалять только через сообщения или вручную при остановленной службе |
