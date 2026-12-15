package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.vdmDataStore: DataStore<Preferences> by preferencesDataStore(name = "vdm_settings")

data class VdmSettings(
    val maxConcurrentDownloads: Int = 3,
    val defaultThreadCount: Int = 8,
    val globalSpeedLimitKbps: Int = 0, // 0 = Unlimited
    val turboModeEnabled: Boolean = false,
    val wifiOnlyMode: Boolean = false,
    val pauseOnMetered: Boolean = false,
    val autoResumeOnWifi: Boolean = true,
    val pauseOnLowBattery: Boolean = true,
    val lowBatteryThreshold: Int = 15,
    val preAllocateFile: Boolean = true,
    val bufferSizeKb: Int = 64,
    val maxRetries: Int = 5,
    val retryDelaySeconds: Int = 5,
    val clipboardAutoDetect: Boolean = true,
    val smartSortingEnabled: Boolean = true,
    val soundOnComplete: Boolean = true,
    val vibrateOnComplete: Boolean = true,
    val autoStartOnBoot: Boolean = false,
    val defaultUserAgent: String = UserAgentPresets.CHROME_ANDROID,
    val proxyEnabled: Boolean = false,
    val proxyHost: String = "",
    val proxyPort: Int = 8080,
    val customStorageTreeUri: String = "",
    val customStorageLabel: String = "Public Downloads/VDM",
    val exportToPublicDownloads: Boolean = true,
    val browserDarkCss: Boolean = true,
    val browserDesktopMode: Boolean = false,
    val browserBlockPopups: Boolean = true,
    val browserSnifferEnabled: Boolean = true
)

object UserAgentPresets {
    const val CHROME_ANDROID =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    const val CHROME_DESKTOP =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    const val FIREFOX_DESKTOP =
        "Mozilla/5.0 (X11; Linux x86_64; rv:128.0) Gecko/20100101 Firefox/128.0"
    const val SAFARI_MAC =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_5) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Safari/605.1.15"
    const val VDM_DIRECT = "VDM/1.0 (Android Multi-Threaded Downloader)"

    val allPresets = listOf(
        "Chrome Android" to CHROME_ANDROID,
        "Chrome Desktop" to CHROME_DESKTOP,
        "Firefox Desktop" to FIREFOX_DESKTOP,
        "Safari macOS" to SAFARI_MAC,
        "VDM Direct" to VDM_DIRECT
    )
}

class SettingsStore(private val context: Context) {
    private object Keys {
        val MAX_CONCURRENT = intPreferencesKey("max_concurrent_downloads")
        val DEFAULT_THREADS = intPreferencesKey("default_thread_count")
        val SPEED_LIMIT_KBPS = intPreferencesKey("global_speed_limit_kbps")
        val TURBO_MODE = booleanPreferencesKey("turbo_mode_enabled")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only_mode")
        val PAUSE_ON_METERED = booleanPreferencesKey("pause_on_metered")
        val AUTO_RESUME_WIFI = booleanPreferencesKey("auto_resume_on_wifi")
        val PAUSE_LOW_BATTERY = booleanPreferencesKey("pause_on_low_battery")
        val LOW_BATTERY_PCT = intPreferencesKey("low_battery_threshold")
        val PRE_ALLOCATE = booleanPreferencesKey("pre_allocate_file")
        val BUFFER_SIZE_KB = intPreferencesKey("buffer_size_kb")
        val MAX_RETRIES = intPreferencesKey("max_retries")
        val RETRY_DELAY_SEC = intPreferencesKey("retry_delay_seconds")
        val CLIPBOARD_DETECT = booleanPreferencesKey("clipboard_auto_detect")
        val SMART_SORTING = booleanPreferencesKey("smart_sorting_enabled")
        val SOUND_COMPLETE = booleanPreferencesKey("sound_on_complete")
        val VIBRATE_COMPLETE = booleanPreferencesKey("vibrate_on_complete")
        val AUTO_BOOT = booleanPreferencesKey("auto_start_on_boot")
        val USER_AGENT = stringPreferencesKey("default_user_agent")
        val PROXY_ENABLED = booleanPreferencesKey("proxy_enabled")
        val PROXY_HOST = stringPreferencesKey("proxy_host")
        val PROXY_PORT = intPreferencesKey("proxy_port")
        val STORAGE_TREE_URI = stringPreferencesKey("custom_storage_tree_uri")
        val STORAGE_LABEL = stringPreferencesKey("custom_storage_label")
        val EXPORT_DOWNLOADS = booleanPreferencesKey("export_to_public_downloads")
        val BROWSER_DARK_CSS = booleanPreferencesKey("browser_dark_css")
        val BROWSER_DESKTOP = booleanPreferencesKey("browser_desktop_mode")
        val BROWSER_POPUPS = booleanPreferencesKey("browser_block_popups")
        val BROWSER_SNIFFER = booleanPreferencesKey("browser_sniffer_enabled")
    }

