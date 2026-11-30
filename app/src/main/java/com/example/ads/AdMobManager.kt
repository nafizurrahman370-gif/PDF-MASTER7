package com.example.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.BuildConfig
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

object AdMobManager {

    private const val TAG = "AdMobManager"
    private const val INTERSTITIAL_COOLDOWN_MS = 90_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val initialized = AtomicBoolean(false)
    private val isLoadingInterstitial = AtomicBoolean(false)

    @Volatile
    private var cachedInterstitial: InterstitialAd? = null

    @Volatile
    private var lastShownTimestampMs: Long = 0L

    val bannerAdUnitId: String
        get() = BuildConfig.ADMOB_BANNER_UNIT_ID

    val interstitialAdUnitId: String
        get() = BuildConfig.ADMOB_INTERSTITIAL_UNIT_ID

    fun initialize(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        scope.launch {
            runCatching {
                MobileAds.initialize(appContext) {
                    mainHandler.post { preloadInterstitial(appContext) }
                }
            }.onFailure { err ->
                Log.w(TAG, "AdMob initialization skipped: ${err.message}")
            }
        }
    }

    fun preloadInterstitial(context: Context) {
        if (cachedInterstitial != null || !isLoadingInterstitial.compareAndSet(false, true)) {
            return
        }
        val appContext = context.applicationContext
        mainHandler.post {
            runCatching {
                val request = AdRequest.Builder().build()
                InterstitialAd.load(
                    appContext,
                    interstitialAdUnitId,
                    request,
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(ad: InterstitialAd) {
                            cachedInterstitial = ad
                            isLoadingInterstitial.set(false)
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            cachedInterstitial = null
                            isLoadingInterstitial.set(false)
                            Log.d(TAG, "Interstitial failed to load: ${error.message}")
                        }
                    }
                )
            }.onFailure {
                isLoadingInterstitial.set(false)
            }
        }
    }

    /**
     * Shows a frequency-capped interstitial ad if loaded and cooldown has elapsed.
     * Always invokes [onComplete] so user actions are never blocked if no ad is ready.
     */
    fun showInterstitialIfReady(
        context: Context,
        onComplete: () -> Unit = {}
    ) {
        val activity = context.findActivity()
        val ad = cachedInterstitial
        val now = System.currentTimeMillis()
        val cooldownPassed = (now - lastShownTimestampMs) >= INTERSTITIAL_COOLDOWN_MS

        if (activity == null || ad == null || !cooldownPassed || activity.isFinishing || activity.isDestroyed) {
            preloadInterstitial(context)
            onComplete()
            return
        }

        cachedInterstitial = null
        lastShownTimestampMs = now

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                preloadInterstitial(activity.applicationContext)
                onComplete()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                preloadInterstitial(activity.applicationContext)
                onComplete()
            }
        }
        ad.show(activity)
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
