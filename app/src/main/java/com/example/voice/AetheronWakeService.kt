package com.example.voice

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R

private const val TAG = "AetheronWakeService"
private const val CHANNEL_ID = "aetheron_wake_bubble_channel"
private const val NOTIFICATION_ID = 4109
private const val BUBBLE_NOTIFICATION_ID = 4110
private const val BUBBLE_SHORTCUT_ID = "aetheron_assistant_bubble"

class AetheronWakeService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val hasAudioPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasAudioPermission) {
            Log.w(TAG, "RECORD_AUDIO not granted; refusing to start microphone foreground service.")
            stopSelf()
            return START_NOT_STICKY
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(EXTRA_START_VOICE, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, AetheronWakeService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Aetheron AI Ready")
            .setContentText("Say \"Hey Aetheron\" or tap to speak a command.")
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Stop", stopIntent)
            .build()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start foreground wake service", e)
            stopSelf()
        }
        return START_STICKY
    }

    companion object {
        const val ACTION_STOP = "com.example.voice.STOP_WAKE_SERVICE"
        const val EXTRA_START_VOICE = "extra_start_voice"

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        context.getString(R.string.wake_service_channel_name),
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = context.getString(R.string.wake_service_channel_desc)
                        setShowBadge(false)
                    }
                    manager.createNotificationChannel(channel)
                }
            }
        }

        fun start(context: Context) {
            val intent = Intent(context, AetheronWakeService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AetheronWakeService::class.java))
        }

        /**
         * Launches an Android System Notification Bubble (Play Policy compliant replacement for SYSTEM_ALERT_WINDOW).
         */
        fun showSystemAssistantBubble(context: Context) {
            ensureNotificationChannel(context)
            val manager = context.getSystemService(NotificationManager::class.java) ?: return

            val icon = IconCompat.createWithResource(context, R.mipmap.ic_launcher_round)
            val person = Person.Builder()
                .setName("Aetheron AI")
                .setIcon(icon)
                .setImportant(true)
                .build()

            val shortcut = ShortcutInfoCompat.Builder(context, BUBBLE_SHORTCUT_ID)
                .setShortLabel(context.getString(R.string.bubble_shortcut_label))
                .setIcon(icon)
                .setPerson(person)
                .setLongLived(true)
                .setIntent(Intent(context, BubbleActivity::class.java).setAction(Intent.ACTION_VIEW))
                .build()
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)

            val bubbleIntent = PendingIntent.getActivity(
                context,
                202,
                Intent(context, BubbleActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )

            val bubbleMeta = NotificationCompat.BubbleMetadata.Builder(bubbleIntent, icon)
                .setDesiredHeight(560)
                .setAutoExpandBubble(true)
                .setSuppressNotification(false)
                .build()

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Aetheron AI Bubble")
                .setContentText("Tap to open your floating royal assistant.")
                .setShortcutId(BUBBLE_SHORTCUT_ID)
                .addPerson(person)
                .setBubbleMetadata(bubbleMeta)
                .setAutoCancel(true)
                .build()

            manager.notify(BUBBLE_NOTIFICATION_ID, notification)
        }
    }
}
