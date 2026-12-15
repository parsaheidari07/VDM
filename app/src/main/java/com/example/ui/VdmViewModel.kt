package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.VdmRepository
import com.example.data.local.BrowserBookmarkEntity
import com.example.data.local.BrowserHistoryEntity
import com.example.data.local.DownloadFilterTab
import com.example.data.local.DownloadSegmentEntity
import com.example.data.local.DownloadStatus
import com.example.data.local.DownloadTaskEntity
import com.example.data.local.ScheduleWindowEntity
import com.example.data.local.SiteProfileEntity
import com.example.data.local.SmartSortRuleEntity
import com.example.data.local.SortDirection
import com.example.data.local.SortOption
import com.example.data.local.TransferLogEntity
import com.example.data.local.VdmSettings
import com.example.engine.DownloadEngine
import com.example.engine.EngineTelemetrySnapshot
import com.example.engine.StorageExporter
import com.example.engine.UrlProbeResult
import com.example.util.BackupManager
import com.example.util.FormatUtils
import com.example.util.ParsedTorrentInfo
import com.example.util.TorrentParser
import com.example.util.VdmBackupPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class PendingDownloadDraft(
    val url: String = "",
    val fileName: String = "",
    val referer: String = "",
    val cookies: String = "",
    val userAgent: String = "",
    val mimeType: String = ""
)

data class DownloadsFilterState(
    val tab: DownloadFilterTab = DownloadFilterTab.ALL,
    val categoryFilter: String = "All",
    val searchQuery: String = "",
    val sortOption: SortOption = SortOption.DATE_ADDED,
    val sortDirection: SortDirection = SortDirection.DESC,
    val selectedIds: Set<Long> = emptySet()
)

data class SniffedMediaItem(
    val url: String,
    val fileName: String,
    val mimeType: String,
    val pageReferer: String,
    val cookies: String,
    val userAgent: String,
    val detectedAt: Long = System.currentTimeMillis()
)

data class BrowserTabState(
    val id: String,
    val title: String = "New Tab",
    val url: String = "https://archive.org",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false
)

