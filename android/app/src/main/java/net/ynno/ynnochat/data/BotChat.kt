package net.ynno.ynnochat.data

/**
 * Виртуальный чат с локальным ИИ.
 *
 * У него нет записи на сервере: сообщения лежат только в локальном
 * зашифрованном кэше приложения. Отрицательный ID гарантированно
 * не пересекается с настоящими чатами.
 */
object BotChat {
    const val CHAT_ID = -1L
    const val SENDER_ID = "bot"
    const val USERNAME = "ai"
    const val DISPLAY_NAME = "Ynnochat AI"
    const val MODEL_LABEL = "Qwen 3.5 2B"

    val peer = UserDto(
        id = SENDER_ID,
        username = USERNAME,
        displayName = DISPLAY_NAME,
        avatarColor = "#00E676",
    )

    fun asChat(lastMessage: MessageDto? = null): ChatDto = ChatDto(
        id = CHAT_ID,
        peer = peer,
        lastMessage = lastMessage,
        createdAt = lastMessage?.createdAt ?: 0L,
    )
}
