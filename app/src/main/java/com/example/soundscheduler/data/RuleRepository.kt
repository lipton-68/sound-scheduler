package com.example.soundscheduler.data

import android.content.Context
import android.content.SharedPreferences
import com.example.soundscheduler.model.AudioChannel
import com.example.soundscheduler.model.IntervalUnit
import com.example.soundscheduler.model.LogEntry
import com.example.soundscheduler.model.RepeatMode
import com.example.soundscheduler.model.SoundRule
import com.example.soundscheduler.model.SoundType
import com.example.soundscheduler.model.ActivePlaybackState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

object RuleRepository {
    private const val PREFS_NAME = "sound_scheduler_prefs"
    private const val KEY_RULES = "rules_json"
    private const val KEY_LOGS = "logs_json"
    private const val KEY_NEXT_ID = "next_rule_id"
    private const val MAX_LOGS = 100

    private val lock = Any()

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _rules = MutableStateFlow<List<SoundRule>>(emptyList())
    val rules: StateFlow<List<SoundRule>> = _rules.asStateFlow()

    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    private val _activePlayback = MutableStateFlow<ActivePlaybackState?>(null)
    val activePlayback: StateFlow<ActivePlaybackState?> = _activePlayback.asStateFlow()

    fun ensureInitialized(context: Context) {
        if (prefs != null) return
        synchronized(lock) {
            if (prefs != null) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp
            _rules.value = loadRules(sp)
            _logs.value = loadLogs(sp)
        }
    }

    fun nextRuleId(context: Context): Int {
        ensureInitialized(context)
        synchronized(lock) {
            val sp = requireNotNull(prefs)
            val id = sp.getInt(KEY_NEXT_ID, 1)
            sp.edit().putInt(KEY_NEXT_ID, id + 1).apply()
            return id
        }
    }

    fun getRulesSnapshot(context: Context): List<SoundRule> {
        ensureInitialized(context)
        return _rules.value
    }

    fun getRuleById(context: Context, ruleId: Int): SoundRule? {
        ensureInitialized(context)
        return _rules.value.firstOrNull { it.id == ruleId }
    }

    fun upsertRule(context: Context, rule: SoundRule) {
        ensureInitialized(context)
        synchronized(lock) {
            val current = _rules.value.toMutableList()
            val idx = current.indexOfFirst { it.id == rule.id }
            if (idx >= 0) {
                current[idx] = rule
            } else {
                current.add(rule)
            }
            val sorted = current.sortedWith(
                compareByDescending<SoundRule> { it.enabled }
                    .thenBy { if (it.nextTriggerMillis > 0L) it.nextTriggerMillis else Long.MAX_VALUE }
                    .thenBy { it.hour * 3600 + it.minute * 60 + it.second }
            )
            _rules.value = sorted
            saveRules(requireNotNull(prefs), sorted)
        }
    }

    fun deleteRule(context: Context, ruleId: Int) {
        ensureInitialized(context)
        synchronized(lock) {
            val updated = _rules.value.filterNot { it.id == ruleId }
            _rules.value = updated
            saveRules(requireNotNull(prefs), updated)
        }
    }

    fun addLog(
        context: Context,
        ruleTitle: String,
        details: String,
        isError: Boolean = false,
        timestampMillis: Long = System.currentTimeMillis()
    ) {
        ensureInitialized(context)
        synchronized(lock) {
            val updated = (listOf(LogEntry(timestampMillis, ruleTitle, details, isError)) + _logs.value)
                .take(MAX_LOGS)
            _logs.value = updated
            saveLogs(requireNotNull(prefs), updated)
        }
    }

    fun clearLogs(context: Context) {
        ensureInitialized(context)
        synchronized(lock) {
            _logs.value = emptyList()
            saveLogs(requireNotNull(prefs), emptyList())
        }
    }

    fun setActivePlayback(state: ActivePlaybackState?) {
        _activePlayback.value = state
    }

