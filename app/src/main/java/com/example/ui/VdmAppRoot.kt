package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.screens.AddDownloadSheet
import com.example.ui.screens.BatchImportSheet
import com.example.ui.screens.BrowserScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.FileInspectorScreen
import com.example.ui.screens.SchedulerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TorrentInspectorSheet
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkMuted
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SurfaceBase
import com.example.ui.theme.SurfaceHigh

enum class VdmDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DOWNLOADS("downloads", "Downloads", Icons.Filled.Download, Icons.Outlined.Download),
    BROWSER("browser", "Browser", Icons.Filled.Public, Icons.Outlined.Public),
    SCHEDULER("scheduler", "Scheduler", Icons.Filled.Schedule, Icons.Outlined.Schedule),
    SETTINGS("settings", "Settings", Icons.Filled.Tune, Icons.Outlined.Tune)
}

@Composable
fun VdmAppRoot(
    viewModel: VdmViewModel,
    incomingTorrentMagnet: String?,
    onConsumeIncomingMagnet: () -> Unit
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val pendingDraft by viewModel.pendingDraft.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(VdmDestination.DOWNLOADS) }
    var inspectedTaskId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showBatchSheet by remember { mutableStateOf(false) }
    var batchSeedText by remember { mutableStateOf("") }
    var showTorrentSheet by remember { mutableStateOf(false) }
    var torrentMagnetSeed by remember { mutableStateOf("") }

    // Request POST_NOTIFICATIONS contextually when the user starts their first active download on API 33+
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    var askedNotifOnce by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(telemetry.activeTaskCount) {
        if (telemetry.activeTaskCount > 0 && !askedNotifOnce && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                askedNotifOnce = true
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(incomingTorrentMagnet) {
        if (!incomingTorrentMagnet.isNullOrBlank()) {
            torrentMagnetSeed = incomingTorrentMagnet
            showTorrentSheet = true
            onConsumeIncomingMagnet()
        }
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
    ) {
        val isWideScreen = maxWidth >= 680.dp

        if (!isWideScreen && inspectedTaskId != null) {
            BackHandler { inspectedTaskId = null }
        }

        if (isWideScreen) {
            // Canonical Adaptive Tablet / Foldable Layout: Side NavigationRail + List-Detail on Downloads
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                NavigationRail(
                    containerColor = AmoledBlack,
                    contentColor = PureWhite
                ) {
                    Spacer(Modifier.weight(0.1f))
                    VdmDestination.entries.forEach { dest ->
                        val selected = currentTab == dest
                        NavigationRailItem(
                            selected = selected,
                            onClick = { currentTab = dest },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.label
                                )
                            },
                            label = { Text(dest.label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = AmoledBlack,
                                selectedTextColor = PureWhite,
                                indicatorColor = PureWhite,
                                unselectedIconColor = InkMuted,
                                unselectedTextColor = InkMuted
                            ),
                            modifier = Modifier.testTag("nav_${dest.route}")
                        )
                    }
                    Spacer(Modifier.weight(1f))
                }
                VerticalDivider(color = HairlineBorder)

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Scaffold(
                        containerColor = AmoledBlack,
                        snackbarHost = {
                            SnackbarHost(snackbarHostState) { data ->
                                Snackbar(
                                    snackbarData = data,
                                    containerColor = PureWhite,
                                    contentColor = AmoledBlack
                                )
                            }
                        }
                    ) { innerPadding ->
                        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                            when (currentTab) {
                                VdmDestination.DOWNLOADS -> {
                                    Row(modifier = Modifier.fillMaxSize()) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            DownloadsScreen(
                                                viewModel = viewModel,
                                                onOpenInspector = { inspectedTaskId = it },
                                                onOpenBatchSheet = { seed ->
                                                    batchSeedText = seed
                                                    showBatchSheet = true
                                                },
                                                onOpenTorrentSheet = {
                                                    torrentMagnetSeed = ""
                                                    showTorrentSheet = true
                                                },
                                                onOpenBrowser = { currentTab = VdmDestination.BROWSER },
                                                selectedTaskIdForWide = inspectedTaskId
                                            )
                                        }
                                        VerticalDivider(color = HairlineBorder)
                                        Box(modifier = Modifier.weight(1.1f)) {
                                            FileInspectorScreen(
                                                taskId = inspectedTaskId ?: -1L,
                                                viewModel = viewModel,
                                                onNavigateBack = null
                                            )
                                        }
                                    }
                                }
                                VdmDestination.BROWSER -> BrowserScreen(viewModel = viewModel)
                                VdmDestination.SCHEDULER -> SchedulerScreen(viewModel = viewModel)
                                VdmDestination.SETTINGS -> SettingsScreen(viewModel = viewModel)
                            }
                        }
                    }
                }
            }
        } else {
            // Compact Phone Layout: Pure AMOLED Bottom NavigationBar + Dedicated Fullscreen Inspector
            Scaffold(
                containerColor = AmoledBlack,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = {
                    SnackbarHost(snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = PureWhite,
                            contentColor = AmoledBlack
                        )
                    }
                },
                bottomBar = {
                    if (inspectedTaskId == null) {
                        Column {
                            HorizontalDivider(color = HairlineBorder)
                            NavigationBar(
                                containerColor = AmoledBlack,
                                contentColor = PureWhite,
                                tonalElevation = 0.dp,
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                VdmDestination.entries.forEach { dest ->
                                    val selected = currentTab == dest
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentTab = dest },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        },
                                        label = { Text(dest.label) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = AmoledBlack,
                                            selectedTextColor = PureWhite,
                                            indicatorColor = PureWhite,
                                            unselectedIconColor = InkMuted,
                                            unselectedTextColor = InkMuted
                                        ),
                                        modifier = Modifier.testTag("nav_${dest.route}")
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    val activeInspect = inspectedTaskId
                    if (activeInspect != null) {
                        FileInspectorScreen(
                            taskId = activeInspect,
                            viewModel = viewModel,
                            onNavigateBack = { inspectedTaskId = null }
                        )
                    } else {
                        when (currentTab) {
                            VdmDestination.DOWNLOADS -> DownloadsScreen(
                                viewModel = viewModel,
                                onOpenInspector = { inspectedTaskId = it },
                                onOpenBatchSheet = { seed ->
                                    batchSeedText = seed
                                    showBatchSheet = true
                                },
                                onOpenTorrentSheet = {
                                    torrentMagnetSeed = ""
                                    showTorrentSheet = true
                                },
                                onOpenBrowser = { currentTab = VdmDestination.BROWSER }
                            )
                            VdmDestination.BROWSER -> BrowserScreen(viewModel = viewModel)
                            VdmDestination.SCHEDULER -> SchedulerScreen(viewModel = viewModel)
                            VdmDestination.SETTINGS -> SettingsScreen(viewModel = viewModel)
                        }
                    }
                }
            }
        }
    }

    // Global Modal Sheets
    pendingDraft?.let { draft ->
        AddDownloadSheet(
            draft = draft,
            viewModel = viewModel,
            onDismiss = { viewModel.closeAddSheet() },
            onOpenTorrentWithMagnet = { magnet ->
                torrentMagnetSeed = magnet
                showTorrentSheet = true
            }
        )
    }

    if (showBatchSheet) {
        BatchImportSheet(
            viewModel = viewModel,
            initialText = batchSeedText,
            onDismiss = {
                showBatchSheet = false
                batchSeedText = ""
            }
        )
    }

    if (showTorrentSheet) {
        TorrentInspectorSheet(
            initialMagnet = torrentMagnetSeed,
            viewModel = viewModel,
            onDismiss = { showTorrentSheet = false }
        )
    }
}
