package net.ynno.ynnochat.ui

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import net.ynno.ynnochat.AppContainer
import net.ynno.ynnochat.KeepAliveService
import net.ynno.ynnochat.data.ApiException
import net.ynno.ynnochat.data.BotChat
import net.ynno.ynnochat.data.BotTurn
import net.ynno.ynnochat.data.ChatDto
import net.ynno.ynnochat.data.MediaPayload
import net.ynno.ynnochat.data.MessageDto
import net.ynno.ynnochat.data.UserDto
import net.ynno.ynnochat.data.normalizeServerUrl
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID

enum class AuthStage { LOADING, NEED_SERVER, LOGGED_OUT, LOGGED_IN }

data class AuthUiState(
    val stage: AuthStage = AuthStage.LOADING,
    val me: UserDto? = null,
    val serverUrl: String = "",
    val busy: Boolean = false,
    val error: String? = null,
)

data class MediaUploadUi(val progress: Float, val kind: String)

sealed interface UiEvent {
    data class Message(val text: String) : UiEvent
    data class Registered(val id: String, val username: String) : UiEvent
    data class OpenChat(val chatId: Long) : UiEvent
}

class MainViewModel(private val container: AppContainer) : ViewModel() {

    private val api = container.api
    private val realtime = container.realtime
    private val store = container.store
    private val crypto = container.crypto
    private val messageStore = container.messages
    private val notifier = container.notifier
    private val json = container.json

    private val _auth = MutableStateFlow(AuthUiState())
    val auth = _auth.asStateFlow()

    private val _useTor = MutableStateFlow(false)
    val useTor = _useTor.asStateFlow()

    private val _chats = MutableStateFlow<List<ChatDto>>(emptyList())
    val chats = _chats.asStateFlow()

    val connected = realtime.connected

    private val _searchResults = MutableStateFlow<List<UserDto>>(emptyList())
    val searchResults = _searchResults.asStateFlow()

    private val _searching = MutableStateFlow(false)
    val searching = _searching.asStateFlow()

    private val _peerProfile = MutableStateFlow<UserDto?>(null)
    val peerProfile = _peerProfile.asStateFlow()

    private val _peerLoading = MutableStateFlow(false)
    val peerLoading = _peerLoading.asStateFlow()

    private val _peerError = MutableStateFlow<String?>(null)
    val peerError = _peerError.asStateFlow()

    private val _encryptedChats = MutableStateFlow<Set<Long>>(emptySet())
    val encryptedChats = _encryptedChats.asStateFlow()

    private val _safetyNumber = MutableStateFlow<String?>(null)
    val safetyNumber = _safetyNumber.asStateFlow()

    private val _safetyLoading = MutableStateFlow(false)
    val safetyLoading = _safetyLoading.asStateFlow()

    private val _safetyError = MutableStateFlow<String?>(null)
    val safetyError = _safetyError.asStateFlow()

    private val _activeChatId = MutableStateFlow<Long?>(null)
    val activeChatId = _activeChatId.asStateFlow()

    private val _activeChat = MutableStateFlow<ChatDto?>(null)
    val activeChat = _activeChat.asStateFlow()

    private val _messages = MutableStateFlow<List<MessageDto>>(emptyList())
    val messages = _messages.asStateFlow()

    private val _hasMore = MutableStateFlow(false)
    val hasMore = _hasMore.asStateFlow()

    private val _loadingMessages = MutableStateFlow(false)
    val loadingMessages = _loadingMessages.asStateFlow()

    private val _loadingOlder = MutableStateFlow(false)
    val loadingOlder = _loadingOlder.asStateFlow()

    private val _peerTyping = MutableStateFlow(false)
    val peerTyping = _peerTyping.asStateFlow()

