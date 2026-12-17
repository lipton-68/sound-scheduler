package com.example.soundscheduler.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.soundscheduler.model.AudioChannel
import com.example.soundscheduler.model.IntervalUnit
import com.example.soundscheduler.model.RepeatMode
import com.example.soundscheduler.model.SoundRule
import com.example.soundscheduler.model.SoundType
import com.example.soundscheduler.service.SoundPlaybackService
import com.example.soundscheduler.ui.theme.SurfaceVariantDark
import com.example.soundscheduler.ui.theme.TealSecondary
import com.example.soundscheduler.ui.theme.TextSecondary
import java.time.LocalTime
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RuleEditorSheet(
    existingRule: SoundRule?,
    onDismiss: () -> Unit,
    onSave: (SoundRule) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val initialTime = remember {
        LocalTime.now().plusMinutes(1)
    }

    var title by remember { mutableStateOf(existingRule?.title ?: "Напоминание") }
    var hour by remember { mutableIntStateOf(existingRule?.hour ?: initialTime.hour) }
    var minute by remember { mutableIntStateOf(existingRule?.minute ?: initialTime.minute) }
    var second by remember { mutableIntStateOf(existingRule?.second ?: 0) }

    var soundType by remember { mutableStateOf(existingRule?.soundType ?: SoundType.SYNTH_CHIME) }
    var customUri by remember { mutableStateOf(existingRule?.customUri) }
    var customName by remember { mutableStateOf(existingRule?.customName) }
    var volume by remember { mutableFloatStateOf(existingRule?.volume ?: 0.9f) }
    var audioChannel by remember { mutableStateOf(existingRule?.audioChannel ?: AudioChannel.ALARM) }

    var repeatCountText by remember { mutableStateOf((existingRule?.repeatCount ?: 3).toString()) }
    var repeatGapText by remember {
        val sec = (existingRule?.repeatGapMs ?: 1_000L) / 1_000.0
        mutableStateOf(if (sec % 1.0 == 0.0) sec.toInt().toString() else "%.1f".format(sec))
    }

    var repeatMode by remember { mutableStateOf(existingRule?.repeatMode ?: RepeatMode.ONCE) }
    var intervalValueText by remember { mutableStateOf((existingRule?.intervalValue ?: 15).toString()) }
    var intervalUnit by remember { mutableStateOf(existingRule?.intervalUnit ?: IntervalUnit.MINUTES) }
    var daysOfWeek by remember { mutableStateOf(existingRule?.daysOfWeek ?: setOf(1, 2, 3, 4, 5)) }
    var maxCyclesText by remember { mutableStateOf((existingRule?.maxCycles ?: 0).toString()) }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
            }
            customUri = uri.toString()
            customName = queryDisplayName(context, uri) ?: "Аудиофайл"
            soundType = SoundType.CUSTOM_URI
        }
    }

    fun applyQuickOffset(secondsToAdd: Long) {
        val t = LocalTime.now().plusSeconds(secondsToAdd)
        hour = t.hour
        minute = t.minute
        second = t.second
    }

    fun buildCurrentRule(id: Int): SoundRule {
        val repeatCount = repeatCountText.toIntOrNull()?.coerceIn(1, 100) ?: 1
        val gapSec = repeatGapText.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 60.0) ?: 1.0
        val rawInterval = intervalValueText.toIntOrNull()?.coerceAtLeast(1) ?: 15
        val safeInterval = if (intervalUnit == IntervalUnit.SECONDS) rawInterval.coerceAtLeast(5) else rawInterval
        val maxCycles = maxCyclesText.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val resolvedSound = if (soundType == SoundType.CUSTOM_URI && customUri.isNullOrBlank()) {
            SoundType.SYNTH_CHIME
        } else {
            soundType
        }

        return SoundRule(
            id = id,
            title = title.trim().ifEmpty { "Звуковой сигнал" },
            enabled = true,
            hour = hour.coerceIn(0, 23),
            minute = minute.coerceIn(0, 59),
            second = second.coerceIn(0, 59),
            soundType = resolvedSound,
            customUri = customUri,
            customName = customName,
            volume = volume.coerceIn(0f, 1f),
            audioChannel = audioChannel,
            repeatCount = repeatCount,
            repeatGapMs = (gapSec * 1_000.0).roundToInt().toLong(),
            repeatMode = repeatMode,
            intervalValue = safeInterval,
            intervalUnit = intervalUnit,
            daysOfWeek = if (daysOfWeek.isEmpty() && repeatMode == RepeatMode.WEEKLY) setOf(1) else daysOfWeek,
            maxCycles = maxCycles,
            completedCycles = 0,
            nextTriggerMillis = 0L
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (existingRule == null) "Новое расписание" else "Редактирование",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Название") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Время срабатывания
            SectionTitle("Время запуска (ЧЧ:ММ:СС)")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TimeStepper(
                    label = "Час",
                    value = hour,
                    max = 23,
                    onChange = { hour = it },
                    modifier = Modifier.weight(1f)
                )
                TimeStepper(
                    label = "Мин",
                    value = minute,
                    max = 59,
                    onChange = { minute = it },
                    modifier = Modifier.weight(1f)
                )
                TimeStepper(
                    label = "Сек",
                    value = second,
                    max = 59,
                    onChange = { second = it },
                    modifier = Modifier.weight(1f)
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    "+10 сек" to 10L,
                    "+1 мин" to 60L,
                    "+5 мин" to 300L,
                    "+15 мин" to 900L,
                    "+30 мин" to 1_800L
                ).forEach { (label, offset) ->
                    FilterChip(
                        selected = false,
                        onClick = { applyQuickOffset(offset) },
                        label = { Text(label) }
                    )
                }
            }

            HorizontalDivider(color = SurfaceVariantDark)

            // Выбор звука
            SectionTitle("Звук сигнала")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SoundType.entries.filter { it != SoundType.CUSTOM_URI }.forEach { item ->
                    FilterChip(
                        selected = soundType == item,
                        onClick = { soundType = item },
                        label = { Text(item.displayName) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (soundType == SoundType.CUSTOM_URI && !customName.isNullOrBlank()) {
                            customName!!
                        } else {
                            "Свой аудиофайл"
                        },
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = {
                        val preview = buildCurrentRule(id = 0)
                        SoundPlaybackService.startPlayback(context, preview, isTest = true)
                    }
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Тест")
                }
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Громкость", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${(volume * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TealSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Slider(
                    value = volume,
                    onValueChange = { volume = it },
                    valueRange = 0.05f..1f
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AudioChannel.entries.forEach { channel ->
                    FilterChip(
                        selected = audioChannel == channel,
                        onClick = { audioChannel = channel },
                        label = {
                            Text(
                                if (channel == AudioChannel.ALARM) {
                                    "Канал: Будильник"
                                } else {
                                    "Канал: Медиа"
                                }
                            )
                        }
                    )
                }
            }

            HorizontalDivider(color = SurfaceVariantDark)

            // Повторы за один запуск
            SectionTitle("Повторы за одно срабатывание")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = repeatCountText,
                    onValueChange = { repeatCountText = it.filter(Char::isDigit).take(3) },
                    label = { Text("Сколько раз (1–100)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = repeatGapText,
                    onValueChange = { raw ->
                        repeatGapText = raw.filter { it.isDigit() || it == '.' || it == ',' }.take(5)
                    },
                    label = { Text("Пауза, сек (0–60)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = SurfaceVariantDark)

            // Цикл повторов
            SectionTitle("Цикл повторов")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RepeatMode.entries.forEach { mode ->
                    FilterChip(
                        selected = repeatMode == mode,
                        onClick = { repeatMode = mode },
                        label = { Text(mode.displayName) }
                    )
                }
            }

            when (repeatMode) {
                RepeatMode.INTERVAL -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = intervalValueText,
                            onValueChange = { intervalValueText = it.filter(Char::isDigit).take(4) },
                            label = {
                                Text(
                                    if (intervalUnit == IntervalUnit.SECONDS) "Интервал (мин. 5)" else "Интервал"
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IntervalUnit.entries.forEach { unit ->
                                FilterChip(
                                    selected = intervalUnit == unit,
                                    onClick = { intervalUnit = unit },
                                    label = { Text(unit.shortLabel) }
                                )
                            }
                        }
                    }
                }

                RepeatMode.WEEKLY -> {
                    val days = listOf(
                        1 to "Пн", 2 to "Вт", 3 to "Ср", 4 to "Чт",
                        5 to "Пт", 6 to "Сб", 7 to "Вс"
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        days.forEach { (value, label) ->
                            val selected = value in daysOfWeek
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    daysOfWeek = if (selected) {
                                        daysOfWeek - value
                                    } else {
                                        daysOfWeek + value
                                    }
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                RepeatMode.ONCE -> Unit
            }

            if (repeatMode != RepeatMode.ONCE) {
                OutlinedTextField(
                    value = maxCyclesText,
                    onValueChange = { maxCyclesText = it.filter(Char::isDigit).take(3) },
                    label = { Text("Лимит циклов (0 = бесконечно)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Отмена")
                }
                Button(
                    onClick = {
                        val ruleId = existingRule?.id ?: -1
                        onSave(buildCurrentRule(ruleId))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Сохранить")
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = TextSecondary,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun TimeStepper(
    label: String,
    value: Int,
    max: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SurfaceVariantDark,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 6.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                IconButton(
                    onClick = { onChange(if (value <= 0) max else value - 1) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Уменьшить", modifier = Modifier.size(16.dp))
                }
                Text(
                    text = "%02d".format(value),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = { onChange(if (value >= max) 0 else value + 1) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Увеличить", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    } catch (_: Exception) {
        null
    }
}
