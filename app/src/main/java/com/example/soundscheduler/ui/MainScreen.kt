package com.example.soundscheduler.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.soundscheduler.data.RuleRepository
import com.example.soundscheduler.model.ActivePlaybackState
import com.example.soundscheduler.model.LogEntry
import com.example.soundscheduler.model.SoundRule
import com.example.soundscheduler.scheduler.AlarmScheduler
import com.example.soundscheduler.scheduler.NextTriggerCalculator
import com.example.soundscheduler.service.SoundPlaybackService
import com.example.soundscheduler.ui.components.RuleEditorSheet
import com.example.soundscheduler.ui.theme.AmberWarning
import com.example.soundscheduler.ui.theme.CoralError
import com.example.soundscheduler.ui.theme.IndigoPrimary
import com.example.soundscheduler.ui.theme.SurfaceVariantDark
import com.example.soundscheduler.ui.theme.TealSecondary
import com.example.soundscheduler.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    canScheduleExact: Boolean,
    hasNotificationPermission: Boolean,
    onRequestExactAlarm: () -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
    val context = LocalContext.current
    val rules by RuleRepository.rules.collectAsState()
    val logs by RuleRepository.logs.collectAsState()
    val activePlayback by RuleRepository.activePlayback.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var editingRule by remember { mutableStateOf<SoundRule?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val clockFormatter = remember { DateTimeFormatter.ofPattern("HH:mm:ss") }
    val clockText = remember(nowMillis) {
        Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault()).format(clockFormatter)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = {
                        editingRule = null
                        showEditor = true
                    },
                    containerColor = IndigoPrimary
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Добавить расписание")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(12.dp))

            // Header with live clock
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Звуковой планировщик",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Точные повторы и циклы в фоне",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceVariantDark
                ) {
                    Text(
                        text = clockText,
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = TealSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Active playback stop banner
            AnimatedVisibility(visible = activePlayback != null) {
                activePlayback?.let { state ->
                    ActivePlaybackBanner(
                        state = state,
                        onStop = { SoundPlaybackService.stopPlayback(context) }
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }

            // Permission cards
            if (!canScheduleExact) {
                PermissionCard(
                    title = "Нужен доступ к точным будильникам",
                    description = "На Android 14+ включите «Будильники и напоминания», чтобы сигналы срабатывали точно по времени.",
                    buttonLabel = "Открыть настройки",
                    onClick = onRequestExactAlarm
                )
                Spacer(Modifier.height(8.dp))
            }

            if (!hasNotificationPermission) {
                PermissionCard(
                    title = "Разрешите уведомления",
                    description = "Уведомление показывает активный сигнал и кнопку «Стоп» при срабатывании в фоне.",
                    buttonLabel = "Разрешить",
                    onClick = onRequestNotificationPermission
                )
                Spacer(Modifier.height(8.dp))
            }

            // Tabs
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.background
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Расписание (${rules.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Журнал (${logs.size})") }
                )
            }

            Spacer(Modifier.height(10.dp))

            if (selectedTab == 0) {
                if (rules.isEmpty()) {
                    EmptyPlaceholder(
                        icon = Icons.Rounded.Alarm,
                        title = "Пока нет ни одного правила",
                        subtitle = "Нажмите «+», чтобы задать время, звук, количество повторов и цикл."
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 96.dp)
                    ) {
                        items(rules, key = { it.id }) { rule ->
                            RuleCard(
                                rule = rule,
                                nowMillis = nowMillis,
                                onToggle = { checked ->
                                    val updated = if (checked) {
                                        val next = NextTriggerCalculator.computeInitialTrigger(rule, System.currentTimeMillis())
                                        rule.copy(
                                            enabled = next != null,
                                            completedCycles = 0,
                                            nextTriggerMillis = next ?: 0L
                                        )
                                    } else {
                                        rule.copy(enabled = false, nextTriggerMillis = 0L)
                                    }
                                    RuleRepository.upsertRule(context, updated)
                                    if (updated.enabled) {
                                        AlarmScheduler.schedule(context, updated)
                                    } else {
                                        AlarmScheduler.cancel(context, updated.id)
                                    }
                                },
                                onTest = {
                                    SoundPlaybackService.startPlayback(context, rule, isTest = true)
                                },
                                onEdit = {
                                    editingRule = rule
                                    showEditor = true
                                },
                                onDelete = {
                                    AlarmScheduler.cancel(context, rule.id)
                                    RuleRepository.deleteRule(context, rule.id)
                                }
                            )
                        }
                    }
                }
            } else {
                if (logs.isEmpty()) {
                    EmptyPlaceholder(
                        icon = Icons.Rounded.Notifications,
                        title = "Журнал пуст",
                        subtitle = "Здесь будут отображаться срабатывания и возможные ошибки."
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { RuleRepository.clearLogs(context) }) {
                            Icon(Icons.Rounded.ClearAll, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Очистить")
                        }
                    }
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(logs) { entry ->
                            LogRow(entry)
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        RuleEditorSheet(
            existingRule = editingRule,
            onDismiss = { showEditor = false },
            onSave = { draft ->
                val resolvedId = if (draft.id > 0) draft.id else RuleRepository.nextRuleId(context)
                val nextTrigger = NextTriggerCalculator.computeInitialTrigger(draft, System.currentTimeMillis())
                val finalRule = draft.copy(
                    id = resolvedId,
                    enabled = nextTrigger != null,
                    completedCycles = 0,
                    nextTriggerMillis = nextTrigger ?: 0L
                )
                RuleRepository.upsertRule(context, finalRule)
                if (finalRule.enabled) {
                    AlarmScheduler.schedule(context, finalRule)
                } else {
                    AlarmScheduler.cancel(context, finalRule.id)
                }
                showEditor = false
            }
        )
    }
}

@Composable
private fun ActivePlaybackBanner(
    state: ActivePlaybackState,
    onStop: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = IndigoPrimary.copy(alpha = 0.22f)),
        border = BorderStroke(1.dp, IndigoPrimary),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = TealSecondary)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = state.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Повтор ${state.currentRepeat}/${state.totalRepeats} · ${state.soundLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onStop,
                colors = ButtonDefaults.buttonColors(containerColor = CoralError),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Стоп")
            }
        }
    }
}

