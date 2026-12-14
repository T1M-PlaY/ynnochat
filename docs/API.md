# Ynnochat API v1

Базовый URL: `http://<host>:8080/api/v1`
Формат: JSON, UTF-8. Авторизация: `Authorization: Bearer <token>`.

Ошибки:

```json
{ "error": { "code": "invalid_credentials", "message": "Неверный ID, @username или пароль" } }
```

---

## Служебные

| Метод | Путь | Описание |
|---|---|---|
| GET | `/health` | `{ ok, version, time }` |
| GET | `/config` | версия, открыта ли регистрация, лимит сообщения |

---

## Авторизация

### POST `/auth/register`

```json
{ "username": "ynno_user", "password": "минимум 8 символов", "displayName": "Имя" }
```

Ответ `201`:

```json
{ "token": "…", "expiresAt": 1790000000000, "user": { "id": "12345678", "username": "ynno_user", "displayName": "Имя", "avatarColor": "#00E676", "online": false, "lastSeen": 0 } }
```

`username`: 3–20 символов, `a-z`, `0-9`, `_` (регистр приводится к нижнему).
`id` генерируется сервером и неизменяем.

### POST `/auth/login`

```json
{ "identifier": "12345678", "password": "…" }
```

`identifier` — 8-значный ID или `@username`. Ответ как у регистрации.

### POST `/auth/logout`

Завершает текущую сессию. `{ "ok": true }`.

---

## Профиль

| Метод | Путь | Описание |
|---|---|---|
| GET | `/me` | текущий пользователь |
| PATCH | `/me` | `{ displayName?, username?, avatarColor? }` |
| POST | `/me/password` | `{ currentPassword, newPassword }` |
| DELETE | `/me` | `{ password }` — удаляет аккаунт, сообщения и чаты |

ID изменить нельзя: сервер игнорирует любые попытки.

---

## Пользователи

| Метод | Путь | Описание |
|---|---|---|
| GET | `/users/search?q=` | поиск по 8-значному ID или `@username` (до 20) |
| GET | `/users/:id` | публичный профиль по 8-значному ID |

Публичный профиль: `id`, `username`, `displayName`, `avatarColor`, `online`, `lastSeen`.
Никаких телефонов/e-mail в API нет. Свой профиль запрашивается через `/me`
(`/users/:id` для собственного ID возвращает ошибку `self`).

---

## Ключи шифрования (E2EE)

| Метод | Путь | Описание |
|---|---|---|
| PUT | `/keys` | `{ publicKey }` — опубликовать публичный keyset устройства (JSON) |
| GET | `/users/:id/key` | публичный ключ пользователя |
| GET | `/chats/:id/key` | обёрнутый ключ чата для текущего пользователя |
| POST | `/chats/:id/keys` | `{ version, keys: { "<8-значный ID>": "<base64>" } }` |

Сервер хранит только публичные ключи и обёрнутые (зашифрованные) ключи чатов.
Приватные ключи не покидают телефон. Ключ чата генерируется на клиенте,
оборачивается публичным ключом каждого участника и сохраняется через
`POST /chats/:id/keys`; версия — любое положительное число (клиент использует
время в миллисекундах).

---

## Чаты

| Метод | Путь | Описание |
|---|---|---|
| GET | `/chats` | список чатов: собеседник, последнее сообщение, unread |
| POST | `/chats` | `{ userId }` — создать/получить личный чат |
| GET | `/chats/:id/messages?before=&after=&limit=` | история (limit ≤ 100, по умолчанию 50) |
| POST | `/chats/:id/messages` | `{ text, clientId?, enc?, kind?, mediaId? }` — отправить |
| POST | `/chats/:id/read` | `{ messageId }` — отметить прочитанным |
| POST | `/chats/:id/typing` | индикатор «печатает» |
| POST | `/chats/:id/media` | тело — бинарный шифротекст, ответ `{ mediaId, size }` |
| GET | `/chats/:id/media/:mediaId` | скачать шифротекст (только участник чата) |

`clientId` (до 64 символов `A-Za-z0-9_-`) обеспечивает идемпотентность:
повторная отправка с тем же `clientId` вернёт существующее сообщение.

`enc: true` означает, что `text` — base64 шифротекста (AES-256-GCM), а не
открытый текст. Сервер не пытается его расшифровать и хранит как есть.
Для зашифрованных сообщений лимит длины выше (до 16 384 символов).

Сообщение:

```json
{ "id": 42, "chatId": 1, "senderId": "12345678", "text": "Привет", "kind": "text", "enc": false, "mediaId": null, "clientId": "…", "createdAt": 1790000000000, "editedAt": null, "deletedAt": null }
```

