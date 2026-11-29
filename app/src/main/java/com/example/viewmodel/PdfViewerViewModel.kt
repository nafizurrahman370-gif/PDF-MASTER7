package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PdfMasterApplication
import com.example.model.InputPickerType
import com.example.storage.FileStorageManager
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.rendering.ImageType
import com.tom_roush.pdfbox.rendering.PDFRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

data class PdfViewerUiState(
    val documentFile: File? = null,
    val displayName: String = "",
    val fileSizeBytes: Long = 0L,
    val pageCount: Int = 0,
    val currentPageIndex: Int = 0,
    val zoomScale: Float = 1.0f,
    val isLoading: Boolean = false,
    val needsPassword: Boolean = false,
    val pendingEncryptedFile: File? = null,
    val pendingDisplayName: String = "",
    val errorMessage: String? = null,
    val renderedPagesVersion: Int = 0
)

class PdfViewerViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PdfMasterApplication
    val fileStorageManager: FileStorageManager = app.fileStorageManager

    private val _uiState = MutableStateFlow(PdfViewerUiState())
    val uiState: StateFlow<PdfViewerUiState> = _uiState.asStateFlow()

    private val renderMutex = Mutex()
    private var openDocument: PDDocument? = null
    private var pdfRenderer: PDFRenderer? = null

    // Keep up to 6 rendered full-width page bitmaps in memory for smooth scrolling without OOM
    private val pageCache = object : LruCache<Int, Bitmap>(6) {
        override fun entryRemoved(evicted: Boolean, key: Int, oldValue: Bitmap, newValue: Bitmap?) {
            // Avoid recycling while Compose might still be drawing the frame; GC reclaims safely on API 26+
        }
    }

    private val inFlightPages = mutableSetOf<Int>()

    fun openPdfFromUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, needsPassword = false) }
            val importResult = fileStorageManager.copyUriToWorkCache(uri, InputPickerType.SINGLE_PDF)
            importResult.onSuccess { imported ->
                openLocalPdfFile(imported.file, imported.displayName, password = null)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Unable to open selected PDF file."
                    )
                }
            }
        }
    }

    fun openLocalPdfPath(path: String, displayName: String? = null) {
        val file = File(path)
        if (!file.exists()) {
            _uiState.update { it.copy(errorMessage = "PDF file could not be found on device.") }
            return
        }
        val current = _uiState.value.documentFile
        if (current != null && current.absolutePath == file.absolutePath && _uiState.value.pageCount > 0) {
            return
        }
        viewModelScope.launch {
            openLocalPdfFile(file, displayName ?: file.name, password = null)
        }
    }

    fun submitPassword(password: String) {
        val pendingFile = _uiState.value.pendingEncryptedFile ?: return
        val name = _uiState.value.pendingDisplayName
        viewModelScope.launch {
            openLocalPdfFile(pendingFile, name, password = password)
        }
    }

    fun dismissPasswordPrompt() {
        _uiState.update {
            it.copy(
                needsPassword = false,
                pendingEncryptedFile = null,
                pendingDisplayName = "",
                isLoading = false
            )
        }
    }

    private suspend fun openLocalPdfFile(file: File, displayName: String, password: String?) {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        withContext(Dispatchers.IO) {
            renderMutex.withLock {
                try {
                    val loadedDoc = if (password.isNullOrEmpty()) {
                        PDDocument.load(file, MemoryUsageSetting.setupMixed(24L * 1024L * 1024L))
                    } else {
                        PDDocument.load(file, password, MemoryUsageSetting.setupMixed(24L * 1024L * 1024L))
                    }

                    closeActiveDocumentLocked()
                    openDocument = loadedDoc
                    pdfRenderer = PDFRenderer(loadedDoc)
                    pageCache.evictAll()
                    inFlightPages.clear()

                    val total = loadedDoc.numberOfPages
                    _uiState.update {
                        it.copy(
                            documentFile = file,
                            displayName = displayName,
                            fileSizeBytes = file.length(),
                            pageCount = total,
                            currentPageIndex = 0,
                            zoomScale = 1.0f,
                            isLoading = false,
                            needsPassword = false,
                            pendingEncryptedFile = null,
                            pendingDisplayName = "",
                            errorMessage = if (total == 0) "This PDF has no pages." else null,
                            renderedPagesVersion = it.renderedPagesVersion + 1
                        )
                    }
                } catch (_: InvalidPasswordException) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            needsPassword = true,
                            pendingEncryptedFile = file,
                            pendingDisplayName = displayName,
                            errorMessage = if (!password.isNullOrEmpty()) {
                                "Incorrect password. Please try again."
                            } else null
                        )
                    }
                } catch (e: Exception) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            needsPassword = false,
                            errorMessage = "Could not render PDF: ${e.message ?: "File may be corrupted."}"
                        )
                    }
                }
            }
        }
    }

    fun getCachedPageBitmap(pageIndex: Int): Bitmap? = pageCache.get(pageIndex)

    fun requestRenderPage(pageIndex: Int, dpi: Float = 140f) {
        if (pageIndex < 0 || pageIndex >= _uiState.value.pageCount) return
        if (pageCache.get(pageIndex) != null) return
        synchronized(inFlightPages) {
            if (!inFlightPages.add(pageIndex)) return
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val bitmap = renderMutex.withLock {
                    val renderer = pdfRenderer ?: return@withLock null
                    val doc = openDocument ?: return@withLock null
                    if (pageIndex !in 0 until doc.numberOfPages) return@withLock null
                    // Cap DPI slightly for very large media boxes to keep rendering fast and crisp
                    val page = doc.getPage(pageIndex)
                    val maxSidePt = maxOf(page.mediaBox.width, page.mediaBox.height)
                    val safeDpi = if (maxSidePt > 1200f) 96f else dpi
                    renderer.renderImageWithDPI(pageIndex, safeDpi, ImageType.RGB)
                }
                if (bitmap != null) {
                    pageCache.put(pageIndex, bitmap)
                    _uiState.update { it.copy(renderedPagesVersion = it.renderedPagesVersion + 1) }
                }
            } catch (_: Exception) {
                // Ignore transient rendering error on closed/switched document
            } finally {
                synchronized(inFlightPages) {
                    inFlightPages.remove(pageIndex)
                }
            }
        }
    }

    fun updateCurrentPage(pageIndex: Int) {
        val total = _uiState.value.pageCount
        if (total <= 0) return
        val clamped = pageIndex.coerceIn(0, total - 1)
        if (_uiState.value.currentPageIndex != clamped) {
            _uiState.update { it.copy(currentPageIndex = clamped) }
        }
    }

    fun zoomIn() {
        _uiState.update { it.copy(zoomScale = (it.zoomScale + 0.25f).coerceAtMost(2.5f)) }
    }

    fun zoomOut() {
        _uiState.update { it.copy(zoomScale = (it.zoomScale - 0.25f).coerceAtLeast(0.75f)) }
    }

    fun resetZoom() {
        _uiState.update { it.copy(zoomScale = 1.0f) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun closeActiveDocumentLocked() {
        runCatching { openDocument?.close() }
        openDocument = null
        pdfRenderer = null
    }

    override fun onCleared() {
        runCatching { openDocument?.close() }
        openDocument = null
        pdfRenderer = null
        pageCache.evictAll()
        super.onCleared()
    }
}
