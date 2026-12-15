package com.example.util

import com.example.data.local.BrowserBookmarkEntity
import com.example.data.local.DownloadStatus
import com.example.data.local.DownloadTaskEntity
import com.example.data.local.ScheduleWindowEntity
import com.example.data.local.SiteProfileEntity
import com.example.data.local.SmartSortRuleEntity
import com.example.data.local.VdmSettings
import org.json.JSONArray
import org.json.JSONObject

data class VdmBackupPayload(
    val settings: VdmSettings,
    val tasks: List<DownloadTaskEntity>,
    val rules: List<SmartSortRuleEntity>,
    val siteProfiles: List<SiteProfileEntity>,
    val bookmarks: List<BrowserBookmarkEntity>,
    val schedules: List<ScheduleWindowEntity>
)

object BackupManager {
    fun exportToJson(payload: VdmBackupPayload): String {
        val root = JSONObject()
        root.put("format", "VDM_BACKUP_V1")
        root.put("exportedAt", System.currentTimeMillis())

        val s = payload.settings
        root.put("settings", JSONObject().apply {
            put("maxConcurrentDownloads", s.maxConcurrentDownloads)
            put("defaultThreadCount", s.defaultThreadCount)
            put("globalSpeedLimitKbps", s.globalSpeedLimitKbps)
            put("turboModeEnabled", s.turboModeEnabled)
            put("wifiOnlyMode", s.wifiOnlyMode)
            put("pauseOnMetered", s.pauseOnMetered)
            put("autoResumeOnWifi", s.autoResumeOnWifi)
            put("pauseOnLowBattery", s.pauseOnLowBattery)
            put("lowBatteryThreshold", s.lowBatteryThreshold)
            put("preAllocateFile", s.preAllocateFile)
            put("bufferSizeKb", s.bufferSizeKb)
            put("maxRetries", s.maxRetries)
            put("retryDelaySeconds", s.retryDelaySeconds)
            put("clipboardAutoDetect", s.clipboardAutoDetect)
            put("smartSortingEnabled", s.smartSortingEnabled)
            put("soundOnComplete", s.soundOnComplete)
            put("vibrateOnComplete", s.vibrateOnComplete)
            put("autoStartOnBoot", s.autoStartOnBoot)
            put("defaultUserAgent", s.defaultUserAgent)
            put("proxyEnabled", s.proxyEnabled)
            put("proxyHost", s.proxyHost)
            put("proxyPort", s.proxyPort)
            put("exportToPublicDownloads", s.exportToPublicDownloads)
            put("browserDarkCss", s.browserDarkCss)
            put("browserDesktopMode", s.browserDesktopMode)
            put("browserBlockPopups", s.browserBlockPopups)
            put("browserSnifferEnabled", s.browserSnifferEnabled)
        })

        root.put("tasks", JSONArray().apply {
            payload.tasks.forEach { t ->
                put(JSONObject().apply {
                    put("url", t.url)
                    put("fileName", t.fileName)
                    put("mimeType", t.mimeType)
                    put("category", t.category)
                    put("folderName", t.folderName)
                    put("totalBytes", t.totalBytes)
                    put("threadCount", t.threadCount)
                    put("userAgent", t.userAgent)
                    put("referer", t.referer)
                    put("cookies", t.cookies)
                    put("speedLimitKbps", t.speedLimitKbps)
                })
            }
        })

        root.put("rules", JSONArray().apply {
            payload.rules.forEach { r ->
                put(JSONObject().apply {
                    put("categoryName", r.categoryName)
                    put("folderName", r.folderName)
                    put("extensionsCsv", r.extensionsCsv)
                    put("enabled", r.enabled)
                })
            }
        })

        root.put("siteProfiles", JSONArray().apply {
            payload.siteProfiles.forEach { p ->
                put(JSONObject().apply {
                    put("domainPattern", p.domainPattern)
                    put("userAgent", p.userAgent)
                    put("customCookies", p.customCookies)
                    put("defaultThreads", p.defaultThreads)
                    put("defaultFolder", p.defaultFolder)
                })
            }
        })

        root.put("bookmarks", JSONArray().apply {
            payload.bookmarks.forEach { b ->
                put(JSONObject().apply {
                    put("title", b.title)
                    put("url", b.url)
                })
            }
        })

        root.put("schedules", JSONArray().apply {
            payload.schedules.forEach { w ->
                put(JSONObject().apply {
                    put("label", w.label)
                    put("enabled", w.enabled)
                    put("startHour", w.startHour)
                    put("startMinute", w.startMinute)
                    put("stopHour", w.stopHour)
                    put("stopMinute", w.stopMinute)
                    put("daysBitmask", w.daysBitmask)
                    put("wifiOnly", w.wifiOnly)
                    put("stopAtEnd", w.stopAtEnd)
                })
            }
        })

        return root.toString(2)
    }

