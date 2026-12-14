package net.ynno.ynnochat.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Локальный кэш сообщений: история доступна сразу при открытии чата и без сети.
 * Текст хранится в зашифрованном виде (AES-256-GCM, ключ в Android Keystore),
 * поэтому даже файл базы на телефоне не содержит открытых сообщений.
 *
 * Кэш очищается при выходе из аккаунта, смене сервера и удалении аккаунта.
 */
class MessageStore(context: Context, private val crypto: CryptoManager) {

    private val helper = Helper(context.applicationContext)

    fun load(chatId: Long, limit: Int = PAGE_SIZE): List<MessageDto> = query(
        "SELECT * FROM messages WHERE chat_id = ? ORDER BY id DESC LIMIT ?",
        arrayOf(chatId.toString(), limit.toString()),
    ).asReversed()

    fun loadBefore(chatId: Long, beforeId: Long, limit: Int = PAGE_SIZE): List<MessageDto> = query(
        "SELECT * FROM messages WHERE chat_id = ? AND id < ? ORDER BY id DESC LIMIT ?",
        arrayOf(chatId.toString(), beforeId.toString(), limit.toString()),
    ).asReversed()

    private fun query(sql: String, args: Array<String>): List<MessageDto> {
        val list = ArrayList<MessageDto>()
        helper.readableDatabase.rawQuery(sql, args).use { cursor ->
            while (cursor.moveToNext()) {
                row(cursor)?.let(list::add)
            }
        }
        return list
    }

    private fun row(cursor: Cursor): MessageDto? {
        val id = cursor.getLong(cursor.getColumnIndexOrThrow("id"))
        val sealed = cursor.getString(cursor.getColumnIndexOrThrow("text"))
        var locked = cursor.getInt(cursor.getColumnIndexOrThrow("locked")) == 1
        val text = sealed?.let { crypto.openLocal(it) }
        if (sealed != null && text == null) locked = true
        return MessageDto(
            id = id,
            chatId = cursor.getLong(cursor.getColumnIndexOrThrow("chat_id")),
            senderId = cursor.getString(cursor.getColumnIndexOrThrow("sender_id")),
            text = text,
            kind = cursor.getString(cursor.getColumnIndexOrThrow("kind")) ?: "text",
            enc = cursor.getInt(cursor.getColumnIndexOrThrow("enc")) == 1,
            locked = locked,
            decrypted = !locked && text != null,
            mediaId = cursor.getString(cursor.getColumnIndexOrThrow("media_id")),
            clientId = cursor.getString(cursor.getColumnIndexOrThrow("client_id")),
            createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at")),
            editedAt = cursor.longOrNull("edited_at"),
            deletedAt = cursor.longOrNull("deleted_at"),
        )
    }

    fun upsert(message: MessageDto) {
        val db = helper.writableDatabase
        val existingLocked = db.rawQuery(
            "SELECT locked FROM messages WHERE id = ?",
            arrayOf(message.id.toString()),
        ).use { if (it.moveToFirst()) it.getInt(0) else null }

        // Не затираем уже расшифрованный текст «закрытой» версией с сервера.
        if (existingLocked == 0 && message.locked) {
            val values = ContentValues().apply {
                put("edited_at", message.editedAt)
                put("deleted_at", message.deletedAt)
            }
            db.update("messages", values, "id = ?", arrayOf(message.id.toString()))
            return
        }

        val values = ContentValues().apply {
            put("id", message.id)
            put("chat_id", message.chatId)
            put("sender_id", message.senderId)
            put("text", message.text?.let { crypto.sealLocal(it) })
            put("kind", message.kind)
            put("enc", if (message.enc) 1 else 0)
            put("locked", if (message.locked) 1 else 0)
            put("media_id", message.mediaId)
            put("client_id", message.clientId)
            put("created_at", message.createdAt)
            put("edited_at", message.editedAt)
            put("deleted_at", message.deletedAt)
        }
        db.insertWithOnConflict("messages", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun upsertAll(messages: List<MessageDto>) {
        if (messages.isEmpty()) return
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            messages.forEach { upsert(it) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun markDeleted(messageId: Long, stamp: Long) {
        val values = ContentValues().apply {
            putNull("text")
            put("deleted_at", stamp)
            put("locked", 0)
        }
        helper.writableDatabase.update("messages", values, "id = ?", arrayOf(messageId.toString()))
    }

    fun clearAll() {
        helper.writableDatabase.delete("messages", null, null)
    }

    /** Удаляет историю одного чата, не трогая остальные. */
    fun clearChat(chatId: Long) {
        helper.writableDatabase.delete("messages", "chat_id = ?", arrayOf(chatId.toString()))
    }

    private fun Cursor.longOrNull(column: String): Long? {
        val index = getColumnIndexOrThrow(column)
        return if (isNull(index)) null else getLong(index)
    }

    private class Helper(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE messages (
                    id         INTEGER PRIMARY KEY,
                    chat_id    INTEGER NOT NULL,
                    sender_id  TEXT,
                    text       TEXT,
                    kind       TEXT NOT NULL DEFAULT 'text',
                    enc        INTEGER NOT NULL DEFAULT 0,
                    locked     INTEGER NOT NULL DEFAULT 0,
                    media_id   TEXT,
                    client_id  TEXT,
                    created_at INTEGER NOT NULL,
                    edited_at  INTEGER,
                    deleted_at INTEGER
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX idx_messages_chat ON messages(chat_id, id)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 2) {
                db.execSQL("ALTER TABLE messages ADD COLUMN kind TEXT NOT NULL DEFAULT 'text'")
                db.execSQL("ALTER TABLE messages ADD COLUMN media_id TEXT")
            }
        }
    }

    private companion object {
        const val DB_NAME = "ynnochat_messages.db"
        const val DB_VERSION = 2
        const val PAGE_SIZE = 50
    }
}
