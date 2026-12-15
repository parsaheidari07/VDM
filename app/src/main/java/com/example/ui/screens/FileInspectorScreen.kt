package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.DownloadStatus
import com.example.data.local.SegmentStatus
import com.example.engine.StorageExporter
import com.example.ui.VdmViewModel
import com.example.ui.components.MonochromeHairlineCard
import com.example.ui.components.MonochromePillTag
import com.example.ui.components.MonochromeProgressBar
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.components.SpeedTelemetryChart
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
import com.example.ui.theme.SurfaceLow
import com.example.util.FormatUtils

@Composable
fun FileInspectorScreen(
    taskId: Long,
    viewModel: VdmViewModel,
    onNavigateBack: (() -> Unit)?
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val task by remember(taskId) { viewModel.observeTask(taskId) }.collectAsStateWithLifecycle(initialValue = null)
    val segments by remember(taskId) { viewModel.observeSegments(taskId) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val logs by remember(taskId) { viewModel.observeLogs(taskId) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val telemetrySnapshot by viewModel.telemetry.collectAsStateWithLifecycle()

    val currentTask = task
    if (currentTask == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AmoledBlack),
            contentAlignment = Alignment.Center
        ) {
            Text("Select a download to inspect", style = MaterialTheme.typography.bodyMedium, color = InkMuted)
        }
        return
    }

    val live = telemetrySnapshot.taskTelemetry[currentTask.id]
    val downloaded = live?.downloadedBytes ?: currentTask.downloadedBytes
    val total = (live?.totalBytes ?: currentTask.totalBytes).takeIf { it > 0L } ?: currentTask.totalBytes
    val progress = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    else if (currentTask.status == DownloadStatus.COMPLETED) 1f else 0f

    var showRefreshUrlDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var expectedHash by remember { mutableStateOf("") }
    var computingHash by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = AmoledBlack
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(AmoledBlack),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Inspector Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onNavigateBack != null) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.testTag("inspector_back_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = PureWhite
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentTask.fileName,
                            style = MaterialTheme.typography.titleLarge,
                            color = PureWhite,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MonochromePillTag(
                                text = currentTask.status.name,
                                inverted = currentTask.status == DownloadStatus.DOWNLOADING || currentTask.status == DownloadStatus.COMPLETED
                            )
                            MonochromePillTag(text = currentTask.category)
                            MonochromePillTag(text = "${currentTask.threadCount}T")
                        }
                    }
                    IconButton(
                        onClick = { showDeleteDialog = true },
                        modifier = Modifier.testTag("inspector_delete_button")
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = PureWhite)
                    }
                }
            }

            // Hero Progress & Primary Action Strip
            item {
                MonochromeHairlineCard(elevated = true) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Text(
                                text = "${(progress * 100).toInt()}%",
                                style = MonoMetricLarge,
                                color = PureWhite
                            )
                            Text(
                                text = if (total > 0L) "${FormatUtils.formatBytes(downloaded)} / ${FormatUtils.formatBytes(total)}"
                                else FormatUtils.formatBytes(downloaded),
                                style = MonoMetricMedium,
                                color = InkSecondary
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        MonochromeProgressBar(
                            progress = progress,
                            paused = currentTask.status == DownloadStatus.PAUSED || currentTask.status == DownloadStatus.FAILED,
                            height = 4.dp
                        )
                        if (currentTask.errorMessage.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "STATUS: ${currentTask.errorMessage}",
                                style = MonoMetricSmall,
                                color = PureWhite
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (currentTask.status != DownloadStatus.COMPLETED) {
                                val running = currentTask.status == DownloadStatus.DOWNLOADING ||
                                    currentTask.status == DownloadStatus.CONNECTING ||
                                    currentTask.status == DownloadStatus.QUEUED
                                Button(
                                    onClick = { viewModel.toggleTaskPlayPause(currentTask) },
                                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = AmoledBlack),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .testTag("inspector_play_pause_button")
                                ) {
                                    Icon(if (running) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (running) "Pause" else "Resume")
                                }
                            } else {
                                val isApk = StorageExporter.isApkPackageFile(currentTask.fileName, currentTask.mimeType)
                                Button(
                                    onClick = {
                                        when (
                                            StorageExporter.openFileExternally(
                                                context, currentTask.localFilePath, currentTask.exportedUri, currentTask.mimeType
                                            )
                                        ) {
                                            StorageExporter.OpenResult.OPENED -> Unit
                                            StorageExporter.OpenResult.NEEDS_INSTALL_PERMISSION -> {
                                                viewModel.postMessage("Allow 'Install unknown apps' for VDM, then tap Install again")
                                            }
                                            StorageExporter.OpenResult.FAILED -> {
                                                viewModel.postMessage(
                                                    if (isApk) "Unable to launch Package Installer for this APK"
                                                    else "No viewer app available for ${currentTask.mimeType}"
                                                )
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = AmoledBlack),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .testTag("inspector_open_file_button")
                                ) {
                                    Icon(
                                        if (isApk) Icons.Outlined.InstallMobile else Icons.Outlined.OpenInNew,
                                        null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isApk) "Install" else "Open")
                                }
                                OutlinedButton(
                                    onClick = {
                                        StorageExporter.shareFile(
                                            context, currentTask.localFilePath, currentTask.exportedUri, currentTask.mimeType
                                        )
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                                    border = BorderStroke(1.dp, StrongBorder),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                ) {
                                    Icon(Icons.Outlined.Share, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Share")
                                }
                            }
                            OutlinedButton(
                                onClick = { viewModel.engine.restartTask(currentTask.id) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                                border = BorderStroke(1.dp, StrongBorder),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(44.dp)
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "Restart", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Live Speed Telemetry Sparkline & Metrics
            item {
                SectionHeaderLabel("Speed Telemetry")
                MonochromeHairlineCard {
                    Column(modifier = Modifier.padding(14.dp)) {
                        SpeedTelemetryChart(samples = live?.speedHistory ?: emptyList())
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MetricTile("CURRENT", FormatUtils.formatSpeed(live?.currentSpeedBytesPerSec ?: 0L))
                            MetricTile("AVERAGE", FormatUtils.formatSpeed(live?.avgSpeedBytesPerSec ?: 0L))
                            MetricTile("PEAK", FormatUtils.formatSpeed(live?.peakSpeedBytesPerSec ?: 0L))
                            MetricTile("ETA", live?.etaText ?: "--:--")
                        }
                    }
                }
            }

            // Per-Thread Segmented Visualizer (1–16 Parts)
            if (segments.isNotEmpty()) {
                item {
                    SectionHeaderLabel("Thread Segments (${segments.size} parts)")
                    MonochromeHairlineCard {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            segments.forEach { seg ->
                                val segTotal = (seg.endByte - seg.startByte + 1L).coerceAtLeast(1L)
                                val currentPos = live?.segmentBytes?.get(seg.partIndex) ?: seg.currentByte
                                val segDone = (currentPos - seg.startByte).coerceIn(0L, segTotal)
                                val segFrac = segDone.toFloat() / segTotal.toFloat()
                                val segSpeed = live?.segmentSpeeds?.get(seg.partIndex) ?: 0L

                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "P${(seg.partIndex + 1).toString().padStart(2, '0')} · ${FormatUtils.formatBytes(segDone)} / ${FormatUtils.formatBytes(segTotal)}",
                                            style = MonoMetricSmall,
                                            color = PureWhite
                                        )
                                        Text(
                                            text = when (seg.status) {
                                                SegmentStatus.DONE -> "DONE"
                                                SegmentStatus.ACTIVE -> FormatUtils.formatSpeed(segSpeed)
                                                SegmentStatus.ERROR -> "ERR"
                                                SegmentStatus.IDLE -> "${(segFrac * 100).toInt()}%"
                                            },
                                            style = MonoMetricSmall,
                                            color = if (seg.status == SegmentStatus.ACTIVE) PureWhite else InkSecondary
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    MonochromeProgressBar(
                                        progress = segFrac,
                                        paused = seg.status != SegmentStatus.ACTIVE && seg.status != SegmentStatus.DONE,
                                        height = 3.dp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Properties, Link Recovery & File Tools
            item {
                SectionHeaderLabel("Properties & Actions")
                MonochromeHairlineCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InspectorPropRow("URL", currentTask.url)
                        InspectorPropRow("Folder", "VDM/${currentTask.folderName}")
                        InspectorPropRow("MIME Type", currentTask.mimeType)
                        InspectorPropRow("Resumable", if (currentTask.supportsResume) "Yes (HTTP Range)" else "No (Single Stream)")
                        InspectorPropRow("Created", FormatUtils.formatDateShort(currentTask.createdAt))
                        if (currentTask.completedAt > 0L) {
                            InspectorPropRow("Completed", FormatUtils.formatDateShort(currentTask.completedAt))
                        }
                        if (currentTask.referer.isNotBlank()) InspectorPropRow("Referer", currentTask.referer)
                        if (currentTask.userAgent.isNotBlank()) InspectorPropRow("User-Agent", currentTask.userAgent)
                        if (currentTask.cookies.isNotBlank()) InspectorPropRow("Cookies", "Attached (${currentTask.cookies.length} chars)")
                        if (currentTask.exportedUri.isNotBlank()) InspectorPropRow("Exported", currentTask.exportedUri)

                        HorizontalDivider(color = HairlineBorder, modifier = Modifier.padding(vertical = 4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showRefreshUrlDialog = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                                border = BorderStroke(1.dp, HairlineBorder),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("refresh_link_button")
                            ) {
                                Icon(Icons.Outlined.Link, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Refresh URL", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { showRenameDialog = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                                border = BorderStroke(1.dp, HairlineBorder),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.DriveFileRenameOutline, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Rename", maxLines = 1)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(currentTask.url))
                                    viewModel.postMessage("URL copied")
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                                border = BorderStroke(1.dp, HairlineBorder),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy URL", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { viewModel.exportTaskManually(context, currentTask) },
                                enabled = currentTask.status == DownloadStatus.COMPLETED,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                                border = BorderStroke(1.dp, HairlineBorder),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.SaveAlt, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export", maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Integrity Checksum Verifier (MD5 / SHA-256)
            item {
                SectionHeaderLabel("Checksum Verification (MD5 / SHA-256)")
                MonochromeHairlineCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Verify downloaded file integrity",
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSecondary
                            )
                            OutlinedButton(
                                onClick = {
                                    computingHash = true
                                    viewModel.computeTaskChecksums(currentTask) { computingHash = false }
                                },
                                enabled = !computingHash && currentTask.status == DownloadStatus.COMPLETED,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                                border = BorderStroke(1.dp, StrongBorder),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("compute_checksum_button")
                            ) {
                                if (computingHash) {
                                    CircularProgressIndicator(color = PureWhite, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                } else {
                                    Icon(Icons.Outlined.Fingerprint, null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Compute")
                            }
                        }

                        if (currentTask.md5Hash.isNotBlank()) {
                            InspectorPropRow("MD5", currentTask.md5Hash)
                            InspectorPropRow("SHA-256", currentTask.sha256Hash)
                            OutlinedTextField(
                                value = expectedHash,
                                onValueChange = { expectedHash = it.trim() },
                                label = { Text("Paste expected MD5 or SHA-256 to compare") },
                                singleLine = true,
                                colors = vdmTextFieldColors(),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (expectedHash.isNotBlank()) {
                                val matched = expectedHash.equals(currentTask.md5Hash, ignoreCase = true) ||
                                    expectedHash.equals(currentTask.sha256Hash, ignoreCase = true)
                                MonochromePillTag(
                                    text = if (matched) "CHECKSUM VERIFIED · MATCH" else "CHECKSUM MISMATCH",
                                    inverted = matched
                                )
                            }
                        }
                    }
                }
            }

            // Transfer Event Log Console
            item {
                SectionHeaderLabel("Transfer Log (${logs.size})") {
                    if (logs.isNotEmpty()) {
                        TextButton(onClick = { viewModel.clearTaskLogs(currentTask.id) }) {
                            Text("Clear", style = MonoMetricSmall, color = InkSecondary)
                        }
                    }
                }
            }

            if (logs.isEmpty()) {
                item {
                    Text("No transfer events recorded yet.", style = MonoMetricSmall, color = InkMuted)
                }
            } else {
                items(logs.take(40), key = { it.id }) { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(SurfaceLow)
                            .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(FormatUtils.formatTimestamp(entry.timestamp), style = MonoMetricSmall, color = InkMuted)
                        Text("[${entry.level}]", style = MonoMetricSmall, color = PureWhite)
                        Text(entry.message, style = MonoMetricSmall, color = InkSecondary, modifier = Modifier.weight(1f))
                    }
                }
            }

            item { Spacer(Modifier.height(32.dp)) }
        }
    }

    // Refresh Expired URL Dialog
    if (showRefreshUrlDialog) {
        var newUrl by remember { mutableStateOf(currentTask.url) }
        AlertDialog(
            onDismissRequest = { showRefreshUrlDialog = false },
            containerColor = SurfaceBase,
            titleContentColor = PureWhite,
            title = { Text("Refresh Expired Download Link") },
            text = {
                Column {
                    Text(
                        "Replace the URL while preserving all already-downloaded bytes and segment offsets.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = newUrl,
                        onValueChange = { newUrl = it },
                        singleLine = true,
                        colors = vdmTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.refreshExpiredUrl(currentTask.id, newUrl)
                        showRefreshUrlDialog = false
                    },
                    enabled = newUrl.startsWith("http://", true) || newUrl.startsWith("https://", true),
                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = AmoledBlack)
                ) { Text("Update & Resume") }
            },
            dismissButton = {
                TextButton(onClick = { showRefreshUrlDialog = false }) {
                    Text("Cancel", color = InkSecondary)
                }
            }
        )
    }

    // Rename Dialog
    if (showRenameDialog) {
        var newName by remember { mutableStateOf(currentTask.fileName) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = SurfaceBase,
            titleContentColor = PureWhite,
            title = { Text("Rename File") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    colors = vdmTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameTaskFile(currentTask, newName)
                        showRenameDialog = false
                    },
                    enabled = newName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = AmoledBlack)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel", color = InkSecondary)
                }
            }
        )
    }

    // Delete Dialog
    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = SurfaceBase,
            titleContentColor = PureWhite,
            textContentColor = InkSecondary,
            title = { Text("Remove Download?") },
            text = { Text("Delete only the record or also remove ${currentTask.fileName} from storage?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.engine.deleteTasks(listOf(currentTask.id), deleteFiles = true)
                        showDeleteDialog = false
                        onNavigateBack?.invoke()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = AmoledBlack)
                ) { Text("Delete + File") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewModel.engine.deleteTasks(listOf(currentTask.id), deleteFiles = false)
                        showDeleteDialog = false
                        onNavigateBack?.invoke()
                    }
                ) { Text("List Only", color = PureWhite) }
            }
        )
    }
}

@Composable
private fun MetricTile(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = InkMuted)
        Spacer(Modifier.height(2.dp))
        Text(value, style = MonoMetricMedium, color = PureWhite)
    }
}

@Composable
private fun InspectorPropRow(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = InkMuted)
        Text(
            text = value,
            style = MonoMetricSmall,
            color = PureWhite,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