    fun importFromJson(json: String, currentSettings: VdmSettings): VdmBackupPayload? {
        return runCatching {
            val root = JSONObject(json)
            val sObj = root.optJSONObject("settings")
            val settings = if (sObj != null) {
                currentSettings.copy(
                    maxConcurrentDownloads = sObj.optInt("maxConcurrentDownloads", currentSettings.maxConcurrentDownloads),
                    defaultThreadCount = sObj.optInt("defaultThreadCount", currentSettings.defaultThreadCount),
                    globalSpeedLimitKbps = sObj.optInt("globalSpeedLimitKbps", currentSettings.globalSpeedLimitKbps),
                    turboModeEnabled = sObj.optBoolean("turboModeEnabled", currentSettings.turboModeEnabled),
                    wifiOnlyMode = sObj.optBoolean("wifiOnlyMode", currentSettings.wifiOnlyMode),
                    pauseOnMetered = sObj.optBoolean("pauseOnMetered", currentSettings.pauseOnMetered),
                    autoResumeOnWifi = sObj.optBoolean("autoResumeOnWifi", currentSettings.autoResumeOnWifi),
                    pauseOnLowBattery = sObj.optBoolean("pauseOnLowBattery", currentSettings.pauseOnLowBattery),
                    lowBatteryThreshold = sObj.optInt("lowBatteryThreshold", currentSettings.lowBatteryThreshold),
                    preAllocateFile = sObj.optBoolean("preAllocateFile", currentSettings.preAllocateFile),
                    bufferSizeKb = sObj.optInt("bufferSizeKb", currentSettings.bufferSizeKb),
                    maxRetries = sObj.optInt("maxRetries", currentSettings.maxRetries),
                    retryDelaySeconds = sObj.optInt("retryDelaySeconds", currentSettings.retryDelaySeconds),
                    clipboardAutoDetect = sObj.optBoolean("clipboardAutoDetect", currentSettings.clipboardAutoDetect),
                    smartSortingEnabled = sObj.optBoolean("smartSortingEnabled", currentSettings.smartSortingEnabled),
                    soundOnComplete = sObj.optBoolean("soundOnComplete", currentSettings.soundOnComplete),
                    vibrateOnComplete = sObj.optBoolean("vibrateOnComplete", currentSettings.vibrateOnComplete),
                    autoStartOnBoot = sObj.optBoolean("autoStartOnBoot", currentSettings.autoStartOnBoot),
                    defaultUserAgent = sObj.optString("defaultUserAgent", currentSettings.defaultUserAgent),
                    proxyEnabled = sObj.optBoolean("proxyEnabled", currentSettings.proxyEnabled),
                    proxyHost = sObj.optString("proxyHost", currentSettings.proxyHost),
                    proxyPort = sObj.optInt("proxyPort", currentSettings.proxyPort),
                    exportToPublicDownloads = sObj.optBoolean("exportToPublicDownloads", currentSettings.exportToPublicDownloads),
                    browserDarkCss = sObj.optBoolean("browserDarkCss", currentSettings.browserDarkCss),
                    browserDesktopMode = sObj.optBoolean("browserDesktopMode", currentSettings.browserDesktopMode),
                    browserBlockPopups = sObj.optBoolean("browserBlockPopups", currentSettings.browserBlockPopups),
                    browserSnifferEnabled = sObj.optBoolean("browserSnifferEnabled", currentSettings.browserSnifferEnabled)
                )
            } else currentSettings

            val tasks = mutableListOf<DownloadTaskEntity>()
            root.optJSONArray("tasks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val url = o.optString("url")
                    if (url.isNotBlank()) {
                        tasks += DownloadTaskEntity(
                            url = url,
                            fileName = o.optString("fileName", FormatUtils.inferFileNameFromUrl(url)),
                            mimeType = o.optString("mimeType", "application/octet-stream"),
                            category = o.optString("category", "Other"),
                            folderName = o.optString("folderName", "Other"),
                            totalBytes = o.optLong("totalBytes", -1L),
                            status = DownloadStatus.PAUSED,
                            threadCount = o.optInt("threadCount", 8).coerceIn(1, 16),
                            userAgent = o.optString("userAgent", ""),
                            referer = o.optString("referer", ""),
                            cookies = o.optString("cookies", ""),
                            speedLimitKbps = o.optInt("speedLimitKbps", 0)
                        )
                    }
                }
            }

            val rules = mutableListOf<SmartSortRuleEntity>()
            root.optJSONArray("rules")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    rules += SmartSortRuleEntity(
                        categoryName = o.optString("categoryName", "Other"),
                        folderName = o.optString("folderName", "Other"),
                        extensionsCsv = o.optString("extensionsCsv", ""),
                        enabled = o.optBoolean("enabled", true)
                    )
                }
            }

            val profiles = mutableListOf<SiteProfileEntity>()
            root.optJSONArray("siteProfiles")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    profiles += SiteProfileEntity(
                        domainPattern = o.optString("domainPattern", ""),
                        userAgent = o.optString("userAgent", ""),
                        customCookies = o.optString("customCookies", ""),
                        defaultThreads = o.optInt("defaultThreads", 8),
                        defaultFolder = o.optString("defaultFolder", "")
                    )
                }
            }

            val bookmarks = mutableListOf<BrowserBookmarkEntity>()
            root.optJSONArray("bookmarks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    bookmarks += BrowserBookmarkEntity(
                        title = o.optString("title", "Bookmark"),
                        url = o.optString("url", "")
                    )
                }
            }

            val schedules = mutableListOf<ScheduleWindowEntity>()
            root.optJSONArray("schedules")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    schedules += ScheduleWindowEntity(
                        label = o.optString("label", "Window"),
                        enabled = o.optBoolean("enabled", false),
                        startHour = o.optInt("startHour", 2),
                        startMinute = o.optInt("startMinute", 0),
                        stopHour = o.optInt("stopHour", 7),
                        stopMinute = o.optInt("stopMinute", 0),
                        daysBitmask = o.optInt("daysBitmask", 127),
                        wifiOnly = o.optBoolean("wifiOnly", true),
                        stopAtEnd = o.optBoolean("stopAtEnd", true)
                    )
                }
            }

            VdmBackupPayload(settings, tasks, rules, profiles, bookmarks, schedules)
        }.getOrNull()
    }
}
