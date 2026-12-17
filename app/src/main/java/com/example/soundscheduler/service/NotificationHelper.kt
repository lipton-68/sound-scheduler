package com.example.soundscheduler.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.soundscheduler.MainActivity
import com.example.soundscheduler.R

object NotificationHelper {
    const val CHANNEL_PLAYBACK_ID = "sound_playback_channel"
    const val CHANNEL_ALERT_ID = "sound_alert_channel"
    const val PLAYBACK_NOTIFICATION_ID = 1001
    const val ERROR_NOTIFICATION_ID = 1002

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val playbackChannel = NotificationChannel(
            CHANNEL_PLAYBACK_ID,
            "Воспроизведение сигналов",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Отображает активный сигнал и кнопку остановки"
            setSound(null, null)
            enableVibration(false)
        }

        val alertChannel = NotificationChannel(
            CHANNEL_ALERT_ID,
            "Уведомления о срабатывании и ошибках",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Резервные уведомления планировщика звуков"
            setSound(null, null)
        }

        manager.createNotificationChannel(playbackChannel)
        manager.createNotificationChannel(alertChannel)
    }

    fun buildPlaybackNotification(
        context: Context,
        title: String,
        subtitle: String
    ): Notification {
        ensureChannels(context)

        val openAppIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            context,
            1,
            Intent(context, SoundPlaybackService::class.java).apply {
                action = SoundPlaybackService.ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_PLAYBACK_ID)
            .setSmallIcon(R.drawable.ic_stat_sound)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(openAppIntent)
            .addAction(0, "Стоп", stopIntent)
            .build()
    }

    fun showFallbackAlert(context: Context, title: String, message: String) {
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERT_ID)
            .setSmallIcon(R.drawable.ic_stat_sound)
            .setContentTitle(title)
            .setContentText(message)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        manager.notify(ERROR_NOTIFICATION_ID, notification)
    }
}
