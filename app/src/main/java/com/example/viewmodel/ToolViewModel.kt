package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PdfMasterApplication
import com.example.conversion.ImagePdfConverter
import com.example.conversion.PdfMarginOption
import com.example.conversion.PdfPageSizeOption
import com.example.conversion.WordPdfConverter
import com.example.model.InputPickerType
import com.example.model.PdfMetadataInfo
import com.example.model.PdfTool
import com.example.model.ProcessedOutputFile
import com.example.model.ProcessingResult
import com.example.model.SelectedFile
import com.example.pdf.PageNumberFormat
import com.example.pdf.PageNumberPosition
import com.example.pdf.PdfPasswordRequiredException
import com.example.pdf.PdfPreviewRenderer
import com.example.pdf.PdfProcessor
import com.example.pdf.SplitMode
import com.example.pdf.WatermarkPosition
import com.example.storage.CompressionLevel
import com.example.storage.FileStorageManager
import com.example.storage.HistoryEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class ToolOptionsState(
    // PDF to Word
    val includeImagesInWord: Boolean = true,
    // Word/Image to PDF
    val pageSize: PdfPageSizeOption = PdfPageSizeOption.A4,
    val margin: PdfMarginOption = PdfMarginOption.SMALL,
    val autoLandscape: Boolean = true,
    // PDF to JPG
    val jpgDpi: Int = 150,
    val jpgQuality: Int = 90,
    // Split PDF
    val splitByRange: Boolean = true,
    val splitRangeExpr: String = "1-1",
    val splitMergeRanges: Boolean = false,
    val splitEveryN: Int = 1,
    // Compress PDF
    val compressionLevel: CompressionLevel = CompressionLevel.MEDIUM,
    // Rotate PDF
    val rotateDegrees: Int = 90,
    val rotateAllPages: Boolean = true,
    // Page selection (Rotate / Delete / Extract / PDF to JPG)
    val selectedPagesZeroBased: Set<Int> = emptySet(),
    // Reorder Pages
    val pageOrderZeroBased: List<Int> = emptyList(),
    // Protect PDF
    val protectUserPassword: String = "",
    val protectOwnerPassword: String = "",
    val allowPrinting: Boolean = true,
    val allowCopying: Boolean = false,
    val allowModifying: Boolean = false,
    // Unlock PDF
    val unlockPassword: String = "",
    val authorizedToModify: Boolean = false,
    // Watermark
    val watermarkText: String = "CONFIDENTIAL",
    val watermarkFontSize: Float = 44f,
    val watermarkOpacity: Float = 0.28f,
    val watermarkAngle: Float = 45f,
    val watermarkColorIndex: Int = 0, // 0=Blue, 1=Purple, 2=Gray, 3=Crimson
    val watermarkPosition: WatermarkPosition = WatermarkPosition.DIAGONAL,
    // Page Numbers
    val pageNumPosition: PageNumberPosition = PageNumberPosition.BOTTOM_CENTER,
    val pageNumFormat: PageNumberFormat = PageNumberFormat.PAGE_OF_TOTAL,
    val pageNumStart: Int = 1,
    val pageNumFontSize: Float = 11f,
    // Sign PDF
    val signatureBitmap: Bitmap? = null,
    val signPageIndex: Int = 0,
    val signXRatio: Float = 0.72f,
    val signYRatio: Float = 0.84f,
    val signWidthRatio: Float = 0.28f,
    val signAllPages: Boolean = false,
    // Edit Metadata
    val metadata: PdfMetadataInfo = PdfMetadataInfo()
)

data class ToolWorkspaceUiState(
    val tool: PdfTool = PdfTool.MERGE_PDF,
    val selectedFiles: List<SelectedFile> = emptyList(),
    val pageThumbnails: Map<Int, Bitmap> = emptyMap(),
    val isLoadingFiles: Boolean = false,
    val isLoadingPreviews: Boolean = false,
    val outputBaseName: String = "",
    val inputDocumentPassword: String = "",
    val needsInputPassword: Boolean = false,
    val options: ToolOptionsState = ToolOptionsState(),
    val isProcessing: Boolean = false,
    val progress: Float = 0f,
    val progressLabel: String = "",
    val errorMessage: String? = null,
    val infoBanner: String? = null,
    val result: ProcessingResult? = null,
    val isSavingDownloads: Boolean = false
)

class ToolViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PdfMasterApplication
    val fileStorageManager: FileStorageManager = app.fileStorageManager
    private val historyRepository = app.historyRepository
    private val settingsDataStore = app.settingsDataStore

    private val _uiState = MutableStateFlow(ToolWorkspaceUiState())
    val uiState: StateFlow<ToolWorkspaceUiState> = _uiState.asStateFlow()

    fun initForTool(tool: PdfTool) {
        if (_uiState.value.tool == tool && _uiState.value.selectedFiles.isNotEmpty()) return
        clearBitmaps()
        viewModelScope.launch {
            val defaultCompression = runCatching {
                settingsDataStore.settingsFlow.first().defaultCompression
            }.getOrDefault(CompressionLevel.MEDIUM)
            _uiState.value = ToolWorkspaceUiState(
                tool = tool,
                options = ToolOptionsState(compressionLevel = defaultCompression)
            )
        }
    }

    fun resetWorkspace() {
        val currentTool = _uiState.value.tool
        val defaultCompression = _uiState.value.options.compressionLevel
        clearBitmaps()
        _uiState.value = ToolWorkspaceUiState(
            tool = currentTool,
            options = ToolOptionsState(compressionLevel = defaultCompression)
        )
    }

    fun onFilesPicked(uris: List<Uri>, append: Boolean = false) {
        if (uris.isEmpty()) return
        val tool = _uiState.value.tool

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFiles = true, errorMessage = null, result = null) }

            val importedList = mutableListOf<SelectedFile>()
            val errors = mutableListOf<String>()

            for (uri in uris) {
                val res = fileStorageManager.copyUriToWorkCache(uri, tool.pickerType)
                res.onSuccess { imported ->
                    var pageCount = 0
                    var isEncrypted = false
                    if (tool.pickerType == InputPickerType.SINGLE_PDF ||
                        tool.pickerType == InputPickerType.MULTIPLE_PDF
                    ) {
                        val inspect = PdfProcessor.inspectPdf(imported.file)
                        pageCount = inspect.pageCount
                        isEncrypted = inspect.isEncrypted
                        if (tool == PdfTool.EDIT_METADATA && !isEncrypted) {
                            _uiState.update { st ->
                                st.copy(options = st.options.copy(metadata = inspect.metadata))
                            }
                        }
                    }
                    importedList.add(
                        SelectedFile(
                            id = UUID.randomUUID().toString(),
                            displayName = imported.displayName,
                            localFile = imported.file,
                            sizeBytes = imported.sizeBytes,
                            mimeType = imported.mimeType,
                            pageCount = pageCount,
                            isEncrypted = isEncrypted
                        )
                    )
                }.onFailure { err ->
                    errors.add(err.message ?: "Could not import selected file.")
                }
            }

            val supportsMultiple = tool.pickerType in setOf(
                InputPickerType.MULTIPLE_PDF,
                InputPickerType.MULTIPLE_IMAGE,
                InputPickerType.MULTIPLE_JPG,
                InputPickerType.MULTIPLE_PNG
            )

            val mergedFiles = if (append && supportsMultiple) {
                _uiState.value.selectedFiles + importedList
            } else if (supportsMultiple) {
                importedList
            } else {
                importedList.take(1)
            }

            val firstFile = mergedFiles.firstOrNull()
            val defaultBase = firstFile?.displayName?.substringBeforeLast('.')
                ?.let { "${it}${tool.defaultOutputSuffix}" }
                ?: "pdf_master${tool.defaultOutputSuffix}"

            val needsPassword = firstFile?.isEncrypted == true && tool != PdfTool.UNLOCK_PDF

            _uiState.update { state ->
                val totalPages = firstFile?.pageCount ?: 0
                val updatedOpts = state.options.copy(
                    pageOrderZeroBased = if (totalPages > 0) (0 until totalPages).toList() else emptyList(),
                    selectedPagesZeroBased = emptySet(),
                    splitRangeExpr = if (totalPages > 1) "1-${(totalPages / 2).coerceAtLeast(1)}" else "1",
                    signPageIndex = 0
                )
                state.copy(
                    selectedFiles = mergedFiles,
                    isLoadingFiles = false,
                    outputBaseName = state.outputBaseName.ifBlank { defaultBase },
                    needsInputPassword = needsPassword,
                    options = updatedOpts,
                    errorMessage = errors.firstOrNull(),
                    infoBanner = if (tool == PdfTool.UNLOCK_PDF && firstFile != null && !firstFile.isEncrypted) {
                        "This PDF is not password-protected."
                    } else null
                )
            }

            if (firstFile != null &&
                (tool.pickerType == InputPickerType.SINGLE_PDF) &&
                !firstFile.isEncrypted
            ) {
                loadThumbnailsForFile(firstFile.localFile, null)
            }
        }
    }

    fun unlockInputPreviewWithPassword(password: String) {
        val file = _uiState.value.selectedFiles.firstOrNull() ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFiles = true, errorMessage = null) }
            val inspect = PdfProcessor.inspectPdf(file.localFile, password)
            if (inspect.pageCount > 0) {
                val updatedFile = file.copy(pageCount = inspect.pageCount, isEncrypted = false)
                _uiState.update { st ->
                    st.copy(
                        selectedFiles = listOf(updatedFile),
                        inputDocumentPassword = password,
                        needsInputPassword = false,
                        isLoadingFiles = false,
                        options = st.options.copy(
                            pageOrderZeroBased = (0 until inspect.pageCount).toList(),
                            metadata = if (st.tool == PdfTool.EDIT_METADATA) inspect.metadata else st.options.metadata
                        )
                    )
                }
                loadThumbnailsForFile(file.localFile, password)
            } else {
                _uiState.update {
                    it.copy(
                        isLoadingFiles = false,
                        errorMessage = "Incorrect password. Unable to open this encrypted PDF."
                    )
                }
            }
        }
    }

    private fun loadThumbnailsForFile(file: File, password: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingPreviews = true) }
            val thumbs = PdfPreviewRenderer.renderPageThumbnails(
                pdfFile = file,
                maxPages = 20,
                dpi = 56f,
                password = password
            )
            _uiState.update { it.copy(pageThumbnails = thumbs, isLoadingPreviews = false) }
        }
    }

    fun removeSelectedFile(id: String) {
        _uiState.update { st ->
            st.copy(
                selectedFiles = st.selectedFiles.filterNot { it.id == id },
                result = null,
                errorMessage = null
            )
        }
    }

    fun moveSelectedFile(index: Int, delta: Int) {
        _uiState.update { st ->
            val list = st.selectedFiles.toMutableList()
            val target = index + delta
            if (index in list.indices && target in list.indices) {
                val item = list.removeAt(index)
                list.add(target, item)
            }
            st.copy(selectedFiles = list)
        }
    }

    fun updateOutputBaseName(name: String) {
        _uiState.update { it.copy(outputBaseName = name) }
    }

    fun updateOptions(transform: (ToolOptionsState) -> ToolOptionsState) {
        _uiState.update { it.copy(options = transform(it.options), errorMessage = null) }
    }

    fun togglePageSelection(pageIndexZeroBased: Int) {
        _uiState.update { st ->
            val current = st.options.selectedPagesZeroBased
            val next = if (pageIndexZeroBased in current) current - pageIndexZeroBased else current + pageIndexZeroBased
            st.copy(options = st.options.copy(selectedPagesZeroBased = next), errorMessage = null)
        }
    }

    fun moveReorderPage(positionIndex: Int, delta: Int) {
        _uiState.update { st ->
            val order = st.options.pageOrderZeroBased.toMutableList()
            val target = positionIndex + delta
            if (positionIndex in order.indices && target in order.indices) {
                val p = order.removeAt(positionIndex)
                order.add(target, p)
            }
            st.copy(options = st.options.copy(pageOrderZeroBased = order))
        }
    }

    fun reversePageOrder() {
        _uiState.update { st ->
            st.copy(options = st.options.copy(pageOrderZeroBased = st.options.pageOrderZeroBased.reversed()))
        }
    }

    fun resetPageOrder() {
        val total = _uiState.value.selectedFiles.firstOrNull()?.pageCount ?: return
        _uiState.update { st ->
            st.copy(options = st.options.copy(pageOrderZeroBased = (0 until total).toList()))
        }
    }

    fun setSignatureBitmap(bitmap: Bitmap?) {
        _uiState.update { st ->
            st.copy(options = st.options.copy(signatureBitmap = bitmap), errorMessage = null)
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun processSelectedTool() {
        val state = _uiState.value
        val tool = state.tool
        val files = state.selectedFiles
        if (files.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Please select a file first.") }
            return
        }

        val opts = state.options
        val cleanBaseName = FileStorageManager.sanitizeFilename(
            state.outputBaseName.ifBlank { "pdf_master${tool.defaultOutputSuffix}" }
        )
        val inputPassword = state.inputDocumentPassword.takeIf { it.isNotEmpty() }
        val originalTotalBytes = files.sumOf { it.sizeBytes }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    progress = 0.05f,
                    progressLabel = "Preparing ${tool.title}…",
                    errorMessage = null,
                    result = null
                )
            }

            try {
                val onProgress: (Float) -> Unit = { p ->
                    _uiState.update { st ->
                        st.copy(
                            progress = p.coerceIn(0f, 1f),
                            progressLabel = "${tool.title}… ${(p * 100).toInt()}%"
                        )
                    }
                }

                val outputs = mutableListOf<ProcessedOutputFile>()
                var summary = "${tool.title} completed successfully."

                when (tool) {
                    PdfTool.PDF_TO_WORD -> {
                        val out = fileStorageManager.createWorkOutputFile(cleanBaseName, "docx")
                        WordPdfConverter.pdfToDocx(
                            pdfFile = files.first().localFile,
                            outputFile = out,
                            includeImages = opts.includeImagesInWord,
                            password = inputPassword,
                            onProgress = onProgress
                        )
                        outputs.add(
                            ProcessedOutputFile(
                                file = out,
                                displayName = FileStorageManager.ensureExtension(cleanBaseName, "docx"),
                                mimeType = tool.outputMimeType,
                                sizeBytes = out.length()
                            )
                        )
                        summary = "Converted ${files.first().pageCount.coerceAtLeast(1)} PDF page(s) to an editable Word (.docx) document."
                    }

                    PdfTool.WORD_TO_PDF -> {
                        val out = fileStorageManager.createWorkOutputFile(cleanBaseName, "pdf")
                        WordPdfConverter.docxToPdf(
                            docxFile = files.first().localFile,
                            outputFile = out,
                            pageSize = opts.pageSize,
                            onProgress = onProgress
                        )
                        val info = PdfProcessor.inspectPdf(out)
                        outputs.add(
                            ProcessedOutputFile(
                                file = out,
                                displayName = FileStorageManager.ensureExtension(cleanBaseName, "pdf"),
                                mimeType = tool.outputMimeType,
                                sizeBytes = out.length()
                            )
                        )
                        summary = "Converted Word document into a ${info.pageCount}-page PDF."
                    }

                    PdfTool.IMAGE_TO_PDF, PdfTool.JPG_TO_PDF, PdfTool.PNG_TO_PDF -> {
                        val out = fileStorageManager.createWorkOutputFile(cleanBaseName, "pdf")
                        ImagePdfConverter.imagesToPdf(
                            imageFiles = files.map { it.localFile },
                            outputFile = out,
                            pageSize = opts.pageSize,
                            margin = opts.margin,
                            autoLandscape = opts.autoLandscape,
                            preserveLosslessPng = (tool == PdfTool.PNG_TO_PDF),
                            autoDetectPngLossless = (tool == PdfTool.IMAGE_TO_PDF),
                            onProgress = onProgress
                        )
                        outputs.add(
                            ProcessedOutputFile(
                                file = out,
                                displayName = FileStorageManager.ensureExtension(cleanBaseName, "pdf"),
                                mimeType = tool.outputMimeType,
                                sizeBytes = out.length()
                            )
                        )
                        summary = "Created a ${files.size}-page PDF from ${files.size} image(s)."
                    }

                    PdfTool.PDF_TO_JPG -> {
                        val dir = File(app.cacheDir, "pdfmaster_out/jpg_${System.currentTimeMillis()}")
                        val jpgFiles = ImagePdfConverter.pdfToJpg(
                            pdfFile = files.first().localFile,
                            outputDir = dir,
                            baseName = cleanBaseName,
                            dpi = opts.jpgDpi,
                            qualityPercent = opts.jpgQuality,
                            selectedPageIndicesZeroBased = opts.selectedPagesZeroBased.ifEmpty { null },
                            password = inputPassword,
                            onProgress = onProgress
                        )
                        jpgFiles.forEach { f ->
                            outputs.add(
                                ProcessedOutputFile(
                                    file = f,
                                    displayName = f.name,
                                    mimeType = "image/jpeg",
                                    sizeBytes = f.length()
                                )
                            )
                        }
                        summary = "Rendered ${jpgFiles.size} page(s) as ${opts.jpgDpi} DPI JPG image(s)."
                    }

                    PdfTool.MERGE_PDF -> {
                        val out = fileStorageManager.createWorkOutputFile(cleanBaseName, "pdf")
                        PdfProcessor.mergePdfs(
                            inputFiles = files.map { it.localFile },
                            outputFile = out,
                            onProgress = onProgress
                        )
                        val info = PdfProcessor.inspectPdf(out)
                        outputs.add(
                            ProcessedOutputFile(
                                file = out,
                                displayName = FileStorageManager.ensureExtension(cleanBaseName, "pdf"),
                                mimeType = tool.outputMimeType,
                                sizeBytes = out.length()
                            )
                        )
                        summary = "Merged ${files.size} PDFs into one ${info.pageCount}-page document."
                    }

                    PdfTool.SPLIT_PDF -> {
                        val dir = File(app.cacheDir, "pdfmaster_out/split_${System.currentTimeMillis()}")
                        val mode = if (opts.splitByRange) {
                            SplitMode.Ranges(opts.splitRangeExpr, opts.splitMergeRanges)
                        } else {
                            SplitMode.EveryNPages(opts.splitEveryN.coerceAtLeast(1))
                        }
                        val splitFiles = PdfProcessor.splitPdf(
                            inputFile = files.first().localFile,
                            mode = mode,
                            outputDir = dir,
                            baseName = cleanBaseName,
                            password = inputPassword,
                            onProgress = onProgress
                        )
                        splitFiles.forEach { f ->
                            outputs.add(
                                ProcessedOutputFile(
                                    file = f,
                                    displayName = f.name,
                                    mimeType = "application/pdf",
                                    sizeBytes = f.length()
                                )
                            )
                        }
                        summary = "Split PDF into ${splitFiles.size} separate PDF file(s)."
                    }

                    PdfTool.COMPRESS_PDF -> {
                        val out = fileStorageManager.createWorkOutputFile(cleanBaseName, "pdf")
                        val report = PdfProcessor.compressPdf(
                            inputFile = files.first().localFile,
                            outputFile = out,
                            level = opts.compressionLevel,
                            password = inputPassword,
                            onProgress = onProgress
                        )
                        outputs.add(
                            ProcessedOutputFile(
                                file = out,
                                displayName = FileStorageManager.ensureExtension(cleanBaseName, "pdf"),
                                mimeType = tool.outputMimeType,
                                sizeBytes = report.compressedBytes
                            )
                        )
                        val savedBytes = (report.originalBytes - report.compressedBytes).coerceAtLeast(0L)
                        val pct = if (report.originalBytes > 0) {
                            ((savedBytes.toDouble() / report.originalBytes.toDouble()) * 100.0).toInt()
                        } else 0
                        summary = if (savedBytes > 0) {
                            "Reduced size by $pct% (${FileStorageManager.formatFileSize(report.originalBytes)} -> ${FileStorageManager.formatFileSize(report.compressedBytes)}), optimizing ${report.imagesOptimized} image(s)."
                        } else {
                            "Document is already compact (${FileStorageManager.formatFileSize(report.compressedBytes)}); metadata and streams verified."
                        }
                    }

                    PdfTool.ROTATE_PDF -> {
                        val out = fileStorageManager.createWorkOutputFile(cleanBaseName, "pdf")
                        val targetPages = if (opts.rotateAllPages || opts.selectedPagesZeroBased.isEmpty()) {
                            null
                        } else opts.selectedPagesZeroBased
                        PdfProcessor.rotatePdf(
                            inputFile = files.first().localFile,
                            outputFile = out,
                            degrees = opts.rotateDegrees,
                            selectedPageIndicesZeroBased = targetPages,
                            password = inputPassword,
                            onProgress = onProgress
                        )
                        outputs.add(
                            ProcessedOutputFile(
                                file = out,
                                displayName = FileStorageManager.ensureExtension(cleanBaseName, "pdf"),
                                mimeType = tool.outputMimeType,
                                sizeBytes = out.length()
                            )
                        )
                        summary = "Rotated ${targetPages?.size ?: files.first().pageCount} page(s) by ${opts.rotateDegrees}°."
                    }

                    PdfTool.DELETE_PAGES -> {
                        val out = fileStorageManager.createWorkOutputFile(cleanBaseName, "pdf")
                        PdfProcessor.deletePages(
                            inputFile = files.first().localFile,
                            outputFile = out,
                            pagesToDeleteZeroBased = opts.selectedPagesZeroBased,
                            password = inputPassword,
                            onProgress = onProgress
                        )
                        val remaining = (files.first().pageCount - opts.selectedPagesZeroBased.size).coerceAtLeast(1)
                        outputs.add(
                            ProcessedOutputFile(
                                file = out,
                                displayName = FileStorageManager.ensureExtension(cleanBaseName, "pdf"),
                                mimeType = tool.outputMimeType,
                                sizeBytes = out.length()
                            )
                        )
                        summary = "Deleted ${opts.selectedPagesZeroBased.size} page(s). $remaining page(s) remaining."
                    }

                    PdfTool.EXTRACT_PAGES -> {
                        val out = fileStorageManager.createWorkOutputFile(cleanBaseName, "pdf")
                        val sorted = opts.selectedPagesZeroBased.sorted()
                        PdfProcessor.extractPages(
                            inputFile = files.first().localFile,
                            outputFile = out,
                            pagesToExtractZeroBased = sorted,
                            password = inputPassword,
                            onProgress = onProgress
                        )
                        outputs.add(
                            ProcessedOutputFile(
                                file = out,
                                displayName = FileStorageManager.ensureExtension(cleanBaseName, "pdf"),
                                mimeType = tool.outputMimeType,
                                sizeBytes = out.length()
                            )
                        )
                        summary = "Extracted ${sorted.size} page(s) into a new PDF."
                    }

                    PdfTool.REORDER_PAGES -> {
                        val out = fileStorageManager.createWorkOutputFile(cleanBaseName, "pdf")
                        PdfProcessor.reorderPages(
                            inputFile = files.first().localFile,
                            outputFile = out,
                            newOrderZeroBased = opts.pageOrderZeroBased,
                            password = inputPassword,
                            onProgress = onProgress
                        )
                        outputs.add(
                            ProcessedOutputFile(
                                file = out,
                                displayName = FileStorageManager.ensureExtension(cleanBaseName, "pdf"),
                                mimeType = tool.outputMimeType,
                                sizeBytes = out.length()
                            )
                        )
                        summary = "Reordered all ${opts.pageOrderZeroBased.size} pages into your custom sequence."
                    }

                    PdfTool.PROTECT_PDF -> {
                        val out = fileStorageManager.createWorkOutputFile(cleanBaseName, "pdf")
                        PdfProcessor.protectPdf(
                            inputFile = files.first().localFile,
                            outputFile = out,
                            userPassword = opts.protectUserPassword,
                            ownerPassword = opts.protectOwnerPassword,
                            allowPrinting = opts.allowPrinting,
                            allowCopying = opts.allowCopying,
                            allowModifying = opts.allowModifying,
                            existingPassword = inputPassword,
                            onProgress = onProgress
                        )
                        outputs.add(
                            ProcessedOutputFile(
                                file = out,
                                displayName = FileStorageManager.ensureExtension(cleanBaseName, "pdf"),
                                mimeType = tool.outputMimeType,
                                sizeBytes = out.length()
                            )
                        )
                        summary = "Encrypted PDF with AES-128 password protection. Your password is not saved anywhere."
                    }

                    PdfTool.UNLOCK_PDF -> {
                        if (!opts.authorizedToModify) {
                            throw IllegalArgumentException(
                                "Please confirm you are authorized to remove protection from this document."
                            )
                        }
                        val out = fileStorageManager.createWorkOutputFile(cleanBaseName, "pdf")
                        PdfProcessor.unlockPdf(
                            inputFile = files.first().localFile,
                            outputFile = out,
                            password = opts.unlockPassword,
                            onProgress = onProgress
                        )
                        outputs.add(
                            ProcessedOutputFile(
                                file = out,
                                displayName = FileStorageManager.ensureExtension(cleanBaseName, "pdf"),
                                mimeType = tool.outputMimeType,
                                sizeBytes = out.length()
                            )
                        )
                        summary = "Password protection successfully removed from authorized PDF."
                    }

                    PdfTool.ADD_WATERMARK -> {
                        val out = fileStorageManager.createWorkOutputFile(cleanBaseName, "pdf")
                        val rgb = when (opts.watermarkColorIndex) {
                            0 -> Triple(37, 99, 235)   // Royal Blue
                            1 -> Triple(124, 58, 237)  // Electric Violet
                            2 -> Triple(71, 85, 105)   // Slate Gray
                            else -> Triple(220, 38, 38) // Crimson
                        }
                        PdfProcessor.addWatermark(
                            inputFile = files.first().localFile,
                            outputFile = out,
                            watermarkText = opts.watermarkText,
                            fontSize = opts.watermarkFontSize,
                            opacity = opts.watermarkOpacity,
                            angleDegrees = opts.watermarkAngle,
                            rgbColor = rgb,
                            position = opts.watermarkPosition,
                            password = inputPassword,
                            onProgress = onProgress
                        )
                        outputs.add(
                            ProcessedOutputFile(
                                file = out,
                                displayName = FileStorageManager.ensureExtension(cleanBaseName, "pdf"),
                                mimeType = tool.outputMimeType,
                                sizeBytes = out.length()
                            )
                        )
                        summary = "Added \"${opts.watermarkText.trim()}\" watermark across ${files.first().pageCount} page(s)."
                    }

                    PdfTool.ADD_PAGE_NUMBERS -> {
                        val out = fileStorageManager.createWorkOutputFile(cleanBaseName, "pdf")
                        PdfProcessor.addPageNumbers(
                            inputFile = files.first().localFile,
                            outputFile = out,
                            position = opts.pageNumPosition,
                            format = opts.pageNumFormat,
                            startNumber = opts.pageNumStart,
                            fontSize = opts.pageNumFontSize,
                            password = inputPassword,
                            onProgress = onProgress
                        )
                        outputs.add(
                            ProcessedOutputFile(
                                file = out,
                                displayName = FileStorageManager.ensureExtension(cleanBaseName, "pdf"),
                                mimeType = tool.outputMimeType,
                                sizeBytes = out.length()
                            )
                        )
                        summary = "Added page numbers to ${files.first().pageCount} page(s)."
                    }

                    PdfTool.SIGN_PDF -> {
                        val sig = opts.signatureBitmap
                            ?: throw IllegalArgumentException("Please draw your signature first.")
                        val out = fileStorageManager.createWorkOutputFile(cleanBaseName, "pdf")
                        PdfProcessor.signPdf(
                            inputFile = files.first().localFile,
                            outputFile = out,
                            signatureBitmap = sig,
                            pageIndexZeroBased = opts.signPageIndex,
                            xRatio = opts.signXRatio,
                            yRatioFromTop = opts.signYRatio,
                            widthRatio = opts.signWidthRatio,
                            applyToAllPages = opts.signAllPages,
                            password = inputPassword,
                            onProgress = onProgress
                        )
                        outputs.add(
                            ProcessedOutputFile(
                                file = out,
                                displayName = FileStorageManager.ensureExtension(cleanBaseName, "pdf"),
                                mimeType = tool.outputMimeType,
                                sizeBytes = out.length()
                            )
                        )
                        summary = if (opts.signAllPages) {
                            "Signed all ${files.first().pageCount} pages."
                        } else {
                            "Stamped your signature on page ${opts.signPageIndex + 1}."
                        }
                    }

                    PdfTool.EDIT_METADATA -> {
                        val out = fileStorageManager.createWorkOutputFile(cleanBaseName, "pdf")
                        PdfProcessor.editMetadata(
                            inputFile = files.first().localFile,
                            outputFile = out,
                            metadata = opts.metadata,
                            password = inputPassword,
                            onProgress = onProgress
                        )
                        outputs.add(
                            ProcessedOutputFile(
                                file = out,
                                displayName = FileStorageManager.ensureExtension(cleanBaseName, "pdf"),
                                mimeType = tool.outputMimeType,
                                sizeBytes = out.length()
                            )
                        )
                        summary = "Updated PDF metadata fields cleanly."
                    }
                }

                // Persist copy to local history store (never persisting passwords!)
                outputs.forEach { output ->
                    val historyCopy = fileStorageManager.copyToHistoryStorage(output.file, output.displayName)
                    historyRepository.recordHistory(
                        HistoryEntity(
                            fileName = output.displayName,
                            toolId = tool.id,
                            toolTitle = tool.title,
                            localFilePath = historyCopy.absolutePath,
                            savedLocation = "App History (Tap Save for Downloads)",
                            mimeType = output.mimeType,
                            fileSizeBytes = output.sizeBytes,
                            summaryNote = summary
                        )
                    )
                }

                val outTotalBytes = outputs.sumOf { it.sizeBytes }
                _uiState.update { st ->
                    // Clear sensitive passwords from memory once processing finishes
                    st.copy(
                        isProcessing = false,
                        progress = 1f,
                        progressLabel = "Done",
                        options = st.options.copy(
                            protectUserPassword = "",
                            protectOwnerPassword = "",
                            unlockPassword = ""
                        ),
                        result = ProcessingResult(
                            outputs = outputs,
                            summaryMessage = summary,
                            originalTotalBytes = originalTotalBytes,
                            outputTotalBytes = outTotalBytes
                        )
                    )
                }
            } catch (e: PdfPasswordRequiredException) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        needsInputPassword = it.tool != PdfTool.UNLOCK_PDF,
                        errorMessage = e.message ?: "This PDF requires a password."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = e.message ?: "Processing failed. Please verify the file and try again."
                    )
                }
            }
        }
    }

    fun saveAllOutputsToDownloads() {
        val currentResult = _uiState.value.result ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingDownloads = true, errorMessage = null) }
            val updatedOutputs = mutableListOf<ProcessedOutputFile>()
            var lastError: String? = null

            for (output in currentResult.outputs) {
                val saveRes = fileStorageManager.saveToDownloadsPdfMaster(
                    sourceFile = output.file,
                    desiredDisplayName = output.displayName,
                    mimeType = output.mimeType
                )
                saveRes.onSuccess { saved ->
                    updatedOutputs.add(
                        output.copy(
                            savedUriString = saved.uriString,
                            savedDisplayLocation = saved.displayLocation
                        )
                    )
                }.onFailure { err ->
                    lastError = err.message
                    updatedOutputs.add(output)
                }
            }

            _uiState.update { st ->
                st.copy(
                    isSavingDownloads = false,
                    errorMessage = lastError,
                    result = currentResult.copy(outputs = updatedOutputs)
                )
            }
        }
    }

    fun renameSingleOutput(newName: String) {
        val currentResult = _uiState.value.result ?: return
        val first = currentResult.outputs.firstOrNull() ?: return
        val ext = first.displayName.substringAfterLast('.', _uiState.value.tool.outputExtension)
        val formatted = FileStorageManager.ensureExtension(newName, ext)
        val updated = currentResult.outputs.mapIndexed { idx, item ->
            if (idx == 0) item.copy(displayName = formatted, savedDisplayLocation = null) else item
        }
        _uiState.update { st ->
            st.copy(result = currentResult.copy(outputs = updated))
        }
    }

    private fun clearBitmaps() {
        _uiState.value.pageThumbnails.values.forEach {
            if (!it.isRecycled) it.recycle()
        }
        _uiState.value.options.signatureBitmap?.let {
            if (!it.isRecycled) it.recycle()
        }
    }

    override fun onCleared() {
        clearBitmaps()
        super.onCleared()
    }
}
