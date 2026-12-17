package com.example.soundscheduler.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import com.example.soundscheduler.model.AudioChannel
import com.example.soundscheduler.model.SoundType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

object SoundPlayer {
    private const val SAMPLE_RATE = 44_100
    private const val SYSTEM_MAX_MS = 15_000L
    private const val CUSTOM_MAX_MS = 180_000L

    suspend fun playOnce(
        context: Context,
        soundType: SoundType,
        customUri: String?,
        volume: Float,
        audioChannel: AudioChannel
    ) {
        val safeVol = volume.coerceIn(0f, 1f)
        when {
            soundType == SoundType.CUSTOM_URI -> {
                val uri = customUri?.let { Uri.parse(it) }
                    ?: throw IllegalStateException("Аудиофайл не выбран")
                playMediaUri(context, uri, safeVol, audioChannel, CUSTOM_MAX_MS)
            }
            soundType.isSystem -> {
                val type = when (soundType) {
                    SoundType.SYSTEM_ALARM -> RingtoneManager.TYPE_ALARM
                    SoundType.SYSTEM_NOTIFICATION -> RingtoneManager.TYPE_NOTIFICATION
                    else -> RingtoneManager.TYPE_RINGTONE
                }
                val uri = RingtoneManager.getDefaultUri(type)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    ?: return playSynth(SoundType.SYNTH_CHIME, safeVol, audioChannel)
                playMediaUri(context, uri, safeVol, audioChannel, SYSTEM_MAX_MS)
            }
            else -> {
                playSynth(soundType, safeVol, audioChannel)
            }
        }
    }

    private fun buildAudioAttributes(channel: AudioChannel): AudioAttributes {
        val usage = if (channel == AudioChannel.ALARM) {
            AudioAttributes.USAGE_ALARM
        } else {
            AudioAttributes.USAGE_MEDIA
        }
        val contentType = if (channel == AudioChannel.ALARM) {
            AudioAttributes.CONTENT_TYPE_SONIFICATION
        } else {
            AudioAttributes.CONTENT_TYPE_MUSIC
        }
        return AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(contentType)
            .build()
    }

    private suspend fun playMediaUri(
        context: Context,
        uri: Uri,
        volume: Float,
        audioChannel: AudioChannel,
        maxDurationMs: Long
    ) {
        withTimeoutOrNull(maxDurationMs) {
            suspendCancellableCoroutine<Unit> { continuation ->
                val player = MediaPlayer()
                val released = AtomicBoolean(false)

                fun releaseSafely() {
                    if (!released.compareAndSet(false, true)) return
                    try {
                        if (player.isPlaying) {
                            player.stop()
                        }
                    } catch (_: IllegalStateException) {
                    }
                    try {
                        player.release()
                    } catch (_: Exception) {
                    }
                }

                continuation.invokeOnCancellation {
                    releaseSafely()
                }

                try {
                    player.setAudioAttributes(buildAudioAttributes(audioChannel))
                    player.setDataSource(context, uri)
                    player.isLooping = false
                    player.setVolume(volume, volume)
                    player.setOnCompletionListener {
                        releaseSafely()
                        if (continuation.isActive) continuation.resume(Unit)
                    }
                    player.setOnErrorListener { _, _, _ ->
                        releaseSafely()
                        if (continuation.isActive) continuation.resume(Unit)
                        true
                    }
                    player.setOnPreparedListener { mp ->
                        if (continuation.isActive) {
                            mp.start()
                        } else {
                            releaseSafely()
                        }
                    }
                    player.prepareAsync()
                } catch (e: Exception) {
                    releaseSafely()
                    if (continuation.isActive) {
                        continuation.cancel(e)
                    }
                }
            }
        }
    }

