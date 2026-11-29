package net.ynno.ynnochat.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.sessionDataStore by preferencesDataStore(name = "ynnochat_session")

data class SessionSnapshot(
    val serverUrl: String?,
    val token: String?,
    val useTor: Boolean = false,
)

class SessionStore(private val context: Context) {

    private val serverKey = stringPreferencesKey("server_url")
    private val tokenKey = stringPreferencesKey("token")
    private val torKey = booleanPreferencesKey("use_tor")

    suspend fun read(): SessionSnapshot {
        val prefs = context.sessionDataStore.data.first()
        return SessionSnapshot(prefs[serverKey], prefs[tokenKey], prefs[torKey] ?: false)
    }

    suspend fun saveServer(url: String) {
        context.sessionDataStore.edit { it[serverKey] = url }
    }

    suspend fun saveTor(enabled: Boolean) {
        context.sessionDataStore.edit { it[torKey] = enabled }
    }

    suspend fun saveToken(token: String) {
        context.sessionDataStore.edit { it[tokenKey] = token }
    }

    suspend fun clearToken() {
        context.sessionDataStore.edit { it.remove(tokenKey) }
    }

    suspend fun clearServer() {
        context.sessionDataStore.edit { it.remove(serverKey) }
    }

    suspend fun clearAll() {
        context.sessionDataStore.edit { it.clear() }
    }
}
