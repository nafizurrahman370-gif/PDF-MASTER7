package com.example.ui.motion

import android.app.Activity
import android.os.Build
import android.util.Log
import android.view.Display

private const val TAG = "HighRefreshRate"

/**
 * Requests the highest supported display refresh rate (120Hz / 144Hz where available)
 * matching the current display resolution so Jetpack Compose animations run at up to 120 FPS.
 */
fun enableHighRefreshRate(activity: Activity) {
    try {
        val window = activity.window ?: return
        val display: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display
        } else {
            @Suppress("DEPRECATION")
            activity.windowManager.defaultDisplay
        }

        val currentMode = display?.mode
        val supportedModes = display?.supportedModes
        if (currentMode != null && !supportedModes.isNullOrEmpty()) {
            // Pick the highest refresh rate mode that preserves the native resolution
            val bestMode = supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate }
                ?: supportedModes.maxByOrNull { it.refreshRate }

            if (bestMode != null) {
                val params = window.attributes
                params.preferredDisplayModeId = bestMode.modeId
                params.preferredRefreshRate = bestMode.refreshRate.coerceAtLeast(120f)
                window.attributes = params
                Log.d(
                    TAG,
                    "Requested high refresh mode: ${bestMode.physicalWidth}x${bestMode.physicalHeight} @ ${bestMode.refreshRate}Hz"
                )
            }
        } else {
            val params = window.attributes
            params.preferredRefreshRate = 120f
            window.attributes = params
        }
    } catch (e: Exception) {
        Log.w(TAG, "Unable to request 120Hz display mode", e)
    }
}
