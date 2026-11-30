package com.example.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

// App Check contract keys defined by the Firebase SDK and runtime harness.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

/**
 * Guarantees that the default [FirebaseApp] is initialized in the current process.
 * Falls back to explicit [FirebaseOptions] resolution from resources and build-time
 * google-services.json fields if [FirebaseApp.initializeApp] cannot resolve options via
 * StringResourceValueReader.
 */
fun ensureFirebaseInitialized(context: Context): FirebaseApp? {
    val appContext = context.applicationContext ?: context
    FirebaseApp.getApps(appContext).firstOrNull()?.let { return it }

    // 1. Standard google-services resource initialization
    val standardApp = runCatching { FirebaseApp.initializeApp(appContext) }.getOrNull()
    if (standardApp != null) {
        return standardApp
    }

    // 2. Fallback: explicitly build FirebaseOptions from string resources or BuildConfig
    val appId = resolveStringRes(appContext, "google_app_id")
        .ifBlank { BuildConfig.FIREBASE_APP_ID }
    val apiKey = resolveStringRes(appContext, "google_api_key")
        .ifBlank { BuildConfig.FIREBASE_API_KEY }
    val projectId = resolveStringRes(appContext, "project_id")
        .ifBlank { BuildConfig.FIREBASE_PROJECT_ID }
    val gcmSenderId = resolveStringRes(appContext, "gcm_defaultSenderId")
        .ifBlank { BuildConfig.FIREBASE_GCM_SENDER_ID }
    val storageBucket = resolveStringRes(appContext, "google_storage_bucket")
        .ifBlank { BuildConfig.FIREBASE_STORAGE_BUCKET }

    if (appId.isBlank() || apiKey.isBlank()) {
        Log.e(TAG, "Unable to initialize FirebaseApp: google_app_id or google_api_key is missing.")
        return null
    }

    val optionsBuilder = FirebaseOptions.Builder()
        .setApplicationId(appId)
        .setApiKey(apiKey)
    if (projectId.isNotBlank()) optionsBuilder.setProjectId(projectId)
    if (gcmSenderId.isNotBlank()) optionsBuilder.setGcmSenderId(gcmSenderId)
    if (storageBucket.isNotBlank()) optionsBuilder.setStorageBucket(storageBucket)

    return try {
        FirebaseApp.initializeApp(appContext, optionsBuilder.build()).also {
            Log.d(TAG, "FirebaseApp initialized via explicit FirebaseOptions fallback.")
        }
    } catch (e: IllegalStateException) {
        // Another thread may have initialized [DEFAULT] concurrently
        FirebaseApp.getApps(appContext).firstOrNull()
    } catch (e: Exception) {
        Log.e(TAG, "Explicit FirebaseApp initialization failed.", e)
        null
    }
}

private fun resolveStringRes(context: Context, name: String): String {
    val packagesToTry = listOf(context.packageName, "com.example").distinct()
    for (pkg in packagesToTry) {
        val id = context.resources.getIdentifier(name, "string", pkg)
        if (id != 0) {
            val value = runCatching { context.getString(id) }.getOrDefault("")
            if (value.isNotBlank()) return value
        }
    }
    return ""
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        // 1. Ensure FirebaseApp is initialized
        val app = ensureFirebaseInitialized(context)
        if (app == null) {
            Log.e(TAG, "Skipping App Check setup because FirebaseApp could not be initialized.")
            return
        }

        if (BuildConfig.DEBUG) {
            // 2. Debug: Read debug token from launch Intent extra
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)

            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = app.persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // CRITICAL: Use synchronous commit() so the debug secret is persisted
                // before DebugAppCheckProviderFactory reads it.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            // 3. Release: Safely look up recaptcha_site_key resource
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )
            val siteKey = when {
                resId != 0 -> runCatching { context.getString(resId) }.getOrDefault("")
                else -> runCatching { context.getString(R.string.recaptcha_site_key) }.getOrDefault("")
            }
            if (siteKey.isNotBlank()) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            } else {
                Log.e(TAG, "recaptcha_site_key string resource is missing or blank.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
