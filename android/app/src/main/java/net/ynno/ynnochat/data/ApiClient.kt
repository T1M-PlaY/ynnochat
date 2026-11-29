package net.ynno.ynnochat.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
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
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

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
        return (if (secure) "wss://" else "ws://") + rest + "/ws?token=" + (token ?: "")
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

    suspend fun sendMessage(chatId: Long, text: String, clientId: String, enc: Boolean = false): MessageDto {
        val body = buildJsonObject {
            put("text", text)
            put("clientId", clientId)
            put("enc", enc)
        }
        return decode<MessageResponse>(
            call("POST", "/api/v1/chats/$chatId/messages", body),
        ).message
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
}
