import { WebSocketServer } from 'ws';
import { authenticateToken } from './auth.js';
import { queries } from './db.js';
import { now, publicUser } from './util.js';

const sockets = new Map(); // internal user id -> Set<WebSocket>
const lastTyping = new Map(); // internal user id -> timestamp
const MAX_CONNECTIONS_PER_USER = 5;

export function isOnline(userId) {
  return sockets.has(Number(userId)) && sockets.get(Number(userId)).size > 0;
}

function send(ws, payload) {
  if (ws.readyState === ws.OPEN) {
    ws.send(JSON.stringify(payload));
  }
}

export function sendToUser(userId, payload) {
  const set = sockets.get(Number(userId));
  if (!set) return;
  for (const ws of set) send(ws, payload);
}

export function broadcastToChat(chatId, payload, exceptUserId = null) {
  const members = queries.memberIds.all(Number(chatId));
  for (const member of members) {
    if (exceptUserId && Number(member.user_id) === Number(exceptUserId)) continue;
    sendToUser(member.user_id, payload);
  }
}

export function peerIds(userId) {
  return queries.peersOfUser.all(Number(userId), Number(userId)).map((row) => Number(row.user_id));
}

export function broadcastPresence(userId, online, lastSeen = 0) {
  const row = queries.userByInternalId.get(Number(userId));
  if (!row) return;
  const payload = {
    type: 'presence',
    user: { ...publicUser(row, online), lastSeen },
    ts: now(),
  };
  for (const peerId of peerIds(userId)) sendToUser(peerId, payload);
  sendToUser(userId, payload);
}

export function attachRealtime(server) {
  const wss = new WebSocketServer({ noServer: true, maxPayload: 16 * 1024 });

  server.on('upgrade', (req, socket, head) => {
    let url;
    try {
      url = new URL(req.url, 'http://localhost');
    } catch {
      socket.destroy();
      return;
    }
    if (url.pathname !== '/ws') {
      socket.destroy();
      return;
    }
    // Токен передаётся заголовком Authorization, чтобы не оседать в логах
    // прокси и URL. Параметр ?token= оставлен для старых сборок приложения.
    const header = String(req.headers.authorization || '');
    const match = /^Bearer\s+(.+)$/i.exec(header);
    const token = match ? match[1].trim() : url.searchParams.get('token');
    const auth = authenticateToken(token);
    if (!auth) {
      socket.write('HTTP/1.1 401 Unauthorized\r\n\r\n');
      socket.destroy();
      return;
    }
    const userId = Number(auth.user.id);
    if ((sockets.get(userId)?.size ?? 0) >= MAX_CONNECTIONS_PER_USER) {
      socket.write('HTTP/1.1 429 Too Many Requests\r\n\r\n');
      socket.destroy();
      return;
    }
    wss.handleUpgrade(req, socket, head, (ws) => {
      ws.userId = Number(auth.user.id);
      wss.emit('connection', ws, req);
    });
  });

  wss.on('connection', (ws) => {
    const userId = ws.userId;
    const wasOnline = isOnline(userId);

    if (!sockets.has(userId)) sockets.set(userId, new Set());
    sockets.get(userId).add(ws);
    ws.isAlive = true;

    const me = queries.userByInternalId.get(userId);
    send(ws, {
      type: 'hello',
      user: publicUser(me, true),
      serverTime: now(),
    });

    if (!wasOnline) {
      queries.setLastSeen.run(now(), userId);
      broadcastPresence(userId, true, now());
    }

    ws.on('pong', () => { ws.isAlive = true; });

    ws.on('message', (raw) => {
      let data;
      try {
        data = JSON.parse(raw.toString());
      } catch {
        return;
      }
      if (!data || typeof data.type !== 'string') return;

      if (data.type === 'ping') {
        send(ws, { type: 'pong', ts: now() });
        return;
      }

      if (data.type === 'typing') {
        const chatId = Number(data.chatId);
        if (!Number.isInteger(chatId)) return;
        if (!queries.membership.get(chatId, userId)) return;
        const stamp = now();
        if (stamp - (lastTyping.get(userId) || 0) < 1000) return;
        lastTyping.set(userId, stamp);
        broadcastToChat(chatId, {
          type: 'typing',
          chatId,
          userId: me.public_id,
          ts: now(),
        }, userId);
        return;
      }

      if (data.type === 'read') {
        const chatId = Number(data.chatId);
        const messageId = Number(data.messageId);
        if (!Number.isInteger(chatId) || !Number.isInteger(messageId)) return;
        if (!queries.membership.get(chatId, userId)) return;
        const message = queries.messageById.get(messageId);
        if (!message || Number(message.chat_id) !== chatId) return;
        const changed = queries.setRead.run(messageId, chatId, userId, messageId);
        if (changed.changes > 0) {
          broadcastToChat(chatId, {
            type: 'read',
            chatId,
            userId: me.public_id,
            messageId,
            ts: now(),
          }, userId);
        }
      }
    });

    ws.on('close', () => {
      const set = sockets.get(userId);
      if (!set) return;
      set.delete(ws);
      if (set.size === 0) {
        sockets.delete(userId);
        const stamp = now();
        queries.setLastSeen.run(stamp, userId);
        broadcastPresence(userId, false, stamp);
      }
    });

    ws.on('error', () => {});
  });

  const heartbeat = setInterval(() => {
    for (const ws of wss.clients) {
      if (ws.isAlive === false) {
        ws.terminate();
        continue;
      }
      ws.isAlive = false;
      try { ws.ping(); } catch { /* ignore */ }
    }
  }, 30_000);
  heartbeat.unref();

  wss.on('close', () => clearInterval(heartbeat));
  return wss;
}

export function shutdownRealtime() {
  for (const set of sockets.values()) {
    for (const ws of set) {
      try { ws.close(1001, 'server shutdown'); } catch { /* ignore */ }
    }
  }
  sockets.clear();
}
