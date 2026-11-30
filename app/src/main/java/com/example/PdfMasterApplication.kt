package com.example

import android.app.Application
import com.example.ads.AdMobManager
import com.example.storage.FileStorageManager
import com.example.storage.HistoryDatabase
import com.example.storage.HistoryRepository
import com.example.storage.SettingsDataStore
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PdfMasterApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var fileStorageManager: FileStorageManager
        private set

    lateinit var historyRepository: HistoryRepository
        private set

    lateinit var settingsDataStore: SettingsDataStore
        private set

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
        AdMobManager.initialize(applicationContext)

        fileStorageManager = FileStorageManager(applicationContext)
        val db = HistoryDatabase.getInstance(applicationContext)
        historyRepository = HistoryRepository(db.historyDao(), db.favoriteToolDao())
        settingsDataStore = SettingsDataStore(applicationContext)

        // Clean stale temporary processing files older than 24 hours on startup
        appScope.launch {
            fileStorageManager.cleanStaleTempFiles()
        }
    }
}
