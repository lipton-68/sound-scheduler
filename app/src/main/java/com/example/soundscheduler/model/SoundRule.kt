package com.example.soundscheduler.model

enum class SoundType(val displayName: String, val isSystem: Boolean = false) {
    SYNTH_CHIME("Мягкий звон"),
    SYNTH_BEEP("Классический бип"),
    SYNTH_ALARM("Тревожный сигнал"),
    SYNTH_DOUBLE("Двойной тон"),
    SYNTH_PULSE("Импульс"),
    SYSTEM_ALARM("Системный будильник", isSystem = true),
    SYSTEM_NOTIFICATION("Системное уведомление", isSystem = true),
    SYSTEM_RINGTONE("Системный рингтон", isSystem = true),
    CUSTOM_URI("Свой аудиофайл")
}

enum class RepeatMode(val displayName: String) {
    ONCE("Однократно"),
    INTERVAL("Интервал"),
    WEEKLY("Дни недели")
}

enum class IntervalUnit(val displayName: String, val shortLabel: String, val millis: Long) {
    SECONDS("Секунды", "сек", 1_000L),
    MINUTES("Минуты", "мин", 60_000L),
    HOURS("Часы", "ч", 3_600_000L)
}

enum class AudioChannel(val displayName: String) {
    ALARM("Будильник"),
    MEDIA("Медиа")
}

data class SoundRule(
    val id: Int,
    val title: String,
    val enabled: Boolean = true,
    val hour: Int = 9,
    val minute: Int = 0,
    val second: Int = 0,
    val soundType: SoundType = SoundType.SYNTH_CHIME,
    val customUri: String? = null,
    val customName: String? = null,
    val volume: Float = 0.9f,
    val audioChannel: AudioChannel = AudioChannel.ALARM,
    val repeatCount: Int = 1,
    val repeatGapMs: Long = 1_000L,
    val repeatMode: RepeatMode = RepeatMode.ONCE,
    val intervalValue: Int = 15,
    val intervalUnit: IntervalUnit = IntervalUnit.MINUTES,
    /** ISO day values: 1 = Пн, 2 = Вт, 3 = Ср, 4 = Чт, 5 = Пт, 6 = Сб, 7 = Вс */
    val daysOfWeek: Set<Int> = setOf(1, 2, 3, 4, 5),
    /** 0 = без ограничения циклов */
    val maxCycles: Int = 0,
    val completedCycles: Int = 0,
    val nextTriggerMillis: Long = 0L
) {
    fun intervalMs(): Long {
        val raw = intervalValue.coerceAtLeast(1) * intervalUnit.millis
        return if (intervalUnit == IntervalUnit.SECONDS) raw.coerceAtLeast(5_000L) else raw
    }

    fun formattedTime(): String = "%02d:%02d:%02d".format(hour, minute, second)

    fun effectiveSoundLabel(): String {
        return if (soundType == SoundType.CUSTOM_URI && !customName.isNullOrBlank()) {
            customName
        } else {
            soundType.displayName
        }
    }

    fun cycleSummary(): String = when (repeatMode) {
        RepeatMode.ONCE -> "Однократно"
        RepeatMode.INTERVAL -> {
            val safeValue = if (intervalUnit == IntervalUnit.SECONDS) intervalValue.coerceAtLeast(5) else intervalValue.coerceAtLeast(1)
            "Каждые $safeValue ${intervalUnit.shortLabel}"
        }
        RepeatMode.WEEKLY -> {
            val labels = mapOf(1 to "Пн", 2 to "Вт", 3 to "Ср", 4 to "Чт", 5 to "Пт", 6 to "Сб", 7 to "Вс")
            if (daysOfWeek.isEmpty()) {
                "Дни не выбраны"
            } else if (daysOfWeek.size == 7) {
                "Каждый день"
            } else {
                daysOfWeek.sorted().mapNotNull { labels[it] }.joinToString(", ")
            }
        }
    }
}

data class LogEntry(
    val timestampMillis: Long,
    val ruleTitle: String,
    val details: String,
    val isError: Boolean = false
)

data class ActivePlaybackState(
    val ruleId: Int,
    val title: String,
    val currentRepeat: Int,
    val totalRepeats: Int,
    val soundLabel: String
)
