package com.mistdream.mistnote.ui.perf

import android.app.Activity
import android.os.Build
import android.view.Choreographer
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

object HighRefreshRateController {

    /**
     * Explicitly locks the Activity Window to the highest refresh-rate Display.Mode (targeting 120Hz+)
     * at native resolution, and configures Window/View frame-rate hints.
     * Returns the selected target refresh rate in Hz.
     */
    fun lockWindowHighRefreshRate(activity: Activity): Int {
        return try {
            val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display
            } else {
                @Suppress("DEPRECATION")
                activity.windowManager.defaultDisplay
            } ?: return 60

            val modes = display.supportedModes
            val currentMode = display.mode
            // Prefer modes matching maximum native resolution, then highest refresh rate (e.g. 120Hz / 144Hz)
            val maxPixels = modes.maxOfOrNull { it.physicalWidth.toLong() * it.physicalHeight.toLong() }
                ?: (currentMode.physicalWidth.toLong() * currentMode.physicalHeight.toLong())

            val bestMode = modes
                .filter { it.physicalWidth.toLong() * it.physicalHeight.toLong() == maxPixels }
                .maxByOrNull { it.refreshRate }
                ?: modes.maxByOrNull { it.refreshRate }
                ?: currentMode

            val targetHz = bestMode.refreshRate.coerceAtLeast(120f)
            val lp = activity.window.attributes
            if (lp.preferredDisplayModeId != bestMode.modeId || lp.preferredRefreshRate != targetHz) {
                lp.preferredDisplayModeId = bestMode.modeId
                lp.preferredRefreshRate = targetHz
                activity.window.attributes = lp
            }

            if (Build.VERSION.SDK_INT >= 35) {
                activity.window.decorView.setRequestedFrameRate(120f)
            } else if (Build.VERSION.SDK_INT >= 34) {
                activity.window.decorView.setRequestedFrameRate(View.REQUESTED_FRAME_RATE_CATEGORY_HIGH)
            }

            bestMode.refreshRate.roundToInt().coerceAtLeast(60)
        } catch (_: Exception) {
            120
        }
    }

    fun setViewHighFrameRateActive(view: View, active: Boolean) {
        try {
            if (Build.VERSION.SDK_INT >= 35) {
                view.setRequestedFrameRate(
                    if (active) 120f else View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT
                )
            } else if (Build.VERSION.SDK_INT >= 34) {
                view.setRequestedFrameRate(
                    if (active) View.REQUESTED_FRAME_RATE_CATEGORY_HIGH else View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT
                )
            }
            view.keepScreenOn = active
        } catch (_: Throwable) {
            // Safe fallback on OEM ROMs restricting SurfaceControl transactions
        }
    }
}

/**
 * LTPO Anti-Early-Throttle Guard:
 * Observes pointer touches, gestures, active animations, text-input focus, and async state transitions.
 * Keeps 120Hz active throughout the entire interaction AND for a 680ms settle tail afterward
 * so LTPO never prematurely drops to 1Hz mid-spring or while typing; releases cleanly once truly idle.
 */
@Composable
fun LtpoFrameRateGuard(
    externalBusySignal: Boolean,
    content: @Composable () -> Unit
) {
    val hostView = LocalView.current
    var activePointerCount by remember { mutableIntStateOf(0) }
    var lastActivityNano by remember { mutableLongStateOf(System.nanoTime()) }
    var keepHighRate by remember { mutableStateOf(true) }

    val immediateActive = activePointerCount > 0 || externalBusySignal

    LaunchedEffect(immediateActive) {
        if (immediateActive) {
            keepHighRate = true
            lastActivityNano = System.nanoTime()
        } else {
            // Hold 120Hz for 680ms after all gestures/animations/focus settle so spring tails never stutter
            delay(680L)
            val elapsedMs = (System.nanoTime() - lastActivityNano) / 1_000_000L
            if (activePointerCount == 0 && !externalBusySignal && elapsedMs >= 650L) {
                keepHighRate = false
            }
        }
    }

    DisposableEffect(hostView, keepHighRate) {
        HighRefreshRateController.setViewHighFrameRateActive(hostView, keepHighRate)
        val choreographer = Choreographer.getInstance()
        var running = keepHighRate
        val frameCallback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (running) {
                    hostView.postInvalidateOnAnimation()
                    choreographer.postFrameCallback(this)
                }
            }
        }
        if (running) {
            choreographer.postFrameCallback(frameCallback)
        }
        onDispose {
            running = false
            choreographer.removeFrameCallback(frameCallback)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressed = event.changes.count { it.pressed }
                        activePointerCount = pressed
                        lastActivityNano = System.nanoTime()
                        if (pressed > 0 && !keepHighRate) {
                            keepHighRate = true
                        }
                    }
                }
            }
    ) {
        content()
    }
}
