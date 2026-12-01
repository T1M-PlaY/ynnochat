// Проверка WebSocket: сообщения, typing, прочтение, присутствие.
import WebSocket from 'ws';

const BASE = process.env.BASE || 'http://127.0.0.1:8098/api/v1';
const WS_BASE = BASE.replace('http://', 'ws://').replace('https://', 'wss://').replace('/api/v1', '');

async function api(method, path, body, token) {
  const response = await fetch(BASE + path, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  const data = await response.json();
  if (!response.ok) throw new Error(`${method} ${path}: ${JSON.stringify(data)}`);
  return data;
}

class Client {
  constructor(ws) {
    this.ws = ws;
    this.queue = [];
    this.waiters = [];
    ws.on('message', (raw) => {
      const event = JSON.parse(raw.toString());
      const index = this.waiters.findIndex((waiter) => waiter.type === event.type);
      if (index >= 0) {
        const [waiter] = this.waiters.splice(index, 1);
        clearTimeout(waiter.timer);
        waiter.resolve(event);
      } else {
        this.queue.push(event);
      }
    });
  }

  next(type, timeout = 4000) {
    const index = this.queue.findIndex((event) => event.type === type);
    if (index >= 0) return Promise.resolve(this.queue.splice(index, 1)[0]);
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        this.waiters = this.waiters.filter((waiter) => waiter.timer !== timer);
        reject(new Error(`timeout waiting for ${type}`));
      }, timeout);
      this.waiters.push({ type, resolve, timer });
    });
  }

  send(payload) {
    this.ws.send(JSON.stringify(payload));
  }

  close() {
    this.ws.close();
  }
}

async function connect(token) {
  const ws = new WebSocket(`${WS_BASE}/ws`, {
    headers: { Authorization: `Bearer ${token}` },
  });
  const client = new Client(ws);
  await new Promise((resolve, reject) => {
    ws.once('open', resolve);
    ws.once('error', reject);
  });
  return client;
}

function check(condition, label) {
  if (!condition) throw new Error(`FAIL: ${label}`);
  console.log(`ok — ${label}`);
}

const suffix = Date.now().toString().slice(-6);
const alice = await api('POST', '/auth/register', {
  username: `alice${suffix}`, password: 'password123', displayName: 'Алиса',
});
const bob = await api('POST', '/auth/register', {
  username: `bob${suffix}`, password: 'password123', displayName: 'Боб',
});

const aliceWs = await connect(alice.token);
const bobWs = await connect(bob.token);
const hello = await aliceWs.next('hello');
check(hello.user.id === alice.user.id, 'hello с профилем');
await aliceWs.next('presence'); // собственный online-статус
const helloBob = await bobWs.next('hello');
check(helloBob.user.id === bob.user.id, 'hello второго клиента');

const chatResponse = await api('POST', '/chats', { userId: bob.user.id }, alice.token);
const chatId = chatResponse.chat.id;
const chatNew = await bobWs.next('chat.new');
check(chatNew.chat.id === chatId, 'собеседник получил chat.new');

const sent = await api('POST', `/chats/${chatId}/messages`, { text: 'Привет!', clientId: `t-${suffix}` }, alice.token);
const incoming = await bobWs.next('message.new');
check(incoming.message.text === 'Привет!' && incoming.message.id === sent.message.id, 'message.new доставлено');
const echo = await aliceWs.next('message.new');
check(echo.message.id === sent.message.id, 'эхо отправителю');

bobWs.send({ type: 'typing', chatId });
const typing = await aliceWs.next('typing');
check(typing.userId === bob.user.id, 'typing доставлен');

bobWs.send({ type: 'read', chatId, messageId: sent.message.id });
const read = await aliceWs.next('read');
check(read.messageId === sent.message.id, 'отметка о прочтении');

bobWs.close();
const offline = await aliceWs.next('presence');
check(offline.user.id === bob.user.id && offline.user.online === false, 'presence offline');

aliceWs.close();
console.log('WS: OK');
process.exit(0);
