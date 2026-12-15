package com.example.engine

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.VdmSettings
import com.example.util.FormatUtils
import java.io.File
import java.io.FileInputStream

object StorageExporter {

    fun hasAllFilesAccess(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun openAllFilesAccessSettings(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appIntent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val fallbackIntent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(appIntent); true }
                .getOrElse { runCatching { context.startActivity(fallbackIntent); true }.getOrDefault(false) }
        } else {
            val detailsIntent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(detailsIntent); true }.getOrDefault(false)
        }
    }

    fun getPublicVdmRootDir(): File {
        return File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "VDM"
        )
    }

    fun resolveWorkspaceFile(context: Context, folderName: String, fileName: String): File {
        val safeFolder = FormatUtils.sanitizeFileName(folderName).ifBlank { "Other" }
        val baseDir = if (hasAllFilesAccess(context)) {
            File(getPublicVdmRootDir(), safeFolder)
        } else {
            val root = context.getExternalFilesDir(null) ?: context.filesDir
            File(File(root, "VDM"), safeFolder)
        }
        if (!baseDir.exists()) baseDir.mkdirs()

        val safeName = FormatUtils.sanitizeFileName(fileName)
        var candidate = File(baseDir, safeName)
        if (!candidate.exists()) return candidate

        val dotIdx = safeName.lastIndexOf('.')
        val base = if (dotIdx > 0) safeName.substring(0, dotIdx) else safeName
        val ext = if (dotIdx > 0) safeName.substring(dotIdx) else ""
        var counter = 1
        while (candidate.exists() && counter < 500) {
            candidate = File(baseDir, "$base ($counter)$ext")
            counter++
        }
        return candidate
    }

    /**
     * Finalizes a completed file:
     * - If custom SAF Tree URI is configured, copies into SAF storage.
     * - If All Files Access is granted and the file is already directly in public Downloads/VDM, indexes it via MediaScanner.
     * - Otherwise exports into public Downloads/VDM/<folderName> via MediaStore (API 29+).
     */
    fun exportCompletedFile(
        context: Context,
        sourceFile: File,
        folderName: String,
        mimeType: String,
        settings: VdmSettings
    ): String {
        if (!sourceFile.exists() || !sourceFile.isFile) return ""

        // 1. Custom SAF Tree URI (SD Card or custom folder)
        if (settings.customStorageTreeUri.isNotBlank()) {
            val exported = runCatching {
                val treeUri = Uri.parse(settings.customStorageTreeUri)
                val rootDoc = DocumentFile.fromTreeUri(context, treeUri) ?: return@runCatching ""
                val safeFolder = FormatUtils.sanitizeFileName(folderName).ifBlank { "Other" }
                val targetDir = rootDoc.findFile(safeFolder) ?: rootDoc.createDirectory(safeFolder) ?: rootDoc
                val destDoc = targetDir.createFile(mimeType, sourceFile.name) ?: return@runCatching ""
                context.contentResolver.openOutputStream(destDoc.uri)?.use { out ->
                    FileInputStream(sourceFile).use { input -> input.copyTo(out, 64 * 1024) }
                }
                destDoc.uri.toString()
            }.getOrDefault("")
            if (exported.isNotBlank()) return exported
        }

        // 2. Already saved directly in public Downloads/VDM via MANAGE_EXTERNAL_STORAGE
        val publicRootPath = getPublicVdmRootDir().absolutePath
        if (sourceFile.absolutePath.startsWith(publicRootPath)) {
            runCatching {
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(sourceFile.absolutePath),
                    arrayOf(mimeType),
                    null
                )
            }
            return ""
        }

        // 3. Fallback: export into public Downloads/VDM/<Category> via MediaStore (API 29+)
        if (settings.exportToPublicDownloads && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return runCatching {
                val safeFolder = FormatUtils.sanitizeFileName(folderName).ifBlank { "Other" }
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, sourceFile.name)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/VDM/$safeFolder")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching ""
                resolver.openOutputStream(itemUri)?.use { out ->
                    FileInputStream(sourceFile).use { input -> input.copyTo(out, 64 * 1024) }
                }
                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(itemUri, doneValues, null, null)
                itemUri.toString()
            }.getOrDefault("")
        }

        return ""
    }

    /**
     * Permanently deletes the downloaded file from device storage (direct file path, MediaStore/SAF exported URI,
     * and any matching copy in public Downloads/VDM when MANAGE_EXTERNAL_STORAGE is granted).
     */
    fun deleteDownloadedFiles(
        context: Context,
        localPath: String,
        exportedUri: String,
        folderName: String,
        fileName: String
    ): Boolean {
        var deletedAny = false

        // 1. Delete primary file on disk
        if (localPath.isNotBlank()) {
            val file = File(localPath)
            if (file.exists()) {
                val deleted = runCatching { file.delete() }.getOrDefault(false)
                if (deleted) {
                    deletedAny = true
                    runCatching {
                        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
                    }
                }
            }
        }

        // 2. Delete exported MediaStore / SAF DocumentFile URI if present
        if (exportedUri.isNotBlank()) {
            runCatching {
                val uri = Uri.parse(exportedUri)
                val docDeleted = DocumentFile.fromSingleUri(context, uri)?.delete() == true
                val resolverDeleted = if (!docDeleted) {
                    context.contentResolver.delete(uri, null, null) > 0
                } else {
                    true
                }
                if (docDeleted || resolverDeleted) deletedAny = true
            }
        }

        // 3. Delete any matching copy in public Downloads/VDM/<folder>/<fileName> using All Files Access
        if (hasAllFilesAccess(context) && fileName.isNotBlank()) {
            val safeFolder = FormatUtils.sanitizeFileName(folderName).ifBlank { "Other" }
            val publicFile = File(File(getPublicVdmRootDir(), safeFolder), fileName)
            if (publicFile.exists()) {
                val deleted = runCatching { publicFile.delete() }.getOrDefault(false)
                if (deleted) {
                    deletedAny = true
                    runCatching {
                        MediaScannerConnection.scanFile(context, arrayOf(publicFile.absolutePath), null, null)
                    }
                }
            }
        }

        return deletedAny
    }

    fun getShareableUri(context: Context, localPath: String, exportedUri: String): Uri? {
        if (localPath.isNotBlank()) {
            val file = File(localPath)
            if (file.exists()) {
                val providerUri = runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }.getOrNull()
                if (providerUri != null) return providerUri
            }
        }
        if (exportedUri.isNotBlank()) {
            return runCatching { Uri.parse(exportedUri) }.getOrNull()
        }
        return null
    }

    enum class OpenResult {
        OPENED,
        NEEDS_INSTALL_PERMISSION,
        FAILED
    }

    fun isApkPackageFile(fileName: String, mimeType: String): Boolean {
        return mimeType.equals("application/vnd.android.package-archive", ignoreCase = true) ||
            fileName.endsWith(".apk", ignoreCase = true)
    }

    private fun resolveOpenMimeType(fileName: String, rawMimeType: String): String {
        val cleaned = rawMimeType.substringBefore(';').trim()
        val isGeneric = cleaned.isBlank() ||
            cleaned == "*/*" ||
            cleaned.equals("application/octet-stream", ignoreCase = true) ||
            cleaned.equals("binary/octet-stream", ignoreCase = true)
        if (!isGeneric) return cleaned
        val guessed = FormatUtils.guessMimeType(fileName)
        return if (guessed.equals("application/octet-stream", ignoreCase = true)) "*/*" else guessed
    }

    fun openFileExternally(
        context: Context,
        localPath: String,
        exportedUri: String,
        mimeType: String,
        displayFileName: String = ""
    ): OpenResult {
        val effectiveName = displayFileName.ifBlank { File(localPath).name }
        val resolvedMime = resolveOpenMimeType(effectiveName, mimeType)

        if (isApkPackageFile(effectiveName, resolvedMime)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                val settingsIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(settingsIntent) }
                return OpenResult.NEEDS_INSTALL_PERMISSION
            }

            val apkUri = getShareableUri(context, localPath, exportedUri) ?: return OpenResult.FAILED
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return if (runCatching { context.startActivity(installIntent); true }.getOrDefault(false)) {
                OpenResult.OPENED
            } else {
                OpenResult.FAILED
            }
        }

        val uri = getShareableUri(context, localPath, exportedUri) ?: return OpenResult.FAILED

        // 1. Launch directly with exact MIME type so default apps (video player, music player, PDF viewer, etc.) open immediately
        val directIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, resolvedMime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(directIntent); true }.getOrDefault(false)) {
            return OpenResult.OPENED
        }

        // 2. Fallback to broad category MIME (e.g., video/* for .mkv or audio/* for .flac) if no app matched the exact subtype
        val slashIdx = resolvedMime.indexOf('/')
        if (slashIdx > 0 && !resolvedMime.endsWith("/*")) {
            val broadMime = "${resolvedMime.substring(0, slashIdx)}/*"
            val broadIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, broadMime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(broadIntent); true }.getOrDefault(false)) {
                return OpenResult.OPENED
            }
        }

        // 3. Final fallback with generic chooser
        val fallbackIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "*/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (runCatching { context.startActivity(Intent.createChooser(fallbackIntent, "Open with")); true }.getOrDefault(false)) {
            OpenResult.OPENED
        } else {
            OpenResult.FAILED
        }
    }

    fun shareFile(context: Context, localPath: String, exportedUri: String, mimeType: String): Boolean {
        val uri = getShareableUri(context, localPath, exportedUri) ?: return false
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(Intent.createChooser(intent, "Share file"))
            true
        }.getOrDefault(false)
    }
}
