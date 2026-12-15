package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VdmDao {
    // --- Download Tasks ---
    @Query("SELECT * FROM download_tasks ORDER BY createdAt DESC")
    fun observeAllTasks(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_tasks ORDER BY createdAt DESC")
    suspend fun getAllTasksOnce(): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_tasks WHERE id = :id")
    fun observeTaskById(id: Long): Flow<DownloadTaskEntity?>

    @Query("SELECT * FROM download_tasks WHERE id = :id")
    suspend fun getTaskById(id: Long): DownloadTaskEntity?

    @Query("SELECT * FROM download_tasks WHERE status IN (:statuses) ORDER BY priority DESC, createdAt ASC")
    suspend fun getTasksByStatuses(statuses: List<DownloadStatus>): List<DownloadTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: DownloadTaskEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasks(tasks: List<DownloadTaskEntity>): List<Long>

    @Update
    suspend fun updateTask(task: DownloadTaskEntity)

    @Query("UPDATE download_tasks SET status = :status, errorMessage = :errorMessage WHERE id = :id")
    suspend fun updateTaskStatus(id: Long, status: DownloadStatus, errorMessage: String = "")

    @Query("UPDATE download_tasks SET downloadedBytes = :downloadedBytes, totalBytes = :totalBytes, elapsedMs = :elapsedMs WHERE id = :id")
    suspend fun updateTaskProgress(id: Long, downloadedBytes: Long, totalBytes: Long, elapsedMs: Long)

    @Query("UPDATE download_tasks SET url = :newUrl, errorMessage = '' WHERE id = :id")
    suspend fun updateTaskUrl(id: Long, newUrl: String)

    @Query("UPDATE download_tasks SET fileName = :newName, localFilePath = :newPath WHERE id = :id")
    suspend fun renameTask(id: Long, newName: String, newPath: String)

    @Query("UPDATE download_tasks SET md5Hash = :md5, sha256Hash = :sha256 WHERE id = :id")
    suspend fun updateTaskHashes(id: Long, md5: String, sha256: String)

    @Query("UPDATE download_tasks SET exportedUri = :uri WHERE id = :id")
    suspend fun updateExportedUri(id: Long, uri: String)

    @Query("DELETE FROM download_tasks WHERE id = :id")
    suspend fun deleteTaskById(id: Long)

    @Query("DELETE FROM download_tasks WHERE id IN (:ids)")
    suspend fun deleteTasksByIds(ids: List<Long>)

    // --- Segments ---
    @Query("SELECT * FROM download_segments WHERE taskId = :taskId ORDER BY partIndex ASC")
    fun observeSegmentsForTask(taskId: Long): Flow<List<DownloadSegmentEntity>>

    @Query("SELECT * FROM download_segments WHERE taskId = :taskId ORDER BY partIndex ASC")
    suspend fun getSegmentsForTask(taskId: Long): List<DownloadSegmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegments(segments: List<DownloadSegmentEntity>)

    @Query("UPDATE download_segments SET currentByte = :currentByte, status = :status WHERE id = :segmentId")
    suspend fun updateSegmentProgress(segmentId: Long, currentByte: Long, status: SegmentStatus)

    @Query("DELETE FROM download_segments WHERE taskId = :taskId")
    suspend fun deleteSegmentsForTask(taskId: Long)

    // --- Transfer Logs ---
    @Query("SELECT * FROM transfer_logs WHERE taskId = :taskId ORDER BY timestamp DESC LIMIT 200")
    fun observeLogsForTask(taskId: Long): Flow<List<TransferLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: TransferLogEntity)

    @Query("DELETE FROM transfer_logs WHERE taskId = :taskId")
    suspend fun clearLogsForTask(taskId: Long)

    // --- Smart Sort Rules ---
    @Query("SELECT * FROM smart_sort_rules ORDER BY id ASC")
    fun observeSmartSortRules(): Flow<List<SmartSortRuleEntity>>

    @Query("SELECT * FROM smart_sort_rules ORDER BY id ASC")
    suspend fun getSmartSortRulesOnce(): List<SmartSortRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSmartSortRule(rule: SmartSortRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSmartSortRules(rules: List<SmartSortRuleEntity>)

    @Update
    suspend fun updateSmartSortRule(rule: SmartSortRuleEntity)

    @Delete
    suspend fun deleteSmartSortRule(rule: SmartSortRuleEntity)

    @Query("DELETE FROM smart_sort_rules")
    suspend fun clearSmartSortRules()

    // --- Site Profiles ---
    @Query("SELECT * FROM site_profiles ORDER BY domainPattern ASC")
    fun observeSiteProfiles(): Flow<List<SiteProfileEntity>>

    @Query("SELECT * FROM site_profiles ORDER BY domainPattern ASC")
    suspend fun getSiteProfilesOnce(): List<SiteProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSiteProfile(profile: SiteProfileEntity): Long

    @Delete
    suspend fun deleteSiteProfile(profile: SiteProfileEntity)

    // --- Browser Bookmarks ---
    @Query("SELECT * FROM browser_bookmarks ORDER BY createdAt DESC")
    fun observeBookmarks(): Flow<List<BrowserBookmarkEntity>>

    @Query("SELECT * FROM browser_bookmarks ORDER BY createdAt DESC")
    suspend fun getBookmarksOnce(): List<BrowserBookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BrowserBookmarkEntity): Long

    @Query("DELETE FROM browser_bookmarks WHERE id = :id")
    suspend fun deleteBookmarkById(id: Long)

    @Query("DELETE FROM browser_bookmarks WHERE url = :url")
    suspend fun deleteBookmarkByUrl(url: String)

    // --- Browser History ---
    @Query("SELECT * FROM browser_history ORDER BY visitedAt DESC LIMIT 100")
    fun observeHistory(): Flow<List<BrowserHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: BrowserHistoryEntity)

    @Query("DELETE FROM browser_history")
    suspend fun clearHistory()

    // --- Schedule Windows ---
    @Query("SELECT * FROM schedule_windows ORDER BY id ASC")
    fun observeSchedules(): Flow<List<ScheduleWindowEntity>>

    @Query("SELECT * FROM schedule_windows ORDER BY id ASC")
    suspend fun getSchedulesOnce(): List<ScheduleWindowEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSchedule(schedule: ScheduleWindowEntity): Long

    @Update
    suspend fun updateSchedule(schedule: ScheduleWindowEntity)

    @Delete
    suspend fun deleteSchedule(schedule: ScheduleWindowEntity)
}
