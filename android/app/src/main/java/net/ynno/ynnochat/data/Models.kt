package net.ynno.ynnochat.data

import kotlinx.serialization.Serializable

@Serializable
data class UserDto(
    val id: String,
    val username: String,
    val displayName: String,
    val avatarColor: String = "#00E676",
    val online: Boolean = false,
    val lastSeen: Long = 0L,
)

@Serializable
data class MessageDto(
    val id: Long,
    val chatId: Long,
    val senderId: String? = null,
    val text: String? = null,
    val kind: String = "text",
    val enc: Boolean = false,
    val locked: Boolean = false,
    val decrypted: Boolean = false,
    val mediaId: String? = null,
    val clientId: String? = null,
    val createdAt: Long,
    val editedAt: Long? = null,
    val deletedAt: Long? = null,
) {
    val isDeleted: Boolean get() = deletedAt != null
}

@Serializable
data class ChatDto(
    val id: Long,
    val peer: UserDto,
    val lastMessage: MessageDto? = null,
    val unread: Int = 0,
    val myRead: Long = 0,
    val peerRead: Long = 0,
    val createdAt: Long = 0,
)

@Serializable
data class AuthResponse(
    val token: String,
    val expiresAt: Long,
    val user: UserDto,
)

@Serializable
data class UserResponse(val user: UserDto)

@Serializable
data class PublicKeyResponse(val publicKey: String, val updatedAt: Long = 0)

@Serializable
data class ChatKeyResponse(val wrappedKey: String, val version: Long)

@Serializable
data class UsersResponse(val users: List<UserDto> = emptyList())

@Serializable
data class ChatsResponse(val chats: List<ChatDto> = emptyList())

@Serializable
data class ChatResponse(val chat: ChatDto)

@Serializable
data class MessagesResponse(
    val messages: List<MessageDto> = emptyList(),
    val hasMore: Boolean = false,
    val myRead: Long = 0,
    val peerRead: Long = 0,
)

@Serializable
data class MessageResponse(
    val message: MessageDto,
    val duplicate: Boolean = false,
)

@Serializable
data class MediaUploadResponse(val mediaId: String, val size: Long = 0)

/** Метаданные медиа внутри зашифрованного сообщения. */
@Serializable
data class MediaPayload(
    val mediaId: String,
    val mime: String = "application/octet-stream",
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0,
    val caption: String = "",
) {
    fun isImage(): Boolean = mime.startsWith("image/")
}

/** Один ход диалога с локальным ИИ. */
@Serializable
data class BotTurn(val role: String, val content: String)

@Serializable
data class BotSource(
    val path: String = "",
    val title: String = "",
    val score: Double = 0.0,
)

@Serializable
data class BotAnswer(
    val answer: String,
    val sources: List<BotSource> = emptyList(),
    val model: String? = null,
    val mode: String? = null,
    val ms: Long = 0,
)

@Serializable
data class BotAskRequest(
    val question: String,
    val history: List<BotTurn> = emptyList(),
)

@Serializable
data class OkResponse(val ok: Boolean = true)

@Serializable
data class ErrorBody(
    val code: String = "error",
    val message: String = "Ошибка",
)

@Serializable
data class ErrorEnvelope(val error: ErrorBody = ErrorBody())
