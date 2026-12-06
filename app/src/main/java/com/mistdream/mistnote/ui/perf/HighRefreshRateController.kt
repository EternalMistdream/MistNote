package com.mistdream.mistnote.ui.perf

import android.app.Activity
import android.os.Build
import android.view.View

data class DisplayModeCandidate(
    val modeId: Int,
    val width: Int,
    val height: Int,
    val refreshRate: Float
)

fun selectOptimalHighRefreshMode(
    modes: List<DisplayModeCandidate>,
    currentWidth: Int,
    currentHeight: Int
): DisplayModeCandidate? {
    if (modes.isEmpty()) return null
    val sameRes = modes.filter { it.width == currentWidth && it.height == currentHeight }
    val pool = if (sameRes.isNotEmpty()) {
        sameRes
    } else {
        val maxPixels = modes.maxOf { it.width.toLong() * it.height.toLong() }
        modes.filter { it.width.toLong() * it.height.toLong() == maxPixels }
    }
    return pool.maxByOrNull { it.refreshRate }
}

object HighRefreshRateController {

    /**
     * Locks the Activity window to the highest supported refresh-rate Display.Mode at the current
     * display resolution, enables touch frame-rate boost on API 35+, and sets the decorView's
     * requested frame rate so Android ARR / LTPO governors allow full 120Hz+ output without
     * keeping an idle Choreographer loop or forcing keepScreenOn.
     */
    fun applyHighRefreshRate(activity: Activity): Float {
        return try {
            val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display
            } else {
                @Suppress("DEPRECATION")
                activity.windowManager.defaultDisplay
            } ?: return 120f

            val currentMode = display.mode
            val candidates = display.supportedModes.map { mode ->
                DisplayModeCandidate(
                    modeId = mode.modeId,
                    width = mode.physicalWidth,
                    height = mode.physicalHeight,
                    refreshRate = mode.refreshRate
                )
            }
            val best = selectOptimalHighRefreshMode(
                modes = candidates,
                currentWidth = currentMode.physicalWidth,
                currentHeight = currentMode.physicalHeight
            )
            val targetModeId = best?.modeId ?: currentMode.modeId
            val targetHz = (best?.refreshRate ?: currentMode.refreshRate).coerceAtLeast(60f)

            val lp = activity.window.attributes
            if (lp.preferredDisplayModeId != targetModeId || lp.preferredRefreshRate != targetHz) {
                lp.preferredDisplayModeId = targetModeId
                lp.preferredRefreshRate = targetHz
                activity.window.attributes = lp
            }

            if (Build.VERSION.SDK_INT >= 35) {
                activity.window.setFrameRateBoostOnTouchEnabled(true)
                activity.window.decorView.setRequestedFrameRate(targetHz)
            } else if (Build.VERSION.SDK_INT >= 34) {
                activity.window.decorView.setRequestedFrameRate(View.REQUESTED_FRAME_RATE_CATEGORY_HIGH)
            }

            targetHz
        } catch (_: Throwable) {
            120f
        }
    }
}