class VdmViewModel(
    private val repository: VdmRepository,
    val engine: DownloadEngine
) : ViewModel() {

    private val _filterState = MutableStateFlow(DownloadsFilterState())
    val filterState: StateFlow<DownloadsFilterState> = _filterState.asStateFlow()

    val settings: StateFlow<VdmSettings> = repository.settings.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), VdmSettings()
    )

    val telemetry: StateFlow<EngineTelemetrySnapshot> = engine.telemetry

    val allTasks: StateFlow<List<DownloadTaskEntity>> = repository.allTasks.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val filteredTasks: StateFlow<List<DownloadTaskEntity>> = combine(
        allTasks,
        _filterState
    ) { tasks, filter ->
        tasks.asSequence()
            .filter { t ->
                when (filter.tab) {
                    DownloadFilterTab.ALL -> true
                    DownloadFilterTab.ACTIVE -> t.status != DownloadStatus.COMPLETED
                    DownloadFilterTab.COMPLETED -> t.status == DownloadStatus.COMPLETED
                }
            }
            .filter { t ->
                filter.categoryFilter == "All" || t.category.equals(filter.categoryFilter, ignoreCase = true)
            }
            .filter { t ->
                filter.searchQuery.isBlank() ||
                    t.fileName.contains(filter.searchQuery, ignoreCase = true) ||
                    t.url.contains(filter.searchQuery, ignoreCase = true)
            }
            .let { seq ->
                val comparator = when (filter.sortOption) {
                    SortOption.DATE_ADDED -> compareBy<DownloadTaskEntity> { it.createdAt }
                    SortOption.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.fileName }
                    SortOption.SIZE -> compareBy { it.totalBytes }
                    SortOption.STATUS -> compareBy { it.status.ordinal }
                    SortOption.QUEUE_ORDER -> compareByDescending<DownloadTaskEntity> { it.priority }.thenBy { it.createdAt }
                }
                if (filter.sortDirection == SortDirection.DESC) seq.sortedWith(comparator.reversed())
                else seq.sortedWith(comparator)
            }
            .toList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val smartSortRules: StateFlow<List<SmartSortRuleEntity>> = repository.smartSortRules.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val siteProfiles: StateFlow<List<SiteProfileEntity>> = repository.siteProfiles.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val bookmarks: StateFlow<List<BrowserBookmarkEntity>> = repository.bookmarks.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val history: StateFlow<List<BrowserHistoryEntity>> = repository.history.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val schedules: StateFlow<List<ScheduleWindowEntity>> = repository.schedules.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    // Sheet & Notification UI States
    private val _pendingDraft = MutableStateFlow<PendingDownloadDraft?>(null)
    val pendingDraft: StateFlow<PendingDownloadDraft?> = _pendingDraft.asStateFlow()

    private val _clipboardBannerUrls = MutableStateFlow<List<String>>(emptyList())
    val clipboardBannerUrls: StateFlow<List<String>> = _clipboardBannerUrls.asStateFlow()
    private var dismissedClipboardSignature: String? = null

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    // Browser Multi-Tab & Media Sniffer State
    private val _browserTabs = MutableStateFlow(
        listOf(BrowserTabState(id = "tab_1", title = "Internet Archive", url = "https://archive.org"))
    )
    val browserTabs: StateFlow<List<BrowserTabState>> = _browserTabs.asStateFlow()

    private val _activeTabId = MutableStateFlow("tab_1")
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

    private val _sniffedMedia = MutableStateFlow<List<SniffedMediaItem>>(emptyList())
    val sniffedMedia: StateFlow<List<SniffedMediaItem>> = _sniffedMedia.asStateFlow()

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun postMessage(msg: String) {
        _statusMessage.value = msg
    }

    // --- Filter & Selection ---
    fun setFilterTab(tab: DownloadFilterTab) = _filterState.update { it.copy(tab = tab) }
    fun setCategoryFilter(cat: String) = _filterState.update { it.copy(categoryFilter = cat) }
    fun setSearchQuery(query: String) = _filterState.update { it.copy(searchQuery = query) }
    fun setSort(option: SortOption, direction: SortDirection) =
        _filterState.update { it.copy(sortOption = option, sortDirection = direction) }

    fun toggleSelectTask(id: Long) = _filterState.update { state ->
        val next = if (id in state.selectedIds) state.selectedIds - id else state.selectedIds + id
        state.copy(selectedIds = next)
    }

    fun clearSelection() = _filterState.update { it.copy(selectedIds = emptySet()) }

    fun selectAllVisible() {
        val ids = filteredTasks.value.map { it.id }.toSet()
        _filterState.update { it.copy(selectedIds = ids) }
    }

    // --- Clipboard & Draft ---
    fun offerClipboardText(raw: String) {
        if (!settings.value.clipboardAutoDetect) return
        val extracted = FormatUtils.extractUrlsFromText(raw)
        if (extracted.isEmpty()) return
        val signature = extracted.joinToString("\n")
        if (signature != dismissedClipboardSignature) {
            _clipboardBannerUrls.value = extracted
        }
    }

    fun dismissClipboardBanner() {
        val current = _clipboardBannerUrls.value
        if (current.isNotEmpty()) {
            dismissedClipboardSignature = current.joinToString("\n")
        }
        _clipboardBannerUrls.value = emptyList()
    }

    fun enqueueAllClipboardUrls(startImmediately: Boolean = true, scheduled: Boolean = false) {
        val urls = _clipboardBannerUrls.value
        if (urls.isEmpty()) return
        val httpUrls = mutableListOf<String>()
        urls.forEach { link ->
            if (link.startsWith("magnet:?", ignoreCase = true)) {
                TorrentParser.parseMagnetUri(link)?.webSeeds?.forEach { seed ->
                    httpUrls += seed
                }
            } else {
                httpUrls += link
            }
        }
        if (httpUrls.isNotEmpty()) {
            enqueueBatchUrls(httpUrls.distinct(), startImmediately = startImmediately, scheduled = scheduled)
        }
        dismissClipboardBanner()
    }

    fun openAddSheetWithDraft(draft: PendingDownloadDraft) {
        _pendingDraft.value = draft
    }

    fun closeAddSheet() {
        _pendingDraft.value = null
    }

    suspend fun probeDownloadUrl(
        url: String,
        userAgent: String = "",
        referer: String = "",
        cookies: String = "",
        customHeadersJson: String = "{}",
        basicAuthHeader: String = ""
    ): UrlProbeResult {
        return engine.probeUrl(url, userAgent, referer, cookies, customHeadersJson, basicAuthHeader)
    }

    fun enqueueDownload(
        url: String,
        fileName: String,
        mimeType: String,
        totalBytes: Long,
        supportsResume: Boolean,
        isHlsStream: Boolean,
        threadCount: Int,
        folderOverride: String = "",
        userAgent: String = "",
        referer: String = "",
        cookies: String = "",
        customHeadersJson: String = "{}",
        basicAuthHeader: String = "",
        speedLimitKbps: Int = 0,
        startImmediately: Boolean = true,
        scheduled: Boolean = false
    ) {
        viewModelScope.launch {
            engine.enqueueDownload(
                url = url,
                fileName = fileName,
                mimeType = mimeType,
                totalBytes = totalBytes,
                supportsResume = supportsResume,
                isHlsStream = isHlsStream,
                threadCount = threadCount,
                folderOverride = folderOverride,
                userAgent = userAgent,
                referer = referer,
                cookies = cookies,
                customHeadersJson = customHeadersJson,
                basicAuthHeader = basicAuthHeader,
                speedLimitKbps = speedLimitKbps,
                startImmediately = startImmediately,
                scheduled = scheduled
            )
            _statusMessage.value = if (scheduled) "Scheduled: $fileName" else "Queued: $fileName"
        }
    }

    fun enqueueBatchUrls(urls: List<String>, startImmediately: Boolean, scheduled: Boolean) {
        viewModelScope.launch {
            val s = settings.value
            urls.forEach { rawUrl ->
                val name = FormatUtils.inferFileNameFromUrl(rawUrl)
                engine.enqueueDownload(
                    url = rawUrl,
                    fileName = name,
                    mimeType = FormatUtils.guessMimeType(name),
                    totalBytes = -1L,
                    supportsResume = true,
                    isHlsStream = name.endsWith(".m3u8", true),
                    threadCount = s.defaultThreadCount,
                    startImmediately = startImmediately,
                    scheduled = scheduled
                )
            }
            _statusMessage.value = "Added ${urls.size} downloads to queue"
        }
    }

    fun toggleTaskPlayPause(task: DownloadTaskEntity) {
        when (task.status) {
            DownloadStatus.DOWNLOADING, DownloadStatus.CONNECTING, DownloadStatus.QUEUED -> engine.pauseTask(task.id)
            DownloadStatus.PAUSED, DownloadStatus.FAILED, DownloadStatus.SCHEDULED -> engine.startTask(task.id)
            DownloadStatus.COMPLETED -> Unit
        }
    }

    fun pauseSelected() {
        val ids = _filterState.value.selectedIds.toList()
        ids.forEach { engine.pauseTask(it) }
        clearSelection()
    }

    fun resumeSelected() {
        val ids = _filterState.value.selectedIds.toList()
        ids.forEach { engine.startTask(it) }
        clearSelection()
    }

    fun restartSelected() {
        val ids = _filterState.value.selectedIds.toList()
        ids.forEach { engine.restartTask(it) }
        clearSelection()
    }

    fun deleteSelected(deleteFiles: Boolean) {
        val ids = _filterState.value.selectedIds.toList()
        engine.deleteTasks(ids, deleteFiles)
        clearSelection()
        _statusMessage.value = "Removed ${ids.size} item(s)"
    }

    // --- Inspector Observers & Operations ---
    fun observeTask(id: Long): Flow<DownloadTaskEntity?> = repository.observeTask(id)
    fun observeSegments(taskId: Long): Flow<List<DownloadSegmentEntity>> = repository.observeSegments(taskId)
    fun observeLogs(taskId: Long): Flow<List<TransferLogEntity>> = repository.observeLogs(taskId)

    fun refreshExpiredUrl(taskId: Long, newUrl: String) {
        engine.refreshExpiredUrl(taskId, newUrl, resumeNow = true)
        _statusMessage.value = "Link refreshed — resuming transfer"
    }

    fun updateTaskSpeedLimit(task: DownloadTaskEntity, kbps: Int) {
        viewModelScope.launch {
            repository.updateTask(task.copy(speedLimitKbps = kbps.coerceAtLeast(0)))
        }
    }

    fun renameTaskFile(task: DownloadTaskEntity, newName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val safe = FormatUtils.sanitizeFileName(newName)
            val oldFile = File(task.localFilePath)
            var finalPath = task.localFilePath
            if (oldFile.exists()) {
                val target = File(oldFile.parentFile, safe)
                if (oldFile.renameTo(target)) {
                    finalPath = target.absolutePath
                }
            }
            repository.renameTask(task.id, safe, finalPath)
            repository.addLog(task.id, "INFO", "Renamed to $safe")
            _statusMessage.value = "Renamed to $safe"
        }
    }

    fun computeTaskChecksums(task: DownloadTaskEntity, onFinished: (Pair<String, String>) -> Unit) {
        viewModelScope.launch {
            val hashes = withContext(Dispatchers.IO) {
                FormatUtils.computeFileHashes(File(task.localFilePath))
            }
            if (hashes.first.isNotBlank()) {
                repository.updateTaskHashes(task.id, hashes.first, hashes.second)
                repository.addLog(task.id, "INFO", "Checksum calculated (MD5/SHA-256)")
            }
            onFinished(hashes)
        }
    }

    fun exportTaskManually(context: Context, task: DownloadTaskEntity) {
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) {
                StorageExporter.exportCompletedFile(
                    context = context,
                    sourceFile = File(task.localFilePath),
                    folderName = task.folderName,
                    mimeType = task.mimeType,
                    settings = settings.value
                )
            }
            if (uri.isNotBlank()) {
                repository.updateExportedUri(task.id, uri)
                _statusMessage.value = "Exported to ${settings.value.customStorageLabel}"
            } else {
                _statusMessage.value = "File already saved in workspace"
            }
        }
    }

    fun clearTaskLogs(taskId: Long) {
        viewModelScope.launch { repository.clearLogs(taskId) }
    }

    // --- Settings Updates ---
    fun updateSettings(transform: (VdmSettings) -> VdmSettings) {
        viewModelScope.launch {
            repository.settingsStore.update(transform)
        }
    }

    fun toggleTurboMode() = updateSettings { it.copy(turboModeEnabled = !it.turboModeEnabled) }

    // --- Smart Sort Rules ---
    fun saveSmartSortRule(rule: SmartSortRuleEntity) {
        viewModelScope.launch { repository.upsertSmartSortRule(rule) }
    }

    fun deleteSmartSortRule(rule: SmartSortRuleEntity) {
        viewModelScope.launch { repository.deleteSmartSortRule(rule) }
    }

    fun resetSmartSortRules() {
        viewModelScope.launch {
            repository.resetSmartSortRules()
            _statusMessage.value = "Smart Sort rules restored to defaults"
        }
    }

    // --- Site Profiles ---
    fun saveSiteProfile(profile: SiteProfileEntity) {
        viewModelScope.launch { repository.upsertSiteProfile(profile) }
    }

    fun deleteSiteProfile(profile: SiteProfileEntity) {
        viewModelScope.launch { repository.deleteSiteProfile(profile) }
    }

    // --- Schedules ---
    fun saveSchedule(schedule: ScheduleWindowEntity) {
        viewModelScope.launch { repository.upsertSchedule(schedule) }
    }

    fun deleteSchedule(schedule: ScheduleWindowEntity) {
        viewModelScope.launch { repository.deleteSchedule(schedule) }
    }

    // --- Browser Tab Management & Sniffer ---
    fun addBrowserTab(url: String = "https://archive.org") {
        val newId = "tab_${System.currentTimeMillis()}"
        _browserTabs.update { it + BrowserTabState(id = newId, title = "New Tab", url = url) }
        _activeTabId.value = newId
    }

    fun switchBrowserTab(id: String) {
        _activeTabId.value = id
    }

    fun closeBrowserTab(id: String) {
        _browserTabs.update { list ->
            val filtered = list.filterNot { it.id == id }
            if (filtered.isEmpty()) {
                val fresh = BrowserTabState(id = "tab_${System.currentTimeMillis()}", title = "New Tab", url = "https://archive.org")
                _activeTabId.value = fresh.id
                listOf(fresh)
            } else {
                if (_activeTabId.value == id) _activeTabId.value = filtered.last().id
                filtered
            }
        }
    }

    fun updateBrowserTab(id: String, transform: (BrowserTabState) -> BrowserTabState) {
        _browserTabs.update { list -> list.map { if (it.id == id) transform(it) else it } }
    }

    fun recordBrowserSniffedMedia(item: SniffedMediaItem) {
        if (!settings.value.browserSnifferEnabled) return
        _sniffedMedia.update { current ->
            if (current.any { it.url == item.url }) current
            else (listOf(item) + current).take(60)
        }
    }

    fun clearSniffedMedia() {
        _sniffedMedia.value = emptyList()
    }

    fun toggleBookmark(title: String, url: String) {
        viewModelScope.launch {
            val existing = bookmarks.value.firstOrNull { it.url == url }
            if (existing != null) {
                repository.deleteBookmarkById(existing.id)
                _statusMessage.value = "Bookmark removed"
            } else {
                repository.addBookmark(title, url)
                _statusMessage.value = "Bookmarked"
            }
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch { repository.deleteBookmarkById(id) }
    }

    fun recordHistory(title: String, url: String) {
        viewModelScope.launch { repository.recordHistory(title, url) }
    }

    fun clearBrowserHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            _statusMessage.value = "Browser history cleared"
        }
    }

    // --- Backup & Restore + Torrent Parsing ---
    fun exportBackupToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val payload = VdmBackupPayload(
                        settings = repository.settingsStore.getSettingsOnce(),
                        tasks = repository.getAllTasksOnce(),
                        rules = repository.getSmartSortRulesOnce(),
                        siteProfiles = repository.getSiteProfilesOnce(),
                        bookmarks = repository.getBookmarksOnce(),
                        schedules = repository.getSchedulesOnce()
                    )
                    val json = BackupManager.exportToJson(payload)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                    true
                }.getOrDefault(false)
            }
            _statusMessage.value = if (ok) "Backup exported successfully" else "Backup export failed"
        }
    }

    fun importBackupFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) {
                runCatching {
                    val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: return@runCatching -1
                    val parsed = BackupManager.importFromJson(json, repository.settingsStore.getSettingsOnce())
                        ?: return@runCatching -1
                    repository.settingsStore.saveAll(parsed.settings)
                    if (parsed.tasks.isNotEmpty()) repository.insertTasks(parsed.tasks)
                    parsed.rules.forEach { repository.upsertSmartSortRule(it) }
                    parsed.siteProfiles.forEach { repository.upsertSiteProfile(it) }
                    parsed.bookmarks.forEach { repository.addBookmark(it.title, it.url) }
                    parsed.schedules.forEach { repository.upsertSchedule(it) }
                    parsed.tasks.size
                }.getOrDefault(-1)
            }
            _statusMessage.value = if (count >= 0) "Restored settings & $count tasks" else "Invalid VDM backup file"
        }
    }

    fun parseTorrentUri(context: Context, uri: Uri, onParsed: (ParsedTorrentInfo?) -> Unit) {
        viewModelScope.launch {
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: return@runCatching null
                    TorrentParser.parseTorrentBytes(bytes)
                }.getOrNull()
            }
            onParsed(parsed)
        }
    }

    class Factory(
        private val repository: VdmRepository,
        private val engine: DownloadEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return VdmViewModel(repository, engine) as T
        }
    }
}
