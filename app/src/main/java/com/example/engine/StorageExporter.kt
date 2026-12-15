package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.VdmSettings
import com.example.util.FormatUtils
import java.io.File
import java.io.FileInputStream

object StorageExporter {

    fun resolveWorkspaceFile(context: Context, folderName: String, fileName: String): File {
        val root = context.getExternalFilesDir(null) ?: context.filesDir
        val dir = File(File(root, "VDM"), FormatUtils.sanitizeFileName(folderName).ifBlank { "Other" })
        if (!dir.exists()) dir.mkdirs()

        val safeName = FormatUtils.sanitizeFileName(fileName)
        var candidate = File(dir, safeName)
        if (!candidate.exists()) return candidate

        val dotIdx = safeName.lastIndexOf('.')
        val base = if (dotIdx > 0) safeName.substring(0, dotIdx) else safeName
        val ext = if (dotIdx > 0) safeName.substring(dotIdx) else ""
        var counter = 1
        while (candidate.exists() && counter < 500) {
            candidate = File(dir, "$base ($counter)$ext")
            counter++
        }
        return candidate
    }

    /**
     * Exports a completed workspace file to either the user's chosen SAF SD Card/folder
     * or public Downloads/VDM/<folderName> via zero-permission MediaStore (API 29+).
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

        // 2. Public Downloads/VDM/<Category> via MediaStore (API 29+, zero permission required)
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

    fun getShareableUri(context: Context, localPath: String, exportedUri: String): Uri? {
        if (exportedUri.isNotBlank()) {
            return runCatching { Uri.parse(exportedUri) }.getOrNull()
        }
        val file = File(localPath)
        if (!file.exists()) return null
        return runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
    }

    fun openFileExternally(context: Context, localPath: String, exportedUri: String, mimeType: String): Boolean {
        val uri = getShareableUri(context, localPath, exportedUri) ?: return false
        val safeMime = if (mimeType == "application/vnd.android.package-archive") {
            // Creator Program policy compliant: do not trigger direct package install; open generically
            "application/octet-stream"
        } else {
            mimeType.ifBlank { "*/*" }
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, safeMime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(Intent.createChooser(intent, "Open with"))
            true
        }.getOrDefault(false)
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
