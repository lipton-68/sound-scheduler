package com.example.soundscheduler.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.soundscheduler.MainActivity
import com.example.soundscheduler.data.RuleRepository
import com.example.soundscheduler.model.SoundRule
import com.example.soundscheduler.receiver.AlarmReceiver

object AlarmScheduler {

    const val EXTRA_RULE_ID = "extra_rule_id"

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return alarmManager.canScheduleExactAlarms()
    }

    fun schedule(context: Context, rule: SoundRule) {
        val appContext = context.applicationContext
        cancel(appContext, rule.id)
        if (!rule.enabled || rule.nextTriggerMillis <= 0L) return

        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerIntent = Intent(appContext, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_RULE
            putExtra(EXTRA_RULE_ID, rule.id)
        }
        val operation = PendingIntent.getBroadcast(
            appContext,
            rule.id,
            triggerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (canScheduleExact(appContext)) {
            val showIntent = PendingIntent.getActivity(
                appContext,
                rule.id,
                Intent(appContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            try {
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(rule.nextTriggerMillis, showIntent),
                    operation
                )
            } catch (_: SecurityException) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    rule.nextTriggerMillis,
                    operation
                )
                RuleRepository.addLog(
                    appContext,
                    rule.title,
                    "Нет доступа к точным будильникам: запланировано примерно",
                    isError = true
                )
            }
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                rule.nextTriggerMillis,
                operation
            )
        }
    }

    fun cancel(context: Context, ruleId: Int) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerIntent = Intent(appContext, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_RULE
        }
        val operation = PendingIntent.getBroadcast(
            appContext,
            ruleId,
            triggerIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (operation != null) {
            alarmManager.cancel(operation)
            operation.cancel()
        }
    }

    fun rescheduleAll(context: Context) {
        val appContext = context.applicationContext
        val now = System.currentTimeMillis()
        val rules = RuleRepository.getRulesSnapshot(appContext)
        for (rule in rules) {
            if (!rule.enabled) continue
            val updatedTrigger = if (rule.nextTriggerMillis > now + 500L) {
                rule.nextTriggerMillis
            } else {
                NextTriggerCalculator.computeInitialTrigger(rule, now)
            }
            if (updatedTrigger == null) {
                RuleRepository.upsertRule(appContext, rule.copy(enabled = false, nextTriggerMillis = 0L))
                cancel(appContext, rule.id)
            } else {
                val updated = rule.copy(nextTriggerMillis = updatedTrigger)
                if (updated != rule) {
                    RuleRepository.upsertRule(appContext, updated)
                }
                schedule(appContext, updated)
            }
        }
    }
}
