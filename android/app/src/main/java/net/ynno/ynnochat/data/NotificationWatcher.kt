package net.ynno.ynnochat.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import net.ynno.ynnochat.AppContainer

/**
 * Слушает WebSocket на уровне приложения и показывает уведомления.
 *
 * В отличие от экрана, живёт, пока жив процесс: если свернуть или закрыть
 * приложение, [KeepAliveService] удерживает процесс, а этот watcher
 * продолжает получать `message.new` и отправлять уведомления.
 *
 * Текст расшифровывается только если ключ чата уже в памяти устройства;
 * иначе показывается нейтральное «Новое сообщение», «Фото» и т.п.
 */
class NotificationWatcher(
    private val container: AppContainer,
    private val scope: CoroutineScope,
) {
    fun start() {
        scope.launch {
            container.realtime.events.collect { event -> onEvent(event) }
        }
    }

    private fun onEvent(event: JsonObject) {
        if (event["type"]?.jsonPrimitive?.contentOrNull != "message.new") return
        if (container.notifier.isForeground) return
        val chatId = event["chatId"]?.jsonPrimitive?.longOrNull ?: return
        val message = runCatching {
            container.json.decodeFromJsonElement(
                MessageDto.serializer(),
                event["message"] ?: return,
            )
        }.getOrNull() ?: return
        val self = container.selfId
        if (self != null && message.senderId == self) return

        val title = container.chatNames.value[chatId] ?: "Ynnochat"
        val body = when {
            message.kind == "voice" -> "Голосовое сообщение"
            message.kind == "video" -> "Видео"
            message.kind == "image" -> "Фото"
            else -> decryptedText(chatId, message) ?: "Новое сообщение"
        }
        container.notifier.notifyMessage(chatId, title, body.trim().take(180))
    }

    private fun decryptedText(chatId: Long, message: MessageDto): String? {
        if (!message.enc) return message.text?.takeIf { it.isNotBlank() }
        val key = container.crypto.cached(chatId)?.key ?: return null
        val plain = container.crypto.decrypt(key, message.text ?: return null)
        return plain?.takeIf { it.isNotBlank() }
    }
}
