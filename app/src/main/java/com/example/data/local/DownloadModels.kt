package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class DownloadStatus {
    QUEUED,
    CONNECTING,
    DOWNLOADING,
    PAUSED,
    SCHEDULED,
    COMPLETED,
    FAILED
}

enum class SegmentStatus {
    IDLE,
    ACTIVE,
    DONE,
    ERROR
}

enum class SortOption {
    DATE_ADDED,
    NAME,
    SIZE,
    STATUS,
    QUEUE_ORDER
}

enum class SortDirection {
    DESC,
    ASC
}

enum class DownloadFilterTab {
    ALL,
    ACTIVE,
    COMPLETED
}

@Entity(tableName = "download_tasks")
data class DownloadTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val url: String,
    val fileName: String,
    val mimeType: String = "application/octet-stream",
    val category: String = "Other",
    val folderName: String = "Other",
    val localFilePath: String = "",
    val exportedUri: String = "",
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val threadCount: Int = 8,
    val supportsResume: Boolean = true,
    val priority: Int = 0,
    val userAgent: String = "",
    val referer: String = "",
    val cookies: String = "",
    val customHeadersJson: String = "{}",
    val basicAuthHeader: String = "",
    val speedLimitKbps: Int = 0,
    val preAllocated: Boolean = false,
    val isHlsStream: Boolean = false,
    val errorMessage: String = "",
    val retryCount: Int = 0,
    val sha256Hash: String = "",
    val md5Hash: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long = 0L,
    val elapsedMs: Long = 0L
)

@Entity(
    tableName = "download_segments",
    foreignKeys = [
        ForeignKey(
            entity = DownloadTaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["taskId"])]
)
data class DownloadSegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val taskId: Long,
    val partIndex: Int,
    val startByte: Long,
    val endByte: Long,
    val currentByte: Long,
    val status: SegmentStatus = SegmentStatus.IDLE
)

@Entity(
    tableName = "transfer_logs",
    foreignKeys = [
        ForeignKey(
            entity = DownloadTaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["taskId"])]
)
data class TransferLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val taskId: Long,
    val timestamp: Long = System.currentTimeMillis(),
    val level: String = "INFO",
    val message: String
)

@Entity(tableName = "smart_sort_rules")
data class SmartSortRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val categoryName: String,
    val folderName: String,
    val extensionsCsv: String,
    val enabled: Boolean = true
)

@Entity(tableName = "site_profiles")
data class SiteProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val domainPattern: String,
    val userAgent: String = "",
    val customCookies: String = "",
    val defaultThreads: Int = 8,
    val defaultFolder: String = ""
)

@Entity(tableName = "browser_bookmarks")
data class BrowserBookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "browser_history")
data class BrowserHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val visitedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "schedule_windows")
data class ScheduleWindowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val label: String,
    val enabled: Boolean = false,
    val startHour: Int = 2,
    val startMinute: Int = 0,
    val stopHour: Int = 7,
    val stopMinute: Int = 0,
    // Bitmask: Mon=1, Tue=2, Wed=4, Thu=8, Fri=16, Sat=32, Sun=64 (127 = every day)
    val daysBitmask: Int = 127,
    val wifiOnly: Boolean = true,
    val stopAtEnd: Boolean = true
)
