package com.hitarashi.multibox.data.telegram

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.hitarashi.multibox.MainActivity
import com.hitarashi.multibox.R
import com.hitarashi.multibox.core.model.di.ApplicationScope
import com.hitarashi.multibox.core.model.telegram.TelegramAuthGateway
import com.hitarashi.multibox.data.applemusic.AppleMusicTokenStore
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Lightweight background connection keeper (matching native Telegram clients without FCM) so
 * Android's App Freezer does not suspend TDLib while Multibox is in the background.
 */
class TelegramChannelMonitorService : Service() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface MonitorEntryPoint {
        @ApplicationScope
        fun applicationScope(): CoroutineScope
        fun authGateway(): TelegramAuthGateway
        fun coordinator(): TelegramChannelNotificationCoordinator
        fun tokenStore(): AppleMusicTokenStore
        fun preferences(): UserPreferencesRepository
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val entry = EntryPointAccessors.fromApplication(applicationContext, MonitorEntryPoint::class.java)
        if (intent?.action == ACTION_STOP_MONITOR) {
            entry.applicationScope().launch {
                entry.preferences().setTelegramBackgroundMonitorEnabled(false)
            }
            isRunning = false
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        isRunning = true
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildStatusNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )

        val appScope = entry.applicationScope()
        serviceScope.launch {
            val enabled = entry.preferences().telegramBackgroundMonitorEnabledFlow.first()
            val binding = entry.tokenStore().observeBotBinding().first()
            val count = binding?.channels?.size ?: 0
            if (!enabled || count <= 0) {
                ServiceCompat.stopForeground(this@TelegramChannelMonitorService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return@launch
            }
            entry.coordinator().start(appScope)
            runCatching { entry.authGateway().ensureInitialized() }
                .onFailure { Timber.w(it, "Failed ensuring TDLib initialized from monitor service") }
        }

        return START_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Timber.w("TelegramChannelMonitorService hit system FGS timeout; stopping cleanly")
        isRunning = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isRunning = false
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun buildStatusNotification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(
            NotificationChannel(
                MONITOR_CHANNEL_ID,
                "Background service",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
            }
        )

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, TelegramChannelMonitorService::class.java).apply { action = ACTION_STOP_MONITOR },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, MONITOR_CHANNEL_ID)
            .setSmallIcon(R.drawable.monochrome_player)
            .setContentTitle("Background connection")
            .setContentText("Ready for new notifications")
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppIntent)
            .addAction(0, "Pause", pauseIntent)
            .build()
    }

    companion object {
        private const val MONITOR_CHANNEL_ID = "multibox_telegram_monitor"
        private const val NOTIFICATION_ID = 42091
        private const val ACTION_STOP_MONITOR = "com.hitarashi.multibox.ACTION_STOP_TELEGRAM_MONITOR"
        private const val EXTRA_CHANNEL_COUNT = "channel_count"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context, channelCount: Int = 0) {
            runCatching {
                val intent = Intent(context, TelegramChannelMonitorService::class.java).apply {
                    putExtra(EXTRA_CHANNEL_COUNT, channelCount)
                }
                ContextCompat.startForegroundService(context, intent)
            }.onFailure { err ->
                Timber.d(err, "Unable to start TelegramChannelMonitorService right now")
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, TelegramChannelMonitorService::class.java))
            }
        }
    }
}
