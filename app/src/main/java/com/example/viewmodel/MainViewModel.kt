package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PdfMasterApplication
import com.example.model.InputPickerType
import com.example.model.ToolCategory
import com.example.storage.CompressionLevel
import com.example.storage.FileStorageManager
import com.example.storage.HistoryEntity
import com.example.storage.UserSettings
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class IncomingPdfRequest(
    val id: Long,
    val localFilePath: String,
    val displayName: String
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PdfMasterApplication
    val fileStorageManager: FileStorageManager = app.fileStorageManager
    private val historyRepository = app.historyRepository
    private val settingsDataStore = app.settingsDataStore

    val userSettings: StateFlow<UserSettings> = settingsDataStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val recentHistory: StateFlow<List<HistoryEntity>> = historyRepository.recentHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allHistory: StateFlow<List<HistoryEntity>> = historyRepository.allHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteToolIds: StateFlow<Set<String>> = historyRepository.favoriteToolIds
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow(ToolCategory.ALL)
    val selectedCategory: StateFlow<ToolCategory> = _selectedCategory.asStateFlow()

    private val _tempCacheSizeBytes = MutableStateFlow(0L)
    val tempCacheSizeBytes: StateFlow<Long> = _tempCacheSizeBytes.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _incomingPdfRequest = MutableStateFlow<IncomingPdfRequest?>(null)
    val incomingPdfRequest: StateFlow<IncomingPdfRequest?> = _incomingPdfRequest.asStateFlow()

    init {
        refreshCacheSize()
    }

    fun handleIncomingPdfUri(uri: Uri) {
        viewModelScope.launch {
            val result = fileStorageManager.copyUriToWorkCache(
                uri = uri,
                expectedType = InputPickerType.SINGLE_PDF,
                relaxExtensionCheck = true
            )
            result.onSuccess { imported ->
                val cleanDisplayName = FileStorageManager.ensureExtension(
                    imported.displayName.ifBlank { "Shared Document" },
                    "pdf"
                )
                _incomingPdfRequest.value = IncomingPdfRequest(
                    id = System.currentTimeMillis(),
                    localFilePath = imported.file.absolutePath,
                    displayName = cleanDisplayName
                )
            }.onFailure { err ->
                _toastMessage.value = err.message ?: "Unable to open shared PDF file."
            }
        }
    }

    fun consumeIncomingPdfRequest() {
        _incomingPdfRequest.value = null
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectCategory(category: ToolCategory) {
        _selectedCategory.value = category
    }

    fun toggleDarkMode(currentlyDark: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setThemePreference(
                if (currentlyDark) ThemePreference.LIGHT else ThemePreference.DARK
            )
        }
    }

    fun setThemePreference(preference: ThemePreference) {
        viewModelScope.launch {
            settingsDataStore.setThemePreference(preference)
        }
    }

    fun setDefaultCompression(level: CompressionLevel) {
        viewModelScope.launch {
            settingsDataStore.setDefaultCompression(level)
        }
    }

    fun setAutoCleanCache(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setAutoCleanCache(enabled)
        }
    }

    fun toggleFavorite(toolId: String) {
        val isFav = toolId in favoriteToolIds.value
        viewModelScope.launch {
            historyRepository.toggleFavorite(toolId, isFav)
        }
    }

    fun deleteHistoryEntry(entry: HistoryEntity) {
        viewModelScope.launch {
            historyRepository.deleteHistoryItem(entry.id)
            fileStorageManager.deleteHistoryFile(entry.localFilePath)
            _toastMessage.value = "Removed ${entry.fileName} from history"
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            historyRepository.clearAllHistory()
            fileStorageManager.clearAllHistoryFiles()
            _toastMessage.value = "Conversion history cleared"
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            _tempCacheSizeBytes.value = fileStorageManager.getTempCacheSizeBytes()
        }
    }

    fun cleanTempCache() {
        viewModelScope.launch {
            val freed = fileStorageManager.cleanTempCache()
            _tempCacheSizeBytes.value = fileStorageManager.getTempCacheSizeBytes()
            _toastMessage.value = "Cleared ${FileStorageManager.formatFileSize(freed)} of temporary files"
        }
    }

    fun saveHistoryEntryToDownloads(entry: HistoryEntity) {
        viewModelScope.launch {
            val file = File(entry.localFilePath)
            if (!file.exists()) {
                _toastMessage.value = "Local file no longer exists on device."
                return@launch
            }
            val result = fileStorageManager.saveToDownloadsPdfMaster(
                sourceFile = file,
                desiredDisplayName = entry.fileName,
                mimeType = entry.mimeType
            )
            result.onSuccess { saved ->
                _toastMessage.value = "Saved to ${saved.displayLocation}"
            }.onFailure { err ->
                _toastMessage.value = "Save failed: ${err.message}"
            }
        }
    }

    fun consumeToast() {
        _toastMessage.value = null
    }
}
