package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.SiteProfileEntity
import com.example.data.local.UserAgentPresets
import com.example.ui.PendingDownloadDraft
import com.example.ui.SniffedMediaItem
import com.example.ui.VdmViewModel
import com.example.ui.components.MonochromePillTag
import com.example.ui.components.MonochromeProgressBar
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.MonoMetricSmall
import com.example.ui.theme.PureWhite
import com.example.ui.theme.StrongBorder
import com.example.ui.theme.SurfaceBase
import com.example.ui.theme.SurfaceHigh
import com.example.ui.theme.SurfaceLow
import com.example.util.FormatUtils

private val SNIFFABLE_EXTENSIONS = setOf(
    "mp4", "mkv", "webm", "m3u8", "mpd", "mov", "avi",
    "mp3", "m4a", "flac", "ogg", "wav", "opus",
    "zip", "rar", "7z", "tar", "gz", "iso", "pdf", "epub", "apk"
)

private val AD_HOST_SUBSTRINGS = listOf(
    "doubleclick.net", "googlesyndication.com", "adservice.google",
    "popads.net", "adnxs.com", "taboola.com", "outbrain.com"
)

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    viewModel: VdmViewModel
) {
    val tabs by viewModel.browserTabs.collectAsStateWithLifecycle()
    val activeTabId by viewModel.activeTabId.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val sniffedMedia by viewModel.sniffedMedia.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val siteProfiles by viewModel.siteProfiles.collectAsStateWithLifecycle()

    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()
    val focusManager = LocalFocusManager.current

    var addressText by remember(activeTab.id, activeTab.url) { mutableStateOf(activeTab.url) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    var showTabsSheet by remember { mutableStateOf(false) }
    var showSnifferSheet by remember { mutableStateOf(false) }
    var showBookmarksHistorySheet by remember { mutableStateOf(false) }
    var showSiteProfilesDialog by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }

    val isBookmarked = bookmarks.any { it.url == activeTab.url }

    fun navigateTo(rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return
        val target = when {
            trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
            trimmed.contains('.') && !trimmed.contains(' ') -> "https://$trimmed"
            else -> "https://duckduckgo.com/?q=${java.net.URLEncoder.encode(trimmed, "UTF-8")}"
        }
        addressText = target
        viewModel.updateBrowserTab(activeTab.id) { it.copy(url = target) }
        webViewRef?.loadUrl(target)
        focusManager.clearFocus()
    }

    LaunchedEffect(activeTab.id) {
        webViewRef?.let { wv ->
            if (wv.url != activeTab.url) {
                wv.loadUrl(activeTab.url)
            }
        }
    }

    LaunchedEffect(settings.browserDesktopMode, settings.defaultUserAgent) {
        webViewRef?.let { wv ->
            wv.settings.userAgentString = if (settings.browserDesktopMode) {
                UserAgentPresets.CHROME_DESKTOP
            } else {
                settings.defaultUserAgent
            }
            wv.settings.useWideViewPort = settings.browserDesktopMode
            wv.settings.loadWithOverviewMode = settings.browserDesktopMode
        }
    }

    BackHandler(enabled = activeTab.canGoBack) {
        webViewRef?.goBack()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
    ) {
        // Monochrome Top Omnibox & Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AmoledBlack)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { webViewRef?.goBack() },
                enabled = activeTab.canGoBack,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.cd_browser_back),
                    tint = if (activeTab.canGoBack) PureWhite else InkMuted,
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = { webViewRef?.goForward() },
                enabled = activeTab.canGoForward,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = stringResource(R.string.cd_browser_forward),
                    tint = if (activeTab.canGoForward) PureWhite else InkMuted,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Omnibox
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceLow)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = addressText,
                    onValueChange = { addressText = it },
                    singleLine = true,
                    textStyle = MonoMetricSmall.copy(color = PureWhite),
                    cursorBrush = SolidColor(PureWhite),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { navigateTo(addressText) }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("browser_url_input")
                )
                IconButton(
                    onClick = {
                        if (activeTab.isLoading) webViewRef?.stopLoading()
                        else webViewRef?.reload()
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        if (activeTab.isLoading) Icons.Outlined.Close else Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.cd_browser_reload),
                        tint = InkSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(Modifier.width(6.dp))

            // Tab Counter Badge
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, StrongBorder, RoundedCornerShape(8.dp))
                    .background(SurfaceBase)
                    .clickable { showTabsSheet = true }
                    .testTag("browser_tabs_button"),
                contentAlignment = Alignment.Center
            ) {
                Text("${tabs.size}", style = MonoMetricSmall, color = PureWhite)
            }

            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.size(40.dp).testTag("browser_menu_button")
                ) {
                    Icon(Icons.Outlined.MoreVert, stringResource(R.string.cd_more_options), tint = PureWhite)
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    containerColor = SurfaceBase,
                    border = BorderStroke(1.dp, HairlineBorder)
                ) {
                    DropdownMenuItem(
                        text = { Text(if (isBookmarked) "Remove Bookmark" else "Bookmark Page", color = PureWhite) },
                        leadingIcon = { Icon(if (isBookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder, null, tint = PureWhite) },
                        onClick = {
                            showMenu = false
                            viewModel.toggleBookmark(activeTab.title, activeTab.url)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Bookmarks & History", color = PureWhite) },
                        leadingIcon = { Icon(Icons.Outlined.History, null, tint = PureWhite) },
                        onClick = {
                            showMenu = false
                            showBookmarksHistorySheet = true
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Site Profiles (Site Manager)", color = PureWhite) },
                        leadingIcon = { Icon(Icons.Outlined.Tune, null, tint = PureWhite) },
                        onClick = {
                            showMenu = false
                            showSiteProfilesDialog = true
                        }
                    )
                    HorizontalDivider(color = HairlineBorder)
                    DropdownMenuItem(
                        text = { Text("Desktop Mode: ${if (settings.browserDesktopMode) "ON" else "OFF"}", color = PureWhite) },
                        leadingIcon = { Icon(Icons.Outlined.DesktopWindows, null, tint = PureWhite) },
                        onClick = {
                            showMenu = false
                            viewModel.updateSettings { it.copy(browserDesktopMode = !it.browserDesktopMode) }
                            webViewRef?.reload()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Popup / Ad Filter: ${if (settings.browserBlockPopups) "ON" else "OFF"}", color = PureWhite) },
                        leadingIcon = { Icon(Icons.Outlined.Shield, null, tint = PureWhite) },
                        onClick = {
                            showMenu = false
                            viewModel.updateSettings { it.copy(browserBlockPopups = !it.browserBlockPopups) }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("AMOLED Dark CSS: ${if (settings.browserDarkCss) "ON" else "OFF"}", color = PureWhite) },
                        onClick = {
                            showMenu = false
                            viewModel.updateSettings { it.copy(browserDarkCss = !it.browserDarkCss) }
                            webViewRef?.reload()
                        }
                    )
                }
            }
        }

        if (activeTab.isLoading) {
            MonochromeProgressBar(progress = activeTab.progress / 100f, height = 2.dp)
        } else {
            HorizontalDivider(color = HairlineBorder)
        }

        // WebView + Floating Sniffer Pill
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        this.settings.javaScriptEnabled = true
                        this.settings.domStorageEnabled = true
                        this.settings.mediaPlaybackRequiresUserGesture = true
                        this.settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        this.settings.userAgentString = if (viewModel.settings.value.browserDesktopMode) {
                            UserAgentPresets.CHROME_DESKTOP
                        } else {
                            viewModel.settings.value.defaultUserAgent
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                viewModel.updateBrowserTab(viewModel.activeTabId.value) {
                                    it.copy(progress = newProgress, isLoading = newProgress < 100)
                                }
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                if (!title.isNullOrBlank()) {
                                    viewModel.updateBrowserTab(viewModel.activeTabId.value) { it.copy(title = title) }
                                }
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (!url.isNullOrBlank()) {
                                    addressText = url
                                    viewModel.updateBrowserTab(viewModel.activeTabId.value) {
                                        it.copy(
                                            url = url,
                                            isLoading = true,
                                            canGoBack = view?.canGoBack() == true,
                                            canGoForward = view?.canGoForward() == true
                                        )
                                    }
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (!url.isNullOrBlank()) {
                                    viewModel.updateBrowserTab(viewModel.activeTabId.value) {
                                        it.copy(
                                            url = url,
                                            title = view?.title?.ifBlank { url } ?: url,
                                            isLoading = false,
                                            canGoBack = view?.canGoBack() == true,
                                            canGoForward = view?.canGoForward() == true
                                        )
                                    }
                                    viewModel.recordHistory(view?.title ?: url, url)
                                    if (viewModel.settings.value.browserDarkCss) {
                                        view?.evaluateJavascript(
                                            "(function(){var s=document.getElementById('vdm-oled');if(!s){s=document.createElement('style');s.id='vdm-oled';s.innerHTML='html,body{background:#000!important;color:#eaeaea!important;}a{color:#fff!important;}';document.head.appendChild(s);}})();",
                                            null
                                        )
                                    }
                                }
                            }

                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val reqUrl = request?.url?.toString().orEmpty()
                                if (reqUrl.isBlank()) return super.shouldInterceptRequest(view, request)

                                if (viewModel.settings.value.browserBlockPopups &&
                                    AD_HOST_SUBSTRINGS.any { reqUrl.contains(it, ignoreCase = true) }
                                ) {
                                    return WebResourceResponse("text/plain", "utf-8", "".byteInputStream())
                                }

                                val pathPart = reqUrl.substringBefore('?').substringBefore('#')
                                val ext = pathPart.substringAfterLast('.', "").lowercase()
                                if (ext in SNIFFABLE_EXTENSIONS || reqUrl.contains(".m3u8", true)) {
                                    val cookies = runCatching { CookieManager.getInstance().getCookie(reqUrl) }.getOrNull().orEmpty()
                                    val fname = FormatUtils.inferFileNameFromUrl(reqUrl)
                                    viewModel.recordBrowserSniffedMedia(
                                        SniffedMediaItem(
                                            url = reqUrl,
                                            fileName = fname,
                                            mimeType = FormatUtils.guessMimeType(fname),
                                            pageReferer = viewModel.browserTabs.value.firstOrNull { it.id == viewModel.activeTabId.value }?.url.orEmpty(),
                                            cookies = cookies,
                                            userAgent = viewModel.settings.value.defaultUserAgent
                                        )
                                    )
                                }
                                return super.shouldInterceptRequest(view, request)
                            }
                        }

                        setDownloadListener { dlUrl, userAgent, contentDisposition, mimetype, _ ->
                            val cookies = runCatching { CookieManager.getInstance().getCookie(dlUrl) }.getOrNull().orEmpty()
                            val inferred = FormatUtils.inferFileNameFromUrl(dlUrl, contentDisposition, mimetype)
                            viewModel.openAddSheetWithDraft(
                                PendingDownloadDraft(
                                    url = dlUrl,
                                    fileName = inferred,
                                    referer = url.orEmpty(),
                                    cookies = cookies,
                                    userAgent = userAgent.orEmpty(),
                                    mimeType = mimetype.orEmpty()
                                )
                            )
                        }

                        loadUrl(activeTab.url)
                        webViewRef = this
                    }
                }
            )

            // Monochrome Floating Sniffer Grabber Pill
            if (sniffedMedia.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(PureWhite)
                        .border(1.dp, AmoledBlack, RoundedCornerShape(14.dp))
                        .clickable { showSnifferSheet = true }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("browser_sniffer_badge"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Download, stringResource(R.string.cd_browser_sniffer), tint = AmoledBlack, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "${sniffedMedia.size} MEDIA",
                        style = MonoMetricSmall,
                        color = AmoledBlack
                    )
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    // Tab Switcher Sheet
    if (showTabsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTabsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SurfaceBase
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Browser Tabs (${tabs.size})", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                    Button(
                        onClick = {
                            viewModel.addBrowserTab()
                            showTabsSheet = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = AmoledBlack),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New Tab")
                    }
                }
                Spacer(Modifier.height(12.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(tabs, key = { it.id }) { tab ->
                        val active = tab.id == activeTabId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) SurfaceHigh else AmoledBlack)
                                .border(1.dp, if (active) PureWhite else HairlineBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    viewModel.switchBrowserTab(tab.id)
                                    showTabsSheet = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tab.title, style = MaterialTheme.typography.titleSmall, color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(tab.url, style = MonoMetricSmall, color = InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { viewModel.closeBrowserTab(tab.id) }) {
                                Icon(Icons.Outlined.Close, "Close tab", tint = InkSecondary)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    // Sniffer Media Grabber Sheet
    if (showSnifferSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSnifferSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SurfaceBase
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Sniffed Media & Links (${sniffedMedia.size})", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                    TextButton(onClick = { viewModel.clearSniffedMedia() }) {
                        Text("Clear", color = InkSecondary)
                    }
                }
                Spacer(Modifier.height(10.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(sniffedMedia, key = { it.url }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(AmoledBlack)
                                .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    showSnifferSheet = false
                                    viewModel.openAddSheetWithDraft(
                                        PendingDownloadDraft(
                                            url = item.url,
                                            fileName = item.fileName,
                                            referer = item.pageReferer,
                                            cookies = item.cookies,
                                            userAgent = item.userAgent,
                                            mimeType = item.mimeType
                                        )
                                    )
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.fileName, style = MaterialTheme.typography.titleSmall, color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(item.url, style = MonoMetricSmall, color = InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.width(8.dp))
                            MonochromePillTag(text = "GRAB", inverted = true)
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    // Bookmarks & History Sheet
    if (showBookmarksHistorySheet) {
        var showingHistory by remember { mutableStateOf(false) }
        ModalBottomSheet(
            onDismissRequest = { showBookmarksHistorySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SurfaceBase
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { showingHistory = false },
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (!showingHistory) PureWhite else AmoledBlack,
                            contentColor = if (!showingHistory) AmoledBlack else PureWhite
                        ),
                        border = BorderStroke(1.dp, StrongBorder)
                    ) { Text("Bookmarks (${bookmarks.size})") }
                    OutlinedButton(
                        onClick = { showingHistory = true },
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (showingHistory) PureWhite else AmoledBlack,
                            contentColor = if (showingHistory) AmoledBlack else PureWhite
                        ),
                        border = BorderStroke(1.dp, StrongBorder)
                    ) { Text("History (${history.size})") }
                    Spacer(Modifier.weight(1f))
                    if (showingHistory && history.isNotEmpty()) {
                        TextButton(onClick = { viewModel.clearBrowserHistory() }) {
                            Text("Clear", color = InkSecondary)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 340.dp)) {
                    if (!showingHistory) {
                        items(bookmarks, key = { it.id }) { bm ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        navigateTo(bm.url)
                                        showBookmarksHistorySheet = false
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(bm.title, style = MaterialTheme.typography.titleSmall, color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(bm.url, style = MonoMetricSmall, color = InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { viewModel.deleteBookmark(bm.id) }) {
                                    Icon(Icons.Outlined.DeleteOutline, "Delete bookmark", tint = InkSecondary)
                                }
                            }
                            HorizontalDivider(color = HairlineBorder)
                        }
                    } else {
                        items(history, key = { it.id }) { h ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        navigateTo(h.url)
                                        showBookmarksHistorySheet = false
                                    }
                                    .padding(vertical = 8.dp)
                            ) {
                                Text(h.title, style = MaterialTheme.typography.titleSmall, color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(h.url, style = MonoMetricSmall, color = InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            HorizontalDivider(color = HairlineBorder)
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    // Site Profiles Manager Dialog
    if (showSiteProfilesDialog) {
        var domain by remember { mutableStateOf("") }
        var folder by remember { mutableStateOf("") }
        var threads by remember { mutableStateOf("8") }
        AlertDialog(
            onDismissRequest = { showSiteProfilesDialog = false },
            containerColor = SurfaceBase,
            titleContentColor = PureWhite,
            title = { Text("Site Manager Profiles") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Automatically apply custom threads, folder, and cookies for matching domains.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                    OutlinedTextField(
                        value = domain,
                        onValueChange = { domain = it },
                        label = { Text("Domain (e.g. archive.org)") },
                        singleLine = true,
                        colors = vdmTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = folder,
                            onValueChange = { folder = it },
                            label = { Text("Folder") },
                            singleLine = true,
                            colors = vdmTextFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = threads,
                            onValueChange = { threads = it.filter { c -> c.isDigit() } },
                            label = { Text("Threads") },
                            singleLine = true,
                            colors = vdmTextFieldColors(),
                            modifier = Modifier.width(90.dp)
                        )
                    }
                    Button(
                        onClick = {
                            if (domain.isNotBlank()) {
                                viewModel.saveSiteProfile(
                                    SiteProfileEntity(
                                        domainPattern = domain.trim(),
                                        defaultFolder = folder.trim(),
                                        defaultThreads = (threads.toIntOrNull() ?: 8).coerceIn(1, 16)
                                    )
                                )
                                domain = ""
                                folder = ""
                            }
                        },
                        enabled = domain.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = AmoledBlack),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Add Site Profile") }

                    if (siteProfiles.isNotEmpty()) {
                        HorizontalDivider(color = HairlineBorder)
                        siteProfiles.forEach { p ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(p.domainPattern, style = MaterialTheme.typography.titleSmall, color = PureWhite)
                                    Text("${p.defaultThreads}T · ${p.defaultFolder.ifBlank { "Auto" }}", style = MonoMetricSmall, color = InkSecondary)
                                }
                                IconButton(onClick = { viewModel.deleteSiteProfile(p) }) {
                                    Icon(Icons.Outlined.DeleteOutline, "Delete profile", tint = InkSecondary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSiteProfilesDialog = false }) {
                    Text("Done", color = PureWhite)
                }
            }
        )
    }
}
