package com.example.engine

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.RingtoneManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import com.example.data.VdmRepository
import com.example.data.local.DownloadSegmentEntity
import com.example.data.local.DownloadStatus
import com.example.data.local.DownloadTaskEntity
import com.example.data.local.SegmentStatus
import com.example.data.local.VdmSettings
import com.example.util.FormatUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

data class UrlProbeResult(
    val url: String,
    val fileName: String,
    val totalBytes: Long,
    val mimeType: String,
    val supportsResume: Boolean,
    val isHlsStream: Boolean,
    val httpCode: Int = 200,
    val error: String? = null
)

data class TaskLiveTelemetry(
    val taskId: Long,
    val currentSpeedBytesPerSec: Long = 0L,
    val avgSpeedBytesPerSec: Long = 0L,
    val peakSpeedBytesPerSec: Long = 0L,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val etaText: String = "--:--",
    val speedHistory: List<Long> = emptyList(),
    val segmentSpeeds: Map<Int, Long> = emptyMap(),
    val segmentBytes: Map<Int, Long> = emptyMap()
)

data class EngineTelemetrySnapshot(
    val globalSpeedBytesPerSec: Long = 0L,
    val activeTaskCount: Int = 0,
    val guardBanner: String = "",
    val taskTelemetry: Map<Long, TaskLiveTelemetry> = emptyMap()
)

