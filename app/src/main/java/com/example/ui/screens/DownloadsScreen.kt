package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.DownloadFilterTab
import com.example.data.local.DownloadStatus
import com.example.data.local.DownloadTaskEntity
import com.example.data.local.SortDirection
import com.example.data.local.SortOption
import com.example.engine.StorageExporter
import com.example.engine.TaskLiveTelemetry
import com.example.ui.PendingDownloadDraft
import com.example.ui.VdmViewModel
import com.example.ui.components.MonochromeEmptyStateArt
import com.example.ui.components.MonochromePillTag
import com.example.ui.components.MonochromeProgressBar
import com.example.ui.components.categoryIcon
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

@Composable
fun DownloadsScreen(
    viewModel: VdmViewModel,
    onOpenInspector: (Long) -> Unit,
    onOpenBatchSheet: (String) -> Unit,
    onOpenTorrentSheet: () -> Unit,
    onOpenBrowser: () -> Unit,
    selectedTaskIdForWide: Long? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val tasks by viewModel.filteredTasks.collectAsStateWithLifecycle()
    val allTasks by viewModel.allTasks.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val clipboardUrls by viewModel.clipboardBannerUrls.collectAsStateWithLifecycle()

    var hasAllFilesAccess by remember { mutableStateOf(StorageExporter.hasAllFilesAccess(context)) }
    var dismissedStoragePrompt by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAllFilesAccess = StorageExporter.hasAllFilesAccess(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showSearch by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showSpeedLimitDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    val selectionMode = filterState.selectedIds.isNotEmpty()
    val categories = remember(allTasks) {
        listOf("All") + allTasks.map { it.category }.distinct().sorted()
    }

    Scaffold(
        containerColor = AmoledBlack,
        floatingActionButton = {
            if (!selectionMode) {
                FloatingActionButton(
                    onClick = { viewModel.openAddSheetWithDraft(PendingDownloadDraft()) },
                    containerColor = PureWhite,
                    contentColor = AmoledBlack,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("add_download_fab")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = stringResource(R.string.cd_add_download)
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(AmoledBlack)
        ) {
            // Minimal Monochrome Header OR Multi-Select Action Bar
            if (selectionMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { viewModel.clearSelection() },
                        modifier = Modifier.testTag("clear_selection_button")
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cd_close), tint = PureWhite)
                    }
                    Text(
                        text = "${filterState.selectedIds.size} selected",
                        style = MaterialTheme.typography.titleMedium,
                        color = PureWhite,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { viewModel.selectAllVisible() }) {
                        Icon(Icons.Outlined.SelectAll, contentDescription = "Select all", tint = PureWhite)
                    }
                    IconButton(onClick = { viewModel.resumeSelected() }) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = "Resume selected", tint = PureWhite)
                    }
                    IconButton(onClick = { viewModel.pauseSelected() }) {
                        Icon(Icons.Outlined.Pause, contentDescription = "Pause selected", tint = PureWhite)
                    }
                    IconButton(onClick = { showDeleteConfirmDialog = true }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete selected", tint = PureWhite)
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "VDM",
                                style = MaterialTheme.typography.headlineMedium,
                                color = PureWhite
                            )
                            if (settings.turboModeEnabled) {
                                Spacer(Modifier.width(8.dp))
                                MonochromePillTag(text = "TURBO", inverted = true)
                            } else if (settings.globalSpeedLimitKbps > 0) {
                                Spacer(Modifier.width(8.dp))
                                MonochromePillTag(text = "${settings.globalSpeedLimitKbps} KB/s")
                            }
                        }
                        if (telemetry.activeTaskCount > 0) {
                            Text(
                                text = "${telemetry.activeTaskCount} active · ${FormatUtils.formatSpeed(telemetry.globalSpeedBytesPerSec)}",
                                style = MonoMetricSmall,
                                color = InkSecondary
                            )
                        }
                    }

                    IconButton(
                        onClick = { viewModel.toggleTurboMode() },
                        modifier = Modifier.testTag("turbo_mode_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Bolt,
                            contentDescription = stringResource(R.string.action_turbo_mode),
                            tint = if (settings.turboModeEnabled) PureWhite else InkMuted
                        )
                    }

                    IconButton(
                        onClick = { showSpeedLimitDialog = true },
                        modifier = Modifier.testTag("speed_limit_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Speed,
                            contentDescription = stringResource(R.string.action_speed_limit),
                            tint = if (settings.globalSpeedLimitKbps > 0 && !settings.turboModeEnabled) PureWhite else InkMuted
                        )
                    }

                    IconButton(
                        onClick = { showSearch = !showSearch },
                        modifier = Modifier.testTag("search_toggle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = stringResource(R.string.cd_search),
                            tint = if (showSearch) PureWhite else InkSecondary
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.testTag("downloads_more_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = stringResource(R.string.cd_more_options),
                                tint = PureWhite
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                            containerColor = SurfaceBase,
                            border = BorderStroke(1.dp, HairlineBorder)
                        ) {
                            DropdownMenuItem(
                                text = { Text("Start All", color = PureWhite) },
                                leadingIcon = { Icon(Icons.Outlined.PlayArrow, null, tint = PureWhite) },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.engine.startAll()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Pause All", color = PureWhite) },
                                leadingIcon = { Icon(Icons.Outlined.Pause, null, tint = PureWhite) },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.engine.pauseAll()
                                }
                            )
                            HorizontalDivider(color = HairlineBorder)
                            DropdownMenuItem(
                                text = { Text("Batch URL Import (.txt / Wildcard)", color = PureWhite) },
                                leadingIcon = { Icon(Icons.Outlined.PlaylistAdd, null, tint = PureWhite) },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenBatchSheet("")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Import .torrent / Magnet", color = PureWhite) },
                                leadingIcon = { Icon(Icons.Outlined.Download, null, tint = PureWhite) },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenTorrentSheet()
                                }
                            )
                            HorizontalDivider(color = HairlineBorder)
                            DropdownMenuItem(
                                text = { Text("Sort Queue...", color = PureWhite) },
                                leadingIcon = { Icon(Icons.Outlined.SwapVert, null, tint = PureWhite) },
                                onClick = {
                                    showOverflowMenu = false
                                    showSortMenu = true
                                }
                            )
                        }

                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                            containerColor = SurfaceBase,
                            border = BorderStroke(1.dp, HairlineBorder)
                        ) {
                            SortOption.entries.forEach { option ->
                                val selected = filterState.sortOption == option
                                val label = when (option) {
                                    SortOption.DATE_ADDED -> "Date Added"
                                    SortOption.NAME -> "File Name"
                                    SortOption.SIZE -> "File Size"
                                    SortOption.STATUS -> "Status"
                                    SortOption.QUEUE_ORDER -> "Queue Priority"
                                }
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (selected) "$label (${filterState.sortDirection.name})" else label,
                                            color = if (selected) PureWhite else InkSecondary
                                        )
                                    },
                                    onClick = {
                                        val nextDir = if (selected && filterState.sortDirection == SortDirection.DESC) {
                                            SortDirection.ASC
                                        } else {
                                            SortDirection.DESC
                                        }
                                        viewModel.setSort(option, nextDir)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Expandable Search Input
            AnimatedVisibility(visible = showSearch) {
                OutlinedTextField(
                    value = filterState.searchQuery,
                    onValueChange = { viewModel.setSearchQuery(it) },
                    placeholder = { Text("Filter by filename or URL...", color = InkMuted) },
                    singleLine = true,
                    trailingIcon = {
                        if (filterState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                Icon(Icons.Outlined.Close, stringResource(R.string.cd_clear_search), tint = PureWhite)
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PureWhite,
                        unfocusedBorderColor = HairlineBorder,
                        focusedTextColor = PureWhite,
                        unfocusedTextColor = PureWhite,
                        cursorColor = PureWhite,
                        focusedContainerColor = SurfaceLow,
                        unfocusedContainerColor = SurfaceLow
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("downloads_search_input")
                )
            }

            // Guard Banner (Wi-Fi Only / Low Battery / Offline)
            AnimatedVisibility(visible = telemetry.guardBanner.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceBase)
                        .border(1.dp, StrongBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = telemetry.guardBanner,
                        style = MonoMetricSmall,
                        color = PureWhite,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // All Files Access Permission Banner (MANAGE_EXTERNAL_STORAGE)
            AnimatedVisibility(visible = !hasAllFilesAccess && !dismissedStoragePrompt) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceBase)
                        .border(1.dp, StrongBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("all_files_permission_banner"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Allow All Files Access", style = MaterialTheme.typography.labelMedium, color = PureWhite)
                        Text(
                            "Grant permission to save directly to Downloads/VDM and delete files from inside VDM.",
                            style = MonoMetricSmall,
                            color = InkSecondary
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { StorageExporter.openAllFilesAccessSettings(context) },
                        colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = AmoledBlack),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("grant_all_files_banner_button")
                    ) {
                        Text("Allow", style = MonoMetricSmall)
                    }
                    IconButton(onClick = { dismissedStoragePrompt = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.Close, stringResource(R.string.cd_close), tint = InkMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // Clipboard Auto-Detect Pill (Single OR Multi-Link Batch!)
            AnimatedVisibility(visible = clipboardUrls.isNotEmpty()) {
                if (clipboardUrls.size == 1) {
                    val singleUrl = clipboardUrls.first()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceBase)
                            .border(1.dp, PureWhite, RoundedCornerShape(12.dp))
                            .clickable {
                                viewModel.openAddSheetWithDraft(PendingDownloadDraft(url = singleUrl))
                                viewModel.dismissClipboardBanner()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("clipboard_capture_banner"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.ContentPaste, null, tint = PureWhite, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Link detected in clipboard", style = MaterialTheme.typography.labelMedium, color = PureWhite)
                            Text(singleUrl, style = MonoMetricSmall, color = InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { viewModel.dismissClipboardBanner() }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Outlined.Close, stringResource(R.string.cd_close), tint = InkSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                } else if (clipboardUrls.size > 1) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceBase)
                            .border(1.dp, PureWhite, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("clipboard_multi_capture_banner")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.ContentPaste, null, tint = PureWhite, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${clipboardUrls.size} separate links detected in clipboard",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PureWhite
                                )
                                Text(
                                    clipboardUrls.take(2).joinToString(" · ") { FormatUtils.inferFileNameFromUrl(it) },
                                    style = MonoMetricSmall,
                                    color = InkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { viewModel.dismissClipboardBanner() }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Outlined.Close, stringResource(R.string.cd_close), tint = InkSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { viewModel.enqueueAllClipboardUrls(startImmediately = true) },
                                colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = AmoledBlack),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .testTag("clipboard_add_all_button")
                            ) {
                                Text("Add All (${clipboardUrls.size})", style = MonoMetricSmall)
                            }
                            OutlinedButton(
                                onClick = {
                                    val joined = clipboardUrls.joinToString("\n")
                                    viewModel.dismissClipboardBanner()
                                    onOpenBatchSheet(joined)
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                                border = BorderStroke(1.dp, StrongBorder),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .height(38.dp)
                                    .testTag("clipboard_review_batch_button")
                            ) {
                                Text("Review", style = MonoMetricSmall)
                            }
                        }
                    }
                }
            }

            // Minimal Segmented Filter Tabs (All · Active · Done)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val activeCount = allTasks.count { it.status != DownloadStatus.COMPLETED }
                val doneCount = allTasks.count { it.status == DownloadStatus.COMPLETED }
                MinimalTabChip(
                    label = "All (${allTasks.size})",
                    selected = filterState.tab == DownloadFilterTab.ALL,
                    onClick = { viewModel.setFilterTab(DownloadFilterTab.ALL) },
                    modifier = Modifier.testTag("tab_all")
                )
                MinimalTabChip(
                    label = "Active ($activeCount)",
                    selected = filterState.tab == DownloadFilterTab.ACTIVE,
                    onClick = { viewModel.setFilterTab(DownloadFilterTab.ACTIVE) },
                    modifier = Modifier.testTag("tab_active")
                )
                MinimalTabChip(
                    label = "Done ($doneCount)",
                    selected = filterState.tab == DownloadFilterTab.COMPLETED,
                    onClick = { viewModel.setFilterTab(DownloadFilterTab.COMPLETED) },
                    modifier = Modifier.testTag("tab_completed")
                )
            }

            // Subtle Category Filter Row (only shown when >1 category exists)
            if (categories.size > 2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        val active = filterState.categoryFilter == cat
                        Text(
                            text = cat,
                            style = MonoMetricSmall,
                            color = if (active) PureWhite else InkMuted,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .border(
                                    1.dp,
                                    if (active) StrongBorder else HairlineBorder,
                                    RoundedCornerShape(8.dp)
                                )
                                .background(if (active) SurfaceHigh else AmoledBlack)
                                .clickable { viewModel.setCategoryFilter(cat) }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            HorizontalDivider(color = HairlineBorder)

            // Main Minimal Queue List
            if (tasks.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    MonochromeEmptyStateArt(
                        title = stringResource(R.string.empty_downloads_title),
                        subtitle = stringResource(R.string.empty_downloads_subtitle)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { viewModel.openAddSheetWithDraft(PendingDownloadDraft()) },
                                colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = AmoledBlack),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("empty_add_url_button")
                            ) {
                                Icon(Icons.Outlined.Add, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add Link")
                            }
                            OutlinedButton(
                                onClick = onOpenBrowser,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                                border = BorderStroke(1.dp, StrongBorder),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("empty_open_browser_button")
                            ) {
                                Icon(Icons.Outlined.Public, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Browser")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    items(items = tasks, key = { it.id }) { task ->
                        val live = telemetry.taskTelemetry[task.id]
                        val isSelected = task.id in filterState.selectedIds
                        val isWideFocused = selectedTaskIdForWide == task.id
                        MinimalDownloadRow(
                            task = task,
                            live = live,
                            isSelected = isSelected,
                            isFocused = isWideFocused,
                            onClick = {
                                if (selectionMode) {
                                    viewModel.toggleSelectTask(task.id)
                                } else if (task.status == DownloadStatus.COMPLETED) {
                                    when (
                                        StorageExporter.openFileExternally(
                                            context = context,
                                            localPath = task.localFilePath,
                                            exportedUri = task.exportedUri,
                                            mimeType = task.mimeType,
                                            displayFileName = task.fileName
                                        )
                                    ) {
                                        StorageExporter.OpenResult.OPENED -> Unit
                                        StorageExporter.OpenResult.NEEDS_INSTALL_PERMISSION ->
                                            viewModel.postMessage("Allow 'Install unknown apps' for VDM, then tap again.")
                                        StorageExporter.OpenResult.FAILED ->
                                            viewModel.postMessage("Unable to open file or no compatible app found")
                                    }
                                } else {
                                    viewModel.postMessage("Download not finished yet — tap Info for details")
                                }
                            },
                            onInspectClick = {
                                if (selectionMode) viewModel.toggleSelectTask(task.id)
                                else onOpenInspector(task.id)
                            },
                            onLongClick = { viewModel.toggleSelectTask(task.id) },
                            onActionClick = { viewModel.toggleTaskPlayPause(task) }
                        )
                        HorizontalDivider(color = HairlineBorder, modifier = Modifier.padding(horizontal = 16.dp))
                    }
                }
            }
        }
    }

    // Real-time Speed Limit Dialog
    if (showSpeedLimitDialog) {
        var sliderVal by remember { mutableFloatStateOf(settings.globalSpeedLimitKbps.toFloat()) }
        AlertDialog(
            onDismissRequest = { showSpeedLimitDialog = false },
            containerColor = SurfaceBase,
            titleContentColor = PureWhite,
            textContentColor = InkSecondary,
            title = { Text("Real-Time Speed Limit", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column {
                    Text(
                        text = if (sliderVal.toInt() == 0) "Unlimited" else "${sliderVal.toInt()} KB/s (${FormatUtils.formatSpeed(sliderVal.toLong() * 1024L)})",
                        style = MonoMetricMedium,
                        color = PureWhite
                    )
                    Spacer(Modifier.height(12.dp))
                    Slider(
                        value = sliderVal,
                        onValueChange = { sliderVal = it },
                        valueRange = 0f..20480f,
                        steps = 39,
                        colors = SliderDefaults.colors(
                            thumbColor = PureWhite,
                            activeTrackColor = PureWhite,
                            inactiveTrackColor = HairlineBorder
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(0 to "Max", 256 to "256K", 1024 to "1M", 5120 to "5M").forEach { (kbps, lbl) ->
                            TextButton(onClick = { sliderVal = kbps.toFloat() }) {
                                Text(lbl, style = MonoMetricSmall, color = PureWhite)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateSettings {
                            it.copy(globalSpeedLimitKbps = sliderVal.toInt(), turboModeEnabled = false)
                        }
                        showSpeedLimitDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = AmoledBlack)
                ) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showSpeedLimitDialog = false }) {
                    Text("Cancel", color = InkSecondary)
                }
            }
        )
    }

    // Batch Delete Confirm Dialog
    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            containerColor = SurfaceBase,
            titleContentColor = PureWhite,
            textContentColor = InkSecondary,
            title = { Text("Delete ${filterState.selectedIds.size} item(s)?") },
            text = { Text("Choose whether to remove only from the VDM list or permanently delete downloaded files from storage.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteSelected(deleteFiles = true)
                        showDeleteConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = AmoledBlack)
                ) { Text("Delete + Files") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteSelected(deleteFiles = false)
                        showDeleteConfirmDialog = false
                    }
                ) { Text("List Only", color = PureWhite) }
            }
        )
    }
}

