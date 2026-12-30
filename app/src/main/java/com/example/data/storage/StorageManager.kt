package com.example.data.storage

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import com.example.data.local.RecordingEntity
import com.example.data.model.AudioFormat
import com.example.data.model.NamingPattern
import com.example.data.model.RecordingSettings
import com.example.data.model.StorageInfo
import com.example.data.model.StorageMode
import com.example.data.model.StorageWarningLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class SavedAudioTarget(
    val fileName: String,
    val title: String,
    val storageMode: StorageMode,
    val filePath: String? = null,
    val contentUri: String? = null,
    val fileSizeBytes: Long
)

class StorageManager(private val context: Context) {

    private val internalRecordingsDir: File
        get() = File(context.filesDir, "recordings").apply { if (!exists()) mkdirs() }

    private val stagingDir: File
        get() = File(context.cacheDir, "staging").apply { if (!exists()) mkdirs() }

    private val exportsDir: File
        get() = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }

    private val fileProviderAuthority: String
        get() = "${context.packageName}.fileprovider"

    fun createStagingFile(format: AudioFormat): File {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        return File(stagingDir, "rec_${stamp}.${format.extension}")
    }

    fun buildBaseName(
        pattern: NamingPattern,
        prefix: String,
        sequenceNumber: Int,
        timestampMs: Long = System.currentTimeMillis()
    ): String {
        val safePrefix = sanitizeFileSegment(prefix.ifBlank { "Sada" })
        val dateStamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date(timestampMs))
        val seq = String.format(Locale.US, "%04d", sequenceNumber.coerceAtLeast(1))
        return when (pattern) {
            NamingPattern.DATE_TIME -> dateStamp
            NamingPattern.PREFIX_DATE -> "${safePrefix}_${dateStamp}"
            NamingPattern.SEQUENTIAL -> "${safePrefix}_${seq}"
        }
    }

    fun ensureUniqueFileName(dir: File, baseName: String, extension: String): String {
        var candidate = "${baseName}.${extension}"
        var index = 1
        while (File(dir, candidate).exists()) {
            candidate = "${baseName}_${index}.${extension}"
            index++
        }
        return candidate
    }

    fun getRemovableSdRecordingsDir(): File? {
        val dirs = context.getExternalFilesDirs(null) ?: return null
        val removable = dirs.filterNotNull().firstOrNull { dir ->
            try {
                Environment.isExternalStorageRemovable(dir)
            } catch (_: Exception) {
                false
            }
        }
        return removable?.let { File(it, "recordings").apply { if (!exists()) mkdirs() } }
    }

    fun getAppExternalRecordingsDir(): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, "recordings").apply { if (!exists()) mkdirs() }
    }

    fun isRemovableSdAvailable(): Boolean = getRemovableSdRecordingsDir() != null

    fun computeStorageInfo(settings: RecordingSettings, usedByRecordingsBytes: Long): StorageInfo {
        val targetDir = when (settings.storageMode) {
            StorageMode.INTERNAL -> internalRecordingsDir
            StorageMode.SD_EXTERNAL -> getRemovableSdRecordingsDir() ?: getAppExternalRecordingsDir()
            StorageMode.SAF -> getAppExternalRecordingsDir()
        }
        val (available, total) = try {
            val stat = StatFs(targetDir.absolutePath)
            stat.availableBytes to stat.totalBytes
        } catch (_: Exception) {
            0L to 0L
        }
        val warningLevel = when {
            available in 1 until CRITICAL_THRESHOLD_BYTES -> StorageWarningLevel.CRITICAL
            available in 1 until LOW_THRESHOLD_BYTES -> StorageWarningLevel.LOW
            else -> StorageWarningLevel.NORMAL
        }
        val label = when (settings.storageMode) {
            StorageMode.INTERNAL -> "Internal"
            StorageMode.SAF -> settings.safDisplayName ?: "SAF Folder"
            StorageMode.SD_EXTERNAL -> if (isRemovableSdAvailable()) "SD Card" else "External"
        }
        return StorageInfo(
            availableBytes = available,
            totalBytes = total,
            usedByRecordingsBytes = usedByRecordingsBytes,
            warningLevel = warningLevel,
            sdCardAvailable = isRemovableSdAvailable(),
            activeLocationLabel = label
        )
    }

    suspend fun persistStagedRecording(
        stagedFile: File,
        format: AudioFormat,
        baseName: String,
        settings: RecordingSettings
    ): SavedAudioTarget = withContext(Dispatchers.IO) {
        val fileName = "${baseName}.${format.extension}"

        // Try SAF first if selected and URI persisted
        if (settings.storageMode == StorageMode.SAF && !settings.safTreeUri.isNullOrBlank()) {
            val safUri = tryCopyToSaf(
                stagedFile = stagedFile,
                treeUriString = settings.safTreeUri,
                mimeType = format.mimeType,
                desiredName = fileName
            )
            if (safUri != null) {
                val size = stagedFile.length()
                stagedFile.delete()
                return@withContext SavedAudioTarget(
                    fileName = fileName,
                    title = baseName,
                    storageMode = StorageMode.SAF,
                    filePath = null,
                    contentUri = safUri.toString(),
                    fileSizeBytes = size
                )
            }
        }

        // Resolve local directory (SD_EXTERNAL or INTERNAL fallback)
        val targetMode = if (settings.storageMode == StorageMode.SD_EXTERNAL) {
            StorageMode.SD_EXTERNAL
        } else {
            StorageMode.INTERNAL
        }
        val targetDir = if (targetMode == StorageMode.SD_EXTERNAL) {
            getRemovableSdRecordingsDir() ?: getAppExternalRecordingsDir()
        } else {
            internalRecordingsDir
        }
        if (!targetDir.exists()) targetDir.mkdirs()

        val uniqueName = ensureUniqueFileName(targetDir, baseName, format.extension)
        val destination = File(targetDir, uniqueName)
        copyFile(stagedFile, destination)
        stagedFile.delete()

        SavedAudioTarget(
            fileName = uniqueName,
            title = uniqueName.substringBeforeLast("."),
            storageMode = targetMode,
            filePath = destination.absolutePath,
            contentUri = null,
            fileSizeBytes = destination.length()
        )
    }

    private fun tryCopyToSaf(
        stagedFile: File,
        treeUriString: String,
        mimeType: String,
        desiredName: String
    ): Uri? {
        return try {
            val treeUri = Uri.parse(treeUriString)
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            val resolver = context.contentResolver
            val createdUri = DocumentsContract.createDocument(
                resolver,
                parentUri,
                mimeType,
                desiredName
            ) ?: return null

            resolver.openOutputStream(createdUri, "w")?.use { out ->
                FileInputStream(stagedFile).use { input ->
                    input.copyTo(out)
                }
            } ?: return null

            createdUri
        } catch (_: Exception) {
            null
        }
    }

    fun resolveFolderDisplayName(treeUri: Uri): String {
        return try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val cleaned = docId.substringAfter(":").trim('/')
            if (cleaned.isBlank()) treeUri.lastPathSegment ?: "Selected Folder" else cleaned
        } catch (_: Exception) {
            treeUri.lastPathSegment ?: "Selected Folder"
        }
    }

    fun getPlayableUri(recording: RecordingEntity): Uri? {
        return when {
            !recording.contentUri.isNullOrBlank() -> Uri.parse(recording.contentUri)
            !recording.filePath.isNullOrBlank() -> {
                val file = File(recording.filePath)
                if (file.exists()) Uri.fromFile(file) else null
            }
            else -> null
        }
    }

    fun getShareableUri(recording: RecordingEntity): Uri? {
        return when {
            !recording.contentUri.isNullOrBlank() -> Uri.parse(recording.contentUri)
            !recording.filePath.isNullOrBlank() -> {
                val file = File(recording.filePath)
                if (file.exists()) {
                    FileProvider.getUriForFile(context, fileProviderAuthority, file)
                } else null
            }
            else -> null
        }
    }

    fun buildShareIntent(recording: RecordingEntity): Intent? {
        val uri = getShareableUri(recording) ?: return null
        return Intent(Intent.ACTION_SEND).apply {
            type = recording.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, recording.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun deletePhysicalFile(recording: RecordingEntity): Boolean = withContext(Dispatchers.IO) {
        var deleted = false
        if (!recording.filePath.isNullOrBlank()) {
            val file = File(recording.filePath)
            if (file.exists()) {
                deleted = file.delete()
            }
        }
        if (!recording.contentUri.isNullOrBlank()) {
            try {
                deleted = DocumentsContract.deleteDocument(
                    context.contentResolver,
                    Uri.parse(recording.contentUri)
                ) || deleted
            } catch (_: Exception) {
                // Ignore if already removed externally
            }
        }
        deleted
    }

    suspend fun exportAsZip(recordings: List<RecordingEntity>): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            require(recordings.isNotEmpty()) { "No recordings to export" }
            if (!exportsDir.exists()) exportsDir.mkdirs()
            val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
            val zipFile = File(exportsDir, "Sada_Export_${stamp}.zip")
            val usedNames = mutableSetOf<String>()
            var writtenCount = 0

            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                recordings.forEach { rec ->
                    val input = openInputStream(context.contentResolver, rec) ?: return@forEach
                    val ext = rec.fileName.substringAfterLast(".", "m4a")
                    val safeTitle = sanitizeFileSegment(rec.title).ifBlank { "recording_${rec.id}" }
                    var entryName = "${safeTitle}.${ext}"
                    var suffix = 1
                    while (!usedNames.add(entryName)) {
                        entryName = "${safeTitle}_${suffix}.${ext}"
                        suffix++
                    }
                    input.use { stream ->
                        zos.putNextEntry(ZipEntry(entryName))
                        stream.copyTo(zos)
                        zos.closeEntry()
                        writtenCount++
                    }
                }
            }

            if (writtenCount == 0) {
                zipFile.delete()
                error("No accessible audio files found for export")
            }

            FileProvider.getUriForFile(context, fileProviderAuthority, zipFile)
        }
    }

    fun buildZipShareIntent(zipUri: Uri): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, zipUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun openInputStream(resolver: ContentResolver, rec: RecordingEntity) =
        when {
            !rec.contentUri.isNullOrBlank() -> try {
                resolver.openInputStream(Uri.parse(rec.contentUri))
            } catch (_: Exception) {
                null
            }
            !rec.filePath.isNullOrBlank() -> {
                val f = File(rec.filePath)
                if (f.exists()) FileInputStream(f) else null
            }
            else -> null
        }

    private fun copyFile(source: File, destination: File) {
        FileInputStream(source).use { input ->
            FileOutputStream(destination).use { output ->
                input.copyTo(output)
            }
        }
    }

    private fun sanitizeFileSegment(raw: String): String {
        return raw.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
            .trim('_')
            .take(48)
    }

    companion object {
        const val LOW_THRESHOLD_BYTES: Long = 500L * 1024L * 1024L      // 500 MB
        const val CRITICAL_THRESHOLD_BYTES: Long = 100L * 1024L * 1024L // 100 MB
        val IS_OPUS_SUPPORTED: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    }
}