    private val _upload = MutableStateFlow<MediaUploadUi?>(null)
    val upload = _upload.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 32)
    val events = _events.asSharedFlow()

    private val _openChatRequest = MutableStateFlow<Long?>(null)
    val openChatRequest = _openChatRequest.asStateFlow()

    private val _notificationsEnabled = MutableStateFlow(notifier.enabled)
    val notificationsEnabled = _notificationsEnabled.asStateFlow()

    private var activeChatInternal: Long? = null
    private var typingJob: Job? = null
    private var searchJob: Job? = null
    private var lastTypingSent = 0L
    private val lastMarkedRead = mutableMapOf<Long, Long>()

    init {
        viewModelScope.launch {
            wsEvents()
        }
        viewModelScope.launch {
            val snapshot = store.read()
            _useTor.value = snapshot.useTor
            container.setTor(snapshot.useTor)
            val server = snapshot.serverUrl
            if (server.isNullOrBlank()) {
                _auth.value = AuthUiState(stage = AuthStage.NEED_SERVER)
                return@launch
            }
            api.baseUrl = server
            _auth.update { it.copy(serverUrl = server) }
            val token = snapshot.token
            if (token.isNullOrBlank()) {
                _auth.update { it.copy(stage = AuthStage.LOGGED_OUT) }
                return@launch
            }
            api.token = token
            try {
                val me = api.me()
                onLoggedIn(me, token)
            } catch (error: Throwable) {
                if (error is ApiException && error.status == 401) {
                    store.clearToken()
                    _auth.update { it.copy(stage = AuthStage.LOGGED_OUT) }
                } else {
                    _auth.update {
                        it.copy(stage = AuthStage.LOGGED_OUT, error = humanError(error))
                    }
                }
            }
        }
    }

    private suspend fun wsEvents() {
        realtime.events.collect { handleEvent(it) }
    }

    // ── Подключение и сессия ────────────────────────────────────────────────
    fun setUseTor(enabled: Boolean) {
        if (_useTor.value == enabled) return
        _useTor.value = enabled
        viewModelScope.launch {
            store.saveTor(enabled)
            container.setTor(enabled)
            if (_auth.value.stage == AuthStage.LOGGED_IN) {
                realtime.connect(api.wsUrl(), api.token)
            }
        }
    }

    fun connectToServer(input: String) {
        val normalized = normalizeServerUrl(input)
        if (normalized == null) {
            _auth.update { it.copy(error = "Адрес должен выглядеть так: http://192.168.1.10:8080") }
            return
        }
        if (_auth.value.busy) return
        viewModelScope.launch {
            _auth.update { it.copy(busy = true, error = null) }
            try {
                if (!api.health(normalized)) {
                    throw ApiException(0, "health", "Сервер не ответил. Проверьте адрес и порт")
                }
                store.saveServer(normalized)
                api.baseUrl = normalized
                val token = store.read().token
                if (token.isNullOrBlank()) {
                    _auth.update {
                        it.copy(stage = AuthStage.LOGGED_OUT, serverUrl = normalized, busy = false)
                    }
                } else {
                    api.token = token
                    val me = api.me()
                    onLoggedIn(me, token)
                }
            } catch (error: Throwable) {
                val hint = if (_useTor.value && (error is ConnectException || error is SocketTimeoutException)) {
                    "Не удалось подключиться через Tor. Проверьте, что Orbot запущен"
                } else {
                    humanError(error)
                }
                _auth.update { it.copy(busy = false, error = hint) }
            }
        }
    }

    private fun onLoggedIn(user: UserDto, token: String) {
        api.token = token
        container.selfId = user.id
        _auth.update {
            it.copy(stage = AuthStage.LOGGED_IN, me = user, busy = false, error = null)
        }
        realtime.connect(api.wsUrl(), token)
        KeepAliveService.start(container.appContext)
        viewModelScope.launch { refreshChatsInternal() }
        publishDeviceKey()
    }

    private fun publishDeviceKey() {
        viewModelScope.launch {
            runCatching {
                val meId = _auth.value.me?.id ?: return@runCatching
                withContext(Dispatchers.IO) { api.putPublicKey(crypto.publicKeyJson()) }
                val stored = withContext(Dispatchers.IO) { api.userKey(meId).publicKey }
                if (!crypto.samePublicKey(stored, crypto.publicKeyJson())) {
                    emitMessage("Не удалось опубликовать ключ шифрования. Проверьте связь и войдите снова.")
                }
            }
        }
    }

    fun login(identifier: String, password: String) {
        if (_auth.value.busy) return
        viewModelScope.launch {
            _auth.update { it.copy(busy = true, error = null) }
            try {
                val response = api.login(identifier.trim(), password)
                store.saveToken(response.token)
                onLoggedIn(response.user, response.token)
            } catch (error: Throwable) {
                _auth.update { it.copy(busy = false, error = humanError(error)) }
            }
        }
    }

    fun register(username: String, displayName: String, password: String) {
        if (_auth.value.busy) return
        viewModelScope.launch {
            _auth.update { it.copy(busy = true, error = null) }
            try {
                val response = api.register(username, password, displayName)
                store.saveToken(response.token)
                onLoggedIn(response.user, response.token)
                _events.emit(UiEvent.Registered(response.user.id, response.user.username))
            } catch (error: Throwable) {
                _auth.update { it.copy(busy = false, error = humanError(error)) }
            }
        }
    }

    fun clearAuthError() {
        _auth.update { it.copy(error = null) }
    }

    /** Короткое сообщение в snackbar — например, про разрешение микрофона. */
    fun showNotice(text: String) {
        emitMessage(text)
    }

    /** Открыть чат по нажатию на уведомление. */
    fun requestOpenChat(chatId: Long) {
        _openChatRequest.value = chatId
    }

    fun clearOpenChatRequest() {
        _openChatRequest.value = null
    }

    fun setNotificationsEnabled(value: Boolean) {
        notifier.enabled = value
        _notificationsEnabled.value = value
        if (value) notifier.postWelcome()
    }

    private fun stopBackgroundSession() {
        container.selfId = null
        container.chatNames.value = emptyMap()
        KeepAliveService.stop(container.appContext)
    }

    fun logout() {
        viewModelScope.launch {
            runCatching { api.logout() }
            store.clearToken()
            realtime.disconnect()
            stopBackgroundSession()
            api.token = null
            activeChatInternal = null
            lastMarkedRead.clear()
            crypto.clearCache()
            withContext(Dispatchers.IO) { runCatching { messageStore.clearAll() } }
            clearMediaCache()
            _encryptedChats.value = emptySet()
            _chats.value = emptyList()
            _messages.value = emptyList()
            _activeChat.value = null
            _activeChatId.value = null
            _openChatRequest.value = null
            _auth.update {
                AuthUiState(stage = AuthStage.LOGGED_OUT, serverUrl = it.serverUrl)
            }
        }
    }

    fun changeServer() {
        viewModelScope.launch {
            runCatching { api.logout() }
            store.clearAll()
            realtime.disconnect()
            stopBackgroundSession()
            api.token = null
            activeChatInternal = null
            lastMarkedRead.clear()
            crypto.clearCache()
            withContext(Dispatchers.IO) { runCatching { messageStore.clearAll() } }
            clearMediaCache()
            _encryptedChats.value = emptySet()
            _chats.value = emptyList()
            _messages.value = emptyList()
            _activeChat.value = null
            _activeChatId.value = null
            _openChatRequest.value = null
            _auth.value = AuthUiState(stage = AuthStage.NEED_SERVER)
        }
    }

    // ── Чаты ────────────────────────────────────────────────────────────────
    fun refreshChats() {
        viewModelScope.launch { refreshChatsInternal() }
    }

    private suspend fun refreshChatsInternal() {
        try {
            val raw = api.chats()
            val list = raw.map { chat ->
                val last = chat.lastMessage
                if (last != null && last.enc && crypto.cached(chat.id) == null) {
                    ensureChatKey(chat.id, chat.peer.id)
                }
                chat.copy(lastMessage = chat.lastMessage?.let { decryptMessage(it) })
            }.map { chat ->
                if (chat.lastMessage?.locked == true && refreshChatKey(chat.id) != null) {
                    chat.copy(lastMessage = chat.lastMessage?.let { decryptMessage(it) })
                } else chat
            }
            val botLast = withContext(Dispatchers.IO) {
                runCatching { messageStore.load(BotChat.CHAT_ID, 1) }.getOrDefault(emptyList())
            }.lastOrNull()
            val all = listOf(BotChat.asChat(botLast)) + sortChats(list)
            _chats.value = all
            container.chatNames.value = all.associate { chat ->
                chat.id to chat.peer.displayName.ifBlank { chat.peer.username }
            }
            _activeChat.value = _activeChat.value?.let { current ->
                all.find { it.id == current.id } ?: current
            }
        } catch (error: Throwable) {
            handleApiError(error)
        }
    }

    // ── Шифрование ──────────────────────────────────────────────────────────
    /**
     * Гарантирует, что у чата есть ключ на этом устройстве.
     * Сначала пробуем забрать уже созданный ключ с сервера, иначе генерируем
     * новый, оборачиваем публичными ключами обоих участников и сохраняем.
     * Возвращает null, если у собеседника ещё нет ключа (старая версия).
     */
    private suspend fun ensureChatKey(chatId: Long, peerId: String): ByteArray? {
        crypto.cached(chatId)?.let { return it.key }
        val me = _auth.value.me ?: return null
        return withContext(Dispatchers.IO) {
            try {
                val existing = runCatching { api.chatKey(chatId) }.getOrNull()
                if (existing != null) {
                    val raw = crypto.unwrapKey(existing.wrappedKey)
                    if (raw != null) {
                        crypto.cache(chatId, raw, existing.version)
                        markEncrypted(chatId)
                        return@withContext raw
                    }
                }

                // Чтобы два устройства не создали разные ключи одновременно,
                // первым создаёт участник с меньшим ID, второй сначала ждёт.
                if (me.id > peerId) {
                    repeat(6) {
                        delay(250)
                        val created = runCatching { api.chatKey(chatId) }.getOrNull()
                        if (created != null) {
                            val raw = crypto.unwrapKey(created.wrappedKey)
                            if (raw != null) {
                                crypto.cache(chatId, raw, created.version)
                                markEncrypted(chatId)
                                return@withContext raw
                            }
                        }
                    }
                }

                val peerPublic = runCatching { api.userKey(peerId) }.getOrNull()?.publicKey
                    ?: return@withContext null
                val raw = crypto.newChatKey()
                val forMe = crypto.wrapKey(raw, crypto.publicKeyJson()) ?: return@withContext null
                val forPeer = crypto.wrapKey(raw, peerPublic) ?: return@withContext null
                val version = System.currentTimeMillis()
                runCatching {
                    api.putChatKeys(chatId, version, mapOf(me.id to forMe, peerId to forPeer))
                }.getOrElse { return@withContext null }

                // Перечитываем: собеседник мог одновременно создать свой ключ,
                // и тогда актуальным стал именно серверный вариант.
                val stored = runCatching { api.chatKey(chatId) }.getOrNull()
                val finalKey = stored?.let { crypto.unwrapKey(it.wrappedKey) } ?: raw
                crypto.cache(chatId, finalKey, stored?.version ?: version)
                markEncrypted(chatId)
                finalKey
            } catch (error: Throwable) {
                null
            }
        }
    }

    private fun markEncrypted(chatId: Long) {
        _encryptedChats.update { if (chatId in it) it else it + chatId }
    }

    /** Принудительно перечитывает ключ чата (например, после смены ключа у собеседника). */
    private suspend fun refreshChatKey(chatId: Long): ByteArray? = withContext(Dispatchers.IO) {
        try {
            val stored = runCatching { api.chatKey(chatId) }.getOrNull()
                ?: return@withContext null
            val raw = crypto.unwrapKey(stored.wrappedKey) ?: return@withContext null
            crypto.cache(chatId, raw, stored.version)
            markEncrypted(chatId)
            raw
        } catch (error: Throwable) {
            null
        }
    }

    /** Расшифровывает сообщение с сервера. Без ключа помечает его закрытым. */
    private fun decryptMessage(message: MessageDto): MessageDto {
        if (!message.enc || message.text == null || message.decrypted) return message
        val key = crypto.cached(message.chatId)?.key
            ?: return message.copy(locked = true)
        val plain = crypto.decrypt(key, message.text)
            ?: return message.copy(locked = true)
        return message.copy(text = plain, locked = false, decrypted = true)
    }

    fun openChat(chatId: Long) {
        if (chatId == BotChat.CHAT_ID) {
            openBotChat()
            return
        }
        activeChatInternal = chatId
        _activeChatId.value = chatId
        _activeChat.value = _chats.value.find { it.id == chatId }
        _messages.value = emptyList()
        _hasMore.value = false
        _peerTyping.value = false
        typingJob?.cancel()
        _chats.update { list ->
            list.map { if (it.id == chatId) it.copy(unread = 0) else it }
        }
        _activeChat.update { chat -> if (chat != null && chat.id == chatId) chat.copy(unread = 0) else chat }

        viewModelScope.launch {
            _loadingMessages.value = true
            try {
                val cached = withContext(Dispatchers.IO) {
                    runCatching { messageStore.load(chatId) }.getOrDefault(emptyList())
                }
                if (activeChatInternal != chatId) return@launch
                if (cached.isNotEmpty()) _messages.value = cached

                val chat = _activeChat.value
                if (chat != null) ensureChatKey(chatId, chat.peer.id)
                val response = api.messages(chatId)
                if (activeChatInternal != chatId) return@launch
                var decoded = response.messages.sortedBy { it.id }.map { decryptMessage(it) }
                if (decoded.any { it.locked } && refreshChatKey(chatId) != null) {
                    decoded = response.messages.sortedBy { it.id }.map { decryptMessage(it) }
                }
                _messages.value = decoded
                withContext(Dispatchers.IO) { runCatching { messageStore.upsertAll(decoded) } }
                _hasMore.value = response.hasMore
                _activeChat.update { chat ->
                    if (chat != null && chat.id == chatId) {
                        chat.copy(myRead = maxOf(chat.myRead, response.myRead), peerRead = maxOf(chat.peerRead, response.peerRead))
                    } else chat
                }
                val lastId = response.messages.maxOfOrNull { it.id }
                markRead(chatId, lastId)
            } catch (error: Throwable) {
                handleApiError(error)
            } finally {
                _loadingMessages.value = false
            }
        }

        if (_activeChat.value == null) {
            viewModelScope.launch {
                refreshChatsInternal()
                if (activeChatInternal == chatId) {
                    _activeChat.value = _chats.value.find { it.id == chatId }
                }
            }
        }
    }

    /** Виртуальный чат с ИИ: только локальная история, без запросов к серверу. */
    private fun openBotChat() {
        activeChatInternal = BotChat.CHAT_ID
        _activeChatId.value = BotChat.CHAT_ID
        _activeChat.value = _chats.value.find { it.id == BotChat.CHAT_ID } ?: BotChat.asChat()
        _messages.value = emptyList()
        _hasMore.value = false
        _peerTyping.value = false
        typingJob?.cancel()

        viewModelScope.launch {
            _loadingMessages.value = true
            try {
                val cached = withContext(Dispatchers.IO) {
                    runCatching { messageStore.load(BotChat.CHAT_ID, BOT_PAGE_SIZE) }
                        .getOrDefault(emptyList())
                }
                if (activeChatInternal != BotChat.CHAT_ID) return@launch
                _messages.value = cached
                _hasMore.value = cached.size >= BOT_PAGE_SIZE
                _activeChat.value = BotChat.asChat(cached.lastOrNull())
            } finally {
                _loadingMessages.value = false
            }
        }
    }

    fun closeChat(chatId: Long) {
        if (activeChatInternal != chatId) return
        activeChatInternal = null
        _activeChatId.value = null
        _activeChat.value = null
        _messages.value = emptyList()
        _hasMore.value = false
        _peerTyping.value = false
        typingJob?.cancel()
    }

    fun sendMessage(text: String) {
        val chatId = activeChatInternal ?: return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        if (trimmed.length > 4000) {
            emitMessage("Сообщение слишком длинное")
            return
        }
        if (chatId == BotChat.CHAT_ID) {
            sendBotMessage(trimmed)
            return
        }
        viewModelScope.launch {
            try {
                val chat = _activeChat.value
                if (chat != null) ensureChatKey(chatId, chat.peer.id)
                val chatKey = crypto.cached(chatId)
                val enc = chatKey != null
                val payload = if (chatKey != null) crypto.encrypt(chatKey.key, trimmed) else trimmed
                val sent = api.sendMessage(chatId, payload, UUID.randomUUID().toString(), enc)
                val message = if (enc) sent.copy(text = trimmed, decrypted = true) else sent
                upsertMessage(message)
                applyLastMessage(chatId, message)
            } catch (error: Throwable) {
                handleApiError(error)
            }
        }
    }

    /**
     * Вопрос локальному ИИ. Сообщения хранятся только в зашифрованном кэше
     * на телефоне; сервер получает вопрос и последние реплики лишь для
     * генерации ответа и ничего не сохраняет.
     */
    private fun sendBotMessage(text: String) {
        val me = _auth.value.me ?: return
        if (_peerTyping.value) {
            emitMessage("Дождитесь ответа Ynnochat AI")
            return
        }
        val history = botHistory()
        val stamp = System.currentTimeMillis()
        val userMessage = MessageDto(
            id = nextBotMessageId(stamp),
            chatId = BotChat.CHAT_ID,
            senderId = me.id,
            text = text,
            kind = "text",
            createdAt = stamp,
            decrypted = true,
        )
        upsertMessage(userMessage)
        applyLastMessage(BotChat.CHAT_ID, userMessage)
        _peerTyping.value = true
        // Запрос живёт в масштабе приложения, а не экрана: если свернуть
        // или закрыть приложение, ответ всё равно досчитается, сохранится
        // и придёт уведомлением — вычисления не пропадают.
        container.appScope.launch {
            withContext(Dispatchers.IO) { runCatching { messageStore.upsert(userMessage) } }
            try {
                val response = api.askBot(text, history)
                val replyStamp = System.currentTimeMillis()
                val reply = MessageDto(
                    id = nextBotMessageId(replyStamp),
                    chatId = BotChat.CHAT_ID,
                    senderId = BotChat.SENDER_ID,
                    text = response.answer.trim(),
                    kind = "text",
                    createdAt = replyStamp,
                    decrypted = true,
                )
                withContext(Dispatchers.IO) { runCatching { messageStore.upsert(reply) } }
                applyLastMessage(BotChat.CHAT_ID, reply)
                if (activeChatInternal == BotChat.CHAT_ID) {
                    _messages.update { current ->
                        val index = current.indexOfFirst { it.id == reply.id }
                        if (index >= 0) {
                            current.toMutableList().also { it[index] = reply }
                        } else {
                            (current + reply).sortedBy { it.id }
                        }
                    }
                }
                notifier.notifyMessage(
                    BotChat.CHAT_ID,
                    BotChat.DISPLAY_NAME,
                    reply.text.orEmpty().ifBlank { "Готов ответ" }.take(180),
                )
            } catch (error: Throwable) {
                runCatching { handleApiError(error) }
            } finally {
                _peerTyping.value = false
            }
        }
    }

    private fun botHistory(): List<BotTurn> = _messages.value
        .filter { it.deletedAt == null && !it.locked && it.kind == "text" && !it.text.isNullOrBlank() }
        .takeLast(BOT_HISTORY_TURNS)
        .map { message ->
            BotTurn(
                role = if (message.senderId == BotChat.SENDER_ID) "assistant" else "user",
                content = (message.text ?: "").take(2000),
            )
        }
        .toList()

    private fun nextBotMessageId(stamp: Long): Long {
        val last = _messages.value.lastOrNull()?.id ?: 0L
        return maxOf(stamp, last + 1)
    }

    /** Очищает только локальную историю с ИИ. */
    fun clearBotChat() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { messageStore.clearChat(BotChat.CHAT_ID) }
            }
            _messages.value = emptyList()
            _hasMore.value = false
            _activeChat.value = BotChat.asChat()
            _chats.update { list ->
                list.map { if (it.id == BotChat.CHAT_ID) BotChat.asChat() else it }
            }
        }
    }

    /**
     * Отправка фото или видео. Файл шифруется ключом чата ещё на телефоне
     * и уходит на сервер потоком, поэтому сервер не видит содержимое.
     */
    fun sendMedia(uri: Uri, caption: String = "") {
        val chatId = activeChatInternal ?: return
        if (_upload.value != null) return
        viewModelScope.launch {
            try {
                val resolver = container.appContext.contentResolver
                val mime = resolver.getType(uri) ?: "application/octet-stream"
                val kind = when {
                    mime.startsWith("image/") -> "image"
                    mime.startsWith("video/") -> "video"
                    else -> {
                        emitMessage("Можно отправлять только фото и видео")
                        return@launch
                    }
                }
                val size = contentSize(resolver, uri)
                if (size <= 0) {
                    emitMessage("Не удалось определить размер файла")
                    return@launch
                }
                if (size > MAX_MEDIA_BYTES) {
                    emitMessage("Файл больше 30 МБ")
                    return@launch
                }
                uploadAndSend(chatId, uri, mime, kind, caption, durationMs = 0L)
            } catch (error: Throwable) {
                handleApiError(error)
            }
        }
    }

    /**
     * Отправка голосового сообщения. Запись уже лежит во временном файле,
     * дальше используется тот же шифрованный медиа-пайплайн, что у видео.
     */
    fun sendVoice(file: java.io.File, durationMs: Long) {
        val chatId = activeChatInternal ?: return
        if (_upload.value != null) {
            file.delete()
            return
        }
        if (durationMs < MIN_VOICE_MS) {
            file.delete()
            emitMessage("Запись слишком короткая")
            return
        }
        if (durationMs > MAX_VOICE_MS) {
            file.delete()
            emitMessage("Голосовое сообщение длиннее 5 минут")
            return
        }
        viewModelScope.launch {
            try {
                val size = file.length()
                if (size <= 0) {
                    emitMessage("Пустая запись")
                    return@launch
                }
                if (size > MAX_MEDIA_BYTES) {
                    emitMessage("Запись больше 30 МБ")
                    return@launch
                }
                uploadAndSend(
                    chatId = chatId,
                    uri = Uri.fromFile(file),
                    mime = "audio/mp4",
                    kind = "voice",
                    caption = "",
                    durationMs = durationMs,
                )
            } catch (error: Throwable) {
                handleApiError(error)
            } finally {
                file.delete()
            }
        }
    }

    private suspend fun uploadAndSend(
        chatId: Long,
        uri: Uri,
        mime: String,
        kind: String,
        caption: String,
        durationMs: Long,
    ) {
        val chat = _activeChat.value ?: _chats.value.find { it.id == chatId }
        if (chat != null) ensureChatKey(chatId, chat.peer.id)
        val chatKey = crypto.cached(chatId)?.key
        if (chatKey == null) {
            emitMessage("Медиа можно отправлять только в зашифрованном чате — собеседнику нужно обновить приложение")
            return
        }
        val resolver = container.appContext.contentResolver
        val size = if (uri.scheme == "file") {
            uri.path?.let { java.io.File(it).length() } ?: -1L
        } else {
            contentSize(resolver, uri)
        }
        if (size <= 0) {
            emitMessage("Не удалось определить размер файла")
            return
        }

        _upload.value = MediaUploadUi(0f, kind)
        try {
            val uploaded = api.uploadMedia(
                chatId = chatId,
                plainSize = size,
                crypto = crypto,
                key = chatKey,
                openStream = {
                    resolver.openInputStream(uri) ?: throw IOException("Не удалось открыть файл")
                },
            ) { progress -> _upload.value = MediaUploadUi(progress, kind) }

            val payload = json.encodeToString(
                MediaPayload(
                    mediaId = uploaded.mediaId,
                    mime = mime,
                    durationMs = durationMs,
                    caption = caption.trim().take(500),
                ),
            )
            val encrypted = crypto.encrypt(chatKey, payload)
            val sent = api.sendMessage(
                chatId = chatId,
                text = encrypted,
                clientId = UUID.randomUUID().toString(),
                enc = true,
                kind = kind,
                mediaId = uploaded.mediaId,
            )
            val message = sent.copy(text = payload, decrypted = true, locked = false)
            upsertMessage(message)
            applyLastMessage(chatId, message)
        } finally {
            _upload.value = null
        }
    }

    /** Расшифровывает медиа в кэш приложения и возвращает локальный файл. */
    suspend fun mediaFile(chatId: Long, mediaId: String): File? = withContext(Dispatchers.IO) {
        if (mediaId.isBlank()) return@withContext null
        val dest = File(container.mediaCache, mediaId)
        if (dest.exists() && dest.length() > 0) return@withContext dest
        var key = crypto.cached(chatId)?.key
        if (key == null) {
            val peerId = _chats.value.find { it.id == chatId }?.peer?.id
                ?: _activeChat.value?.takeIf { it.id == chatId }?.peer?.id
            if (peerId != null) {
                ensureChatKey(chatId, peerId)
                key = crypto.cached(chatId)?.key
            }
        }
        if (key == null) return@withContext null
        runCatching { api.downloadMedia(chatId, mediaId, dest, crypto, key) }
            .getOrNull()
            ?.takeIf { it.exists() && it.length() > 0 }
    }

    private fun contentSize(resolver: ContentResolver, uri: Uri): Long {
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) return cursor.getLong(0)
            }
        }
        runCatching {
            resolver.openAssetFileDescriptor(uri, "r")?.use { return it.length }
        }
        return -1
    }

    private suspend fun clearMediaCache() = withContext(Dispatchers.IO) {
        runCatching { container.mediaCache.listFiles()?.forEach { it.delete() } }
    }

    fun loadOlder() {
        val chatId = activeChatInternal ?: return
        if (_loadingOlder.value || !_hasMore.value) return
        val oldest = _messages.value.firstOrNull()?.id ?: return
        if (chatId == BotChat.CHAT_ID) {
            loadOlderBot(oldest)
            return
        }
        viewModelScope.launch {
            _loadingOlder.value = true
            try {
                val response = api.messages(chatId, before = oldest)
                if (activeChatInternal == chatId) {
                    val older = response.messages.map { decryptMessage(it) }
                    _messages.update { current ->
                        (older + current)
                            .distinctBy { it.id }
                            .sortedBy { it.id }
                    }
                    withContext(Dispatchers.IO) { runCatching { messageStore.upsertAll(older) } }
                    _hasMore.value = response.hasMore
                }
            } catch (error: Throwable) {
                handleApiError(error)
            } finally {
                _loadingOlder.value = false
            }
        }
    }

    private fun loadOlderBot(beforeId: Long) {
        viewModelScope.launch {
            _loadingOlder.value = true
            try {
                val older = withContext(Dispatchers.IO) {
                    runCatching { messageStore.loadBefore(BotChat.CHAT_ID, beforeId, BOT_PAGE_SIZE) }
                        .getOrDefault(emptyList())
                }
                if (activeChatInternal == BotChat.CHAT_ID) {
                    _messages.update { current ->
                        (older + current).distinctBy { it.id }.sortedBy { it.id }
                    }
                    _hasMore.value = older.size >= BOT_PAGE_SIZE
                }
            } finally {
                _loadingOlder.value = false
            }
        }
    }

    fun editMessage(messageId: Long, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val existing = _messages.value.firstOrNull { it.id == messageId }
        if (existing?.chatId == BotChat.CHAT_ID) {
            val edited = existing.copy(text = trimmed, editedAt = System.currentTimeMillis())
            upsertMessage(edited)
            applyLastMessage(BotChat.CHAT_ID, edited)
            return
        }
        viewModelScope.launch {
            try {
                val chatId = _messages.value.firstOrNull { it.id == messageId }?.chatId
                    ?: _activeChat.value?.id
                val chatKey = chatId?.let { crypto.cached(it) }
                val enc = chatKey != null
                val payload = if (chatKey != null) crypto.encrypt(chatKey.key, trimmed) else trimmed
                val edited = api.editMessage(messageId, payload, enc)
                val message = if (enc) edited.copy(text = trimmed, decrypted = true) else edited
                upsertMessage(message)
                applyLastMessage(message.chatId, message)
            } catch (error: Throwable) {
                handleApiError(error)
            }
        }
    }

    fun deleteMessage(messageId: Long) {
        val existing = _messages.value.firstOrNull { it.id == messageId }
        if (existing?.chatId == BotChat.CHAT_ID) {
            val wasLast = _messages.value.lastOrNull()?.id == messageId
            val deleted = existing.copy(text = null, deletedAt = System.currentTimeMillis())
            upsertMessage(deleted)
            if (wasLast) applyLastMessage(BotChat.CHAT_ID, deleted)
            return
        }
        viewModelScope.launch {
            try {
                api.deleteMessage(messageId)
            } catch (error: Throwable) {
                handleApiError(error)
            }
        }
    }

    fun notifyTyping() {
        val chatId = activeChatInternal ?: return
        if (chatId == BotChat.CHAT_ID) return
        val stamp = System.currentTimeMillis()
        if (stamp - lastTypingSent < 2500) return
        lastTypingSent = stamp
        realtime.sendTyping(chatId)
    }

    private fun markRead(chatId: Long, messageId: Long?) {
        if (messageId == null || messageId <= 0) return
        if (messageId <= (lastMarkedRead[chatId] ?: 0L)) return
        lastMarkedRead[chatId] = messageId
        _chats.update { list ->
            list.map {
                if (it.id == chatId) it.copy(myRead = maxOf(it.myRead, messageId), unread = 0) else it
            }
        }
        _activeChat.update { chat ->
            if (chat != null && chat.id == chatId) chat.copy(myRead = maxOf(chat.myRead, messageId), unread = 0) else chat
        }
        viewModelScope.launch {
            try {
                api.markRead(chatId, messageId)
            } catch (_: Throwable) {
                lastMarkedRead.remove(chatId)
            }
        }
    }

    // ── Поиск и создание чата ───────────────────────────────────────────────
    fun searchUsers(query: String) {
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _searchResults.value = emptyList()
            _searching.value = false
            return
        }
        searchJob = viewModelScope.launch {
            delay(250)
            _searching.value = true
            try {
                _searchResults.value = api.search(trimmed)
            } catch (error: Throwable) {
                _searchResults.value = emptyList()
                handleApiError(error)
            } finally {
                _searching.value = false
            }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _searchResults.value = emptyList()
        _searching.value = false
    }

    fun startChat(userId: String) {
        if (_auth.value.busy) return
        viewModelScope.launch {
            _auth.update { it.copy(busy = true) }
            try {
                val chat = api.createChat(userId)
                upsertChat(chat)
                _events.emit(UiEvent.OpenChat(chat.id))
            } catch (error: Throwable) {
                handleApiError(error)
            } finally {
                _auth.update { it.copy(busy = false) }
            }
        }
    }

    // ── Профиль ─────────────────────────────────────────────────────────────
    fun openPeer(userId: String) {
        _peerError.value = null
        _peerProfile.value = _chats.value.firstOrNull { it.peer.id == userId }?.peer
        viewModelScope.launch {
            _peerLoading.value = true
            try {
                _peerProfile.value = api.user(userId)
            } catch (error: Throwable) {
                if (_peerProfile.value == null) _peerError.value = humanError(error)
            } finally {
                _peerLoading.value = false
            }
        }
    }

    fun clearPeer() {
        _peerProfile.value = null
        _peerError.value = null
        _peerLoading.value = false
        clearSafetyNumber()
    }

    /**
     * Считает «код безопасности» из публичных ключей обоих участников.
     * Ключи берутся с сервера — ровно те, которые видят собеседники.
     */
    fun loadSafetyNumber(peerId: String) {
        viewModelScope.launch {
            _safetyLoading.value = true
            _safetyError.value = null
            _safetyNumber.value = null
            try {
                val myId = _auth.value.me?.id
                val myKey = withContext(Dispatchers.IO) { crypto.publicKeyJson() }
                if (myId != null) {
                    val myServerKey = try {
                        withContext(Dispatchers.IO) { api.userKey(myId).publicKey }
                    } catch (error: ApiException) {
                        if (error.status == 404) {
                            _safetyError.value =
                                "Ключ этого устройства ещё не опубликован на сервере. Войдите в аккаунт заново."
                            return@launch
                        }
                        throw error
                    }
                    if (!crypto.samePublicKey(myKey, myServerKey)) {
                        _safetyError.value =
                            "Ключ на сервере не совпадает с ключом этого устройства. Выйдите из аккаунта и войдите снова."
                        return@launch
                    }
                }
                val peerKey = withContext(Dispatchers.IO) { api.userKey(peerId).publicKey }
                _safetyNumber.value = withContext(Dispatchers.Default) {
                    crypto.safetyNumber(myKey, peerKey)
                }
            } catch (error: Throwable) {
                _safetyError.value = if (error is ApiException && error.status == 404) {
                    "У собеседника нет ключа шифрования — вероятно, старая версия приложения"
                } else {
                    "Не удалось получить ключи для проверки"
                }
            } finally {
                _safetyLoading.value = false
            }
        }
    }

    fun clearSafetyNumber() {
        _safetyNumber.value = null
        _safetyError.value = null
        _safetyLoading.value = false
    }

    fun updateProfile(displayName: String? = null, username: String? = null) {
        viewModelScope.launch {
            try {
                val user = api.updateProfile(displayName = displayName, username = username)
                _auth.update { it.copy(me = user) }
                emitMessage("Профиль обновлён")
            } catch (error: Throwable) {
                handleApiError(error)
            }
        }
    }

    fun changePassword(current: String, next: String) {
        viewModelScope.launch {
            try {
                api.changePassword(current, next)
                emitMessage("Пароль изменён")
            } catch (error: Throwable) {
                handleApiError(error)
            }
        }
    }

    fun deleteAccount(password: String) {
        viewModelScope.launch {
            try {
                api.deleteAccount(password)
                store.clearToken()
                realtime.disconnect()
                stopBackgroundSession()
                api.token = null
                activeChatInternal = null
                lastMarkedRead.clear()
                crypto.clearCache()
                withContext(Dispatchers.IO) { runCatching { messageStore.clearAll() } }
            clearMediaCache()
                _encryptedChats.value = emptySet()
                _chats.value = emptyList()
                _messages.value = emptyList()
                _activeChat.value = null
                _activeChatId.value = null
                _auth.update {
                    AuthUiState(stage = AuthStage.LOGGED_OUT, serverUrl = it.serverUrl)
                }
                emitMessage("Аккаунт удалён")
            } catch (error: Throwable) {
                handleApiError(error)
            }
        }
    }

    // ── События WebSocket ───────────────────────────────────────────────────
    private fun handleEvent(event: JsonObject) {
        when (event.string("type")) {
            "message.new" -> {
                val chatId = event.long("chatId") ?: return
                val message = decode<MessageDto>(event["message"]) ?: return
                onIncomingMessage(chatId, message)
            }
            "message.updated" -> {
                val message = decode<MessageDto>(event["message"]) ?: return
                if (message.enc && !message.decrypted && crypto.cached(message.chatId) == null) {
                    val peerId = _chats.value.find { it.id == message.chatId }?.peer?.id
                    if (peerId != null) {
                        viewModelScope.launch {
                            ensureChatKey(message.chatId, peerId)
                            val plain = decryptMessage(message)
                            upsertMessage(plain)
                            applyLastMessage(plain.chatId, plain)
                        }
                        return
                    }
                }
                val plain = decryptMessage(message)
                upsertMessage(plain)
                applyLastMessage(plain.chatId, plain)
            }
            "message.deleted" -> {
                val chatId = event.long("chatId") ?: return
                val messageId = event.long("messageId") ?: return
                val stamp = System.currentTimeMillis()
                val cachedMediaId = _messages.value.find { it.id == messageId }?.mediaId
                    ?: _chats.value.find { it.lastMessage?.id == messageId }?.lastMessage?.mediaId
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching { messageStore.markDeleted(messageId, stamp) }
                    if (cachedMediaId != null) {
                        runCatching { File(container.mediaCache, cachedMediaId).delete() }
                    }
                }
                _messages.update { list ->
                    list.map {
                        if (it.id == messageId) it.copy(text = null, deletedAt = stamp) else it
                    }
                }
                _chats.update { list ->
                    list.map { chat ->
                        val last = chat.lastMessage
                        if (chat.id == chatId && last != null && last.id == messageId) {
                            chat.copy(lastMessage = last.copy(text = null, deletedAt = stamp))
                        } else chat
                    }
                }
                _activeChat.update { chat ->
                    val last = chat?.lastMessage
                    if (chat != null && chat.id == chatId && last != null && last.id == messageId) {
                        chat.copy(lastMessage = last.copy(text = null, deletedAt = stamp))
                    } else chat
                }
            }
            "read" -> {
                val chatId = event.long("chatId") ?: return
                val userId = event.string("userId")
                val messageId = event.long("messageId") ?: return
                if (userId == _auth.value.me?.id) return
                _chats.update { list ->
                    list.map {
                        if (it.id == chatId) it.copy(peerRead = maxOf(it.peerRead, messageId)) else it
                    }
                }
                _activeChat.update { chat ->
                    if (chat != null && chat.id == chatId) chat.copy(peerRead = maxOf(chat.peerRead, messageId)) else chat
                }
            }
            "typing" -> {
                val chatId = event.long("chatId") ?: return
                val userId = event.string("userId")
                if (chatId != activeChatInternal || userId == _auth.value.me?.id) return
                showTyping(chatId)
            }
            "presence" -> {
                val user = decode<UserDto>(event["user"]) ?: return
                applyUserUpdate(user)
            }
            "chat.new" -> {
                val chat = decode<ChatDto>(event["chat"]) ?: return
                val pending = if (chat.lastMessage?.enc == true) {
                    chat.copy(lastMessage = chat.lastMessage?.copy(locked = true))
                } else chat
                upsertChat(pending)
                if (chat.lastMessage?.enc == true) {
                    viewModelScope.launch {
                        ensureChatKey(chat.id, chat.peer.id)
                        _chats.update { list ->
                            list.map { item ->
                                if (item.id == chat.id) {
                                    item.copy(lastMessage = item.lastMessage?.let { decryptMessage(it) })
                                } else item
                            }
                        }
                        _activeChat.update { active ->
                            if (active != null && active.id == chat.id) {
                                active.copy(lastMessage = active.lastMessage?.let { decryptMessage(it) })
                            } else active
                        }
                    }
                }
            }
            "chat.removed" -> {
                val chatId = event.long("chatId") ?: return
                _chats.update { list -> list.filterNot { it.id == chatId } }
                if (activeChatInternal == chatId) {
                    activeChatInternal = null
                    _activeChatId.value = null
                    _activeChat.value = null
                    _messages.value = emptyList()
                }
            }
            "profile.updated" -> {
                val user = decode<UserDto>(event["user"]) ?: return
                if (user.id == _auth.value.me?.id) {
                    _auth.update { it.copy(me = user) }
                } else {
                    applyUserUpdate(user)
                }
            }
        }
    }

    private fun onIncomingMessage(chatId: Long, message: MessageDto) {
        if (message.enc && !message.decrypted && crypto.cached(chatId) == null) {
            val peerId = _chats.value.find { it.id == chatId }?.peer?.id
            if (peerId != null) {
                viewModelScope.launch {
                    ensureChatKey(chatId, peerId)
                    onIncomingMessageDecrypted(chatId, decryptMessage(message))
                }
                return
            }
        }
        onIncomingMessageDecrypted(chatId, decryptMessage(message))
    }

    private fun onIncomingMessageDecrypted(chatId: Long, message: MessageDto) {
        val mine = message.senderId == _auth.value.me?.id
        val isActive = activeChatInternal == chatId
        upsertMessage(message)

        var found = false
        _chats.update { list ->
            val updated = list.map { chat ->
                if (chat.id == chatId) {
                    found = true
                    chat.copy(
                        lastMessage = message,
                        unread = if (isActive || mine) 0 else chat.unread + 1,
                    )
                } else chat
            }
            sortChats(updated)
        }
        _activeChat.update { chat ->
            if (chat != null && chat.id == chatId) chat.copy(lastMessage = message) else chat
        }
        if (!found) {
            viewModelScope.launch { refreshChatsInternal() }
        }
        if (isActive && !mine) markRead(chatId, message.id)
    }

    private fun applyLastMessage(chatId: Long, message: MessageDto) {
        _chats.update { list ->
            sortChats(list.map { chat ->
                if (chat.id == chatId) chat.copy(lastMessage = message) else chat
            })
        }
        _activeChat.update { chat ->
            if (chat != null && chat.id == chatId) chat.copy(lastMessage = message) else chat
        }
    }

    private fun applyUserUpdate(user: UserDto) {
        _chats.update { list ->
            list.map { chat ->
                if (chat.peer.id == user.id) {
                    chat.copy(peer = chat.peer.copy(
                        displayName = user.displayName,
                        username = user.username,
                        avatarColor = user.avatarColor,
                        online = user.online,
                        lastSeen = user.lastSeen,
                    ))
                } else chat
            }
        }
        _activeChat.update { chat ->
            if (chat != null && chat.peer.id == user.id) chat.copy(peer = user) else chat
        }
        _peerProfile.update { peer ->
            if (peer != null && peer.id == user.id) user else peer
        }
    }

    private fun showTyping(chatId: Long) {
        _peerTyping.value = true
        typingJob?.cancel()
        typingJob = viewModelScope.launch {
            delay(4000)
            if (activeChatInternal == chatId) _peerTyping.value = false
        }
    }

    private fun upsertChat(chat: ChatDto) {
        _chats.update { list ->
            sortChats(list.filterNot { it.id == chat.id } + chat)
        }
        if (activeChatInternal == chat.id) {
            _activeChat.value = chat
        }
    }

    private fun upsertMessage(message: MessageDto) {
        viewModelScope.launch(Dispatchers.IO) { runCatching { messageStore.upsert(message) } }
        if (activeChatInternal != message.chatId) return
        _messages.update { current ->
            val index = current.indexOfFirst { it.id == message.id }
            if (index >= 0) {
                current.toMutableList().also { it[index] = message }
            } else {
                (current + message).sortedBy { it.id }
            }
        }
    }

    private fun sortChats(list: List<ChatDto>): List<ChatDto> =
        list.sortedWith(
            compareByDescending<ChatDto> { it.id == BotChat.CHAT_ID }
                .thenByDescending { it.lastMessage?.createdAt ?: it.createdAt },
        )

    private fun handleApiError(error: Throwable) {
        if (error is ApiException && error.status == 401) {
            sessionExpired()
        } else {
            emitMessage(humanError(error))
        }
    }

    private fun sessionExpired() {
        viewModelScope.launch {
            runCatching { store.clearToken() }
            realtime.disconnect()
            stopBackgroundSession()
            api.token = null
            activeChatInternal = null
            lastMarkedRead.clear()
            crypto.clearCache()
            withContext(Dispatchers.IO) { runCatching { messageStore.clearAll() } }
            clearMediaCache()
            _encryptedChats.value = emptySet()
            _chats.value = emptyList()
            _messages.value = emptyList()
            _activeChat.value = null
            _activeChatId.value = null
            _openChatRequest.value = null
            _auth.update {
                AuthUiState(
                    stage = AuthStage.LOGGED_OUT,
                    serverUrl = it.serverUrl,
                    error = "Сессия истекла. Войдите снова",
                )
            }
        }
    }

    private fun emitMessage(text: String) {
        _events.tryEmit(UiEvent.Message(text))
    }

    private fun humanError(error: Throwable): String = when (error) {
        is ApiException -> error.message
        is UnknownHostException -> "Сервер не найден. Проверьте адрес"
        is ConnectException -> "Не удалось подключиться к серверу"
        is SocketTimeoutException -> "Сервер не отвечает"
        else -> "Ошибка соединения. Проверьте сеть"
    }

    private inline fun <reified T> decode(element: JsonElement?): T? =
        element?.let { runCatching { json.decodeFromString<T>(it.toString()) }.getOrNull() }

    private fun JsonObject.long(key: String): Long? = this[key]?.jsonPrimitive?.longOrNull

    private fun JsonObject.string(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull

    companion object {
        private const val MAX_MEDIA_BYTES = 30L * 1024 * 1024
        private const val MIN_VOICE_MS = 500L
        private const val MAX_VOICE_MS = 5L * 60L * 1000L
        private const val BOT_PAGE_SIZE = 50
        private const val BOT_HISTORY_TURNS = 6

        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    MainViewModel(container) as T
            }
    }
}
