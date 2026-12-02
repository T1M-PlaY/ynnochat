# Ynnochat

Приватный мессенджер для сети Ynno: Android-клиент + собственный сервер на
Fedora, Ubuntu или WSL2. Доступ — по **8-значному ID**, **@username** и
**паролю**. Без телефона, e-mail, контактов и аналитики.

Текущая версия: **1.3.1** — исправлены подключение в реальном времени и «код
безопасности», новый значок приложения.

**Скачать APK:** [последний релиз](https://github.com/T1M-PlaY/ynnochat/releases/latest)
· [прямая ссылка](https://github.com/T1M-PlaY/ynnochat/releases/latest/download/Ynnochat.apk)
(Android 8.0+, устанавливается поверх предыдущей версии). Для совпадения
«кода безопасности» обновите приложение на обоих устройствах.

---

## Возможности

**Клиент (Android, Kotlin + Jetpack Compose)**
- Чёрная тема с зелёным акцентом, современный Material 3.
- Регистрация и вход по ID или `@username` + пароль.
- Постоянный 8-значный ID, который нельзя изменить.
- Поиск собеседника по ID или `@username`.
- Просмотр профиля собеседника: имя, `@username`, ID, статус.
- Личные чаты, история сообщений, real-time через WebSocket.
- Сквозное шифрование (E2EE): Tink ECIES P-256 + AES-256-GCM.
- Фото и видео: отправка, прогресс, просмотр, шифрование файлов ключом чата.
- «Код безопасности» для проверки ключей собеседника (SHA-256).
- Локальная история хранится в зашифрованном виде и доступна без сети.
- Работа через Tor (`.onion`) — без белого IP и домена.
- Статус «в сети», «печатает…», отметки «прочитано», счётчики непрочитанных.
- Редактирование, удаление и копирование сообщений.
- Профиль: имя, username, смена пароля, выход, удаление аккаунта.
- Разрешение только `INTERNET` — никаких контактов, геолокации и т.п.

**Сервер (Node.js + SQLite + WebSocket)**
- Без внешней БД и без нативных сборок.
- Пароли — scrypt с солью; сессии — случайные токены (в БД только SHA-256).
- Ограничение частоты запросов, валидация ввода, лимиты размера.
- Медиа хранится только шифротекстом, лимит 30 МБ, очистка неотправленного.
- Не пишет IP-адреса в логи; нет аналитики и трекеров.
- Страница статуса и раздача APK по адресу `/`.
- systemd-служба, админ-CLI, скрипты запуска.

---

## Структура проекта

```
D:\Ynnochat\
├─ server\                 # сервер
│  ├─ src\                 # код (index, routes, db, auth, realtime…)
│  ├─ scripts\             # install-node, setup, start, stop, admin, tor-setup…
│  ├─ data\                # база SQLite и media/ (создаются автоматически)
│  └─ package.json
├─ android\                # Android-проект
│  ├─ app\src\main\java\net\ynno\ynnochat\
│  ├─ keystore\            # ключ подписи (не в git)
│  └─ build.gradle.kts
├─ tests\e2ee\             # JVM-тест криптосхемы
├─ tools\                  # JDK, Android SDK, Gradle (не в git)
├─ docs\API.md
├─ docs\SECURITY.md
├─ docs\SECURITY-AUDIT.md
├─ docs\TOR.md
├─ docs\FEDORA.md
├─ start-server.ps1        # запуск сервера из Windows
├─ stop-server.ps1
└─ build-apk.cmd           # сборка APK
```

---

## Быстрый старт (Windows 10 + WSL2)

### 1. Подготовка (один раз)

Node.js уже установлен в окружение этого проекта. Если папку перенесли на другой ПК:

```powershell
wsl -e bash /mnt/d/Ynnochat/server/scripts/install-node.sh
wsl -e bash /mnt/d/Ynnochat/server/scripts/setup.sh
```

### 2. Запуск сервера

Лучше **от имени администратора** — тогда сразу настроятся проброс порта и firewall:

```powershell
powershell -ExecutionPolicy Bypass -File D:\Ynnochat\start-server.ps1
```

Если запускали без администратора, один раз выполните от админа:

```powershell
powershell -ExecutionPolicy Bypass -File D:\Ynnochat\tools\setup-lan.ps1
```

Скрипт выведет адрес вида `http://192.168.1.10:8080`.

Проверка: откройте этот адрес в браузере телефона — должна открыться страница Ynnochat.

> После перезагрузки Windows IP у WSL2 меняется. Перезапустите `setup-lan.ps1`
> (или `start-server.ps1` от администратора), чтобы обновить проброс.

### 3. Установка приложения

1. На телефоне откройте `http://<IP-ПК>:8080/download/Ynnochat.apk`.
   Либо скопируйте файл `android\app\build\outputs\apk\release\app-release.apk`.
2. Разрешите установку из неизвестных источников.
3. В приложении введите адрес сервера, зарегистрируйтесь.
4. **Сохраните 8-значный ID** — это ваш постоянный логин.

> **E2EE:** начиная с версии 1.1.0 сообщения личных чатов шифруются на телефоне.
> Чтобы переписка была зашифрована, оба собеседника должны обновиться до 1.1.0+.
> Аккаунт рассчитан на одно устройство: переустановка приложения создаёт новый
> ключ, и старые зашифрованные сообщения на нём уже не прочитать.

---

## Сервер на Fedora / Ubuntu / VPS

**Fedora 45 (ноутбук как домашний сервер):** пошагово в
[docs/FEDORA.md](docs/FEDORA.md) — Node.js, systemd, firewalld, SELinux,
Tor, отключение сна и перенос старого `.onion`.

Коротко для Fedora:

```bash
sudo dnf install -y nodejs npm tor
cd ~/Ynnochat/server
bash scripts/install-fedora.sh
sudo bash scripts/install-service.sh
sudo bash scripts/tor-setup.sh
```

Для Ubuntu / VPS:

```bash
cd /opt/ynnochat/server
bash scripts/install-node.sh     # Node.js LTS без sudo
bash scripts/setup.sh            # npm install
sudo bash scripts/install-service.sh
sudo ufw allow 8080/tcp
```

Служба запускается автоматически и перезапускается при падении:

```bash
systemctl status ynnochat
journalctl -u ynnochat -f
```

### HTTPS для доступа из интернета

HTTP без шифрования допустим только в доверенной локальной сети.
Для публичного адреса поставьте reverse-proxy с TLS. Пример Caddy:

```
ynno.example.com {
    reverse_proxy 127.0.0.1:8080
}
```

WebSocket проксируется автоматически. В приложении укажите `https://ynno.example.com`.
Альтернатива без белого IP — Cloudflare Tunnel.

### Доступ через Tor (.onion)

Если белого IP и домена нет, сервер можно опубликовать как скрытый сервис Tor:

```bash
sudo bash server/scripts/tor-setup.sh   # напечатает http://<адрес>.onion
```

На телефоне установите **Orbot**, запустите его и включите в Ynnochat
переключатель «Подключение через Tor», затем укажите адрес `.onion`.
Подробно: [docs/TOR.md](docs/TOR.md).

Настройки сервера — в `server/.env` (скопируйте из `.env.example`).

---

## Администрирование

```bash
cd server
node scripts/admin.js list
node scripts/admin.js stats
node scripts/admin.js reset-password 12345678 новыйпароль123
node scripts/admin.js delete 12345678 --yes
```

Из Windows то же самое через обёртку:

```powershell
wsl -e bash /mnt/d/Ynnochat/server/scripts/admin.sh list
wsl -e bash /mnt/d/Ynnochat/server/scripts/admin.sh reset-password 12345678 новыйпароль123
```

`reset-password` также завершает все сессии пользователя.
Восстановления пароля по e-mail нет — только через админа.

### Резервная копия

Остановите сервер и скопируйте папку `server/data` (база + WAL).
Либо используйте `sqlite3 data/ynnochat.db ".backup backup.db"`.

---

## Сборка APK

Всё необходимое уже лежит в `D:\Ynnochat\tools` (JDK 17, Android SDK 35, Gradle 8.9).

```powershell
D:\Ynnochat\build-apk.cmd
```

Либо через wrapper:

```powershell
cd D:\Ynnochat\android
.\gradlew.bat :app:assembleRelease
```

Готовый файл:
`android\app\build\outputs\apk\release\app-release.apk`

Подпись настраивается в `android/keystore.properties` (файл в `.gitignore`):

```properties
storeFile=keystore/ynnochat.jks
storePassword=ваш_пароль
keyAlias=ynnochat
keyPassword=ваш_пароль
```

Создать новый ключ:

```bash
keytool -genkeypair -v -keystore android/keystore/ynnochat.jks \
  -alias ynnochat -keyalg RSA -keysize 2048 -validity 10000
```

Без `keystore.properties` сборка использует локальные значения по умолчанию
(`keystore/ynnochat.jks`, пароль `ynnochat`). **Для публичного релиза
обязательно создайте свой ключ.**

Если сборка упала после аварийного завершения ПК — удалите
`D:\Ynnochat\.gradle\caches\8.9` и запустите снова.

---

## API

Краткое описание — в [docs/API.md](docs/API.md).
Безопасность и модель угроз — в [docs/SECURITY.md](docs/SECURITY.md),
результаты аудита 1.3.0 — в [docs/SECURITY-AUDIT.md](docs/SECURITY-AUDIT.md).
Базовый префикс: `/api/v1`, WebSocket: `/ws` (токен в заголовке
`Authorization: Bearer`).

---

## Приватность и ограничения

**Что хранит сервер:** ID, username, отображаемое имя, хеш пароля (scrypt),
чаты, шифротекст сообщений и медиа, тип медиа (`image`/`video`), размер файла,
время последней активности. Всё.

**Чего нет:** телефона, e-mail, адреса, контактов, геолокации, рекламных
и аналитических SDK, передачи данных третьим лицам, логов IP.

**Важно понимать:**
- Личные чаты шифруются **сквозным шифрованием (E2EE)**: сервер хранит только
  шифротекст и не может прочитать сообщения. Ключ чата генерируется на телефоне
  и передаётся собеседнику обёрнутым его публичным ключом (Tink ECIES P-256);
  текст сообщений — AES-256-GCM.
- Ключ устройства хранится в Android Keystore. Переустановка приложения создаёт
  новый ключ: старые сообщения станут нечитаемыми. Это ожидаемо.
- В профиле собеседника есть «код безопасности» — SHA-256 от публичных ключей.
  Сверьте его лично: совпадение означает, что сервер не подменял ключи.
- История сообщений кэшируется на телефоне в зашифрованном виде (AES-256-GCM,
  ключ в Keystore) и доступна без сети. Кэш очищается при выходе из аккаунта.
- Forward secrecy (ratchet) пока нет: при утечке ключа устройства старые
  сообщения теоретически можно расшифровать.
- Фото и видео шифруются ключом чата ещё на телефоне; сервер видит только
  шифротекст, тип и размер. Лимит — 30 МБ на файл. Медиа можно отправлять
  только в зашифрованном чате (оба собеседника на 1.1.0+).
- Расшифрованные медиа лежат в кэше приложения (`cacheDir`, не попадает в
  бэкап) и удаляются при выходе, смене сервера и удалении аккаунта.
- В локальной сети используется HTTP. Для интернета — только HTTPS/WSS или Tor.
- Пока только личные чаты: без групп, звонков и push-уведомлений.
- Токен сессии хранится в DataStore приложения; выход удаляет сессию на сервере.
- Удаление аккаунта удаляет сообщения и чаты без возможности восстановления.

---

## Частые проблемы

| Проблема | Решение |
|---|---|
| Телефон не видит сервер | Телефон и ПК в одной Wi-Fi; проверьте firewall; запустите `setup-lan.ps1` от админа; открывайте IP ПК, а не `127.0.0.1` |
| «Сервер не отвечает» | `wsl -e bash /mnt/d/Ynnochat/server/scripts/status.sh` и `server/logs/server.log` |
| После перезагрузки ПК нет связи | IP WSL изменился — снова `setup-lan.ps1` |
| Сборка Gradle падает | Удалите `D:\Ynnochat\.gradle\caches\8.9`, повторите |
| Забыли пароль | `node scripts/admin.js reset-password <ID> <новый>` |
