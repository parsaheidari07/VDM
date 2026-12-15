package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.SmartSortRuleEntity
import com.example.data.local.UserAgentPresets
import com.example.engine.StorageExporter
import com.example.ui.VdmViewModel
import com.example.ui.components.MonochromeHairlineCard
import com.example.ui.components.MonochromePillTag
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.MonoMetricMedium
import com.example.ui.theme.MonoMetricSmall
import com.example.ui.theme.PureWhite
import com.example.ui.theme.StrongBorder
import com.example.ui.theme.SurfaceBase
import com.example.ui.theme.SurfaceLow

@Composable
fun SettingsScreen(
    viewModel: VdmViewModel
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val smartRules by viewModel.smartSortRules.collectAsStateWithLifecycle()

    var hasAllFilesAccess by remember { mutableStateOf(StorageExporter.hasAllFilesAccess(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAllFilesAccess = StorageExporter.hasAllFilesAccess(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showRuleDialog by remember { mutableStateOf(false) }
    var showProxyDialog by remember { mutableStateOf(false) }
    var showUserAgentDialog by remember { mutableStateOf(false) }

    // SAF SD Card / External Folder Picker (Zero storage permissions required)
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val label = DocumentFile.fromTreeUri(context, uri)?.name ?: "Custom Folder"
            viewModel.updateSettings {
                it.copy(customStorageTreeUri = uri.toString(), customStorageLabel = "SAF: $label")
            }
            viewModel.postMessage("Storage root set to $label")
        }
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.exportBackupToUri(context, uri)
    }

    val backupImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importBackupFromUri(context, uri)
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.postMessage(if (granted) "Notifications enabled" else "Notifications denied")
    }

    Scaffold(containerColor = AmoledBlack) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(AmoledBlack),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text("Settings", style = MaterialTheme.typography.headlineMedium, color = PureWhite)
                Text("Engine, network, smart sorting, automation & backup", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
            }

            // 1. Downloading Core
            item {
                SectionHeaderLabel("Downloading Core")
                MonochromeHairlineCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsSliderRow(
                            title = "Simultaneous Downloads",
                            valueText = "${settings.maxConcurrentDownloads} files",
                            value = settings.maxConcurrentDownloads.toFloat(),
                            range = 1f..5f,
                            steps = 3,
                            onChange = { v -> viewModel.updateSettings { it.copy(maxConcurrentDownloads = v.toInt()) } }
                        )
                        HorizontalDivider(color = HairlineBorder)
                        SettingsSliderRow(
                            title = "Default Parallel Threads",
                            valueText = "${settings.defaultThreadCount} parts",
                            value = settings.defaultThreadCount.toFloat(),
                            range = 1f..16f,
                            steps = 14,
                            onChange = { v -> viewModel.updateSettings { it.copy(defaultThreadCount = v.toInt()) } }
                        )
                        HorizontalDivider(color = HairlineBorder)
                        SettingsSliderRow(
                            title = "Stream Buffer Size",
                            valueText = "${settings.bufferSizeKb} KB",
                            value = settings.bufferSizeKb.toFloat(),
                            range = 16f..512f,
                            steps = 15,
                            onChange = { v -> viewModel.updateSettings { it.copy(bufferSizeKb = v.toInt()) } }
                        )
                        HorizontalDivider(color = HairlineBorder)
                        SettingsSliderRow(
                            title = "Auto-Retry Attempts",
                            valueText = "${settings.maxRetries} retries",
                            value = settings.maxRetries.toFloat(),
                            range = 0f..15f,
                            steps = 14,
                            onChange = { v -> viewModel.updateSettings { it.copy(maxRetries = v.toInt()) } }
                        )
                        HorizontalDivider(color = HairlineBorder)
                        SettingsToggleRow(
                            title = "Turbo Mode",
                            subtitle = "Max 16 parts & lift speed caps for peak throughput",
                            checked = settings.turboModeEnabled,
                            onCheckedChange = { c -> viewModel.updateSettings { it.copy(turboModeEnabled = c) } }
                        )
                        SettingsToggleRow(
                            title = "Pre-Allocate Empty File",
                            subtitle = "Reserve full disk space upfront for faster segmented writes",
                            checked = settings.preAllocateFile,
                            onCheckedChange = { c -> viewModel.updateSettings { it.copy(preAllocateFile = c) } }
                        )
                    }
                }
            }

            // 2. Network & Proxy
            item {
                SectionHeaderLabel("Network & Headers")
                MonochromeHairlineCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SettingsToggleRow(
                            title = "Wi-Fi Only Mode",
                            subtitle = "Pause downloads automatically on cellular data",
                            checked = settings.wifiOnlyMode,
                            onCheckedChange = { c -> viewModel.updateSettings { it.copy(wifiOnlyMode = c) } }
                        )
                        SettingsToggleRow(
                            title = "Pause on Metered Networks",
                            subtitle = "Protect limited hotspots and metered connections",
                            checked = settings.pauseOnMetered,
                            onCheckedChange = { c -> viewModel.updateSettings { it.copy(pauseOnMetered = c) } }
                        )
                        SettingsToggleRow(
                            title = "Auto-Resume on Wi-Fi Reconnect",
                            subtitle = "Automatically resume paused transfers when Wi-Fi returns",
                            checked = settings.autoResumeOnWifi,
                            onCheckedChange = { c -> viewModel.updateSettings { it.copy(autoResumeOnWifi = c) } }
                        )
                        HorizontalDivider(color = HairlineBorder)
                        SettingsClickRow(
                            title = "Default User-Agent",
                            subtitle = UserAgentPresets.allPresets.firstOrNull { it.second == settings.defaultUserAgent }?.first ?: "Custom",
                            onClick = { showUserAgentDialog = true }
                        )
                        SettingsClickRow(
                            title = "HTTP Proxy",
                            subtitle = if (settings.proxyEnabled && settings.proxyHost.isNotBlank()) "${settings.proxyHost}:${settings.proxyPort}" else "Disabled",
                            onClick = { showProxyDialog = true }
                        )
                    }
                }
            }

            // 3. Storage, All Files Access & SD Card (SAF)
            item {
                SectionHeaderLabel("Storage & All Files Access")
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
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("Manage All Files", style = MaterialTheme.typography.titleSmall, color = PureWhite)
                                    MonochromePillTag(
                                        text = if (hasAllFilesAccess) "GRANTED" else "OFF",
                                        inverted = hasAllFilesAccess
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "Required to delete downloaded files directly from inside VDM and write straight to Downloads/VDM.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkMuted
                                )
                            }
                            OutlinedButton(
                                onClick = { StorageExporter.openAllFilesAccessSettings(context) },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (hasAllFilesAccess) AmoledBlack else PureWhite,
                                    contentColor = if (hasAllFilesAccess) PureWhite else AmoledBlack
                                ),
                                border = BorderStroke(1.dp, if (hasAllFilesAccess) StrongBorder else PureWhite),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("settings_all_files_button")
                            ) {
                                Text(if (hasAllFilesAccess) "Manage" else "Allow")
                            }
                        }
                        HorizontalDivider(color = HairlineBorder)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Destination Root", style = MaterialTheme.typography.titleSmall, color = PureWhite)
                                Text(settings.customStorageLabel, style = MonoMetricSmall, color = InkSecondary)
                            }
                            OutlinedButton(
                                onClick = { folderPicker.launch(null) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                                border = BorderStroke(1.dp, StrongBorder),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("pick_saf_folder_button")
                            ) {
                                Icon(Icons.Outlined.FolderOpen, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Choose")
                            }
                        }
                        if (settings.customStorageTreeUri.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    viewModel.updateSettings {
                                        it.copy(customStorageTreeUri = "", customStorageLabel = "Public Downloads/VDM")
                                    }
                                }
                            ) {
                                Text("Reset to Public Downloads/VDM", style = MonoMetricSmall, color = InkSecondary)
                            }
                        }
                        SettingsToggleRow(
                            title = "Export to Public Downloads",
                            subtitle = "Save finished files to Downloads/VDM/<Category>",
                            checked = settings.exportToPublicDownloads,
                            onCheckedChange = { c -> viewModel.updateSettings { it.copy(exportToPublicDownloads = c) } }
                        )
                    }
                }
            }

            // 4. Smart Folder Sorting Rules
            item {
                SectionHeaderLabel("Smart Folder Sorting") {
                    Row {
                        TextButton(onClick = { viewModel.resetSmartSortRules() }) {
                            Text("Reset", style = MonoMetricSmall, color = InkSecondary)
                        }
                        TextButton(onClick = { showRuleDialog = true }) {
                            Icon(Icons.Outlined.Add, null, tint = PureWhite, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("Rule", style = MonoMetricSmall, color = PureWhite)
                        }
                    }
                }
                MonochromeHairlineCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SettingsToggleRow(
                            title = "Auto-Sort by File Extension",
                            subtitle = "Route videos, music, archives, docs, and images into subfolders",
                            checked = settings.smartSortingEnabled,
                            onCheckedChange = { c -> viewModel.updateSettings { it.copy(smartSortingEnabled = c) } }
                        )
                        if (settings.smartSortingEnabled) {
                            HorizontalDivider(color = HairlineBorder)
                            smartRules.forEach { rule ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${rule.categoryName} → /${rule.folderName}", style = MaterialTheme.typography.titleSmall, color = PureWhite)
                                        Text(rule.extensionsCsv, style = MonoMetricSmall, color = InkMuted)
                                    }
                                    Switch(
                                        checked = rule.enabled,
                                        onCheckedChange = { viewModel.saveSmartSortRule(rule.copy(enabled = it)) },
                                        colors = vdmSwitchColors()
                                    )
                                    IconButton(onClick = { viewModel.deleteSmartSortRule(rule) }) {
                                        Icon(Icons.Outlined.DeleteOutline, "Delete rule", tint = InkMuted, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. Automation, Battery & Alerts
            item {
                SectionHeaderLabel("Automation & Alerts")
                MonochromeHairlineCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SettingsToggleRow(
                            title = "Clipboard Link Interception",
                            subtitle = "Show 1-tap capture bar when copying HTTP/Magnet links",
                            checked = settings.clipboardAutoDetect,
                            onCheckedChange = { c -> viewModel.updateSettings { it.copy(clipboardAutoDetect = c) } }
                        )
                        SettingsToggleRow(
                            title = "Pause on Low Battery",
                            subtitle = "Stop active threads below battery threshold when unplugged",
                            checked = settings.pauseOnLowBattery,
                            onCheckedChange = { c -> viewModel.updateSettings { it.copy(pauseOnLowBattery = c) } }
                        )
                        if (settings.pauseOnLowBattery) {
                            SettingsSliderRow(
                                title = "Battery Cutoff Level",
                                valueText = "${settings.lowBatteryThreshold}%",
                                value = settings.lowBatteryThreshold.toFloat(),
                                range = 5f..50f,
                                steps = 8,
                                onChange = { v -> viewModel.updateSettings { it.copy(lowBatteryThreshold = v.toInt()) } }
                            )
                        }
                        SettingsToggleRow(
                            title = "Auto-Resume on Boot",
                            subtitle = "Resume queued tasks automatically after device restart",
                            checked = settings.autoStartOnBoot,
                            onCheckedChange = { c -> viewModel.updateSettings { it.copy(autoStartOnBoot = c) } }
                        )
                        SettingsToggleRow(
                            title = "Completion Sound",
                            subtitle = "Play notification chime when downloads finish",
                            checked = settings.soundOnComplete,
                            onCheckedChange = { c -> viewModel.updateSettings { it.copy(soundOnComplete = c) } }
                        )
                        SettingsToggleRow(
                            title = "Completion Vibration",
                            subtitle = "Tactile haptic pulse when transfers finish",
                            checked = settings.vibrateOnComplete,
                            onCheckedChange = { c -> viewModel.updateSettings { it.copy(vibrateOnComplete = c) } }
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            HorizontalDivider(color = HairlineBorder)
                            OutlinedButton(
                                onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                                border = BorderStroke(1.dp, HairlineBorder),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Outlined.Notifications, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Grant Notification Permission")
                            }
                        }
                    }
                }
            }

            // 6. Backup & Restore
            item {
                SectionHeaderLabel("Backup & Restore")
                MonochromeHairlineCard {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { backupExportLauncher.launch("vdm_backup.json") },
                            colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = AmoledBlack),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).testTag("export_backup_button")
                        ) {
                            Icon(Icons.Outlined.Backup, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export JSON")
                        }
                        OutlinedButton(
                            onClick = { backupImportLauncher.launch(arrayOf("application/json", "*/*")) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                            border = BorderStroke(1.dp, StrongBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).testTag("import_backup_button")
                        ) {
                            Icon(Icons.Outlined.Restore, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restore")
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    // Add Smart Sort Rule Dialog
    if (showRuleDialog) {
        var cat by remember { mutableStateOf("") }
        var folder by remember { mutableStateOf("") }
        var exts by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRuleDialog = false },
            containerColor = SurfaceBase,
            titleContentColor = PureWhite,
            title = { Text("Add Smart Sort Rule") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = cat, onValueChange = { cat = it }, label = { Text("Category Name") }, singleLine = true, colors = vdmTextFieldColors())
                    OutlinedTextField(value = folder, onValueChange = { folder = it }, label = { Text("Folder Name") }, singleLine = true, colors = vdmTextFieldColors())
                    OutlinedTextField(value = exts, onValueChange = { exts = it }, label = { Text("Extensions (comma-separated)") }, placeholder = { Text("iso,img,bin") }, singleLine = true, colors = vdmTextFieldColors())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveSmartSortRule(
                            SmartSortRuleEntity(
                                categoryName = cat.trim(),
                                folderName = folder.trim().ifBlank { cat.trim() },
                                extensionsCsv = exts.trim()
                            )
                        )
                        showRuleDialog = false
                    },
                    enabled = cat.isNotBlank() && exts.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = AmoledBlack)
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showRuleDialog = false }) { Text("Cancel", color = InkSecondary) }
            }
        )
    }

    // User-Agent Preset Picker Dialog
    if (showUserAgentDialog) {
        AlertDialog(
            onDismissRequest = { showUserAgentDialog = false },
            containerColor = SurfaceBase,
            titleContentColor = PureWhite,
            title = { Text("Default User-Agent") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    UserAgentPresets.allPresets.forEach { (name, ua) ->
                        val selected = settings.defaultUserAgent == ua
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) PureWhite else SurfaceLow)
                                .border(1.dp, if (selected) PureWhite else HairlineBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    viewModel.updateSettings { it.copy(defaultUserAgent = ua) }
                                    showUserAgentDialog = false
                                }
                                .padding(10.dp)
                        ) {
                            Text(name, style = MaterialTheme.typography.titleSmall, color = if (selected) AmoledBlack else PureWhite)
                            Text(ua, style = MonoMetricSmall, color = if (selected) AmoledBlack.copy(alpha = 0.7f) else InkMuted, maxLines = 1)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showUserAgentDialog = false }) { Text("Close", color = PureWhite) }
            }
        )
    }

    // HTTP Proxy Dialog
    if (showProxyDialog) {
        var enabled by remember { mutableStateOf(settings.proxyEnabled) }
        var host by remember { mutableStateOf(settings.proxyHost) }
        var port by remember { mutableStateOf(settings.proxyPort.toString()) }
        AlertDialog(
            onDismissRequest = { showProxyDialog = false },
            containerColor = SurfaceBase,
            titleContentColor = PureWhite,
            title = { Text("HTTP Proxy") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingsToggleRow("Enable HTTP Proxy", "Route download threads through proxy", enabled) { enabled = it }
                    OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Proxy Host / IP") }, singleLine = true, colors = vdmTextFieldColors())
                    OutlinedTextField(value = port, onValueChange = { port = it.filter { c -> c.isDigit() } }, label = { Text("Port") }, singleLine = true, colors = vdmTextFieldColors())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateSettings {
                            it.copy(
                                proxyEnabled = enabled,
                                proxyHost = host.trim(),
                                proxyPort = port.toIntOrNull() ?: 8080
                            )
                        }
                        showProxyDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = AmoledBlack)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showProxyDialog = false }) { Text("Cancel", color = InkSecondary) }
            }
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = PureWhite)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = InkMuted)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, colors = vdmSwitchColors())
    }
}

@Composable
private fun SettingsSliderRow(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = PureWhite)
            Text(valueText, style = MonoMetricMedium, color = PureWhite)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = PureWhite,
                activeTrackColor = PureWhite,
                inactiveTrackColor = HairlineBorder
            )
        )
    }
}

@Composable
private fun SettingsClickRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = PureWhite)
            Text(subtitle, style = MonoMetricSmall, color = InkSecondary)
        }
        Text("EDIT", style = MonoMetricSmall, color = PureWhite)
    }
}
