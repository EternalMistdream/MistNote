package com.mistdream.mistnote.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.mistdream.mistnote.ui.theme.MistMotion
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * In-window 120Hz Physics Bottom Drawer:
 * - Stays inside the Activity's 120Hz window (unlike ModalBottomSheet's DialogWindow which often drops to 60Hz).
 * - Uses MistMotion.smoothSpring() for silky entrance/settle/dismiss curves.
 * - High anti-mis-touch dismissal thresholds (default 156.dp drag distance AND 1650.dp/s fling velocity).
 * - NestedScroll-aware: scrolling inside child lists/grids NEVER pulls the drawer down unless the child
 *   list has already reached top (unconsumed downward delta) AND user drags past the high threshold.
 */
@Composable
fun PhysicsBottomDrawer(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    showDragHandle: Boolean = true,
    dragDistanceThreshold: Dp = 156.dp,
    velocityThresholdDpPerSec: Dp = 1650.dp,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    content: @Composable ColumnScope.(requestAnimatedClose: () -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val distThresholdPx = with(density) { dragDistanceThreshold.toPx() }
    val velThresholdPx = with(density) { velocityThresholdDpPerSec.toPx() }

    var keepComposed by remember { mutableStateOf(visible) }
    var sheetHeightPx by remember { mutableFloatStateOf(1200f) }
    val offsetY = remember { Animatable(1200f) }
    val scrimAlpha = remember { Animatable(0f) }

    fun animateDismiss() {
        scope.launch {
            launch {
                scrimAlpha.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 200, easing = MistMotion.EmphasizedAccelerate)
                )
            }
            offsetY.animateTo(
                targetValue = max(sheetHeightPx, 800f),
                animationSpec = MistMotion.gentleNoBounceSpring()
            )
            keepComposed = false
            onDismissRequest()
        }
    }

    LaunchedEffect(visible) {
        if (visible) {
            keepComposed = true
            offsetY.snapTo(max(sheetHeightPx, 900f))
            launch {
                scrimAlpha.animateTo(
                    targetValue = 0.42f,
                    animationSpec = tween(durationMillis = 240, easing = MistMotion.EmphasizedDecelerate)
                )
            }
            offsetY.animateTo(
                targetValue = 0f,
                animationSpec = MistMotion.smoothSpring()
            )
        } else if (keepComposed) {
            launch {
                scrimAlpha.animateTo(0f, tween(180))
            }
            offsetY.animateTo(
                targetValue = max(sheetHeightPx, 900f),
                animationSpec = MistMotion.gentleNoBounceSpring()
            )
            keepComposed = false
        }
    }

    if (!keepComposed) return

    BackHandler(enabled = visible) {
        animateDismiss()
    }

    fun settleOrDismiss(flingVelocityY: Float) {
        val dynamicDistThreshold = max(distThresholdPx, sheetHeightPx * 0.36f)
        val shouldDismiss = offsetY.value >= dynamicDistThreshold ||
            (offsetY.value >= distThresholdPx * 0.48f && flingVelocityY >= velThresholdPx)

        if (shouldDismiss) {
            animateDismiss()
        } else {
            scope.launch {
                offsetY.animateTo(0f, MistMotion.smoothSpring())
            }
        }
    }

    val nestedScrollConnection = remember(distThresholdPx, velThresholdPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // If drawer is already pulled down and user pushes back up, return drawer to 0 first
                if (source == NestedScrollSource.UserInput && available.y < 0f && offsetY.value > 0f) {
                    val consumedY = max(available.y, -offsetY.value)
                    scope.launch { offsetY.snapTo((offsetY.value + consumedY).coerceAtLeast(0f)) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                // Only pull drawer down if child scrollable is already at the very top (available.y > 0 unconsumed)
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    val damped = available.y * 0.85f
                    scope.launch { offsetY.snapTo((offsetY.value + damped).coerceAtLeast(0f)) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (offsetY.value > 0f) {
                    settleOrDismiss(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    val headerDragState = rememberDraggableState { delta ->
        val next = (offsetY.value + delta).coerceAtLeast(0f)
        scope.launch { offsetY.snapTo(next) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(40f)
    ) {
        // Scrim backdrop
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = scrimAlpha.value))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    animateDismiss()
                }
        )

        // Drawer Surface
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = containerColor,
            tonalElevation = 3.dp,
            shadowElevation = 14.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { sz ->
                    if (sz.height > 0) sheetHeightPx = sz.height.toFloat()
                }
                .offset { IntOffset(0, offsetY.value.roundToInt()) }
                .nestedScroll(nestedScrollConnection)
                .draggable(
                    state = headerDragState,
                    orientation = Orientation.Vertical,
                    onDragStopped = { velocity -> settleOrDismiss(velocity) }
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                if (showDragHandle) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 38.dp, height = 4.dp)
                                .background(
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f),
                                    CircleShape
                                )
                        )
                    }
                }
                content(::animateDismiss)
            }
        }
    }
}
