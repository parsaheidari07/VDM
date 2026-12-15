package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.DownloadStatus
import com.example.data.local.ScheduleWindowEntity
import com.example.ui.VdmViewModel
import com.example.ui.components.MonochromeHairlineCard
import com.example.ui.components.MonochromePillTag
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.MonoMetricLarge
import com.example.ui.theme.MonoMetricMedium
import com.example.ui.theme.MonoMetricSmall
import com.example.ui.theme.PureWhite
import com.example.ui.theme.StrongBorder
import com.example.ui.theme.SurfaceBase
import com.example.ui.theme.SurfaceHigh
import com.example.ui.theme.SurfaceLow
import com.example.util.FormatUtils
import java.util.Locale

@Composable
fun SchedulerScreen(
    viewModel: VdmViewModel
) {
    val schedules by viewModel.schedules.collectAsStateWithLifecycle()
    val allTasks by viewModel.allTasks.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val scheduledTasks = remember(allTasks) {
        allTasks.filter { it.status == DownloadStatus.SCHEDULED }
    }

    var editingSchedule by remember { mutableStateOf<ScheduleWindowEntity?>(null) }

    Scaffold(containerColor = AmoledBlack) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(AmoledBlack),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Scheduler", style = MaterialTheme.typography.headlineMedium, color = PureWhite)
                        Text("Off-peak automation & queue timers", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                    }
                    OutlinedButton(
                        onClick = {
                            editingSchedule = ScheduleWindowEntity(
                                label = "Custom Window",
                                enabled = true,
                                startHour = 1,
                                startMinute = 0,
                                stopHour = 6,
                                stopMinute = 0
                            )
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                        border = BorderStroke(1.dp, StrongBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("add_schedule_button")
                    ) {
                        Icon(Icons.Outlined.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New")
                    }
                }
            }

            item {
                SectionHeaderLabel("Active Automation Guards")
                MonochromeHairlineCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GuardSummaryRow("Wi-Fi Only Transfers", if (settings.wifiOnlyMode) "ACTIVE" else "OFF")
                        GuardSummaryRow("Auto-Resume on Wi-Fi", if (settings.autoResumeOnWifi) "ACTIVE" else "OFF")
                        GuardSummaryRow(
                            "Low Battery Protection",
                            if (settings.pauseOnLowBattery) "PAUSE ≤ ${settings.lowBatteryThreshold}%" else "OFF"
                        )
                        GuardSummaryRow("Auto-Start on Boot", if (settings.autoStartOnBoot) "ACTIVE" else "OFF")
                    }
                }
            }

            item {
                SectionHeaderLabel("Time Windows (${schedules.size})")
            }

            items(schedules, key = { it.id }) { window ->
                MonochromeHairlineCard(
                    elevated = window.enabled,
                    activeBorder = window.enabled,
                    modifier = Modifier.clickable { editingSchedule = window }
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(window.label, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "%02d:%02d  →  %02d:%02d",
                                        window.startHour, window.startMinute, window.stopHour, window.stopMinute
                                    ),
                                    style = MonoMetricLarge,
                                    color = PureWhite
                                )
                            }
                            Switch(
                                checked = window.enabled,
                                onCheckedChange = { viewModel.saveSchedule(window.copy(enabled = it)) },
                                colors = vdmSwitchColors()
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                MonochromePillTag(text = FormatUtils.formatDaysMask(window.daysBitmask))
                                if (window.wifiOnly) MonochromePillTag(text = "WI-FI ONLY")
                                if (window.stopAtEnd) MonochromePillTag(text = "AUTO-STOP")
                            }
                            if (schedules.size > 1) {
                                IconButton(onClick = { viewModel.deleteSchedule(window) }) {
                                    Icon(Icons.Outlined.DeleteOutline, "Delete schedule", tint = InkSecondary)
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionHeaderLabel("Scheduled Queue (${scheduledTasks.size})")
            }

            if (scheduledTasks.isEmpty()) {
                item {
                    MonochromeHairlineCard {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Schedule, null, tint = InkMuted, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "No tasks waiting for a schedule window. Enable 'Queue for Scheduler Window' when adding a download.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary
                            )
                        }
                    }
                }
            } else {
                items(scheduledTasks, key = { it.id }) { task ->
                    MonochromeHairlineCard {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(task.fileName, style = MaterialTheme.typography.titleSmall, color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(FormatUtils.formatBytes(task.totalBytes), style = MonoMetricSmall, color = InkSecondary)
                            }
                            OutlinedButton(
                                onClick = { viewModel.engine.startTask(task.id) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                                border = BorderStroke(1.dp, StrongBorder),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Outlined.PlayArrow, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Run Now")
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(64.dp)) }
        }
    }

    editingSchedule?.let { current ->
        ScheduleEditorDialog(
            initial = current,
            onDismiss = { editingSchedule = null },
            onSave = { updated ->
                viewModel.saveSchedule(updated)
                editingSchedule = null
            }
        )
    }
}

