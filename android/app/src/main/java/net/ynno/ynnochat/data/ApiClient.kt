package net.ynno.ynnochat.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.URLEncoder
import kotlin.math.min

class ApiException(
    val status: Int,
    val code: String,
    override val message: String,
) : Exception(message)

fun normalizeServerUrl(input: String): String? {
    var value = input.trim()
    if (value.isEmpty()) return null
    if (!value.startsWith("http://") && !value.startsWith("https://")) value = "http://$value"
    value = value.trimEnd('/')
    return runCatching {
        val uri = URI(value)
        if (uri.host.isNullOrBlank()) null else value
    }.getOrNull()
}

class ApiClient(val json: Json, var client: OkHttpClient) {

    var baseUrl: String = ""
    var token: String? = null

    fun wsUrl(): String {
        val root = baseUrl.trimEnd('/')
        val secure = root.startsWith("https://")
        val rest = root.substringAfter("://")
        return (if (secure) "wss://" else "ws://") + rest + "/ws"
    }

    private inline fun <reified T> decode(element: JsonObject): T =
        json.decodeFromString<T>(element.toString())

    private suspend fun call(
        method: String,
        path: String,
        body: JsonObject? = null,
        absolute: String? = null,
        withAuth: Boolean = true,
    ): JsonObject = withContext(Dispatchers.IO) {
        val url = absolute ?: (baseUrl.trimEnd('/') + path)
        val builder = Request.Builder().url(url)
        if (withAuth) token?.let { builder.header("Authorization", "Bearer $it") }
        val requestBody = body?.toString()?.toRequestBody("application/json; charset=utf-8".toMediaType())
        builder.method(method, requestBody)
        client.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val envelope = runCatching { json.decodeFromString<ErrorEnvelope>(text) }.getOrNull()
                throw ApiException(
                    response.code,
                    envelope?.error?.code ?: "http_${response.code}",
                    envelope?.error?.message ?: "Ошибка сети (${response.code})",
                )
            }
            if (text.isBlank()) buildJsonObject { } else json.parseToJsonElement(text).jsonObject
        }
    }

    suspend fun health(candidate: String): Boolean {
        val root = normalizeServerUrl(candidate) ?: return false
        val result = call("GET", "", absolute = "$root/api/v1/health", withAuth = false)
        return result["ok"]?.jsonPrimitive?.booleanOrNull == true
    }

    suspend fun register(username: String, password: String, displayName: String): AuthResponse {
        val body = buildJsonObject {
            put("username", username)
            put("password", password)
            if (displayName.isNotBlank()) put("displayName", displayName)
        }
        return decode<AuthResponse>(call("POST", "/api/v1/auth/register", body))
    }

    suspend fun login(identifier: String, password: String): AuthResponse {
        val body = buildJsonObject {
            put("identifier", identifier)
            put("password", password)
        }
        return decode<AuthResponse>(call("POST", "/api/v1/auth/login", body))
    }

    suspend fun logout() {
        call("POST", "/api/v1/auth/logout", buildJsonObject { })
    }

    suspend fun me(): UserDto {
        return decode<UserResponse>(call("GET", "/api/v1/me")).user
    }

    /**
     * Спрашивает локального ИИ на сервере. История передаётся только для
     * контекста ответа и не сохраняется на сервере.
     */
    suspend fun askBot(question: String, history: List<BotTurn>): BotAnswer {
        val payload = json.encodeToString(BotAskRequest(question, history))
        val body = json.parseToJsonElement(payload).jsonObject
        return decode<BotAnswer>(call("POST", "/api/v1/bot/ask", body))
    }

    suspend fun updateProfile(
        displayName: String? = null,
        username: String? = null,
        avatarColor: String? = null,
    ): UserDto {
        val body = buildJsonObject {
            displayName?.let { put("displayName", it) }
            username?.let { put("username", it) }
            avatarColor?.let { put("avatarColor", it) }
        }
        return decode<UserResponse>(call("PATCH", "/api/v1/me", body)).user
    }

    suspend fun changePassword(currentPassword: String, newPassword: String) {
        val body = buildJsonObject {
            put("currentPassword", currentPassword)
            put("newPassword", newPassword)
        }
        call("POST", "/api/v1/me/password", body)
    }

    suspend fun deleteAccount(password: String) {
        call("DELETE", "/api/v1/me", buildJsonObject { put("password", password) })
    }

    suspend fun search(query: String): List<UserDto> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        return decode<UsersResponse>(
            call("GET", "/api/v1/users/search?q=$encoded"),
        ).users
    }

    suspend fun user(id: String): UserDto {
        val encoded = URLEncoder.encode(id, "UTF-8")
        return decode<UserResponse>(call("GET", "/api/v1/users/$encoded")).user
    }

    suspend fun putPublicKey(publicKey: String) {
        call("PUT", "/api/v1/keys", buildJsonObject { put("publicKey", publicKey) })
    }

    suspend fun userKey(id: String): PublicKeyResponse {
        val encoded = URLEncoder.encode(id, "UTF-8")
        return decode(call("GET", "/api/v1/users/$encoded/key"))
    }

    suspend fun chatKey(chatId: Long): ChatKeyResponse {
        return decode(call("GET", "/api/v1/chats/$chatId/key"))
    }

    suspend fun putChatKeys(chatId: Long, version: Long, keys: Map<String, String>) {
        val keysJson = buildJsonObject {
            keys.forEach { (userId, wrapped) -> put(userId, wrapped) }
        }
        val body = buildJsonObject {
            put("version", version)
            put("keys", keysJson)
        }
        call("POST", "/api/v1/chats/$chatId/keys", body)
    }

    suspend fun chats(): List<ChatDto> {
        return decode<ChatsResponse>(call("GET", "/api/v1/chats")).chats
    }

    suspend fun createChat(userId: String): ChatDto {
        return decode<ChatResponse>(
            call("POST", "/api/v1/chats", buildJsonObject { put("userId", userId) }),
        ).chat
    }

    suspend fun messages(chatId: Long, before: Long? = null, after: Long? = null): MessagesResponse {
        val params = buildList {
            before?.let { add("before=$it") }
            after?.let { add("after=$it") }
            add("limit=50")
        }.joinToString("&")
        return decode<MessagesResponse>(
            call("GET", "/api/v1/chats/$chatId/messages?$params"),
        )
    }

    suspend fun sendMessage(
        chatId: Long,
        text: String,
        clientId: String,
        enc: Boolean = false,
        kind: String = "text",
        mediaId: String? = null,
    ): MessageDto {
        val body = buildJsonObject {
            put("text", text)
            put("clientId", clientId)
            put("enc", enc)
            if (kind != "text") put("kind", kind)
            mediaId?.let { put("mediaId", it) }
        }
        return decode<MessageResponse>(
            call("POST", "/api/v1/chats/$chatId/messages", body),
        ).message
    }

    // ── Медиа ───────────────────────────────────────────────────────────────

    /**
     * Загружает файл, зашифрованный кусками ключом чата. Сервер получает
     * только шифротекст, поэтому фото и видео для него — поток байтов.
     */
    suspend fun uploadMedia(
        chatId: Long,
        plainSize: Long,
        crypto: CryptoManager,
        key: ByteArray,
        openStream: () -> InputStream,
        onProgress: (Float) -> Unit = {},
    ): MediaUploadResponse = withContext(Dispatchers.IO) {
        val chunkCount = crypto.mediaChunkCount(plainSize)
        require(chunkCount > 0) { "Пустой файл" }
        val encryptedSize = crypto.encryptedMediaSize(plainSize)
        val body = object : RequestBody() {
            override fun contentType() = "application/octet-stream".toMediaType()
            override fun contentLength() = encryptedSize
            override fun writeTo(sink: BufferedSink) {
                openStream().use { input ->
                    val buffer = ByteArray(CHUNK)
                    for (index in 0 until chunkCount) {
                        val want = min(CHUNK.toLong(), plainSize - index.toLong() * CHUNK).toInt()
                        var read = 0
                        while (read < want) {
                            val count = input.read(buffer, read, want - read)
                            if (count < 0) throw IOException("Файл изменился во время отправки")
                            read += count
                        }
                        sink.write(crypto.encryptMediaChunk(key, index.toLong(), buffer, read))
                        onProgress((index + 1).toFloat() / chunkCount)
                    }
                }
            }
        }
        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/api/v1/chats/$chatId/media")
            .apply { token?.let { header("Authorization", "Bearer $it") } }
            .post(body)
            .build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw apiError(response.code, text)
            json.decodeFromString<MediaUploadResponse>(text)
        }
    }

    /** Скачивает шифротекст и построчно расшифровывает его в [dest]. */
    suspend fun downloadMedia(
        chatId: Long,
        mediaId: String,
        dest: File,
        crypto: CryptoManager,
        key: ByteArray,
        onProgress: (Float) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/api/v1/chats/$chatId/media/$mediaId")
            .apply { token?.let { header("Authorization", "Bearer $it") } }
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            val stream = response.body?.byteStream()
                ?: throw IOException("Пустой ответ сервера")
            if (!response.isSuccessful) {
                val text = stream.bufferedReader().use { it.readText() }
                throw apiError(response.code, text)
            }
            val total = response.body?.contentLength() ?: -1L
            dest.parentFile?.mkdirs()
            var index = 0L
            var written = 0L
            stream.use { input ->
                FileOutputStream(dest).use { out ->
                    val buffer = ByteArray(CHUNK + 16)
                    while (true) {
                        val read = input.readFully(buffer, CHUNK + 16)
                        if (read == 0) break
                        if (read <= 16) throw IOException("Повреждённый медиафайл")
                        val plain = crypto.decryptMediaChunk(key, index, buffer.copyOf(read))
                        out.write(plain)
                        written += plain.size
                        index += 1
                        if (total > 0) onProgress(written.toFloat() / total)
                    }
                }
            }
            if (written == 0L) throw IOException("Пустой медиафайл")
            dest
        }
    }

    private fun InputStream.readFully(buffer: ByteArray, max: Int): Int {
        var read = 0
        while (read < max) {
            val count = read(buffer, read, max - read)
            if (count < 0) break
            read += count
        }
        return read
    }

    private fun apiError(status: Int, text: String): ApiException {
        val envelope = runCatching { json.decodeFromString<ErrorEnvelope>(text) }.getOrNull()
        return ApiException(
            status,
            envelope?.error?.code ?: "http_$status",
            envelope?.error?.message ?: "Ошибка сети ($status)",
        )
    }

    suspend fun markRead(chatId: Long, messageId: Long) {
        call("POST", "/api/v1/chats/$chatId/read", buildJsonObject { put("messageId", messageId) })
    }

    suspend fun typing(chatId: Long) {
        call("POST", "/api/v1/chats/$chatId/typing", buildJsonObject { })
    }

    suspend fun editMessage(messageId: Long, text: String, enc: Boolean = false): MessageDto {
        return decode<MessageResponse>(
            call("PATCH", "/api/v1/messages/$messageId", buildJsonObject {
                put("text", text)
                put("enc", enc)
            }),
        ).message
    }

    suspend fun deleteMessage(messageId: Long) {
        call("DELETE", "/api/v1/messages/$messageId", buildJsonObject { })
    }

    fun codeOf(error: Throwable): String? = (error as? ApiException)?.code

    private companion object {
        const val CHUNK = CryptoManager.MEDIA_CHUNK
    }
}
