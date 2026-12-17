package com.example.soundscheduler.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.example.soundscheduler.data.RuleRepository
import com.example.soundscheduler.scheduler.AlarmScheduler
import com.example.soundscheduler.scheduler.NextTriggerCalculator
import com.example.soundscheduler.service.NotificationHelper
import com.example.soundscheduler.service.SoundPlaybackService

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_TRIGGER_RULE) return

        val appContext = context.applicationContext
        RuleRepository.ensureInitialized(appContext)

        val ruleId = intent.getIntExtra(AlarmScheduler.EXTRA_RULE_ID, -1)
        if (ruleId < 0) return

        val rule = RuleRepository.getRuleById(appContext, ruleId) ?: return
        if (!rule.enabled) return

        val pm = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "SoundScheduler::AlarmTriggerWakeLock"
        ).apply {
            setReferenceCounted(false)
            acquire(10_000L)
        }

        val now = System.currentTimeMillis()
        val newCycles = rule.completedCycles + 1
        val nextTrigger = NextTriggerCalculator.computeNextAfterFire(rule, newCycles, now)

        val updatedRule = if (nextTrigger != null) {
            rule.copy(
                completedCycles = newCycles,
                nextTriggerMillis = nextTrigger
            )
        } else {
            rule.copy(
                enabled = false,
                completedCycles = newCycles,
                nextTriggerMillis = 0L
            )
        }

        RuleRepository.upsertRule(appContext, updatedRule)
        if (updatedRule.enabled) {
            AlarmScheduler.schedule(appContext, updatedRule)
        } else {
            AlarmScheduler.cancel(appContext, updatedRule.id)
        }

        try {
            SoundPlaybackService.startPlayback(appContext, rule, isTest = false)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Система заблокировала запуск звука в фоне"
            RuleRepository.addLog(appContext, rule.title, msg, isError = true)
            NotificationHelper.showFallbackAlert(appContext, rule.title, msg)
            if (wakeLock.isHeld) wakeLock.release()
        }
    }

    companion object {
        const val ACTION_TRIGGER_RULE = "com.example.soundscheduler.action.TRIGGER_RULE"
    }
}
