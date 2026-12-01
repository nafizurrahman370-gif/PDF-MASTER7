package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.content.IntentCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ads.AdMobManager
import com.example.ai.configureAppCheck
import com.example.navigation.PdfMasterApp
import com.example.ui.motion.enableHighRefreshRate
import com.example.ui.theme.PdfMasterTheme
import com.example.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {

    private val mainViewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        // Configure Firebase & App Check BEFORE setContent, ViewModels, or Firebase operations
        configureAppCheck(this, intent)
        // Initialize Start.io SDK (App ID: 211423479)
        AdMobManager.initialize(this)
        enableEdgeToEdge()
        enableHighRefreshRate(this)

        if (savedInstanceState == null) {
            extractIncomingPdfUri(intent)?.let { uri ->
                mainViewModel.handleIncomingPdfUri(uri)
            }
        }

        setContent {
            val settings by mainViewModel.userSettings.collectAsStateWithLifecycle()

            PdfMasterTheme(themePreference = settings.themePreference) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxSize()
                ) {
                    PdfMasterApp(mainViewModel = mainViewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingPdfUri(intent)?.let { uri ->
            mainViewModel.handleIncomingPdfUri(uri)
        }
    }

    private fun extractIncomingPdfUri(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> {
                intent.data ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            }
            Intent.ACTION_SEND -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                    ?: intent.data
            }
            else -> null
        }
    }
}