    val settingsFlow: Flow<VdmSettings> = context.vdmDataStore.data.map { p ->
        VdmSettings(
            maxConcurrentDownloads = (p[Keys.MAX_CONCURRENT] ?: 3).coerceIn(1, 5),
            defaultThreadCount = (p[Keys.DEFAULT_THREADS] ?: 8).coerceIn(1, 16),
            globalSpeedLimitKbps = (p[Keys.SPEED_LIMIT_KBPS] ?: 0).coerceAtLeast(0),
            turboModeEnabled = p[Keys.TURBO_MODE] ?: false,
            wifiOnlyMode = p[Keys.WIFI_ONLY] ?: false,
            pauseOnMetered = p[Keys.PAUSE_ON_METERED] ?: false,
            autoResumeOnWifi = p[Keys.AUTO_RESUME_WIFI] ?: true,
            pauseOnLowBattery = p[Keys.PAUSE_LOW_BATTERY] ?: true,
            lowBatteryThreshold = (p[Keys.LOW_BATTERY_PCT] ?: 15).coerceIn(5, 50),
            preAllocateFile = p[Keys.PRE_ALLOCATE] ?: true,
            bufferSizeKb = (p[Keys.BUFFER_SIZE_KB] ?: 64).coerceIn(16, 512),
            maxRetries = (p[Keys.MAX_RETRIES] ?: 5).coerceIn(0, 20),
            retryDelaySeconds = (p[Keys.RETRY_DELAY_SEC] ?: 5).coerceIn(1, 60),
            clipboardAutoDetect = p[Keys.CLIPBOARD_DETECT] ?: true,
            smartSortingEnabled = p[Keys.SMART_SORTING] ?: true,
            soundOnComplete = p[Keys.SOUND_COMPLETE] ?: true,
            vibrateOnComplete = p[Keys.VIBRATE_COMPLETE] ?: true,
            autoStartOnBoot = p[Keys.AUTO_BOOT] ?: false,
            defaultUserAgent = p[Keys.USER_AGENT] ?: UserAgentPresets.CHROME_ANDROID,
            proxyEnabled = p[Keys.PROXY_ENABLED] ?: false,
            proxyHost = p[Keys.PROXY_HOST] ?: "",
            proxyPort = p[Keys.PROXY_PORT] ?: 8080,
            customStorageTreeUri = p[Keys.STORAGE_TREE_URI] ?: "",
            customStorageLabel = p[Keys.STORAGE_LABEL] ?: "Public Downloads/VDM",
            exportToPublicDownloads = p[Keys.EXPORT_DOWNLOADS] ?: true,
            browserDarkCss = p[Keys.BROWSER_DARK_CSS] ?: true,
            browserDesktopMode = p[Keys.BROWSER_DESKTOP] ?: false,
            browserBlockPopups = p[Keys.BROWSER_POPUPS] ?: true,
            browserSnifferEnabled = p[Keys.BROWSER_SNIFFER] ?: true
        )
    }

    suspend fun getSettingsOnce(): VdmSettings = settingsFlow.first()

    suspend fun update(transform: (VdmSettings) -> VdmSettings) {
        val updated = transform(getSettingsOnce())
        saveAll(updated)
    }

    suspend fun saveAll(s: VdmSettings) {
        context.vdmDataStore.edit { p ->
            p[Keys.MAX_CONCURRENT] = s.maxConcurrentDownloads.coerceIn(1, 5)
            p[Keys.DEFAULT_THREADS] = s.defaultThreadCount.coerceIn(1, 16)
            p[Keys.SPEED_LIMIT_KBPS] = s.globalSpeedLimitKbps.coerceAtLeast(0)
            p[Keys.TURBO_MODE] = s.turboModeEnabled
            p[Keys.WIFI_ONLY] = s.wifiOnlyMode
            p[Keys.PAUSE_ON_METERED] = s.pauseOnMetered
            p[Keys.AUTO_RESUME_WIFI] = s.autoResumeOnWifi
            p[Keys.PAUSE_LOW_BATTERY] = s.pauseOnLowBattery
            p[Keys.LOW_BATTERY_PCT] = s.lowBatteryThreshold.coerceIn(5, 50)
            p[Keys.PRE_ALLOCATE] = s.preAllocateFile
            p[Keys.BUFFER_SIZE_KB] = s.bufferSizeKb.coerceIn(16, 512)
            p[Keys.MAX_RETRIES] = s.maxRetries.coerceIn(0, 20)
            p[Keys.RETRY_DELAY_SEC] = s.retryDelaySeconds.coerceIn(1, 60)
            p[Keys.CLIPBOARD_DETECT] = s.clipboardAutoDetect
            p[Keys.SMART_SORTING] = s.smartSortingEnabled
            p[Keys.SOUND_COMPLETE] = s.soundOnComplete
            p[Keys.VIBRATE_COMPLETE] = s.vibrateOnComplete
            p[Keys.AUTO_BOOT] = s.autoStartOnBoot
            p[Keys.USER_AGENT] = s.defaultUserAgent
            p[Keys.PROXY_ENABLED] = s.proxyEnabled
            p[Keys.PROXY_HOST] = s.proxyHost
            p[Keys.PROXY_PORT] = s.proxyPort
            p[Keys.STORAGE_TREE_URI] = s.customStorageTreeUri
            p[Keys.STORAGE_LABEL] = s.customStorageLabel
            p[Keys.EXPORT_DOWNLOADS] = s.exportToPublicDownloads
            p[Keys.BROWSER_DARK_CSS] = s.browserDarkCss
            p[Keys.BROWSER_DESKTOP] = s.browserDesktopMode
            p[Keys.BROWSER_POPUPS] = s.browserBlockPopups
            p[Keys.BROWSER_SNIFFER] = s.browserSnifferEnabled
        }
    }
}
