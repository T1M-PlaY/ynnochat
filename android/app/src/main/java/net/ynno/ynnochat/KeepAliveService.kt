package net.ynno.ynnochat

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat

/**
 * Фоновое подключение.
 *
 * Пока сервис работает, Android не выгружает процесс и не «замораживает»
 * его целиком: WebSocket остаётся живым, ответ Ynnochat AI досчитывается,
 * а уведомления приходят, даже если приложение свёрнуто или закрыто.
 *
 * Взамен в шторке висит тихое постоянное уведомление «На связи».
 * Облачных push (FCM) нет — это осознанный компромисс ради приватности.
 */
class KeepAliveService : Service() {
    override fun onCreate() {
        super.onCreate()
        val notifier = (application as YnnochatApp).container.notifier
        val notification = notifier.connectionNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIFICATION_ID = 11

        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, KeepAliveService::class.java),
                )
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, KeepAliveService::class.java)) }
        }
    }
}
