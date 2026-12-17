package com.example.soundscheduler.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.soundscheduler.audio.SoundPlayer
import com.example.soundscheduler.data.RuleRepository
import com.example.soundscheduler.model.ActivePlaybackState
import com.example.soundscheduler.model.AudioChannel
import com.example.soundscheduler.model.SoundRule
import com.example.soundscheduler.model.SoundType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SoundPlaybackService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var playbackJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        RuleRepository.ensureInitialized(applicationContext)
        NotificationHelper.ensureChannels(applicationContext)

        if (intent?.action == ACTION_STOP) {
            playbackJob?.cancel()
            RuleRepository.setActivePlayback(null)
            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val ruleId = intent?.getIntExtra(EXTRA_RULE_ID, -1) ?: -1
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Звуковой сигнал"
        val soundTypeName = intent?.getStringExtra(EXTRA_SOUND_TYPE)
        val soundType = try {
            if (soundTypeName != null) SoundType.valueOf(soundTypeName) else SoundType.SYNTH_CHIME
        } catch (_: IllegalArgumentException) {
            SoundType.SYNTH_CHIME
        }
        val customUri = intent?.getStringExtra(EXTRA_CUSTOM_URI)
        val soundLabel = intent?.getStringExtra(EXTRA_SOUND_LABEL) ?: soundType.displayName
        val volume = intent?.getFloatExtra(EXTRA_VOLUME, 0.9f) ?: 0.9f
        val channelName = intent?.getStringExtra(EXTRA_AUDIO_CHANNEL)
        val audioChannel = try {
            if (channelName != null) AudioChannel.valueOf(channelName) else AudioChannel.ALARM
        } catch (_: IllegalArgumentException) {
            AudioChannel.ALARM
        }
        val repeatCount = (intent?.getIntExtra(EXTRA_REPEAT_COUNT, 1) ?: 1).coerceIn(1, 100)
        val repeatGapMs = (intent?.getLongExtra(EXTRA_REPEAT_GAP_MS, 1_000L) ?: 1_000L).coerceIn(0L, 60_000L)
        val isTest = intent?.getBooleanExtra(EXTRA_IS_TEST, false) ?: false

        val initialNotification = NotificationHelper.buildPlaybackNotification(
            context = this,
            title = title,
            subtitle = "Повтор 1 из $repeatCount · $soundLabel"
        )
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            NotificationHelper.PLAYBACK_NOTIFICATION_ID,
            initialNotification,
            fgsType
        )

        acquireWakeLock()
        playbackJob?.cancel()
        playbackJob = serviceScope.launch {
            var completed = 0
            try {
                for (i in 1..repeatCount) {
                    val subtitle = "Повтор $i из $repeatCount · $soundLabel"
                    RuleRepository.setActivePlayback(
                        ActivePlaybackState(
                            ruleId = ruleId,
                            title = title,
                            currentRepeat = i,
                            totalRepeats = repeatCount,
                            soundLabel = soundLabel
                        )
                    )
                    updateNotification(title, subtitle)

                    SoundPlayer.playOnce(
                        context = applicationContext,
                        soundType = soundType,
                        customUri = customUri,
                        volume = volume,
                        audioChannel = audioChannel
                    )
                    completed = i

                    if (i < repeatCount && repeatGapMs > 0L) {
                        delay(repeatGapMs)
                    }
                }
                if (!isTest) {
                    RuleRepository.addLog(
                        applicationContext,
                        title,
                        "Воспроизведено $completed/$repeatCount · $soundLabel"
                    )
                }
            } catch (_: CancellationException) {
                if (!isTest) {
                    RuleRepository.addLog(
                        applicationContext,
                        title,
                        "Остановлено пользователем ($completed/$repeatCount)"
                    )
                }
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Ошибка воспроизведения"
                RuleRepository.addLog(applicationContext, title, msg, isError = true)
                NotificationHelper.showFallbackAlert(applicationContext, title, msg)
            } finally {
                RuleRepository.setActivePlayback(null)
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }

        return START_NOT_STICKY
    }

    private fun updateNotification(title: String, subtitle: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(
            NotificationHelper.PLAYBACK_NOTIFICATION_ID,
            NotificationHelper.buildPlaybackNotification(this, title, subtitle)
        )
    }

    private fun acquireWakeLock() {
        releaseWakeLock()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "SoundScheduler::PlaybackWakeLock"
        ).apply {
            setReferenceCounted(false)
            acquire(10 * 60 * 1_000L)
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        }
        wakeLock = null
    }

    override fun onDestroy() {
        playbackJob?.cancel()
        RuleRepository.setActivePlayback(null)
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_PLAY = "com.example.soundscheduler.action.PLAY"
        const val ACTION_STOP = "com.example.soundscheduler.action.STOP"

        const val EXTRA_RULE_ID = "extra_rule_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_SOUND_TYPE = "extra_sound_type"
        const val EXTRA_CUSTOM_URI = "extra_custom_uri"
        const val EXTRA_SOUND_LABEL = "extra_sound_label"
        const val EXTRA_VOLUME = "extra_volume"
        const val EXTRA_AUDIO_CHANNEL = "extra_audio_channel"
        const val EXTRA_REPEAT_COUNT = "extra_repeat_count"
        const val EXTRA_REPEAT_GAP_MS = "extra_repeat_gap_ms"
        const val EXTRA_IS_TEST = "extra_is_test"

        fun createPlayIntent(context: Context, rule: SoundRule, isTest: Boolean = false): Intent {
            return Intent(context, SoundPlaybackService::class.java).apply {
                action = ACTION_PLAY
                putExtra(EXTRA_RULE_ID, rule.id)
                putExtra(EXTRA_TITLE, if (isTest) "Тест: ${rule.title}" else rule.title)
                putExtra(EXTRA_SOUND_TYPE, rule.soundType.name)
                putExtra(EXTRA_CUSTOM_URI, rule.customUri)
                putExtra(EXTRA_SOUND_LABEL, rule.effectiveSoundLabel())
                putExtra(EXTRA_VOLUME, rule.volume)
                putExtra(EXTRA_AUDIO_CHANNEL, rule.audioChannel.name)
                putExtra(EXTRA_REPEAT_COUNT, if (isTest) 1 else rule.repeatCount)
                putExtra(EXTRA_REPEAT_GAP_MS, rule.repeatGapMs)
                putExtra(EXTRA_IS_TEST, isTest)
            }
        }

        fun startPlayback(context: Context, rule: SoundRule, isTest: Boolean = false) {
            ContextCompat.startForegroundService(context, createPlayIntent(context, rule, isTest))
        }

        fun stopPlayback(context: Context) {
            val stopIntent = Intent(context, SoundPlaybackService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(stopIntent)
        }
    }
}
