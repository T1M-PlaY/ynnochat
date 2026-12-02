package net.ynno.ynnochat.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

class RealtimeClient(
    var client: OkHttpClient,
    private val json: Json,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _events = MutableSharedFlow<JsonObject>(extraBufferCapacity = 128)
    val events = _events.asSharedFlow()

    private val _connected = MutableStateFlow(false)
    val connected = _connected.asStateFlow()

    @Volatile private var shouldRun = false
    private var loopJob: Job? = null
    private var socket: WebSocket? = null
    @Volatile private var authToken: String? = null
    @Volatile private var generation = 0

    fun connect(wsUrl: String, token: String?) {
        disconnect()
        val gen = generation + 1
        generation = gen
        authToken = token
        shouldRun = true
        loopJob = scope.launch { runLoop(wsUrl, gen) }
    }

    fun disconnect() {
        generation += 1
        shouldRun = false
        loopJob?.cancel()
        loopJob = null
        socket?.close(1000, "bye")
        socket = null
        _connected.value = false
    }

    fun sendTyping(chatId: Long) {
        val ws = socket ?: return
        ws.send(buildJsonObject {
            put("type", "typing")
            put("chatId", chatId)
        }.toString())
    }

    private suspend fun runLoop(wsUrl: String, gen: Int) {
        var backoff = 1000L
        while (shouldRun && gen == generation) {
            val closed = CompletableDeferred<Unit>()
            val request = Request.Builder()
                .url(wsUrl)
                .apply { authToken?.let { header("Authorization", "Bearer $it") } }
                .build()
            val listener = object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (gen != generation) return
                    backoff = 1000L
                    _connected.value = true
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (gen != generation) return
                    val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
                    if (obj != null) _events.tryEmit(obj)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (gen == generation) _connected.value = false
                    closed.complete(Unit)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (gen == generation) _connected.value = false
                    closed.complete(Unit)
                }
            }
            socket = client.newWebSocket(request, listener)
            closed.await()
            if (gen != generation) break
            socket = null
            if (!shouldRun) break
            delay(backoff)
            backoff = (backoff * 2).coerceAtMost(15_000L)
        }
    }
}
