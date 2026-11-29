#!/usr/bin/env node
// Администрирование Ynnochat без веб-панели.
// Использование:
//   node scripts/admin.js list
//   node scripts/admin.js stats
//   node scripts/admin.js reset-password <ID|@username> <новый пароль>
//   node scripts/admin.js delete <ID|@username> --yes
import { db, queries } from '../src/db.js';
import { hashPassword } from '../src/auth.js';
import { now } from '../src/util.js';

const [, , command = 'help', ...args] = process.argv;

function findUser(identifier) {
  if (!identifier) return null;
  const value = String(identifier).trim().replace(/^@/, '');
  if (/^\d{8}$/.test(value)) {
    return queries.userByPublicId.get(value) || null;
  }
  return queries.userByUsername.get(value.toLowerCase()) || null;
}

function formatDate(ms) {
  if (!ms) return '—';
  return new Date(Number(ms)).toLocaleString('ru-RU');
}

async function main() {
  switch (command) {
    case 'list': {
      const rows = db.prepare(`
        SELECT public_id, username, display_name, created_at, last_seen
        FROM users ORDER BY created_at DESC
      `).all();
      if (!rows.length) {
        console.log('Пользователей пока нет.');
        return;
      }
      console.log('ID        @username           Имя                       Создан');
      for (const row of rows) {
        console.log(
          `${row.public_id}  @${String(row.username).padEnd(18)} ${String(row.display_name).slice(0, 24).padEnd(25)} ${formatDate(row.created_at)}`,
        );
      }
      return;
    }

    case 'stats': {
      const users = db.prepare('SELECT COUNT(*) AS n FROM users').get().n;
      const chats = db.prepare('SELECT COUNT(*) AS n FROM chats').get().n;
      const messages = db.prepare('SELECT COUNT(*) AS n FROM messages WHERE deleted_at IS NULL').get().n;
      const sessions = db.prepare('SELECT COUNT(*) AS n FROM sessions WHERE expires_at > ?').get(now()).n;
      console.log(`Пользователей: ${users}`);
      console.log(`Чатов:         ${chats}`);
      console.log(`Сообщений:     ${messages}`);
      console.log(`Сессий:        ${sessions}`);
      return;
    }

    case 'reset-password': {
      const [identifier, password] = args;
      const user = findUser(identifier);
      if (!user) throw new Error('Пользователь не найден');
      if (!password || password.length < 8) throw new Error('Пароль должен быть не короче 8 символов');
      const hash = await hashPassword(password);
      queries.updatePassword.run(hash, user.id);
      db.prepare('DELETE FROM sessions WHERE user_id = ?').run(user.id);
      console.log(`Пароль для @${user.username} (${user.public_id}) изменён. Все сессии завершены.`);
      return;
    }

    case 'delete': {
      const [identifier] = args;
      if (!args.includes('--yes')) {
        throw new Error('Подтвердите удаление флагом --yes');
      }
      const user = findUser(identifier);
      if (!user) throw new Error('Пользователь не найден');
      queries.deleteUser.run(user.id);
      queries.deleteOrphanChats.run();
      console.log(`Аккаунт @${user.username} (${user.public_id}) удалён.`);
      return;
    }

    default:
      console.log(`Ynnochat admin

Команды:
  list                                  список пользователей
  stats                                 статистика
  reset-password <ID|@username> <пароль> сбросить пароль и завершить сессии
  delete <ID|@username> --yes           удалить аккаунт

Пример:
  node scripts/admin.js reset-password 12345678 новыйпароль123`);
  }
}

main()
  .catch((error) => {
    console.error('Ошибка: ' + error.message);
    process.exitCode = 1;
  })
  .finally(() => {
    try { db.close(); } catch { /* ignore */ }
  });