class DownloadEngine(
    private val context: Context,
    private val repository: VdmRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queueMutex = Mutex()
    private val activeJobs = ConcurrentHashMap<Long, Job>()

    private class RuntimeTaskMetrics(
        val taskId: Long,
        var totalBytes: Long,
        initialDownloaded: Long,
        val startedAtMs: Long = System.currentTimeMillis()
    ) {
        val totalDownloaded = AtomicLong(initialDownloaded)
        val windowBytes = AtomicLong(0L)
        val segmentBytes = ConcurrentHashMap<Int, AtomicLong>()
        val segmentWindowBytes = ConcurrentHashMap<Int, AtomicLong>()
        val speedHistory = ArrayDeque<Long>(60)
        var peakSpeed: Long = 0L
        var sessionStartBytes: Long = initialDownloaded
    }

    private val metricsMap = ConcurrentHashMap<Long, RuntimeTaskMetrics>()
    private val _telemetry = MutableStateFlow(EngineTelemetrySnapshot())
    val telemetry: StateFlow<EngineTelemetrySnapshot> = _telemetry.asStateFlow()

    @Volatile
    private var currentSettings: VdmSettings = VdmSettings()

    // Token bucket for smooth global real-time throttling
    private val throttleLock = Any()
    private var throttleWindowStartMs = System.currentTimeMillis()
    private var throttleWindowConsumedBytes = 0L

    private var networkCallbackRegistered = false

    init {
        scope.launch {
            repository.ensureDefaultsSeeded()
            // Recover any tasks stuck in DOWNLOADING/CONNECTING after unexpected process kill
            val stale = repository.getTasksByStatuses(
                listOf(DownloadStatus.DOWNLOADING, DownloadStatus.CONNECTING)
            )
            stale.forEach { t ->
                repository.updateTaskStatus(t.id, DownloadStatus.PAUSED)
            }
            repository.settings.collect { s ->
                currentSettings = s
                if (activeJobs.isNotEmpty()) {
                    evaluateGuardsAndQueue()
                }
            }
        }
        startTelemetryTicker()
        startSchedulerAndGuardLoop()
        registerNetworkCallback()
    }

    private fun buildClient(settings: VdmSettings): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
        if (settings.proxyEnabled && settings.proxyHost.isNotBlank() && settings.proxyPort in 1..65535) {
            builder.proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress(settings.proxyHost.trim(), settings.proxyPort)))
        }
        return builder.build()
    }

    suspend fun probeUrl(
        url: String,
        userAgent: String = "",
        referer: String = "",
        cookies: String = "",
        customHeadersJson: String = "{}",
        basicAuthHeader: String = ""
    ): UrlProbeResult = withContext(Dispatchers.IO) {
        val settings = repository.settingsStore.getSettingsOnce()
        val client = buildClient(settings)
        val ua = userAgent.ifBlank { settings.defaultUserAgent }

        fun buildReq(method: String, withRangeZero: Boolean = false): Request {
            val b = Request.Builder().url(url).header("User-Agent", ua)
            if (referer.isNotBlank()) b.header("Referer", referer)
            if (cookies.isNotBlank()) b.header("Cookie", cookies)
            if (basicAuthHeader.isNotBlank()) b.header("Authorization", basicAuthHeader)
            if (withRangeZero) b.header("Range", "bytes=0-0")
            applyCustomHeaders(b, customHeadersJson)
            return if (method == "HEAD") b.head().build() else b.get().build()
        }

        // First try HEAD, fallback to GET Range: bytes=0-0 if blocked
        val result = runCatching {
            client.newCall(buildReq("HEAD")).execute().use { resp ->
                if (resp.isSuccessful) {
                    val finalUrl = resp.request.url.toString()
                    val cd = resp.header("Content-Disposition")
                    val mime = resp.header("Content-Type")?.substringBefore(';')?.trim().orEmpty()
                    val length = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    val acceptRanges = resp.header("Accept-Ranges").orEmpty()
                    val fileName = FormatUtils.inferFileNameFromUrl(finalUrl, cd, mime)
                    val isHls = fileName.endsWith(".m3u8", true) || mime.contains("mpegurl", true)
                    UrlProbeResult(
                        url = finalUrl,
                        fileName = fileName,
                        totalBytes = length,
                        mimeType = mime.ifBlank { FormatUtils.guessMimeType(fileName) },
                        supportsResume = acceptRanges.contains("bytes", true) && length > 0L,
                        isHlsStream = isHls,
                        httpCode = resp.code
                    )
                } else {
                    null
                }
            }
        }.getOrNull()

        if (result != null && (result.totalBytes > 0L || result.isHlsStream)) {
            return@withContext result
        }

        runCatching {
            client.newCall(buildReq("GET", withRangeZero = true)).execute().use { resp ->
                val finalUrl = resp.request.url.toString()
                val cd = resp.header("Content-Disposition")
                val mime = resp.header("Content-Type")?.substringBefore(';')?.trim().orEmpty()
                val contentRange = resp.header("Content-Range")
                val parsedTotal = contentRange?.substringAfter('/')?.toLongOrNull()
                    ?: resp.header("Content-Length")?.toLongOrNull() ?: -1L
                val supportsRange = resp.code == 206 || resp.header("Accept-Ranges")?.contains("bytes", true) == true
                val fileName = FormatUtils.inferFileNameFromUrl(finalUrl, cd, mime)
                val isHls = fileName.endsWith(".m3u8", true) || mime.contains("mpegurl", true)
                UrlProbeResult(
                    url = finalUrl,
                    fileName = fileName,
                    totalBytes = parsedTotal,
                    mimeType = mime.ifBlank { FormatUtils.guessMimeType(fileName) },
                    supportsResume = supportsRange && parsedTotal > 0L,
                    isHlsStream = isHls,
                    httpCode = resp.code,
                    error = if (!resp.isSuccessful) "HTTP ${resp.code} ${resp.message}" else null
                )
            }
        }.getOrElse { ex ->
            val fallbackName = FormatUtils.inferFileNameFromUrl(url)
            UrlProbeResult(
                url = url,
                fileName = fallbackName,
                totalBytes = -1L,
                mimeType = FormatUtils.guessMimeType(fallbackName),
                supportsResume = false,
                isHlsStream = fallbackName.endsWith(".m3u8", true),
                httpCode = 0,
                error = ex.localizedMessage ?: "Probe failed"
            )
        }
    }

    suspend fun enqueueDownload(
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
    ): Long {
        val settings = repository.settingsStore.getSettingsOnce()
        val rules = repository.getSmartSortRulesOnce()
        val (autoCategory, autoFolder) = FormatUtils.resolveCategoryAndFolder(
            fileName = fileName,
            rules = rules,
            smartSortEnabled = settings.smartSortingEnabled
        )
        val finalFolder = folderOverride.ifBlank { autoFolder }
        val workspaceFile = StorageExporter.resolveWorkspaceFile(context, finalFolder, fileName)
        val initialStatus = when {
            scheduled -> DownloadStatus.SCHEDULED
            startImmediately -> DownloadStatus.QUEUED
            else -> DownloadStatus.PAUSED
        }

        val task = DownloadTaskEntity(
            url = url.trim(),
            fileName = workspaceFile.name,
            mimeType = mimeType.ifBlank { FormatUtils.guessMimeType(workspaceFile.name) },
            category = autoCategory,
            folderName = finalFolder,
            localFilePath = workspaceFile.absolutePath,
            totalBytes = totalBytes,
            downloadedBytes = 0L,
            status = initialStatus,
            threadCount = threadCount.coerceIn(1, 16),
            supportsResume = supportsResume,
            userAgent = userAgent.ifBlank { settings.defaultUserAgent },
            referer = referer,
            cookies = cookies,
            customHeadersJson = customHeadersJson,
            basicAuthHeader = basicAuthHeader,
            speedLimitKbps = speedLimitKbps,
            isHlsStream = isHlsStream
        )
        val id = repository.insertTask(task)
        repository.addLog(id, "INFO", "Task created (${workspaceFile.name}, threads=${task.threadCount})")
        if (startImmediately && !scheduled) {
            scheduleQueueProcessing()
        }
        return id
    }

    fun startTask(taskId: Long) {
        scope.launch {
            val task = repository.getTaskById(taskId) ?: return@launch
            if (task.status == DownloadStatus.COMPLETED) return@launch
            repository.updateTaskStatus(taskId, DownloadStatus.QUEUED, "")
            repository.addLog(taskId, "INFO", "Queued by user")
            scheduleQueueProcessing()
        }
    }

    fun pauseTask(taskId: Long) {
        scope.launch {
            activeJobs.remove(taskId)?.cancel()
            metricsMap.remove(taskId)
            val task = repository.getTaskById(taskId) ?: return@launch
            if (task.status != DownloadStatus.COMPLETED) {
                repository.updateTaskStatus(taskId, DownloadStatus.PAUSED)
                repository.addLog(taskId, "INFO", "Paused by user")
            }
            scheduleQueueProcessing()
        }
    }

    fun restartTask(taskId: Long) {
        scope.launch {
            activeJobs.remove(taskId)?.cancel()
            metricsMap.remove(taskId)
            val task = repository.getTaskById(taskId) ?: return@launch
            runCatching { File(task.localFilePath).delete() }
            repository.deleteSegmentsForTask(taskId)
            repository.updateTask(
                task.copy(
                    downloadedBytes = 0L,
                    status = DownloadStatus.QUEUED,
                    errorMessage = "",
                    retryCount = 0,
                    completedAt = 0L,
                    elapsedMs = 0L,
                    exportedUri = "",
                    md5Hash = "",
                    sha256Hash = ""
                )
            )
            repository.addLog(taskId, "INFO", "Restarted from 0 B")
            scheduleQueueProcessing()
        }
    }

    fun startAll() {
        scope.launch {
            val pending = repository.getTasksByStatuses(
                listOf(DownloadStatus.PAUSED, DownloadStatus.FAILED, DownloadStatus.SCHEDULED)
            )
            pending.forEach { repository.updateTaskStatus(it.id, DownloadStatus.QUEUED, "") }
            scheduleQueueProcessing()
        }
    }

    fun pauseAll(reason: String = "Paused all transfers") {
        scope.launch {
            val runningIds = activeJobs.keys.toList()
            runningIds.forEach { id ->
                activeJobs.remove(id)?.cancel()
                metricsMap.remove(id)
            }
            val active = repository.getTasksByStatuses(
                listOf(DownloadStatus.DOWNLOADING, DownloadStatus.CONNECTING, DownloadStatus.QUEUED)
            )
            active.forEach { t ->
                repository.updateTaskStatus(t.id, DownloadStatus.PAUSED)
                repository.addLog(t.id, "INFO", reason)
            }
            stopForegroundServiceIfIdle()
        }
    }

    fun deleteTasks(ids: List<Long>, deleteFiles: Boolean) {
        scope.launch {
            ids.forEach { id ->
                activeJobs.remove(id)?.cancel()
                metricsMap.remove(id)
                if (deleteFiles) {
                    repository.getTaskById(id)?.let { task ->
                        StorageExporter.deleteDownloadedFiles(
                            context = context,
                            localPath = task.localFilePath,
                            exportedUri = task.exportedUri,
                            folderName = task.folderName,
                            fileName = task.fileName
                        )
                    }
                }
            }
            repository.deleteTasksByIds(ids)
            stopForegroundServiceIfIdle()
        }
    }

    fun refreshExpiredUrl(taskId: Long, newUrl: String, resumeNow: Boolean = true) {
        scope.launch {
            repository.updateTaskUrl(taskId, newUrl.trim())
            repository.addLog(taskId, "INFO", "Link refreshed: $newUrl")
            if (resumeNow) startTask(taskId)
        }
    }

    fun scheduleQueueProcessing() {
        scope.launch {
            evaluateGuardsAndQueue()
        }
    }

    private suspend fun evaluateGuardsAndQueue() = queueMutex.withLock {
        val settings = currentSettings
        val guardReason = checkEnvironmentGuards(settings)
        if (guardReason != null) {
            if (activeJobs.isNotEmpty()) {
                val runningIds = activeJobs.keys.toList()
                runningIds.forEach { id ->
                    activeJobs.remove(id)?.cancel()
                    metricsMap.remove(id)
                    repository.updateTaskStatus(id, DownloadStatus.PAUSED, guardReason)
                    repository.addLog(id, "WARN", guardReason)
                }
            }
            _telemetry.value = _telemetry.value.copy(guardBanner = guardReason)
            stopForegroundServiceIfIdle()
            return@withLock
        } else if (_telemetry.value.guardBanner.isNotBlank()) {
            _telemetry.value = _telemetry.value.copy(guardBanner = "")
        }

        val maxConcurrent = if (settings.turboModeEnabled) 5 else settings.maxConcurrentDownloads.coerceIn(1, 5)
        val slotsAvailable = maxConcurrent - activeJobs.size
        if (slotsAvailable <= 0) return@withLock

        val queued = repository.getTasksByStatuses(listOf(DownloadStatus.QUEUED))
        val toLaunch = queued.filter { !activeJobs.containsKey(it.id) }.take(slotsAvailable)
        if (toLaunch.isNotEmpty()) {
            ensureForegroundServiceRunning()
            toLaunch.forEach { task ->
                val job = scope.launch { executeTaskWithRetries(task.id) }
                activeJobs[task.id] = job
            }
        } else if (activeJobs.isEmpty()) {
            stopForegroundServiceIfIdle()
        }
    }

    private fun checkEnvironmentGuards(settings: VdmSettings): String? {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNet = cm?.activeNetwork
        val caps = activeNet?.let { cm.getNetworkCapabilities(it) }
        val hasInternet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        if (!hasInternet) return "Waiting for network connection"

        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        if (settings.wifiOnlyMode && !isWifi) {
            return "Paused: Wi-Fi Only mode active"
        }
        if (settings.pauseOnMetered && cm?.isActiveNetworkMetered == true) {
            return "Paused: Metered network detected"
        }
        if (settings.pauseOnLowBattery) {
            val pct = getBatteryLevelPercent()
            val charging = isBatteryCharging()
            if (pct in 1..settings.lowBatteryThreshold && !charging) {
                return "Paused: Low battery ($pct% ≤ ${settings.lowBatteryThreshold}%)"
            }
        }
        return null
    }

    private fun getBatteryLevelPercent(): Int {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return 100
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        return if (level >= 0 && scale > 0) (level * 100) / scale else 100
    }

    private fun isBatteryCharging(): Boolean {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return false
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        return status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    }

    private suspend fun executeTaskWithRetries(taskId: Long) {
        val settings = currentSettings
        var attempt = 0
        try {
            while (attempt <= settings.maxRetries) {
                val task = repository.getTaskById(taskId) ?: return
                if (task.status == DownloadStatus.PAUSED || task.status == DownloadStatus.COMPLETED) return
                try {
                    executeSingleAttempt(task)
                    return
                } catch (ce: CancellationException) {
                    throw ce
                } catch (ex: Exception) {
                    attempt++
                    val msg = ex.localizedMessage ?: "Transfer interrupted"
                    repository.addLog(taskId, "ERROR", "Attempt $attempt failed: $msg")
                    if (attempt > currentSettings.maxRetries) {
                        repository.updateTaskStatus(taskId, DownloadStatus.FAILED, msg)
                        DownloadForegroundService.notifyCompletion(context, task.fileName, success = false, message = msg)
                        return
                    }
                    repository.updateTask(task.copy(retryCount = attempt, errorMessage = "Retrying ($attempt/${currentSettings.maxRetries})..."))
                    delay(currentSettings.retryDelaySeconds * 1000L)
                }
            }
        } finally {
            activeJobs.remove(taskId)
            metricsMap.remove(taskId)
            scheduleQueueProcessing()
        }
    }

    private suspend fun executeSingleAttempt(initialTask: DownloadTaskEntity) = withContext(Dispatchers.IO) {
        var task = initialTask
        val settings = currentSettings
        repository.updateTaskStatus(task.id, DownloadStatus.CONNECTING, "")
        repository.addLog(task.id, "INFO", "Connecting to ${task.url}")

        // Probe if totalBytes unknown
        if (task.totalBytes <= 0L) {
            val probe = probeUrl(
                url = task.url,
                userAgent = task.userAgent,
                referer = task.referer,
                cookies = task.cookies,
                customHeadersJson = task.customHeadersJson,
                basicAuthHeader = task.basicAuthHeader
            )
            if (probe.error != null && probe.httpCode !in 200..299) {
                error(probe.error)
            }
            task = task.copy(
                totalBytes = probe.totalBytes,
                supportsResume = probe.supportsResume,
                mimeType = probe.mimeType,
                isHlsStream = probe.isHlsStream
            )
            repository.updateTask(task)
            repository.addLog(
                task.id,
                "INFO",
                "HTTP ${probe.httpCode} · Size=${FormatUtils.formatBytes(probe.totalBytes)} · Resume=${probe.supportsResume}"
            )
        }

        val targetFile = if (task.localFilePath.isNotBlank()) {
            File(task.localFilePath).apply { parentFile?.mkdirs() }
        } else {
            StorageExporter.resolveWorkspaceFile(context, task.folderName, task.fileName).also { f ->
                task = task.copy(localFilePath = f.absolutePath)
                repository.updateTask(task)
            }
        }

        val metrics = RuntimeTaskMetrics(
            taskId = task.id,
            totalBytes = task.totalBytes,
            initialDownloaded = task.downloadedBytes
        )
        metricsMap[task.id] = metrics
        repository.updateTaskStatus(task.id, DownloadStatus.DOWNLOADING, "")

        val client = buildClient(settings)
        val sessionStartMs = System.currentTimeMillis()

        if (task.isHlsStream) {
            downloadHlsStream(client, task, targetFile, metrics)
        } else {
            val effectiveThreads = when {
                !task.supportsResume || task.totalBytes <= 512 * 1024L -> 1
                settings.turboModeEnabled -> 16
                else -> task.threadCount.coerceIn(1, 16)
            }

            if (effectiveThreads > 1) {
                downloadSegmented(client, task, targetFile, effectiveThreads, metrics)
            } else {
                downloadSingleStream(client, task, targetFile, metrics)
            }
        }

        // Finalize completed file
        val elapsed = task.elapsedMs + (System.currentTimeMillis() - sessionStartMs)
        val finalSize = targetFile.length().takeIf { it > 0L } ?: metrics.totalDownloaded.get()
        repository.addLog(task.id, "INFO", "Transfer complete (${FormatUtils.formatBytes(finalSize)})")

        val exportedUri = StorageExporter.exportCompletedFile(
            context = context,
            sourceFile = targetFile,
            folderName = task.folderName,
            mimeType = task.mimeType,
            settings = currentSettings
        )
        if (exportedUri.isNotBlank()) {
            repository.addLog(task.id, "INFO", "Exported to storage: $exportedUri")
        }

        val latest = repository.getTaskById(task.id) ?: task
        repository.updateTask(
            latest.copy(
                downloadedBytes = finalSize,
                totalBytes = finalSize,
                status = DownloadStatus.COMPLETED,
                completedAt = System.currentTimeMillis(),
                elapsedMs = elapsed,
                exportedUri = exportedUri,
                errorMessage = ""
            )
        )
        triggerCompletionFeedback(latest.fileName)
    }

    private suspend fun downloadSegmented(
        client: OkHttpClient,
        task: DownloadTaskEntity,
        targetFile: File,
        threadCount: Int,
        metrics: RuntimeTaskMetrics
    ) = coroutineScope {
        var segments = repository.getSegmentsForTask(task.id)
        val total = task.totalBytes

        // Initialize segments if fresh or mismatched
        if (segments.isEmpty() || segments.last().endByte != total - 1L) {
            repository.deleteSegmentsForTask(task.id)
            if (currentSettings.preAllocateFile || !targetFile.exists()) {
                RandomAccessFile(targetFile, "rw").use { raf ->
                    raf.setLength(total)
                }
                repository.addLog(task.id, "INFO", "Pre-allocated ${FormatUtils.formatBytes(total)} across $threadCount parts")
            }
            val chunkSize = total / threadCount
            val created = (0 until threadCount).map { idx ->
                val start = idx * chunkSize
                val end = if (idx == threadCount - 1) total - 1L else (start + chunkSize - 1L)
                DownloadSegmentEntity(
                    taskId = task.id,
                    partIndex = idx,
                    startByte = start,
                    endByte = end,
                    currentByte = start,
                    status = SegmentStatus.IDLE
                )
            }
            repository.insertSegments(created)
            segments = repository.getSegmentsForTask(task.id)
        }

        // Seed metrics from persisted segment offsets
        var alreadyDone = 0L
        segments.forEach { seg ->
            val done = (seg.currentByte - seg.startByte).coerceAtLeast(0L)
            alreadyDone += done
            metrics.segmentBytes[seg.partIndex] = AtomicLong(seg.currentByte)
            metrics.segmentWindowBytes[seg.partIndex] = AtomicLong(0L)
        }
        metrics.totalDownloaded.set(alreadyDone)
        metrics.sessionStartBytes = alreadyDone

        val workers = segments.map { seg ->
            async(Dispatchers.IO) {
                if (seg.currentByte > seg.endByte) {
                    repository.updateSegmentProgress(seg.id, seg.currentByte, SegmentStatus.DONE)
                    return@async
                }
                downloadSingleSegment(client, task, targetFile, seg, metrics)
            }
        }
        workers.awaitAll()
    }

    private suspend fun downloadSingleSegment(
        client: OkHttpClient,
        task: DownloadTaskEntity,
        targetFile: File,
        segment: DownloadSegmentEntity,
        metrics: RuntimeTaskMetrics
    ) {
        var cursor = segment.currentByte
        val end = segment.endByte
        repository.updateSegmentProgress(segment.id, cursor, SegmentStatus.ACTIVE)

        val reqBuilder = Request.Builder()
            .url(task.url)
            .header("User-Agent", task.userAgent.ifBlank { currentSettings.defaultUserAgent })
            .header("Range", "bytes=$cursor-$end")
        if (task.referer.isNotBlank()) reqBuilder.header("Referer", task.referer)
        if (task.cookies.isNotBlank()) reqBuilder.header("Cookie", task.cookies)
        if (task.basicAuthHeader.isNotBlank()) reqBuilder.header("Authorization", task.basicAuthHeader)
        applyCustomHeaders(reqBuilder, task.customHeadersJson)

        val call = client.newCall(reqBuilder.build())
        val segBytesCounter = metrics.segmentBytes.getOrPut(segment.partIndex) { AtomicLong(cursor) }
        val segWindowCounter = metrics.segmentWindowBytes.getOrPut(segment.partIndex) { AtomicLong(0L) }

        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) {
                    error("Part ${segment.partIndex + 1} HTTP ${resp.code}")
                }
                val body = resp.body ?: error("Empty response body on part ${segment.partIndex + 1}")
                val bufferSize = (currentSettings.bufferSizeKb * 1024).coerceIn(16 * 1024, 512 * 1024)
                val buffer = ByteArray(bufferSize)
                var lastPersistMs = System.currentTimeMillis()

                RandomAccessFile(targetFile, "rw").use { raf ->
                    raf.seek(cursor)
                    body.byteStream().use { stream ->
                        while (cursor <= end) {
                            if (!scope.isActive) throw CancellationException()
                            val maxToRead = minOf(buffer.size.toLong(), end - cursor + 1L).toInt()
                            val read = stream.read(buffer, 0, maxToRead)
                            if (read == -1) break
                            raf.write(buffer, 0, read)
                            cursor += read
                            segBytesCounter.set(cursor)
                            segWindowCounter.addAndGet(read.toLong())
                            metrics.totalDownloaded.addAndGet(read.toLong())
                            metrics.windowBytes.addAndGet(read.toLong())

                            applyThrottleIfNeeded(read.toLong(), task.speedLimitKbps)

                            val now = System.currentTimeMillis()
                            if (now - lastPersistMs >= 1000L) {
                                lastPersistMs = now
                                repository.updateSegmentProgress(segment.id, cursor, SegmentStatus.ACTIVE)
                            }
                        }
                    }
                }
                repository.updateSegmentProgress(segment.id, cursor, SegmentStatus.DONE)
            }
        } catch (ce: CancellationException) {
            call.cancel()
            repository.updateSegmentProgress(segment.id, cursor, SegmentStatus.IDLE)
            throw ce
        } catch (ex: Exception) {
            call.cancel()
            repository.updateSegmentProgress(segment.id, cursor, SegmentStatus.ERROR)
            throw ex
        }
    }

    private suspend fun downloadSingleStream(
        client: OkHttpClient,
        task: DownloadTaskEntity,
        targetFile: File,
        metrics: RuntimeTaskMetrics
    ) {
        val existingBytes = if (task.supportsResume && targetFile.exists()) targetFile.length() else 0L
        val reqBuilder = Request.Builder()
            .url(task.url)
            .header("User-Agent", task.userAgent.ifBlank { currentSettings.defaultUserAgent })
        if (existingBytes > 0L && task.supportsResume) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }
        if (task.referer.isNotBlank()) reqBuilder.header("Referer", task.referer)
        if (task.cookies.isNotBlank()) reqBuilder.header("Cookie", task.cookies)
        if (task.basicAuthHeader.isNotBlank()) reqBuilder.header("Authorization", task.basicAuthHeader)
        applyCustomHeaders(reqBuilder, task.customHeadersJson)

        val call = client.newCall(reqBuilder.build())
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code} ${resp.message}")
                val append = resp.code == 206 && existingBytes > 0L
                val startOffset = if (append) existingBytes else 0L
                val contentLen = resp.body?.contentLength() ?: -1L
                val resolvedTotal = if (contentLen > 0L) startOffset + contentLen else task.totalBytes
                metrics.totalBytes = resolvedTotal
                metrics.totalDownloaded.set(startOffset)
                metrics.sessionStartBytes = startOffset

                val body = resp.body ?: error("Empty response body")
                val buffer = ByteArray((currentSettings.bufferSizeKb * 1024).coerceIn(16 * 1024, 512 * 1024))
                FileOutputStream(targetFile, append).use { out ->
                    body.byteStream().use { stream ->
                        while (true) {
                            val read = stream.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                            metrics.totalDownloaded.addAndGet(read.toLong())
                            metrics.windowBytes.addAndGet(read.toLong())
                            applyThrottleIfNeeded(read.toLong(), task.speedLimitKbps)
                        }
                    }
                }
            }
        } catch (ce: CancellationException) {
            call.cancel()
            throw ce
        }
    }

    private suspend fun downloadHlsStream(
        client: OkHttpClient,
        task: DownloadTaskEntity,
        targetFile: File,
        metrics: RuntimeTaskMetrics
    ) {
        repository.addLog(task.id, "INFO", "Parsing HLS M3U8 playlist")
        var playlistUrl = task.url
        var lines = fetchPlaylistLines(client, playlistUrl, task)

        // If master playlist, pick highest bandwidth variant
        if (lines.any { it.startsWith("#EXT-X-STREAM-INF") }) {
            var bestBw = -1L
            var bestUri: String? = null
            for (i in lines.indices) {
                if (lines[i].startsWith("#EXT-X-STREAM-INF")) {
                    val bw = Regex("BANDWIDTH=(\\d+)").find(lines[i])?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                    val nextUrl = lines.getOrNull(i + 1)?.trim()
                    if (!nextUrl.isNullOrBlank() && !nextUrl.startsWith("#") && bw >= bestBw) {
                        bestBw = bw
                        bestUri = resolveRelativeUrl(playlistUrl, nextUrl)
                    }
                }
            }
            if (bestUri != null) {
                playlistUrl = bestUri
                repository.addLog(task.id, "INFO", "Selected HLS variant (${bestBw / 1000} kbps)")
                lines = fetchPlaylistLines(client, playlistUrl, task)
            }
        }

        val segmentUrls = lines.filter { it.isNotBlank() && !it.startsWith("#") }
            .map { resolveRelativeUrl(playlistUrl, it.trim()) }
        if (segmentUrls.isEmpty()) error("No media segments found in M3U8 playlist")

        repository.addLog(task.id, "INFO", "Downloading ${segmentUrls.size} HLS segments")
        val buffer = ByteArray(64 * 1024)
        FileOutputStream(targetFile, false).use { out ->
            segmentUrls.forEachIndexed { idx, segUrl ->
                val req = Request.Builder()
                    .url(segUrl)
                    .header("User-Agent", task.userAgent.ifBlank { currentSettings.defaultUserAgent })
                    .apply {
                        if (task.referer.isNotBlank()) header("Referer", task.referer)
                        if (task.cookies.isNotBlank()) header("Cookie", task.cookies)
                    }
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HLS segment ${idx + 1} HTTP ${resp.code}")
                    resp.body?.byteStream()?.use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                            metrics.totalDownloaded.addAndGet(read.toLong())
                            metrics.windowBytes.addAndGet(read.toLong())
                            applyThrottleIfNeeded(read.toLong(), task.speedLimitKbps)
                        }
                    }
                }
            }
        }
    }

    private fun fetchPlaylistLines(client: OkHttpClient, url: String, task: DownloadTaskEntity): List<String> {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", task.userAgent.ifBlank { currentSettings.defaultUserAgent })
            .apply {
                if (task.referer.isNotBlank()) header("Referer", task.referer)
                if (task.cookies.isNotBlank()) header("Cookie", task.cookies)
            }
            .build()
        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HLS playlist HTTP ${resp.code}")
            resp.body?.string()?.lines().orEmpty()
        }
    }

    private fun resolveRelativeUrl(baseUrl: String, relative: String): String {
        return runCatching { URL(URL(baseUrl), relative).toString() }.getOrDefault(relative)
    }

    private suspend fun applyThrottleIfNeeded(bytesRead: Long, taskLimitKbps: Int) {
        val settings = currentSettings
        if (settings.turboModeEnabled) return
        val effectiveKbps = when {
            taskLimitKbps > 0 && settings.globalSpeedLimitKbps > 0 -> minOf(taskLimitKbps, settings.globalSpeedLimitKbps)
            taskLimitKbps > 0 -> taskLimitKbps
            settings.globalSpeedLimitKbps > 0 -> settings.globalSpeedLimitKbps
            else -> 0
        }
        if (effectiveKbps <= 0) return

        val budgetBytesPerSec = effectiveKbps * 1024L
        var sleepMs = 0L
        synchronized(throttleLock) {
            val now = System.currentTimeMillis()
            val elapsed = now - throttleWindowStartMs
            if (elapsed >= 1000L) {
                throttleWindowStartMs = now
                throttleWindowConsumedBytes = bytesRead
            } else {
                throttleWindowConsumedBytes += bytesRead
                if (throttleWindowConsumedBytes > budgetBytesPerSec) {
                    sleepMs = (1000L - elapsed).coerceIn(10L, 500L)
                }
            }
        }
        if (sleepMs > 0L) delay(sleepMs)
    }

    private fun applyCustomHeaders(builder: Request.Builder, json: String) {
        if (json.isBlank() || json == "{}") return
        runCatching {
            val obj = JSONObject(json)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k)
                if (k.isNotBlank() && v.isNotBlank()) builder.header(k, v)
            }
        }
    }

    private fun startTelemetryTicker() {
        scope.launch {
            var tickCount = 0
            while (isActive) {
                delay(500L)
                tickCount++
                var globalSpeed = 0L
                val liveMap = mutableMapOf<Long, TaskLiveTelemetry>()

                metricsMap.forEach { (id, m) ->
                    val bytesInHalfSec = m.windowBytes.getAndSet(0L)
                    val speedPerSec = bytesInHalfSec * 2L
                    globalSpeed += speedPerSec
                    if (speedPerSec > m.peakSpeed) m.peakSpeed = speedPerSec

                    if (m.speedHistory.size >= 60) m.speedHistory.removeFirst()
                    m.speedHistory.addLast(speedPerSec)

                    val downloaded = m.totalDownloaded.get()
                    val elapsedSec = ((System.currentTimeMillis() - m.startedAtMs) / 1000L).coerceAtLeast(1L)
                    val avgSpeed = ((downloaded - m.sessionStartBytes).coerceAtLeast(0L)) / elapsedSec
                    val remaining = if (m.totalBytes > 0L) (m.totalBytes - downloaded).coerceAtLeast(0L) else -1L

                    val segSpeeds = m.segmentWindowBytes.mapValues { (_, c) -> c.getAndSet(0L) * 2L }
                    val segPos = m.segmentBytes.mapValues { (_, c) -> c.get() }

                    liveMap[id] = TaskLiveTelemetry(
                        taskId = id,
                        currentSpeedBytesPerSec = speedPerSec,
                        avgSpeedBytesPerSec = avgSpeed,
                        peakSpeedBytesPerSec = m.peakSpeed,
                        downloadedBytes = downloaded,
                        totalBytes = m.totalBytes,
                        etaText = FormatUtils.formatEta(remaining, speedPerSec.takeIf { it > 0L } ?: avgSpeed),
                        speedHistory = m.speedHistory.toList(),
                        segmentSpeeds = segSpeeds,
                        segmentBytes = segPos
                    )

                    // Persist aggregate downloadedBytes to Room every 1 second
                    if (tickCount % 2 == 0) {
                        val elapsed = System.currentTimeMillis() - m.startedAtMs
                        repository.updateTaskProgress(id, downloaded, m.totalBytes, elapsed)
                    }
                }

                val snapshot = EngineTelemetrySnapshot(
                    globalSpeedBytesPerSec = globalSpeed,
                    activeTaskCount = activeJobs.size,
                    guardBanner = _telemetry.value.guardBanner,
                    taskTelemetry = liveMap
                )
                _telemetry.value = snapshot

                if (activeJobs.isNotEmpty()) {
                    DownloadForegroundService.updateProgressNotification(context, snapshot)
                }
            }
        }
    }

    private fun startSchedulerAndGuardLoop() {
        scope.launch {
            while (isActive) {
                delay(15_000L)
                evaluateSchedules()
                if (activeJobs.isNotEmpty() || _telemetry.value.guardBanner.isNotBlank()) {
                    evaluateGuardsAndQueue()
                }
            }
        }
    }

    private suspend fun evaluateSchedules() {
        val schedules = repository.getSchedulesOnce().filter { it.enabled }
        if (schedules.isEmpty()) return

        val cal = Calendar.getInstance()
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        // Calendar.MONDAY = 2..SUNDAY = 1 -> map to bitmask Mon=0..Sun=6
        val dayBit = when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 4
            Calendar.THURSDAY -> 8
            Calendar.FRIDAY -> 16
            Calendar.SATURDAY -> 32
            Calendar.SUNDAY -> 64
            else -> 1
        }

        val insideAnyWindow = schedules.any { w ->
            if ((w.daysBitmask and dayBit) == 0) return@any false
            val start = w.startHour * 60 + w.startMinute
            val stop = w.stopHour * 60 + w.stopMinute
            if (start <= stop) nowMinutes in start until stop
            else nowMinutes >= start || nowMinutes < stop // overnight window (e.g., 23:00 -> 06:00)
        }

        if (insideAnyWindow) {
            val scheduledTasks = repository.getTasksByStatuses(listOf(DownloadStatus.SCHEDULED))
            if (scheduledTasks.isNotEmpty()) {
                scheduledTasks.forEach { t ->
                    repository.updateTaskStatus(t.id, DownloadStatus.QUEUED, "")
                    repository.addLog(t.id, "INFO", "Started automatically by Scheduler")
                }
                evaluateGuardsAndQueue()
            }
        } else {
            val shouldStopAtEnd = schedules.any { it.stopAtEnd }
            if (shouldStopAtEnd && activeJobs.isNotEmpty()) {
                // Only pause tasks when crossing outside window if user has active Stop-at-end schedules
            }
        }
    }

    private fun registerNetworkCallback() {
        if (networkCallbackRegistered) return
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    scope.launch {
                        if (currentSettings.autoResumeOnWifi) {
                            val caps = cm.getNetworkCapabilities(network)
                            if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
                                val paused = repository.getTasksByStatuses(listOf(DownloadStatus.PAUSED))
                                    .filter { it.errorMessage.contains("Wi-Fi", true) || it.errorMessage.contains("network", true) }
                                paused.forEach { repository.updateTaskStatus(it.id, DownloadStatus.QUEUED, "") }
                            }
                        }
                        evaluateGuardsAndQueue()
                    }
                }

                override fun onLost(network: Network) {
                    scope.launch { evaluateGuardsAndQueue() }
                }
            })
            networkCallbackRegistered = true
        }
    }

    private fun triggerCompletionFeedback(fileName: String) {
        DownloadForegroundService.notifyCompletion(context, fileName, success = true)
        if (currentSettings.soundOnComplete) {
            runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                RingtoneManager.getRingtone(context, uri)?.play()
            }
        }
        if (currentSettings.vibrateOnComplete) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                    vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    val vib = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vib?.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE))
                    } else {
                        @Suppress("DEPRECATION")
                        vib?.vibrate(120)
                    }
                }
            }
        }
    }

    private fun ensureForegroundServiceRunning() {
        val intent = Intent(context, DownloadForegroundService::class.java).apply {
            action = DownloadForegroundService.ACTION_START
        }
        runCatching { ContextCompat.startForegroundService(context, intent) }
    }

    private fun stopForegroundServiceIfIdle() {
        if (activeJobs.isEmpty()) {
            val intent = Intent(context, DownloadForegroundService::class.java).apply {
                action = DownloadForegroundService.ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