### Медиа (фото, видео, голосовые)

1. Клиент шифрует файл ключом чата кусками по 512 КиБ (AES-256-GCM) и
   отправляет шифротекст на `POST /chats/:id/media` с заголовком
   `Content-Type: application/octet-stream` и `Content-Length`.
   Ответ `201`: `{ "mediaId": "<32 hex>", "size": 123456 }`.
2. Затем отправляет сообщение с `kind: "image" | "video" | "voice"`, `mediaId`
   и `enc: true`. Поле `text` — зашифрованный JSON с метаданными
   (`mediaId`, `mime`, `durationMs`, `caption` и т.п.). Сервер его не читает.
3. Собеседник скачивает `GET /chats/:id/media/:mediaId` и расшифровывает
   локально.

Голосовое сообщение — это `kind: "voice"`, `mime: "audio/mp4"` и
`durationMs` в зашифрованном payload. На Android используется AAC в m4a,
до 5 минут; серверу тип содержимого неизвестен, он хранит только шифротекст.

Ограничения: 30 МБ на файл (настраивается `MAX_MEDIA_BYTES`),
20 загрузок в минуту на пользователя, только участники чата, только
зашифрованные чаты. Неотправленные файлы удаляются через сутки.
При удалении сообщения файл удаляется с диска.

### Сообщения

| Метод | Путь | Описание |
|---|---|---|
| PATCH | `/messages/:id` | `{ text, enc? }` — только своё |
| DELETE | `/messages/:id` | мягкое удаление, только своё |

---

## ИИ-помощник

`POST /bot/ask` — вопрос локальному боту. Требует токен.
Лимит — 10 вопросов в минуту на пользователя.

```json
{
  "question": "Как подключиться через Tor?",
  "history": [
    { "role": "user", "content": "…" },
    { "role": "assistant", "content": "…" }
  ]
}
```

`history` необязательна (до 6 последних сообщений). Бот гибридный: если в
вопросе есть темы Ynnochat (Tor, WSL2, E2EE, сервер, APK, голосовые и т.п.),
он ищет ответ в `README.md` и `docs/`; иначе отвечает как обычная модель.
Ответ:

```json
{
  "answer": "…",
  "sources": [{ "path": "docs/TOR.md", "title": "…", "score": 0.1 }],
  "model": "local",
  "mode": "docs",
  "ms": 1234
}
```

`mode` — `docs` или `chat`. В режиме `chat` поле `sources` пустое.
Сервер не сохраняет вопросы и историю: они нужны только для генерации.
В Android-клиенте переписка с ботом хранится локально в зашифрованном виде.

Бот и модель запускаются отдельно (`bot/server.sh`, `ai/server.sh`) и слушают
только `127.0.0.1`. Если они не запущены — `503 bot_unavailable`.

---

## WebSocket

Подключение: `ws://<host>:8080/ws`
Заголовок: `Authorization: Bearer <token>`

Старый вариант `ws://<host>:8080/ws?token=<token>` поддерживается для
совместимости, но токен в URL может попасть в логи прокси — используйте
заголовок.

Сервер присылает события:

```json
{ "type": "hello", "user": { … }, "serverTime": 0 }
{ "type": "message.new", "chatId": 1, "message": { … }, "ts": 0 }
{ "type": "message.updated", "chatId": 1, "message": { … } }
{ "type": "message.deleted", "chatId": 1, "messageId": 42 }
{ "type": "read", "chatId": 1, "userId": "12345678", "messageId": 42 }
{ "type": "typing", "chatId": 1, "userId": "12345678" }
{ "type": "presence", "user": { …, "online": true, "lastSeen": 0 } }
{ "type": "chat.new", "chat": { … } }
{ "type": "chat.removed", "chatId": 1 }
{ "type": "profile.updated", "user": { … } }
{ "type": "pong", "ts": 0 }
```

Клиент может отправлять:

```json
{ "type": "ping" }
{ "type": "typing", "chatId": 1 }
{ "type": "read", "chatId": 1, "messageId": 42 }
```

Транспорт пингуется автоматически (WebSocket ping каждые 30 с на сервере и 20 с на клиенте).

---

## Коды ошибок

| HTTP | code | Значение |
|---|---|---|
| 400 | `bad_json`, `bad_username`, `bad_password`, `bad_text` | некорректный ввод |
| 401 | `unauthorized`, `invalid_credentials` | нет/неверный токен или пароль |
| 403 | `wrong_password`, `registration_closed` | действие запрещено |
| 404 | `user_not_found`, `chat_not_found`, `message_not_found` | не найдено |
| 409 | `username_taken` | имя занято |
| 429 | `rate_limited` | слишком много запросов |
