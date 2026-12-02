package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PdfMasterApplication
import com.example.ai.AiChatMessage
import com.example.ai.AiPdfAction
import com.example.ai.AiPdfService
import com.example.ai.PdfAiDocumentContext
import com.example.model.InputPickerType
import com.example.pdf.PdfPasswordRequiredException
import com.example.storage.FileStorageManager
import com.example.storage.HistoryEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

sealed interface AiStreamUiState {
    data object Idle : AiStreamUiState
    data object Loading : AiStreamUiState
    data class Streaming(val partialText: String) : AiStreamUiState
    data object Success : AiStreamUiState
    data class Error(val message: String) : AiStreamUiState
}

data class AiPdfUiState(
    val documentFile: File? = null,
    val displayName: String = "",
    val fileSizeBytes: Long = 0L,
    val documentContext: PdfAiDocumentContext? = null,
    val isLoadingDocument: Boolean = false,
    val needsPassword: Boolean = false,
    val pendingFile: File? = null,
    val pendingDisplayName: String = "",
    val selectedLanguage: String = "English",
    val messages: List<AiChatMessage> = emptyList(),
    val streamState: AiStreamUiState = AiStreamUiState.Idle,
    val documentError: String? = null,
    val savedNotice: String? = null,
    val isSavingPdf: Boolean = false
)

class AiPdfViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PdfMasterApplication
    private val fileStorageManager: FileStorageManager = app.fileStorageManager
    private val historyRepository = app.historyRepository
    private val aiService = AiPdfService(application.applicationContext)

    private val _uiState = MutableStateFlow(AiPdfUiState())
    val uiState: StateFlow<AiPdfUiState> = _uiState.asStateFlow()

    private var activeStreamJob: Job? = null

    fun openPdfFromUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingDocument = true,
                    documentError = null,
                    savedNotice = null
                )
            }
            val imported = fileStorageManager.copyUriToWorkCache(uri, InputPickerType.SINGLE_PDF)
            imported.onSuccess { result ->
                loadDocumentContext(result.file, result.displayName, password = null)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingDocument = false,
                        documentError = err.message ?: "Unable to open selected PDF."
                    )
                }
            }
        }
    }

    fun openLocalPdfPath(path: String, displayName: String?) {
        val file = File(path)
        if (!file.exists()) {
            _uiState.update { it.copy(documentError = "PDF file could not be found on device.") }
            return
        }
        if (_uiState.value.documentFile?.absolutePath == file.absolutePath &&
            _uiState.value.documentContext != null
        ) {
            return
        }
        viewModelScope.launch {
            loadDocumentContext(file, displayName?.takeIf { it.isNotBlank() } ?: file.name, password = null)
        }
    }

    fun submitPassword(password: String) {
        val pending = _uiState.value.pendingFile ?: return
        val name = _uiState.value.pendingDisplayName
        viewModelScope.launch {
            loadDocumentContext(pending, name, password = password)
        }
    }

    fun dismissPasswordPrompt() {
        _uiState.update {
            it.copy(
                needsPassword = false,
                pendingFile = null,
                pendingDisplayName = "",
                documentError = null
            )
        }
    }

    private suspend fun loadDocumentContext(file: File, displayName: String, password: String?) {
        activeStreamJob?.cancel()
        recycleCurrentBitmaps()

        _uiState.update {
            it.copy(
                isLoadingDocument = true,
                documentError = null,
                savedNotice = null
            )
        }

        try {
            val ctx = aiService.extractPdfContext(
                pdfFile = file,
                displayName = displayName,
                password = password
            )
            _uiState.update {
                it.copy(
                    documentFile = file,
                    displayName = displayName,
                    fileSizeBytes = file.length(),
                    documentContext = ctx,
                    isLoadingDocument = false,
                    needsPassword = false,
                    pendingFile = null,
                    pendingDisplayName = "",
                    messages = emptyList(),
                    streamState = AiStreamUiState.Idle,
                    documentError = null
                )
            }
        } catch (e: PdfPasswordRequiredException) {
            _uiState.update {
                it.copy(
                    isLoadingDocument = false,
                    needsPassword = true,
                    pendingFile = file,
                    pendingDisplayName = displayName,
                    documentError = if (password != null) "Incorrect password. Please try again." else null
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _uiState.update {
                it.copy(
                    isLoadingDocument = false,
                    documentError = e.message ?: "Unable to read PDF document."
                )
            }
        }
    }

    fun setTargetLanguage(language: String) {
        _uiState.update { it.copy(selectedLanguage = language) }
    }

    fun runQuickAction(action: AiPdfAction) {
        val ctx = _uiState.value.documentContext ?: return
        val lang = _uiState.value.selectedLanguage
        val userLabel = when (action) {
            AiPdfAction.TRANSLATE -> "Translate document to $lang"
            else -> "${action.label} this PDF"
        }

        val userMsg = AiChatMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = userLabel,
            actionTitle = action.label
        )

        startStreamingResponse(
            userMessage = userMsg,
            actionTitle = if (action == AiPdfAction.TRANSLATE) "Translation ($lang)" else action.label,
            streamProvider = { aiService.streamQuickAction(ctx, action, lang) }
        )
    }

    fun askQuestion(question: String) {
        val trimmed = question.trim()
        if (trimmed.isEmpty()) return
        val ctx = _uiState.value.documentContext ?: return
        val historySnapshot = _uiState.value.messages

        val userMsg = AiChatMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = trimmed
        )

        startStreamingResponse(
            userMessage = userMsg,
            actionTitle = "AI Answer",
            streamProvider = { aiService.streamChatQuestion(ctx, historySnapshot, trimmed) }
        )
    }

    fun askDirectText(inputText: String) {
        val trimmed = inputText.trim()
        if (trimmed.isEmpty()) return

        val userMsg = AiChatMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = trimmed,
            actionTitle = "Ask AI"
        )

        startStreamingResponse(
            userMessage = userMsg,
            actionTitle = "PDF Master AI",
            streamProvider = { aiService.streamDirectText(trimmed) }
        )
    }

    private fun startStreamingResponse(
        userMessage: AiChatMessage,
        actionTitle: String,
        streamProvider: () -> kotlinx.coroutines.flow.Flow<String>
    ) {
        activeStreamJob?.cancel()
        val assistantMsgId = UUID.randomUUID().toString()

        _uiState.update {
            it.copy(
                messages = it.messages + userMessage,
                streamState = AiStreamUiState.Loading,
                savedNotice = null
            )
        }

        activeStreamJob = viewModelScope.launch {
            val accumulated = StringBuilder()
            try {
                streamProvider().collect { chunk ->
                    accumulated.append(chunk)
                    _uiState.update { st ->
                        st.copy(streamState = AiStreamUiState.Streaming(accumulated.toString()))
                    }
                }

                val finalReply = accumulated.toString().trim()
                if (finalReply.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            streamState = AiStreamUiState.Error(
                                "AI returned an empty response. Please try asking again."
                            )
                        )
                    }
                } else {
                    val replyMessage = AiChatMessage(
                        id = assistantMsgId,
                        isUser = false,
                        text = finalReply,
                        actionTitle = actionTitle
                    )
                    _uiState.update { st ->
                        st.copy(
                            messages = st.messages + replyMessage,
                            streamState = AiStreamUiState.Success
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val readableError = aiService.formatAiError(e)
                _uiState.update {
                    it.copy(streamState = AiStreamUiState.Error(readableError))
                }
            }
        }
    }

    fun saveResponseAsPdf(message: AiChatMessage) {
        val state = _uiState.value
        val sourceName = state.displayName.ifBlank { "document.pdf" }
        val baseName = FileStorageManager.sanitizeFilename(
            "${sourceName.substringBeforeLast('.')}_ai_report"
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isSavingPdf = true, savedNotice = null) }
            try {
                val tempPdf = fileStorageManager.createWorkOutputFile(baseName, "pdf")
                val reportTitle = message.actionTitle ?: "AI PDF Summary"
                aiService.exportAiTextToPdf(
                    title = reportTitle,
                    sourceDocumentName = sourceName,
                    bodyText = message.text,
                    outputFile = tempPdf
                )

                val displayFileName = FileStorageManager.ensureExtension(baseName, "pdf")
                val saveRes = fileStorageManager.saveToDownloadsPdfMaster(
                    sourceFile = tempPdf,
                    desiredDisplayName = displayFileName,
                    mimeType = "application/pdf"
                )
                val historyCopy = fileStorageManager.copyToHistoryStorage(tempPdf, displayFileName)

                saveRes.onSuccess { saved ->
                    historyRepository.recordHistory(
                        HistoryEntity(
                            fileName = displayFileName,
                            toolId = "ai_pdf_assistant",
                            toolTitle = "AI PDF Assistant",
                            localFilePath = historyCopy.absolutePath,
                            savedLocation = saved.displayLocation,
                            mimeType = "application/pdf",
                            fileSizeBytes = tempPdf.length(),
                            summaryNote = "$reportTitle generated from $sourceName"
                        )
                    )
                    _uiState.update {
                        it.copy(
                            isSavingPdf = false,
                            savedNotice = "Saved to ${saved.displayLocation}"
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSavingPdf = false,
                            savedNotice = err.message ?: "Could not save AI PDF report."
                        )
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isSavingPdf = false,
                        savedNotice = e.message ?: "Failed to create PDF report."
                    )
                }
            }
        }
    }

    fun clearConversation() {
        activeStreamJob?.cancel()
        _uiState.update {
            it.copy(
                messages = emptyList(),
                streamState = AiStreamUiState.Idle,
                savedNotice = null
            )
        }
    }

    fun clearErrorsAndNotices() {
        _uiState.update {
            it.copy(
                documentError = null,
                savedNotice = null,
                streamState = if (it.streamState is AiStreamUiState.Error) AiStreamUiState.Idle else it.streamState
            )
        }
    }

    private fun recycleCurrentBitmaps() {
        _uiState.value.documentContext?.pagePreviewBitmaps?.forEach { bmp ->
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    override fun onCleared() {
        activeStreamJob?.cancel()
        recycleCurrentBitmaps()
        super.onCleared()
    }
}
