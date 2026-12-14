package net.ynno.ynnochat.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import net.ynno.ynnochat.MainActivity
import net.ynno.ynnochat.R

/**
 * Локальные уведомления о новых сообщениях.
 *
 * Работают без облака и FCM: уведомление появляется, пока приложение
 * подключено к серверу по WebSocket (в том числе в фоне). Если Android
 * полностью выгрузил процесс, уведомление придёт при следующем запуске.
 * Пока приложение открыто, системные уведомления не показываются —
 * новые сообщения видны в списке чатов и в самом чате.
 */
class Notifier(private val context: Context) {
    private val prefs =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val manager = NotificationManagerCompat.from(context)

    @Volatile
    private var foreground = false

    /** Открыто ли приложение на экране (тогда системные уведомления не нужны). */
    val isForeground: Boolean get() = foreground

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_ENABLED, value).apply()
        }

    /** Первый запуск после входа: системный запрос разрешения показываем один раз. */
    fun consumeAutoPermissionRequest(): Boolean {
        if (prefs.getBoolean(KEY_ASKED_PERMISSION, false)) return false
        prefs.edit().putBoolean(KEY_ASKED_PERMISSION, true).apply()
        return true
    }

    /** Отслеживать, открыто ли приложение: в фоне шлём уведомления, на экране — нет. */
    fun trackAppVisibility() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    foreground = true
                }

                override fun onStop(owner: LifecycleOwner) {
                    foreground = false
                }
            },
        )
    }

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val service = context.getSystemService(NotificationManager::class.java) ?: return
        val messages = NotificationChannel(
            CHANNEL_MESSAGES,
            "Сообщения",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Новые сообщения Ynnochat"
            enableVibration(true)
        }
        service.createNotificationChannel(messages)

        val connection = NotificationChannel(
            CHANNEL_CONNECTION,
            "Фоновое подключение",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Держит связь с сервером, пока приложение свёрнуто"
            setShowBadge(false)
            enableVibration(false)
        }
        service.createNotificationChannel(connection)
    }

    /** Постоянное уведомление foreground-сервиса, который держит WebSocket. */
    fun connectionNotification(): Notification {
        ensureChannels()
        val pending = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL_CONNECTION)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setContentTitle("Ynnochat")
            .setContentText("На связи — уведомления придут в фоне")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pending)
            .build()
    }

    /** Проверочное уведомление, когда пользователь включает их в профиле. */
    fun postWelcome() {
        if (!enabled || !manager.areNotificationsEnabled()) return
        ensureChannels()
        val pending = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setContentTitle("Уведомления включены")
            .setContentText("Ynnochat сообщит о новых сообщениях, пока приложение свёрнуто")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        runCatching { manager.notify(WELCOME_ID, notification) }
    }

    fun notifyMessage(chatId: Long, title: String, body: String) {
        if (foreground || !enabled || !manager.areNotificationsEnabled()) return
        ensureChannels()

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_CHAT_ID, chatId)
        }
        val requestCode = MESSAGE_ID_BASE + ((chatId xor (chatId ushr 32)).toInt() and 0x3FFFFFFF)
        val pending = PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        // На заблокированном экране показываем только факт сообщения:
        // текст переписки не должен светиться без разблокировки.
        val publicVersion = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setContentTitle("Ynnochat")
            .setContentText("Новое сообщение")
            .setContentIntent(pending)
            .build()

        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setContentTitle(title.ifBlank { "Новое сообщение" })
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        runCatching { manager.notify(requestCode, notification) }
    }

    companion object {
        private const val PREFS = "ynnochat_prefs"
        private const val KEY_ENABLED = "notifications_enabled"
        private const val KEY_ASKED_PERMISSION = "notifications_permission_asked"
        private const val WELCOME_ID = 2
        private const val MESSAGE_ID_BASE = 10_000_000
        const val CHANNEL_MESSAGES = "ynnochat_messages"
        const val CHANNEL_CONNECTION = "ynnochat_connection"
    }
}
