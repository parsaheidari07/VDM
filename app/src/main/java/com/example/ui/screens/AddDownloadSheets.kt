package com.example.ui.screens

import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.UserAgentPresets
import com.example.engine.UrlProbeResult
import com.example.ui.PendingDownloadDraft
import com.example.ui.VdmViewModel
import com.example.ui.components.MonochromePillTag
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.MonoMetricMedium
import com.example.ui.theme.MonoMetricSmall
import com.example.ui.theme.PureWhite
import com.example.ui.theme.StrongBorder
import com.example.ui.theme.SurfaceBase
import com.example.ui.theme.SurfaceHigh
import com.example.ui.theme.SurfaceLow
import com.example.util.FormatUtils
import com.example.util.ParsedTorrentInfo
import com.example.util.TorrentParser
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddDownloadSheet(
    draft: PendingDownloadDraft,
    viewModel: VdmViewModel,
    onDismiss: () -> Unit,
    onOpenTorrentWithMagnet: (String) -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val siteProfiles by viewModel.siteProfiles.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var url by remember(draft) { mutableStateOf(draft.url) }
    var fileName by remember(draft) { mutableStateOf(draft.fileName) }
    var folderOverride by remember { mutableStateOf("") }
    var threads by remember { mutableFloatStateOf(settings.defaultThreadCount.toFloat()) }
    var scheduled by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(draft.referer.isNotBlank() || draft.cookies.isNotBlank()) }
    var referer by remember(draft) { mutableStateOf(draft.referer) }
    var cookies by remember(draft) { mutableStateOf(draft.cookies) }
    var userAgent by remember(draft) { mutableStateOf(draft.userAgent.ifBlank { settings.defaultUserAgent }) }
    var authUser by remember { mutableStateOf("") }
    var authPass by remember { mutableStateOf("") }
    var perFileSpeedLimit by remember { mutableStateOf("0") }

    var probing by remember { mutableStateOf(false) }
    var probeResult by remember { mutableStateOf<UrlProbeResult?>(null) }

    fun triggerProbe(targetUrl: String) {
        val clean = targetUrl.trim()
        if (clean.startsWith("magnet:?", true)) {
            onDismiss()
            onOpenTorrentWithMagnet(clean)
            return
        }
        if (!clean.startsWith("http://", true) && !clean.startsWith("https://", true)) return
        // Apply matching Site Profile automatically
        val matchedProfile = siteProfiles.firstOrNull { p ->
            p.domainPattern.isNotBlank() && clean.contains(p.domainPattern, ignoreCase = true)
        }
        if (matchedProfile != null) {
            if (matchedProfile.userAgent.isNotBlank()) userAgent = matchedProfile.userAgent
            if (matchedProfile.customCookies.isNotBlank() && cookies.isBlank()) cookies = matchedProfile.customCookies
            if (matchedProfile.defaultFolder.isNotBlank()) folderOverride = matchedProfile.defaultFolder
            threads = matchedProfile.defaultThreads.toFloat().coerceIn(1f, 16f)
        }
        probing = true
        scope.launch {
            val authHeader = if (authUser.isNotBlank()) {
                val encoded = Base64.encodeToString("$authUser:$authPass".toByteArray(), Base64.NO_WRAP)
                "Basic $encoded"
            } else ""
            val res = viewModel.probeDownloadUrl(
                url = clean,
                userAgent = userAgent,
                referer = referer,
                cookies = cookies,
                basicAuthHeader = authHeader
            )
            probeResult = res
            if (fileName.isBlank() || fileName.startsWith("vdm_file_")) {
                fileName = res.fileName
            }
            probing = false
        }
    }

    LaunchedEffect(draft.url) {
        if (draft.url.isNotBlank()) triggerProbe(draft.url)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceBase,
        contentColor = PureWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("New Download", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                if (probing) {
                    CircularProgressIndicator(
                        color = PureWhite,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("Download URL(s) (HTTP / HTTPS / M3U8 / Magnet)") },
                maxLines = 4,
                trailingIcon = {
                    TextButton(onClick = { triggerProbe(url) }) {
                        Text("PROBE", style = MonoMetricSmall, color = PureWhite)
                    }
                },
                colors = vdmTextFieldColors(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_url_input")
            )

            val pastedUrls = remember(url) { FormatUtils.extractUrlsFromText(url) }
            if (pastedUrls.size > 1) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(AmoledBlack)
                        .border(1.dp, PureWhite, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "${pastedUrls.size} separate links detected — will queue one by one",
                        style = MonoMetricSmall,
                        color = PureWhite
                    )
                }
            }

            // Live Probe Telemetry Strip
            probeResult?.let { pr ->
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(AmoledBlack)
                        .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MonochromePillTag(text = FormatUtils.formatBytes(pr.totalBytes))
                    MonochromePillTag(text = if (pr.supportsResume) "RESUMABLE" else "SINGLE STREAM")
                    if (pr.isHlsStream) MonochromePillTag(text = "HLS M3U8", inverted = true)
                    if (pr.error != null) {
                        Text(pr.error, style = MonoMetricSmall, color = InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = fileName,
                onValueChange = { fileName = it },
                label = { Text("File Name") },
                placeholder = { Text("Auto-detected from URL", color = InkMuted) },
                singleLine = true,
                colors = vdmTextFieldColors(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_filename_input")
            )

            Spacer(Modifier.height(14.dp))

            // Thread Count Slider (1–16)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Parallel Threads (Parts)", style = MaterialTheme.typography.bodyMedium, color = PureWhite)
                Text("${threads.toInt()} parts", style = MonoMetricMedium, color = PureWhite)
            }
            Slider(
                value = threads,
                onValueChange = { threads = it },
                valueRange = 1f..16f,
                steps = 14,
                colors = SliderDefaults.colors(
                    thumbColor = PureWhite,
                    activeTrackColor = PureWhite,
                    inactiveTrackColor = HairlineBorder
                )
            )

            // Schedule Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Schedule, null, tint = PureWhite, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Queue for Scheduler Window", style = MaterialTheme.typography.bodyMedium, color = PureWhite)
                }
                Switch(
                    checked = scheduled,
                    onCheckedChange = { scheduled = it },
                    colors = vdmSwitchColors()
                )
            }

            // Collapsible Advanced Headers / Auth / Folder / Limit
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAdvanced = !showAdvanced }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Advanced (Headers, Cookies, Auth, Folder)", style = MaterialTheme.typography.labelLarge, color = InkSecondary)
                Icon(
                    if (showAdvanced) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = "Toggle advanced options",
                    tint = InkSecondary
                )
            }

            AnimatedVisibility(visible = showAdvanced) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = folderOverride,
                        onValueChange = { folderOverride = it },
                        label = { Text("Subfolder Override (blank = Smart Sort)") },
                        singleLine = true,
                        colors = vdmTextFieldColors(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = referer,
                        onValueChange = { referer = it },
                        label = { Text("HTTP Referer") },
                        singleLine = true,
                        colors = vdmTextFieldColors(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = cookies,
                        onValueChange = { cookies = it },
                        label = { Text("Cookies") },
                        singleLine = true,
                        colors = vdmTextFieldColors(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = userAgent,
                        onValueChange = { userAgent = it },
                        label = { Text("User-Agent") },
                        singleLine = true,
                        colors = vdmTextFieldColors(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UserAgentPresets.allPresets.take(3).forEach { (label, ua) ->
                            Text(
                                text = label,
                                style = MonoMetricSmall,
                                color = PureWhite,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .border(1.dp, HairlineBorder, RoundedCornerShape(6.dp))
                                    .clickable { userAgent = ua }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = authUser,
                            onValueChange = { authUser = it },
                            label = { Text("Auth User") },
                            singleLine = true,
                            colors = vdmTextFieldColors(),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = authPass,
                            onValueChange = { authPass = it },
                            label = { Text("Password") },
                            singleLine = true,
                            colors = vdmTextFieldColors(),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = perFileSpeedLimit,
                        onValueChange = { perFileSpeedLimit = it.filter { c -> c.isDigit() } },
                        label = { Text("Per-File Speed Limit (KB/s, 0 = Unlimited)") },
                        singleLine = true,
                        colors = vdmTextFieldColors(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            val canSubmit = pastedUrls.isNotEmpty()
            fun submit(startNow: Boolean) {
                if (pastedUrls.size > 1) {
                    val httpLinks = pastedUrls.filterNot { it.startsWith("magnet:?", ignoreCase = true) }
                    if (httpLinks.isNotEmpty()) {
                        viewModel.enqueueBatchUrls(
                            urls = httpLinks,
                            startImmediately = startNow && !scheduled,
                            scheduled = scheduled
                        )
                    }
                    onDismiss()
                    return
                }

                val cleanUrl = pastedUrls.firstOrNull() ?: url.trim()
                if (cleanUrl.startsWith("magnet:?", ignoreCase = true)) {
                    onDismiss()
                    onOpenTorrentWithMagnet(cleanUrl)
                    return
                }
                val resolvedName = fileName.ifBlank {
                    probeResult?.fileName ?: FormatUtils.inferFileNameFromUrl(cleanUrl)
                }
                val authHeader = if (authUser.isNotBlank()) {
                    val encoded = Base64.encodeToString("$authUser:$authPass".toByteArray(), Base64.NO_WRAP)
                    "Basic $encoded"
                } else ""
                viewModel.enqueueDownload(
                    url = cleanUrl,
                    fileName = resolvedName,
                    mimeType = probeResult?.mimeType ?: FormatUtils.guessMimeType(resolvedName),
                    totalBytes = probeResult?.totalBytes ?: -1L,
                    supportsResume = probeResult?.supportsResume ?: true,
                    isHlsStream = probeResult?.isHlsStream ?: resolvedName.endsWith(".m3u8", true),
                    threadCount = threads.toInt(),
                    folderOverride = folderOverride.trim(),
                    userAgent = userAgent.trim(),
                    referer = referer.trim(),
                    cookies = cookies.trim(),
                    basicAuthHeader = authHeader,
                    speedLimitKbps = perFileSpeedLimit.toIntOrNull() ?: 0,
                    startImmediately = startNow,
                    scheduled = scheduled
                )
                onDismiss()
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { submit(startNow = false) },
                    enabled = canSubmit,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                    border = BorderStroke(1.dp, StrongBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("add_paused_button")
                ) {
                    Text(if (pastedUrls.size > 1) "Add ${pastedUrls.size} Paused" else "Add Paused")
                }
                Button(
                    onClick = { submit(startNow = true) },
                    enabled = canSubmit,
                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = AmoledBlack),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("start_download_button")
                ) {
                    Text(
                        when {
                            pastedUrls.size > 1 && scheduled -> "Schedule ${pastedUrls.size}"
                            pastedUrls.size > 1 -> "Add All (${pastedUrls.size})"
                            scheduled -> "Schedule"
                            else -> "Download"
                        }
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchImportSheet(
    viewModel: VdmViewModel,
    initialText: String = "",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var rawText by remember(initialText) { mutableStateOf(initialText) }
    var scheduled by remember { mutableStateOf(false) }

    val txtPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                if (!content.isNullOrBlank()) rawText = content
            }
        }
    }

    val expanded = remember(rawText) { FormatUtils.expandBatchUrls(rawText) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceBase,
        contentColor = PureWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Batch URL Import", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                OutlinedButton(
                    onClick = { txtPicker.launch(arrayOf("text/plain", "*/*")) },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                    border = BorderStroke(1.dp, StrongBorder),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Outlined.FileOpen, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Load .txt")
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = "Paste one URL per line, or use numeric wildcards like https://host.com/part_[01-10].zip",
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary
            )

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = rawText,
                onValueChange = { rawText = it },
                placeholder = { Text("https://example.com/file_[01-05].zip", color = InkMuted) },
                minLines = 5,
                maxLines = 8,
                colors = vdmTextFieldColors(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("batch_urls_input")
            )

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${expanded.size} valid URL(s) detected", style = MonoMetricSmall, color = PureWhite)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Schedule", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                    Spacer(Modifier.width(6.dp))
                    Switch(checked = scheduled, onCheckedChange = { scheduled = it }, colors = vdmSwitchColors())
                }
            }

            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    viewModel.enqueueBatchUrls(expanded, startImmediately = !scheduled, scheduled = scheduled)
                    onDismiss()
                },
                enabled = expanded.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = AmoledBlack),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("batch_enqueue_button")
            ) {
                Text("Queue ${expanded.size} Download(s)")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TorrentInspectorSheet(
    initialMagnet: String = "",
    viewModel: VdmViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var magnetInput by remember(initialMagnet) { mutableStateOf(initialMagnet) }
    var parsed by remember(initialMagnet) {
        mutableStateOf(if (initialMagnet.isNotBlank()) TorrentParser.parseMagnetUri(initialMagnet) else null)
    }
    var fileFilter by remember { mutableStateOf("") }
    var selectedPaths by remember(parsed) {
        mutableStateOf(parsed?.files?.map { it.path }?.toSet() ?: emptySet())
    }

    val torrentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            viewModel.parseTorrentUri(context, uri) { result ->
                parsed = result
                selectedPaths = result?.files?.map { it.path }?.toSet() ?: emptySet()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceBase,
        contentColor = PureWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Torrent & Magnet Loader", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                OutlinedButton(
                    onClick = { torrentPicker.launch(arrayOf("application/x-bittorrent", "*/*")) },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                    border = BorderStroke(1.dp, StrongBorder),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Outlined.FileOpen, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open .torrent")
                }
            }

            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = magnetInput,
                onValueChange = { magnetInput = it },
                label = { Text("Paste magnet:? URI") },
                singleLine = true,
                trailingIcon = {
                    TextButton(onClick = {
                        val p = TorrentParser.parseMagnetUri(magnetInput.trim())
                        parsed = p
                        selectedPaths = p?.files?.map { it.path }?.toSet() ?: emptySet()
                    }) {
                        Text("PARSE", style = MonoMetricSmall, color = PureWhite)
                    }
                },
                colors = vdmTextFieldColors(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            parsed?.let { info ->
                Spacer(Modifier.height(14.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AmoledBlack)
                        .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(info.name, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                    Text("INFO-HASH: ${info.infoHash}", style = MonoMetricSmall, color = InkSecondary)
                    Text(
                        "SIZE: ${FormatUtils.formatBytes(info.totalBytes)} · TRACKERS: ${info.trackers.size} · WEBSEEDS: ${info.webSeeds.size}",
                        style = MonoMetricSmall,
                        color = InkSecondary
                    )
                    if (info.webSeeds.isEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Peer-only swarm detected (no HTTP WebSeed url-list/ws). Metadata and file tree are ready for inspection; direct HTTP transfer requires a WebSeed mirror.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted
                        )
                    }
                }

                if (info.files.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = fileFilter,
                        onValueChange = { fileFilter = it },
                        placeholder = { Text("Search files inside torrent...", color = InkMuted) },
                        leadingIcon = { Icon(Icons.Outlined.Search, null, tint = InkSecondary) },
                        singleLine = true,
                        colors = vdmTextFieldColors(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    val visibleFiles = info.files.filter {
                        fileFilter.isBlank() || it.path.contains(fileFilter, true)
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                        items(visibleFiles, key = { it.path }) { entry ->
                            val checked = entry.path in selectedPaths
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedPaths = if (checked) selectedPaths - entry.path else selectedPaths + entry.path
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selectedPaths = if (it) selectedPaths + entry.path else selectedPaths - entry.path
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = PureWhite,
                                        checkmarkColor = AmoledBlack,
                                        uncheckedColor = StrongBorder
                                    )
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.path, style = MaterialTheme.typography.bodySmall, color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(FormatUtils.formatBytes(entry.sizeBytes), style = MonoMetricSmall, color = InkMuted)
                                }
                            }
                            HorizontalDivider(color = HairlineBorder)
                        }
                    }

                    val downloadable = info.files.filter { it.path in selectedPaths && !it.webSeedUrl.isNullOrBlank() }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            viewModel.enqueueBatchUrls(
                                urls = downloadable.mapNotNull { it.webSeedUrl },
                                startImmediately = true,
                                scheduled = false
                            )
                            onDismiss()
                        },
                        enabled = downloadable.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = AmoledBlack),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(
                            if (downloadable.isNotEmpty()) "Download ${downloadable.size} WebSeed File(s)"
                            else "No HTTP WebSeeds Available"
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun vdmTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = PureWhite,
    unfocusedBorderColor = HairlineBorder,
    focusedLabelColor = PureWhite,
    unfocusedLabelColor = InkSecondary,
    focusedTextColor = PureWhite,
    unfocusedTextColor = PureWhite,
    cursorColor = PureWhite,
    focusedContainerColor = SurfaceLow,
    unfocusedContainerColor = SurfaceLow
)

@Composable
fun vdmSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = AmoledBlack,
    checkedTrackColor = PureWhite,
    uncheckedThumbColor = InkSecondary,
    uncheckedTrackColor = SurfaceHigh,
    uncheckedBorderColor = StrongBorder
)