@Composable
private fun PermissionCard(
    title: String,
    description: String,
    buttonLabel: String,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = AmberWarning.copy(alpha = 0.14f)),
        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Warning, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(4.dp))
            Text(description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(containerColor = AmberWarning),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(buttonLabel, color = MaterialTheme.colorScheme.background, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleCard(
    rule: SoundRule,
    nowMillis: Long,
    onToggle: (Boolean) -> Unit,
    onTest: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (rule.enabled) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
            }
        ),
        border = BorderStroke(
            1.dp,
            if (rule.enabled) IndigoPrimary.copy(alpha = 0.4f) else SurfaceVariantDark
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = rule.formattedTime(),
                        style = MaterialTheme.typography.headlineSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = if (rule.enabled) MaterialTheme.colorScheme.onSurface else TextSecondary
                    )
                    Text(
                        text = rule.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = rule.enabled,
                    onCheckedChange = onToggle
                )
            }

            Spacer(Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                InfoPill(rule.effectiveSoundLabel())
                val gapLabel = if (rule.repeatGapMs > 0L) {
                    val sec = rule.repeatGapMs / 1_000.0
                    val formatted = if (sec % 1.0 == 0.0) "${sec.toInt()}с" else "%.1fс".format(sec)
                    "×${rule.repeatCount}, пауза $formatted"
                } else {
                    "×${rule.repeatCount}"
                }
                InfoPill(gapLabel)
                InfoPill(rule.cycleSummary())
                if (rule.maxCycles > 0) {
                    InfoPill("Цикл ${rule.completedCycles}/${rule.maxCycles}")
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (rule.enabled && rule.nextTriggerMillis > 0L) {
                        Icon(
                            Icons.Rounded.Repeat,
                            contentDescription = null,
                            tint = TealSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Через ${NextTriggerCalculator.formatCountdown(rule.nextTriggerMillis, nowMillis)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TealSecondary,
                            fontFamily = FontFamily.Monospace
                        )
                    } else {
                        Text(
                            text = "Отключено",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                    }
                }
                Row {
                    IconButton(onClick = onTest, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Тест", tint = TealSecondary)
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Изменить", tint = TextSecondary)
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Удалить", tint = CoralError)
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoPill(text: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = SurfaceVariantDark
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun LogRow(entry: LogEntry) {
    val formatter = remember { DateTimeFormatter.ofPattern("dd.MM HH:mm:ss") }
    val timeText = remember(entry.timestampMillis) {
        Instant.ofEpochMilli(entry.timestampMillis).atZone(ZoneId.systemDefault()).format(formatter)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 5.dp)
                    .size(8.dp)
                    .background(
                        color = if (entry.isError) CoralError else TealSecondary,
                        shape = RoundedCornerShape(4.dp)
                    )
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = entry.ruleTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = entry.details,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (entry.isError) CoralError else TextSecondary
                )
            }
        }
    }
}

@Composable
private fun EmptyPlaceholder(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = IndigoPrimary.copy(alpha = 0.7f), modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
    }
}