@Composable
private fun MinimalTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) PureWhite else SurfaceLow)
            .border(1.dp, if (selected) PureWhite else HairlineBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) AmoledBlack else InkSecondary
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MinimalDownloadRow(
    task: DownloadTaskEntity,
    live: TaskLiveTelemetry?,
    isSelected: Boolean,
    isFocused: Boolean,
    onClick: () -> Unit,
    onInspectClick: () -> Unit,
    onLongClick: () -> Unit,
    onActionClick: () -> Unit
) {
    val downloaded = live?.downloadedBytes ?: task.downloadedBytes
    val total = (live?.totalBytes ?: task.totalBytes).takeIf { it > 0L } ?: task.totalBytes
    val progress = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    else if (task.status == DownloadStatus.COMPLETED) 1f else 0f

    val speed = live?.currentSpeedBytesPerSec ?: 0L
    val eta = live?.etaText ?: "--:--"

    val telemetryLine = when (task.status) {
        DownloadStatus.DOWNLOADING -> {
            val sizePart = if (total > 0L) "${FormatUtils.formatBytes(downloaded)} / ${FormatUtils.formatBytes(total)}"
            else FormatUtils.formatBytes(downloaded)
            "$sizePart · ${FormatUtils.formatSpeed(speed)} · $eta"
        }
        DownloadStatus.CONNECTING -> "Connecting · ${task.threadCount} threads..."
        DownloadStatus.QUEUED -> "Queued · ${FormatUtils.formatBytes(downloaded)}"
        DownloadStatus.SCHEDULED -> "Scheduled · Waiting for time window"
        DownloadStatus.PAUSED -> {
            val pct = (progress * 100).toInt()
            val sizePart = if (total > 0L) "${FormatUtils.formatBytes(downloaded)} / ${FormatUtils.formatBytes(total)}"
            else FormatUtils.formatBytes(downloaded)
            "Paused ($pct%) · $sizePart"
        }
        DownloadStatus.COMPLETED -> "${FormatUtils.formatBytes(total.takeIf { it > 0L } ?: downloaded)} · Completed"
        DownloadStatus.FAILED -> "Error · ${task.errorMessage.ifBlank { "Tap to inspect or retry" }}"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                when {
                    isSelected -> SurfaceHigh
                    isFocused -> SurfaceBase
                    else -> AmoledBlack
                }
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp)
            .testTag("download_item_${task.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Minimal monochrome category / selection glyph
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isSelected) PureWhite else SurfaceLow)
                .border(1.dp, if (isSelected) PureWhite else HairlineBorder, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isSelected) Icons.Outlined.Check else categoryIcon(task.category),
                contentDescription = task.category,
                tint = if (isSelected) AmoledBlack else PureWhite,
                modifier = Modifier.size(18.dp)
            )
        }

        Spacer(Modifier.width(12.dp))

        // Filename + 2dp Progress Track + Single Tabular Telemetry Line
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = task.fileName,
                style = MaterialTheme.typography.titleMedium,
                color = PureWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            MonochromeProgressBar(
                progress = progress,
                indeterminate = task.status == DownloadStatus.CONNECTING || (task.status == DownloadStatus.DOWNLOADING && total <= 0L),
                paused = task.status == DownloadStatus.PAUSED || task.status == DownloadStatus.FAILED || task.status == DownloadStatus.SCHEDULED,
                height = 2.dp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = telemetryLine,
                style = MonoMetricSmall,
                color = if (task.status == DownloadStatus.DOWNLOADING) PureWhite else InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.width(4.dp))

        // Play / Pause / Retry button for non-completed transfers
        if (task.status != DownloadStatus.COMPLETED) {
            IconButton(
                onClick = onActionClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("download_toggle_${task.id}")
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .border(
                            1.dp,
                            if (task.status == DownloadStatus.DOWNLOADING) PureWhite else HairlineBorder,
                            CircleShape
                        )
                        .background(if (task.status == DownloadStatus.DOWNLOADING) PureWhite else SurfaceLow),
                    contentAlignment = Alignment.Center
                ) {
                    val icon = when (task.status) {
                        DownloadStatus.DOWNLOADING, DownloadStatus.CONNECTING, DownloadStatus.QUEUED -> Icons.Outlined.Pause
                        DownloadStatus.FAILED -> Icons.Outlined.Refresh
                        else -> Icons.Outlined.PlayArrow
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = stringResource(R.string.cd_pause_resume),
                        tint = if (task.status == DownloadStatus.DOWNLOADING) AmoledBlack else PureWhite,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Dedicated File Info / Inspector button (48dp touch target)
        IconButton(
            onClick = onInspectClick,
            modifier = Modifier
                .size(48.dp)
                .testTag("download_info_${task.id}")
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .border(1.dp, HairlineBorder, CircleShape)
                    .background(SurfaceLow),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = stringResource(R.string.cd_file_details),
                    tint = InkSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