    private fun saveRules(sp: SharedPreferences, list: List<SoundRule>) {
        val arr = JSONArray()
        for (rule in list) {
            val obj = JSONObject().apply {
                put("id", rule.id)
                put("title", rule.title)
                put("enabled", rule.enabled)
                put("hour", rule.hour)
                put("minute", rule.minute)
                put("second", rule.second)
                put("soundType", rule.soundType.name)
                if (rule.customUri != null) put("customUri", rule.customUri)
                if (rule.customName != null) put("customName", rule.customName)
                put("volume", rule.volume.toDouble())
                put("audioChannel", rule.audioChannel.name)
                put("repeatCount", rule.repeatCount)
                put("repeatGapMs", rule.repeatGapMs)
                put("repeatMode", rule.repeatMode.name)
                put("intervalValue", rule.intervalValue)
                put("intervalUnit", rule.intervalUnit.name)
                val daysArr = JSONArray()
                rule.daysOfWeek.sorted().forEach { daysArr.put(it) }
                put("daysOfWeek", daysArr)
                put("maxCycles", rule.maxCycles)
                put("completedCycles", rule.completedCycles)
                put("nextTriggerMillis", rule.nextTriggerMillis)
            }
            arr.put(obj)
        }
        sp.edit().putString(KEY_RULES, arr.toString()).apply()
    }

    private fun loadRules(sp: SharedPreferences): List<SoundRule> {
        val raw = sp.getString(KEY_RULES, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val daysSet = mutableSetOf<Int>()
                    val daysArr = obj.optJSONArray("daysOfWeek")
                    if (daysArr != null) {
                        for (j in 0 until daysArr.length()) {
                            val d = daysArr.optInt(j, -1)
                            if (d in 1..7) daysSet.add(d)
                        }
                    }
                    add(
                        SoundRule(
                            id = obj.getInt("id"),
                            title = obj.optString("title", "Сигнал"),
                            enabled = obj.optBoolean("enabled", true),
                            hour = obj.optInt("hour", 9).coerceIn(0, 23),
                            minute = obj.optInt("minute", 0).coerceIn(0, 59),
                            second = obj.optInt("second", 0).coerceIn(0, 59),
                            soundType = parseEnum(obj.optString("soundType"), SoundType.SYNTH_CHIME),
                            customUri = obj.optString("customUri").takeIf { it.isNotBlank() },
                            customName = obj.optString("customName").takeIf { it.isNotBlank() },
                            volume = obj.optDouble("volume", 0.9).toFloat().coerceIn(0f, 1f),
                            audioChannel = parseEnum(obj.optString("audioChannel"), AudioChannel.ALARM),
                            repeatCount = obj.optInt("repeatCount", 1).coerceIn(1, 100),
                            repeatGapMs = obj.optLong("repeatGapMs", 1_000L).coerceIn(0L, 60_000L),
                            repeatMode = parseEnum(obj.optString("repeatMode"), RepeatMode.ONCE),
                            intervalValue = obj.optInt("intervalValue", 15).coerceAtLeast(1),
                            intervalUnit = parseEnum(obj.optString("intervalUnit"), IntervalUnit.MINUTES),
                            daysOfWeek = daysSet,
                            maxCycles = obj.optInt("maxCycles", 0).coerceAtLeast(0),
                            completedCycles = obj.optInt("completedCycles", 0).coerceAtLeast(0),
                            nextTriggerMillis = obj.optLong("nextTriggerMillis", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveLogs(sp: SharedPreferences, list: List<LogEntry>) {
        val arr = JSONArray()
        for (entry in list) {
            val obj = JSONObject().apply {
                put("timestampMillis", entry.timestampMillis)
                put("ruleTitle", entry.ruleTitle)
                put("details", entry.details)
                put("isError", entry.isError)
            }
            arr.put(obj)
        }
        sp.edit().putString(KEY_LOGS, arr.toString()).apply()
    }

    private fun loadLogs(sp: SharedPreferences): List<LogEntry> {
        val raw = sp.getString(KEY_LOGS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        LogEntry(
                            timestampMillis = obj.optLong("timestampMillis", 0L),
                            ruleTitle = obj.optString("ruleTitle", "Сигнал"),
                            details = obj.optString("details", ""),
                            isError = obj.optBoolean("isError", false)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private inline fun <reified T : Enum<T>> parseEnum(value: String?, default: T): T {
        if (value.isNullOrBlank()) return default
        return try {
            enumValueOf<T>(value)
        } catch (_: IllegalArgumentException) {
            default
        }
    }
}
