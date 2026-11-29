// Проверка серверной части E2EE: ключи устройств, ключи чата, флаг enc.
const BASE = process.env.BASE || 'http://127.0.0.1:8099/api/v1';

async function api(method, path, body, token) {
  const response = await fetch(BASE + path, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  const data = await response.json().catch(() => ({}));
  return { status: response.status, data };
}

function check(condition, label) {
  if (!condition) throw new Error(`FAIL: ${label}`);
  console.log(`ok — ${label}`);
}

const suffix = Date.now().toString().slice(-6);
const alice = (await api('POST', '/auth/register', {
  username: `e2e${suffix}`, password: 'password123', displayName: 'Алиса',
})).data;
const bob = (await api('POST', '/auth/register', {
  username: `bob${suffix}`, password: 'password123', displayName: 'Боб',
})).data;

const aliceKey = JSON.stringify({ keyId: 1, device: `alice-${suffix}` });
const bobKey = JSON.stringify({ keyId: 2, device: `bob-${suffix}` });

check((await api('PUT', '/keys', { publicKey: aliceKey }, alice.token)).status === 200, 'публикация ключа Алисы');
check((await api('PUT', '/keys', { publicKey: bobKey }, bob.token)).status === 200, 'публикация ключа Боба');

const bobFetched = await api('GET', `/users/${bob.user.id}/key`, null, alice.token);
check(bobFetched.status === 200 && bobFetched.data.publicKey === bobKey, 'Алиса получила ключ Боба');

const missing = await api('GET', '/users/00000000/key', null, alice.token);
check(missing.status === 404, 'неизвестный пользователь — 404');

const chat = (await api('POST', '/chats', { userId: bob.user.id }, alice.token)).data.chat;
const noKey = await api('GET', `/chats/${chat.id}/key`, null, alice.token);
check(noKey.status === 404, 'до создания ключа чата — 404');

const wrappedAlice = 'QUJDREVGR0g=';
const wrappedBob = 'SEdGRURDQkE=';
const version = Date.now();
const put = await api('POST', `/chats/${chat.id}/keys`, {
  version,
  keys: { [alice.user.id]: wrappedAlice, [bob.user.id]: wrappedBob },
}, alice.token);
check(put.status === 200, 'ключи чата сохранены');

const aliceGot = await api('GET', `/chats/${chat.id}/key`, null, alice.token);
check(aliceGot.data.wrappedKey === wrappedAlice && aliceGot.data.version === version, 'Алиса получила свой обёрнутый ключ');

const bobGot = await api('GET', `/chats/${chat.id}/key`, null, bob.token);
check(bobGot.data.wrappedKey === wrappedBob, 'Боб получил свой обёрнутый ключ');

const rotate = await api('POST', `/chats/${chat.id}/keys`, {
  version: version + 1,
  keys: { [alice.user.id]: 'TkVXQUxJQ0U=', [bob.user.id]: 'TkVXQk9C' },
}, bob.token);
check(rotate.status === 200, 'ротация ключа разрешена участнику');
const rotated = await api('GET', `/chats/${chat.id}/key`, null, alice.token);
check(rotated.data.version === version + 1 && rotated.data.wrappedKey === 'TkVXQUxJQ0U=', 'версия ключа обновилась');

const cipher = 'AQIDBAUGBwgJCgsMDQ4PEA==';
const sent = await api('POST', `/chats/${chat.id}/messages`, {
  text: cipher, clientId: `e2e-${suffix}`, enc: true,
}, alice.token);
check(sent.status === 201 && sent.data.message.enc === true, 'зашифрованное сообщение сохранено с enc=true');
check(sent.data.message.text === cipher, 'шифротекст не изменён сервером');

const history = await api('GET', `/chats/${chat.id}/messages`, null, bob.token);
check(history.data.messages.some((m) => m.id === sent.data.message.id && m.enc === true), 'история отдаёт enc=true');

const edited = await api('PATCH', `/messages/${sent.data.message.id}`, {
  text: 'RURJVEVE', enc: true,
}, alice.token);
check(edited.status === 200 && edited.data.message.enc === true && edited.data.message.text === 'RURJVEVE', 'редактирование шифротекста');

const plain = await api('POST', `/chats/${chat.id}/messages`, {
  text: 'обычный текст', clientId: `plain-${suffix}`,
}, alice.token);
check(plain.status === 201 && plain.data.message.enc === false, 'обычное сообщение остаётся enc=false');

const bad = await api('POST', `/chats/${chat.id}/keys`, {
  version: version + 2, keys: { [alice.user.id]: 'not base64!' },
}, alice.token);
check(bad.status === 400, 'некорректный ключ отклонён');

console.log('E2EE server: OK');
