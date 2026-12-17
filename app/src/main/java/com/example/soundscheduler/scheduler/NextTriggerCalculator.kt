package com.example.soundscheduler.scheduler

import com.example.soundscheduler.model.RepeatMode
import com.example.soundscheduler.model.SoundRule
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

object NextTriggerCalculator {

    fun computeInitialTrigger(
        rule: SoundRule,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        val targetTime = LocalTime.of(
            rule.hour.coerceIn(0, 23),
            rule.minute.coerceIn(0, 59),
            rule.second.coerceIn(0, 59)
        )
        val nowZdt = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val today = nowZdt.toLocalDate()

        return when (rule.repeatMode) {
            RepeatMode.ONCE -> {
                val todayCandidate = ZonedDateTime.of(today, targetTime, zoneId).toInstant().toEpochMilli()
                if (todayCandidate > nowMillis + 500L) {
                    todayCandidate
                } else {
                    ZonedDateTime.of(today.plusDays(1), targetTime, zoneId).toInstant().toEpochMilli()
                }
            }

            RepeatMode.INTERVAL -> {
                val intervalMs = rule.intervalMs()
                val baseCandidate = ZonedDateTime.of(today, targetTime, zoneId).toInstant().toEpochMilli()
                if (baseCandidate > nowMillis + 500L) {
                    baseCandidate
                } else {
                    val elapsed = (nowMillis + 500L) - baseCandidate
                    val steps = (elapsed / intervalMs) + 1L
                    baseCandidate + steps * intervalMs
                }
            }

            RepeatMode.WEEKLY -> {
                if (rule.daysOfWeek.isEmpty()) return null
                for (offset in 0L..7L) {
                    val date: LocalDate = today.plusDays(offset)
                    if (date.dayOfWeek.value in rule.daysOfWeek) {
                        val candidate = ZonedDateTime.of(date, targetTime, zoneId).toInstant().toEpochMilli()
                        if (candidate > nowMillis + 500L) {
                            return candidate
                        }
                    }
                }
                null
            }
        }
    }

    fun computeNextAfterFire(
        rule: SoundRule,
        newCompletedCycles: Int,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        if (rule.maxCycles > 0 && newCompletedCycles >= rule.maxCycles) {
            return null
        }

        return when (rule.repeatMode) {
            RepeatMode.ONCE -> null

            RepeatMode.INTERVAL -> {
                val intervalMs = rule.intervalMs()
                val base = if (rule.nextTriggerMillis > 0L) rule.nextTriggerMillis else nowMillis
                if (base + intervalMs > nowMillis + 500L) {
                    base + intervalMs
                } else {
                    val elapsed = (nowMillis + 500L) - base
                    val steps = (elapsed / intervalMs) + 1L
                    base + steps * intervalMs
                }
            }

            RepeatMode.WEEKLY -> {
                computeInitialTrigger(rule, nowMillis + 1_000L, zoneId)
            }
        }
    }

    fun formatCountdown(targetMillis: Long, nowMillis: Long): String {
        val diffSec = ((targetMillis - nowMillis) / 1_000L).coerceAtLeast(0L)
        val days = diffSec / 86_400L
        val hours = (diffSec % 86_400L) / 3_600L
        val minutes = (diffSec % 3_600L) / 60L
        val seconds = diffSec % 60L
        return if (days > 0) {
            "${days}д %02d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d:%02d".format(hours, minutes, seconds)
        }
    }
}
