package com.example.data

import com.example.data.local.BrowserBookmarkEntity
import com.example.data.local.BrowserHistoryEntity
import com.example.data.local.DownloadSegmentEntity
import com.example.data.local.DownloadStatus
import com.example.data.local.DownloadTaskEntity
import com.example.data.local.ScheduleWindowEntity
import com.example.data.local.SegmentStatus
import com.example.data.local.SettingsStore
import com.example.data.local.SiteProfileEntity
import com.example.data.local.SmartSortRuleEntity
import com.example.data.local.TransferLogEntity
import com.example.data.local.VdmDao
import com.example.data.local.VdmDatabase
import com.example.data.local.VdmSettings
import kotlinx.coroutines.flow.Flow

class VdmRepository(
    private val dao: VdmDao,
    val settingsStore: SettingsStore
) {
    val allTasks: Flow<List<DownloadTaskEntity>> = dao.observeAllTasks()
    val smartSortRules: Flow<List<SmartSortRuleEntity>> = dao.observeSmartSortRules()
    val siteProfiles: Flow<List<SiteProfileEntity>> = dao.observeSiteProfiles()
    val bookmarks: Flow<List<BrowserBookmarkEntity>> = dao.observeBookmarks()
    val history: Flow<List<BrowserHistoryEntity>> = dao.observeHistory()
    val schedules: Flow<List<ScheduleWindowEntity>> = dao.observeSchedules()
    val settings: Flow<VdmSettings> = settingsStore.settingsFlow

    suspend fun ensureDefaultsSeeded() {
        if (dao.getSmartSortRulesOnce().isEmpty()) {
            dao.insertSmartSortRules(VdmDatabase.defaultSmartSortRules)
        }
        if (dao.getSchedulesOnce().isEmpty()) {
            dao.insertSchedule(VdmDatabase.defaultScheduleWindow)
        }
    }

    fun observeTask(id: Long): Flow<DownloadTaskEntity?> = dao.observeTaskById(id)
    fun observeSegments(taskId: Long): Flow<List<DownloadSegmentEntity>> = dao.observeSegmentsForTask(taskId)
    fun observeLogs(taskId: Long): Flow<List<TransferLogEntity>> = dao.observeLogsForTask(taskId)

    suspend fun getAllTasksOnce(): List<DownloadTaskEntity> = dao.getAllTasksOnce()
    suspend fun getTaskById(id: Long): DownloadTaskEntity? = dao.getTaskById(id)
    suspend fun getTasksByStatuses(statuses: List<DownloadStatus>): List<DownloadTaskEntity> =
        dao.getTasksByStatuses(statuses)

    suspend fun insertTask(task: DownloadTaskEntity): Long = dao.insertTask(task)
    suspend fun insertTasks(tasks: List<DownloadTaskEntity>): List<Long> = dao.insertTasks(tasks)
    suspend fun updateTask(task: DownloadTaskEntity) = dao.updateTask(task)
    suspend fun updateTaskStatus(id: Long, status: DownloadStatus, errorMessage: String = "") =
        dao.updateTaskStatus(id, status, errorMessage)
    suspend fun updateTaskProgress(id: Long, downloaded: Long, total: Long, elapsedMs: Long) =
        dao.updateTaskProgress(id, downloaded, total, elapsedMs)
    suspend fun updateTaskUrl(id: Long, newUrl: String) = dao.updateTaskUrl(id, newUrl)
    suspend fun renameTask(id: Long, newName: String, newPath: String) = dao.renameTask(id, newName, newPath)
    suspend fun updateTaskHashes(id: Long, md5: String, sha256: String) = dao.updateTaskHashes(id, md5, sha256)
    suspend fun updateExportedUri(id: Long, uri: String) = dao.updateExportedUri(id, uri)
    suspend fun deleteTaskById(id: Long) = dao.deleteTaskById(id)
    suspend fun deleteTasksByIds(ids: List<Long>) = dao.deleteTasksByIds(ids)

    suspend fun getSegmentsForTask(taskId: Long): List<DownloadSegmentEntity> = dao.getSegmentsForTask(taskId)
    suspend fun insertSegments(segments: List<DownloadSegmentEntity>) = dao.insertSegments(segments)
    suspend fun updateSegmentProgress(segmentId: Long, currentByte: Long, status: SegmentStatus) =
        dao.updateSegmentProgress(segmentId, currentByte, status)
    suspend fun deleteSegmentsForTask(taskId: Long) = dao.deleteSegmentsForTask(taskId)

    suspend fun addLog(taskId: Long, level: String, message: String) {
        dao.insertLog(TransferLogEntity(taskId = taskId, level = level, message = message))
    }
    suspend fun clearLogs(taskId: Long) = dao.clearLogsForTask(taskId)

    suspend fun getSmartSortRulesOnce(): List<SmartSortRuleEntity> = dao.getSmartSortRulesOnce()
    suspend fun upsertSmartSortRule(rule: SmartSortRuleEntity) = dao.insertSmartSortRule(rule)
    suspend fun deleteSmartSortRule(rule: SmartSortRuleEntity) = dao.deleteSmartSortRule(rule)
    suspend fun resetSmartSortRules() {
        dao.clearSmartSortRules()
        dao.insertSmartSortRules(VdmDatabase.defaultSmartSortRules)
    }

    suspend fun getSiteProfilesOnce(): List<SiteProfileEntity> = dao.getSiteProfilesOnce()
    suspend fun upsertSiteProfile(profile: SiteProfileEntity) = dao.insertSiteProfile(profile)
    suspend fun deleteSiteProfile(profile: SiteProfileEntity) = dao.deleteSiteProfile(profile)

    suspend fun getBookmarksOnce(): List<BrowserBookmarkEntity> = dao.getBookmarksOnce()
    suspend fun addBookmark(title: String, url: String) =
        dao.insertBookmark(BrowserBookmarkEntity(title = title.ifBlank { url }, url = url))
    suspend fun deleteBookmarkById(id: Long) = dao.deleteBookmarkById(id)
    suspend fun deleteBookmarkByUrl(url: String) = dao.deleteBookmarkByUrl(url)

    suspend fun recordHistory(title: String, url: String) {
        if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
            dao.insertHistory(BrowserHistoryEntity(title = title.ifBlank { url }, url = url))
        }
    }
    suspend fun clearHistory() = dao.clearHistory()

    suspend fun getSchedulesOnce(): List<ScheduleWindowEntity> = dao.getSchedulesOnce()
    suspend fun upsertSchedule(schedule: ScheduleWindowEntity) = dao.insertSchedule(schedule)
    suspend fun updateSchedule(schedule: ScheduleWindowEntity) = dao.updateSchedule(schedule)
    suspend fun deleteSchedule(schedule: ScheduleWindowEntity) = dao.deleteSchedule(schedule)
}