    private suspend fun playSynth(
        soundType: SoundType,
        volume: Float,
        audioChannel: AudioChannel
    ) = withContext(Dispatchers.Default) {
        val pcm = synthesizePcm(soundType, volume)
        if (pcm.isEmpty()) return@withContext

        val chunkSize = 1_024
        val minBufBytes = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(chunkSize * 2)

        val track = AudioTrack.Builder()
            .setAudioAttributes(buildAudioAttributes(audioChannel))
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBufBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        try {
            track.play()
            var offset = 0
            while (offset < pcm.size && currentCoroutineContext().isActive) {
                val count = min(chunkSize, pcm.size - offset)
                val written = track.write(pcm, offset, count)
                if (written <= 0) break
                offset += written
            }
            if (currentCoroutineContext().isActive) {
                try {
                    track.stop()
                } catch (_: IllegalStateException) {
                }
            }
        } finally {
            try {
                track.pause()
                track.flush()
            } catch (_: IllegalStateException) {
            }
            track.release()
        }
    }

    private fun synthesizePcm(soundType: SoundType, volume: Float): ShortArray {
        val segments = when (soundType) {
            SoundType.SYNTH_CHIME -> listOf(
                ToneSegment(523.25, 0.35, 0.9, decay = true),
                ToneSegment(659.25, 0.45, 0.85, decay = true),
                ToneSegment(783.99, 0.70, 0.95, decay = true)
            )
            SoundType.SYNTH_BEEP -> listOf(
                ToneSegment(880.0, 0.25, 0.9),
                ToneSegment(0.0, 0.12, 0.0),
                ToneSegment(880.0, 0.25, 0.9)
            )
            SoundType.SYNTH_ALARM -> listOf(
                ToneSegment(1046.5, 0.18, 1.0, squareMix = 0.35),
                ToneSegment(783.99, 0.18, 1.0, squareMix = 0.35),
                ToneSegment(1046.5, 0.18, 1.0, squareMix = 0.35),
                ToneSegment(783.99, 0.18, 1.0, squareMix = 0.35)
            )
            SoundType.SYNTH_DOUBLE -> listOf(
                ToneSegment(587.33, 0.16, 0.95, decay = true),
                ToneSegment(0.0, 0.08, 0.0),
                ToneSegment(880.0, 0.28, 0.95, decay = true)
            )
            SoundType.SYNTH_PULSE -> listOf(
                ToneSegment(440.0, 0.20, 0.85, sweepToHz = 660.0),
                ToneSegment(0.0, 0.08, 0.0),
                ToneSegment(440.0, 0.20, 0.85, sweepToHz = 880.0),
                ToneSegment(0.0, 0.08, 0.0),
                ToneSegment(660.0, 0.35, 0.95, decay = true)
            )
            else -> listOf(ToneSegment(660.0, 0.35, 0.9, decay = true))
        }

        val totalSamples = segments.sumOf { (it.durationSec * SAMPLE_RATE).toInt() }
        val output = ShortArray(totalSamples)
        var cursor = 0
        var phase = 0.0

        for (seg in segments) {
            val count = (seg.durationSec * SAMPLE_RATE).toInt()
            val fadeSamples = min(count / 8, (0.015 * SAMPLE_RATE).toInt()).coerceAtLeast(1)
            for (i in 0 until count) {
                val t = i.toDouble() / count
                val freq = if (seg.sweepToHz != null) {
                    seg.freqHz + (seg.sweepToHz - seg.freqHz) * t
                } else {
                    seg.freqHz
                }
                val sample = if (freq <= 0.0) {
                    0.0
                } else {
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    val sine = sin(phase)
                    val mixed = if (seg.squareMix > 0.0) {
                        val square = if (sine >= 0.0) 1.0 else -1.0
                        sine * (1.0 - seg.squareMix) + square * seg.squareMix
                    } else {
                        sine
                    }
                    val attack = min(1.0, i.toDouble() / fadeSamples)
                    val release = if (seg.decay) {
                        exp(-3.2 * t) * min(1.0, (count - 1 - i).toDouble() / fadeSamples)
                    } else {
                        min(1.0, (count - 1 - i).toDouble() / fadeSamples)
                    }
                    mixed * seg.gain * attack * release * volume
                }
                val clamped = (sample * Short.MAX_VALUE).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                output[cursor++] = clamped.toShort()
            }
        }
        return output
    }

    private data class ToneSegment(
        val freqHz: Double,
        val durationSec: Double,
        val gain: Double,
        val decay: Boolean = false,
        val squareMix: Double = 0.0,
        val sweepToHz: Double? = null
    )
}
