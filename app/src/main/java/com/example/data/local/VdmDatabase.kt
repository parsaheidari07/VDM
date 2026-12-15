package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class VdmTypeConverters {
    @TypeConverter
    fun fromDownloadStatus(value: DownloadStatus): String = value.name

    @TypeConverter
    fun toDownloadStatus(value: String): DownloadStatus =
        runCatching { DownloadStatus.valueOf(value) }.getOrDefault(DownloadStatus.QUEUED)

    @TypeConverter
    fun fromSegmentStatus(value: SegmentStatus): String = value.name

    @TypeConverter
    fun toSegmentStatus(value: String): SegmentStatus =
        runCatching { SegmentStatus.valueOf(value) }.getOrDefault(SegmentStatus.IDLE)
}

@Database(
    entities = [
        DownloadTaskEntity::class,
        DownloadSegmentEntity::class,
        TransferLogEntity::class,
        SmartSortRuleEntity::class,
        SiteProfileEntity::class,
        BrowserBookmarkEntity::class,
        BrowserHistoryEntity::class,
        ScheduleWindowEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(VdmTypeConverters::class)
abstract class VdmDatabase : RoomDatabase() {
    abstract fun vdmDao(): VdmDao

    companion object {
        @Volatile
        private var INSTANCE: VdmDatabase? = null

        fun getInstance(context: Context): VdmDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VdmDatabase::class.java,
                    "vdm_database.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        val defaultSmartSortRules = listOf(
            SmartSortRuleEntity(
                categoryName = "Video",
                folderName = "Video",
                extensionsCsv = "mp4,mkv,webm,avi,mov,flv,m4v,ts,m3u8,3gp"
            ),
            SmartSortRuleEntity(
                categoryName = "Music",
                folderName = "Music",
                extensionsCsv = "mp3,flac,wav,aac,ogg,m4a,opus,wma"
            ),
            SmartSortRuleEntity(
                categoryName = "Archives",
                folderName = "Archives",
                extensionsCsv = "zip,rar,7z,tar,gz,bz2,xz,iso,dmg"
            ),
            SmartSortRuleEntity(
                categoryName = "Documents",
                folderName = "Documents",
                extensionsCsv = "pdf,doc,docx,xls,xlsx,ppt,pptx,txt,md,csv,epub,json,xml"
            ),
            SmartSortRuleEntity(
                categoryName = "Images",
                folderName = "Images",
                extensionsCsv = "jpg,jpeg,png,webp,gif,svg,bmp,heic,raw,tiff"
            ),
            SmartSortRuleEntity(
                categoryName = "Software",
                folderName = "Software",
                extensionsCsv = "apk,apks,xapk,exe,msi,deb,rpm,bin,jar,AppImage"
            )
        )

        val defaultScheduleWindow = ScheduleWindowEntity(
            label = "Night Off-Peak Window",
            enabled = false,
            startHour = 2,
            startMinute = 0,
            stopHour = 7,
            stopMinute = 0,
            daysBitmask = 127,
            wifiOnly = true,
            stopAtEnd = true
        )
    }
}
