package com.example.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import com.example.BuildConfig
import com.startapp.sdk.adsbase.Ad
import com.startapp.sdk.adsbase.StartAppAd
import com.startapp.sdk.adsbase.StartAppSDK
import com.startapp.sdk.adsbase.adlisteners.AdDisplayListener
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Centralized Start.io SDK manager (App ID: 211423479).
 * Keeps existing call-sites working cleanly with frequency-capped interstitials.
 */
object AdMobManager {

    private const val TAG = "StartIoAdManager"
    private const val INTERSTITIAL_COOLDOWN_MS = 90_000L

    private val initialized = AtomicBoolean(false)

    @Volatile
    private var lastShownTimestampMs: Long = 0L

    val appId: String
        get() = BuildConfig.STARTIO_APP_ID

    fun initialize(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        runCatching {
            StartAppSDK.initParams(context.applicationContext, appId)
                .setReturnAdsEnabled(false)
                .init()
            StartAppSDK.setTestAdsEnabled(BuildConfig.DEBUG)
            Log.d(TAG, "Start.io SDK initialized (testAds=${BuildConfig.DEBUG})")
        }.onFailure { err ->
            initialized.set(false)
            Log.w(TAG, "Start.io initialization skipped: ${err.message}")
        }
    }

    /**
     * Shows a frequency-capped Start.io interstitial ad if cooldown has elapsed.
     * Always invokes [onComplete] so user actions are never blocked.
     */
    fun showInterstitialIfReady(
        context: Context,
        onComplete: () -> Unit = {}
    ) {
        val activity = context.findActivity()
        val now = System.currentTimeMillis()
        val cooldownPassed = (now - lastShownTimestampMs) >= INTERSTITIAL_COOLDOWN_MS

        if (activity == null || !cooldownPassed || activity.isFinishing || activity.isDestroyed) {
            onComplete()
            return
        }

        lastShownTimestampMs = now
        val displayed = runCatching {
            StartAppAd(activity).showAd(
                object : AdDisplayListener {
                    override fun adHidden(ad: Ad?) = onComplete()
                    override fun adDisplayed(ad: Ad?) = Unit
                    override fun adClicked(ad: Ad?) = Unit
                    override fun adNotDisplayed(ad: Ad?) = onComplete()
                }
            )
        }.getOrDefault(false)

        if (!displayed) {
            onComplete()
        }
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