@Composable
private fun GuardSummaryRow(label: String, status: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        Text(status, style = MonoMetricSmall, color = if (status == "OFF") InkMuted else PureWhite)
    }
}

@Composable
private fun ScheduleEditorDialog(
    initial: ScheduleWindowEntity,
    onDismiss: () -> Unit,
    onSave: (ScheduleWindowEntity) -> Unit
) {
    var label by remember { mutableStateOf(initial.label) }
    var startHour by remember { mutableIntStateOf(initial.startHour) }
    var startMinute by remember { mutableIntStateOf(initial.startMinute) }
    var stopHour by remember { mutableIntStateOf(initial.stopHour) }
    var stopMinute by remember { mutableIntStateOf(initial.stopMinute) }
    var daysMask by remember { mutableIntStateOf(initial.daysBitmask) }
    var wifiOnly by remember { mutableStateOf(initial.wifiOnly) }
    var stopAtEnd by remember { mutableStateOf(initial.stopAtEnd) }

    val dayLabels = listOf("M", "T", "W", "T", "F", "S", "S")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceBase,
        titleContentColor = PureWhite,
        title = { Text("Configure Time Window") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label") },
                    singleLine = true,
                    colors = vdmTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                TimeStepperRow(
                    title = "Start Time",
                    hour = startHour,
                    minute = startMinute,
                    onHourChange = { startHour = (it + 24) % 24 },
                    onMinuteChange = { startMinute = (it + 60) % 60 }
                )

                TimeStepperRow(
                    title = "Stop Time",
                    hour = stopHour,
                    minute = stopMinute,
                    onHourChange = { stopHour = (it + 24) % 24 },
                    onMinuteChange = { stopMinute = (it + 60) % 60 }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    dayLabels.forEachIndexed { idx, letter ->
                        val bit = 1 shl idx
                        val active = (daysMask and bit) != 0
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) PureWhite else SurfaceLow)
                                .border(1.dp, if (active) PureWhite else HairlineBorder, RoundedCornerShape(8.dp))
                                .clickable {
                                    daysMask = if (active) daysMask and bit.inv() else daysMask or bit
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(letter, style = MonoMetricSmall, color = if (active) AmoledBlack else InkMuted)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Wi-Fi Only", style = MaterialTheme.typography.bodyMedium, color = PureWhite)
                    Switch(checked = wifiOnly, onCheckedChange = { wifiOnly = it }, colors = vdmSwitchColors())
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pause When Window Ends", style = MaterialTheme.typography.bodyMedium, color = PureWhite)
                    Switch(checked = stopAtEnd, onCheckedChange = { stopAtEnd = it }, colors = vdmSwitchColors())
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            label = label.ifBlank { "Window" },
                            startHour = startHour,
                            startMinute = startMinute,
                            stopHour = stopHour,
                            stopMinute = stopMinute,
                            daysBitmask = daysMask.takeIf { it != 0 } ?: 127,
                            wifiOnly = wifiOnly,
                            stopAtEnd = stopAtEnd
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = AmoledBlack)
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = InkSecondary) }
        }
    )
}

@Composable
private fun TimeStepperRow(
    title: String,
    hour: Int,
    minute: Int,
    onHourChange: (Int) -> Unit,
    onMinuteChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(AmoledBlack)
            .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            StepPill("-1h") { onHourChange(hour - 1) }
            Text(String.format(Locale.US, "%02d:%02d", hour, minute), style = MonoMetricMedium, color = PureWhite, modifier = Modifier.padding(horizontal = 6.dp))
            StepPill("+1h") { onHourChange(hour + 1) }
            StepPill("+15m") { onMinuteChange(minute + 15) }
        }
    }
}

@Composable
private fun StepPill(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(SurfaceHigh)
            .border(1.dp, HairlineBorder, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp)
    ) {
        Text(text, style = MonoMetricSmall, color = PureWhite)
    }
}
