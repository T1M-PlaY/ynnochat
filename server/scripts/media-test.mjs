// Проверка медиа: загрузка, доступ, привязка к сообщению, удаление.
const BASE = process.env.BASE || 'http://127.0.0.1:8098/api/v1';

async function api(method, path, body, token) {
  const hasBody = body !== undefined && body !== null;
  const isBinary = body instanceof Uint8Array;
  const response = await fetch(BASE + path, {
    method,
    headers: {
      ...(isBinary ? { 'Content-Type': 'application/octet-stream' } : { 'Content-Type': 'application/json' }),
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: hasBody ? (isBinary ? body : JSON.stringify(body)) : undefined,
  });
  const buffer = new Uint8Array(await response.arrayBuffer());
  let data = {};
  if (buffer.length) {
    try { data = JSON.parse(new TextDecoder().decode(buffer)); } catch { data = {}; }
  }
  return { status: response.status, data, buffer };
}

function check(condition, label) {
  if (!condition) throw new Error(`FAIL: ${label}`);
  console.log(`ok — ${label}`);
}

const suffix = Date.now().toString().slice(-6);
const alice = (await api('POST', '/auth/register', {
  username: `ma${suffix}`, password: 'password123', displayName: 'Алиса',
})).data;
const bob = (await api('POST', '/auth/register', {
  username: `mb${suffix}`, password: 'password123', displayName: 'Боб',
})).data;
const eve = (await api('POST', '/auth/register', {
  username: `me${suffix}`, password: 'password123', displayName: 'Ева',
})).data;

const chat = (await api('POST', '/chats', { userId: bob.user.id }, alice.token)).data.chat;

const payload = new Uint8Array(700 * 1024 + 123);
for (let i = 0; i < payload.length; i += 1) payload[i] = i % 251;

const uploaded = await api('POST', `/chats/${chat.id}/media`, payload, alice.token);
check(
  uploaded.status === 201 && /^[a-f0-9]{32}$/.test(uploaded.data.mediaId),
  `медиа загружено (${uploaded.status} ${JSON.stringify(uploaded.data)})`,
);
check(Number(uploaded.data.size) === payload.length, 'размер медиа совпадает');
const mediaId = uploaded.data.mediaId;

const downloaded = await api('GET', `/chats/${chat.id}/media/${mediaId}`, null, bob.token);
check(downloaded.status === 200 && downloaded.buffer.length === payload.length, 'участник чата скачал файл');
check(downloaded.buffer.every((value, index) => value === payload[index]), 'байты не изменились');

const stranger = await api('GET', `/chats/${chat.id}/media/${mediaId}`, null, eve.token);
check(stranger.status === 404, 'посторонний не получил файл');

const plain = await api('POST', `/chats/${chat.id}/messages`, {
  text: 'открытое фото', kind: 'image', mediaId, clientId: `plain-${suffix}`,
}, alice.token);
check(plain.status === 400 && plain.data.error?.code === 'media_requires_encryption', 'медиа без шифрования отклонено');

const sent = await api('POST', `/chats/${chat.id}/messages`, {
  text: 'AQIDBAUGBwgJCgsMDQ4PEA==', kind: 'image', mediaId, enc: true, clientId: `img-${suffix}`,
}, alice.token);
check(sent.status === 201 && sent.data.message.kind === 'image' && sent.data.message.mediaId === mediaId, 'медиа-сообщение сохранено');
const messageId = sent.data.message.id;

const reused = await api('POST', `/chats/${chat.id}/messages`, {
  text: 'AQIDBAUGBwgJCgsMDQ4PEA==', kind: 'image', mediaId, enc: true, clientId: `reuse-${suffix}`,
}, bob.token);
check(reused.status === 400 && reused.data.error?.code === 'bad_media', 'чужой файл нельзя прикрепить');

const badKind = await api('POST', `/chats/${chat.id}/messages`, {
  text: 'AQIDBAUGBwgJCgsMDQ4PEA==', kind: 'audio', mediaId, enc: true, clientId: `kind-${suffix}`,
}, alice.token);
check(badKind.status === 201 && badKind.data.message.kind === 'text', 'неизвестный тип становится текстом');

const voiceBytes = new Uint8Array(4096);
for (let i = 0; i < voiceBytes.length; i += 1) voiceBytes[i] = (i * 7) % 251;
const voiceUpload = await api('POST', `/chats/${chat.id}/media`, voiceBytes, alice.token);
check(voiceUpload.status === 201, 'голосовое медиа загружено');
const plainVoice = await api('POST', `/chats/${chat.id}/messages`, {
  text: 'открытый голос', kind: 'voice', mediaId: voiceUpload.data.mediaId,
  clientId: `plain-voice-${suffix}`,
}, alice.token);
check(plainVoice.status === 400 && plainVoice.data.error?.code === 'media_requires_encryption', 'голос без шифрования отклонён');
const voiceSent = await api('POST', `/chats/${chat.id}/messages`, {
  text: 'AQIDBAUGBwgJCgsMDQ4PEA==', kind: 'voice', mediaId: voiceUpload.data.mediaId,
  enc: true, clientId: `voice-${suffix}`,
}, alice.token);
check(
  voiceSent.status === 201 && voiceSent.data.message.kind === 'voice' &&
    voiceSent.data.message.mediaId === voiceUpload.data.mediaId,
  'голосовое сообщение сохранено',
);

const empty = await api('POST', `/chats/${chat.id}/media`, new Uint8Array(0), alice.token);
check(empty.status >= 400, 'пустая загрузка отклонена');

const removed = await api('DELETE', `/messages/${messageId}`, null, alice.token);
check(removed.status === 200, 'медиа-сообщение удалено');
const gone = await api('GET', `/chats/${chat.id}/media/${mediaId}`, null, bob.token);
check(gone.status === 404, 'файл удалён вместе с сообщением');

console.log('Media server: OK');
