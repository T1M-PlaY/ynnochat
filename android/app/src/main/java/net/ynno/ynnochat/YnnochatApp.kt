package net.ynno.ynnochat

import android.app.Application
import android.content.Context
import net.ynno.ynnochat.data.ApiClient
import net.ynno.ynnochat.data.CryptoManager
import net.ynno.ynnochat.data.MessageStore
import net.ynno.ynnochat.data.NotificationWatcher
import net.ynno.ynnochat.data.Notifier
import net.ynno.ynnochat.data.RealtimeClient
import net.ynno.ynnochat.data.SessionStore
import net.ynno.ynnochat.ui.theme.ThemeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit

class AppContainer(context: Application) {
    val appContext: Context = context.applicationContext

    /** Работа, которая должна пережить закрытие экрана: ответы Ynnochat AI, watcher. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** ID текущего пользователя — чтобы не уведомлять о собственных сообщениях. */
    @Volatile
    var selfId: String? = null

    /** Названия чатов для уведомлений: id чата → имя собеседника. */
    val chatNames = MutableStateFlow<Map<Long, String>>(emptyMap())

    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
        isLenient = true
    }

    /** Расшифрованные медиа живут только в кэше приложения и не попадают в бэкап. */
    val mediaCache: File by lazy { File(appContext.cacheDir, "media").apply { mkdirs() } }

    private val directClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.MINUTES)
        .writeTimeout(5, TimeUnit.MINUTES)
        .pingInterval(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    val api = ApiClient(json, directClient)
    val realtime = RealtimeClient(directClient, json)
    val store = SessionStore(context)
    val crypto = CryptoManager(context)
    val messages = MessageStore(context, crypto)
    val notifier = Notifier(appContext)

    val notificationWatcher: NotificationWatcher by lazy { NotificationWatcher(this, appScope) }

    /**
     * Tor-режим: весь HTTP и WebSocket идут через SOCKS5 Orbot (127.0.0.1:9050).
     * Orbot должен быть запущен на телефоне. Для .onion это обязательный путь.
     */
    fun setTor(enabled: Boolean) {
        val client = if (enabled) {
            directClient.newBuilder()
                .proxy(Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", 9050)))
                .build()
        } else {
            directClient
        }
        api.client = client
        realtime.client = client
    }
}

class YnnochatApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        ThemeManager.init(this)
        container = AppContainer(this)
        container.notifier.ensureChannels()
        container.notifier.trackAppVisibility()
        container.notificationWatcher.start()
    }
}
