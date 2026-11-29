package net.ynno.ynnochat

import android.app.Application
import net.ynno.ynnochat.data.ApiClient
import net.ynno.ynnochat.data.CryptoManager
import net.ynno.ynnochat.data.MessageStore
import net.ynno.ynnochat.data.RealtimeClient
import net.ynno.ynnochat.data.SessionStore
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit

class AppContainer(context: Application) {
    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
        isLenient = true
    }

    private val directClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    val api = ApiClient(json, directClient)
    val realtime = RealtimeClient(directClient, json)
    val store = SessionStore(context)
    val crypto = CryptoManager(context)
    val messages = MessageStore(context, crypto)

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
        container = AppContainer(this)
    }
}
