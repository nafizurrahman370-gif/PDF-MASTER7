package com.example.storage

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.model.InputPickerType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.UUID

data class ImportedFileResult(
    val file: File,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long
)

data class SavedDownloadResult(
    val uriString: String,
    val displayLocation: String
)

class FileStorageManager(private val context: Context) {

    private val workDir: File
        get() = File(context.cacheDir, "pdfmaster_work").apply { if (!exists()) mkdirs() }

    private val outputWorkDir: File
        get() = File(context.cacheDir, "pdfmaster_out").apply { if (!exists()) mkdirs() }

    private val historyStoreDir: File
        get() = File(context.filesDir, "pdfmaster_history").apply { if (!exists()) mkdirs() }

    fun createWorkOutputFile(baseName: String, extension: String): File {
        val cleanBase = sanitizeFilename(baseName).ifBlank { "document" }
        val cleanExt = extension.trimStart('.').lowercase(Locale.US)
        val uniqueSuffix = UUID.randomUUID().toString().take(6)
        return File(outputWorkDir, "${cleanBase}_${uniqueSuffix}.$cleanExt")
    }

    suspend fun copyUriToWorkCache(
        uri: Uri,
        expectedType: InputPickerType,
        relaxExtensionCheck: Boolean = false
    ): Result<ImportedFileResult> = withContext(Dispatchers.IO) {
        try {
            val contentResolver = context.contentResolver
            val rawName = queryDisplayName(uri) ?: "document_${System.currentTimeMillis()}.${defaultExtensionFor(expectedType)}"
            val detectedMime = contentResolver.getType(uri) ?: guessMimeFromName(rawName)

            val ext = rawName.substringAfterLast('.', "").lowercase(Locale.US)
            if (!relaxExtensionCheck) {
                validateExtensionAndMime(expectedType, ext, detectedMime)
            }

            val safeName = sanitizeFilename(rawName).ifBlank {
                "input_${System.currentTimeMillis()}.${defaultExtensionFor(expectedType)}"
            }
            val destFile = File(workDir, "${UUID.randomUUID().toString().take(8)}_$safeName")

            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            } ?: return@withContext Result.failure(IOException("Unable to open selected file stream."))

            if (!destFile.exists() || destFile.length() == 0L) {
                destFile.delete()
                return@withContext Result.failure(IOException("The selected file is empty or unreadable."))
            }

            // Validate file magic bytes to catch misnamed or corrupted files early
            validateFileHeader(destFile, expectedType)

            Result.success(
                ImportedFileResult(
                    file = destFile,
                    displayName = rawName,
                    mimeType = detectedMime,
                    sizeBytes = destFile.length()
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun validateExtensionAndMime(
        expectedType: InputPickerType,
        ext: String,
        mime: String
    ) {
        when (expectedType) {
            InputPickerType.SINGLE_PDF, InputPickerType.MULTIPLE_PDF -> {
                if (ext != "pdf" && !mime.contains("pdf", ignoreCase = true)) {
                    throw IllegalArgumentException("Please select a valid PDF (.pdf) document.")
                }
            }
            InputPickerType.SINGLE_DOCX -> {
                if (ext == "doc") {
                    throw IllegalArgumentException(
                        "Legacy .doc format is not supported locally. Please select a modern Word (.docx) document."
                    )
                }
                val isDocx = ext == "docx" ||
                    mime.contains("wordprocessingml", ignoreCase = true) ||
                    mime.contains("officedocument", ignoreCase = true)
                if (!isDocx) {
                    throw IllegalArgumentException("Please select a valid Word (.docx) document.")
                }
            }
            InputPickerType.MULTIPLE_IMAGE -> {
                val allowedExt = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "bmp", "gif")
                val isImage = ext in allowedExt || mime.startsWith("image/", ignoreCase = true)
                if (!isImage) {
                    throw IllegalArgumentException("Please select valid image files (JPG, PNG, WebP, HEIC, or BMP).")
                }
            }
            InputPickerType.MULTIPLE_JPG -> {
                val isJpg = ext in setOf("jpg", "jpeg") ||
                    mime.equals("image/jpeg", ignoreCase = true) ||
                    mime.equals("image/jpg", ignoreCase = true)
                if (!isJpg) {
                    throw IllegalArgumentException("Please select JPG or JPEG images.")
                }
            }
            InputPickerType.MULTIPLE_PNG -> {
                val isPng = ext == "png" || mime.equals("image/png", ignoreCase = true)
                if (!isPng) {
                    throw IllegalArgumentException("Please select PNG images.")
                }
            }
        }
    }

    private fun validateFileHeader(file: File, expectedType: InputPickerType) {
        val header = ByteArray(8)
        val bytesRead = FileInputStream(file).use { it.read(header) }
        if (bytesRead < 4) {
            file.delete()
            throw IOException("File appears truncated or corrupted.")
        }
        when (expectedType) {
            InputPickerType.SINGLE_PDF, InputPickerType.MULTIPLE_PDF -> {
                // Allow leading whitespace/BOM before %PDF-
                val probe = ByteArray(minOf(file.length(), 1024L).toInt())
                FileInputStream(file).use { it.read(probe) }
                val text = String(probe, Charsets.ISO_8859_1)
                if (!text.contains("%PDF-")) {
                    file.delete()
                    throw IllegalArgumentException("This file is not a valid PDF document (missing %PDF header).")
                }
            }
            InputPickerType.SINGLE_DOCX -> {
                // OOXML DOCX is a ZIP container starting with PK\x03\x04
                val isZip = header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
                if (!isZip) {
                    file.delete()
                    throw IllegalArgumentException("Invalid or corrupted DOCX file (not a valid OOXML package).")
                }
            }
            InputPickerType.MULTIPLE_IMAGE -> {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, opts)
                if (opts.outWidth <= 0 || opts.outHeight <= 0) {
                    file.delete()
                    throw IllegalArgumentException("Selected file is not a valid or supported image.")
                }
            }
            InputPickerType.MULTIPLE_JPG -> {
                val isJpeg = (header[0].toInt() and 0xFF) == 0xFF &&
                    (header[1].toInt() and 0xFF) == 0xD8
                if (!isJpeg) {
                    file.delete()
                    throw IllegalArgumentException("Selected file is not a valid JPEG image.")
                }
            }
            InputPickerType.MULTIPLE_PNG -> {
                val isPng = (header[0].toInt() and 0xFF) == 0x89 &&
                    header[1] == 0x50.toByte() &&
                    header[2] == 0x4E.toByte() &&
                    header[3] == 0x47.toByte()
                if (!isPng) {
                    file.delete()
                    throw IllegalArgumentException("Selected file is not a valid PNG image.")
                }
            }
        }
    }

    suspend fun copyToHistoryStorage(sourceFile: File, displayName: String): File =
        withContext(Dispatchers.IO) {
            val safeName = sanitizeFilename(displayName)
            val target = File(historyStoreDir, "${System.currentTimeMillis()}_$safeName")
            sourceFile.copyTo(target, overwrite = true)
            target
        }

    suspend fun saveToDownloadsPdfMaster(
        sourceFile: File,
        desiredDisplayName: String,
        mimeType: String
    ): Result<SavedDownloadResult> = withContext(Dispatchers.IO) {
        try {
            val cleanName = sanitizeFilename(desiredDisplayName).ifBlank { sourceFile.name }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/PDF Master"
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, cleanName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }

                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IOException("Could not create entry in Downloads/PDF Master."))

                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(sourceFile).use { input ->
                            input.copyTo(out, bufferSize = 16 * 1024)
                        }
                    } ?: throw IOException("Unable to write to Downloads stream.")

                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)

                    Result.success(
                        SavedDownloadResult(
                            uriString = uri.toString(),
                            displayLocation = "Downloads/PDF Master/$cleanName"
                        )
                    )
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                    throw e
                }
            } else {
                // Scoped app external Downloads directory for API 24-28 (zero storage permissions needed)
                val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: context.filesDir
                val pdfMasterDir = File(baseDir, "PDF Master").apply { if (!exists()) mkdirs() }
                val destFile = resolveNonCollidingFile(pdfMasterDir, cleanName)
                sourceFile.copyTo(destFile, overwrite = false)
                val uri = getFileProviderUri(destFile)
                Result.success(
                    SavedDownloadResult(
                        uriString = uri.toString(),
                        displayLocation = "Downloads/PDF Master/${destFile.name}"
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveToCustomUri(sourceFile: File, targetUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(targetUri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out, bufferSize = 16 * 1024)
                    }
                } ?: return@withContext Result.failure(IOException("Could not open selected save location."))
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun getFileProviderUri(file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    fun createShareIntent(file: File, mimeType: String, title: String): Intent {
        val uri = getFileProviderUri(file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(shareIntent, "Share $title")
    }

    fun createOpenIntent(file: File, mimeType: String): Intent {
        val uri = getFileProviderUri(file)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    suspend fun getTempCacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        dirSize(workDir) + dirSize(outputWorkDir)
    }

    suspend fun cleanTempCache(): Long = withContext(Dispatchers.IO) {
        val before = dirSize(workDir) + dirSize(outputWorkDir)
        workDir.listFiles()?.forEach { it.deleteRecursively() }
        outputWorkDir.listFiles()?.forEach { it.deleteRecursively() }
        before
    }

    suspend fun cleanStaleTempFiles(maxAgeMillis: Long = 24L * 60 * 60 * 1000) =
        withContext(Dispatchers.IO) {
            val cutoff = System.currentTimeMillis() - maxAgeMillis
            listOf(workDir, outputWorkDir).forEach { dir ->
                dir.listFiles()?.forEach { file ->
                    if (file.lastModified() < cutoff) {
                        file.deleteRecursively()
                    }
                }
            }
        }

    suspend fun deleteHistoryFile(path: String) = withContext(Dispatchers.IO) {
        try {
            val file = File(path)
            if (file.exists() && file.canonicalPath.startsWith(historyStoreDir.canonicalPath)) {
                file.delete()
            }
        } catch (_: Exception) {
        }
    }

    suspend fun clearAllHistoryFiles() = withContext(Dispatchers.IO) {
        historyStoreDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        } catch (_: Exception) {
            uri.lastPathSegment
        }
    }

    private fun resolveNonCollidingFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val base = fileName.substringBeforeLast('.')
        val ext = fileName.substringAfterLast('.', "")
        var counter = 1
        while (candidate.exists()) {
            val numbered = if (ext.isNotEmpty()) "${base}_($counter).$ext" else "${base}_($counter)"
            candidate = File(dir, numbered)
            counter++
        }
        return candidate
    }

    companion object {
        fun sanitizeFilename(name: String): String {
            return name
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(120)
        }

        fun ensureExtension(name: String, extension: String): String {
            val clean = sanitizeFilename(name).ifBlank { "pdf_master_output" }
            val ext = extension.trimStart('.').lowercase(Locale.US)
            return if (clean.lowercase(Locale.US).endsWith(".$ext")) clean else "$clean.$ext"
        }

        fun formatFileSize(bytes: Long): String {
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
            val gb = mb / 1024.0
            return String.format(Locale.US, "%.2f GB", gb)
        }

        private fun guessMimeFromName(name: String): String {
            return when (name.substringAfterLast('.', "").lowercase(Locale.US)) {
                "pdf" -> "application/pdf"
                "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "webp" -> "image/webp"
                "heic" -> "image/heic"
                "heif" -> "image/heif"
                "bmp" -> "image/bmp"
                "gif" -> "image/gif"
                else -> "application/octet-stream"
            }
        }

        private fun defaultExtensionFor(type: InputPickerType): String = when (type) {
            InputPickerType.SINGLE_PDF, InputPickerType.MULTIPLE_PDF -> "pdf"
            InputPickerType.SINGLE_DOCX -> "docx"
            InputPickerType.MULTIPLE_IMAGE, InputPickerType.MULTIPLE_JPG -> "jpg"
            InputPickerType.MULTIPLE_PNG -> "png"
        }
    }
}
