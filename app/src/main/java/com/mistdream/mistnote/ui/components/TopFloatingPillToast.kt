package com.mistdream.mistnote.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.mistdream.mistnote.ui.icons.MistIcons
import com.mistdream.mistnote.ui.theme.MistMotion
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

data class FloatingToastEvent(
    val id: Long,
    val message: String
)

/**
 * Material 3 themed Floating Pill Toast:
 * - Adapts automatically to the active MD3 colorScheme (Dynamic Color, Custom Theme Color, Light/Dark/Warm Paper).
 * - When both [topBoundaryWindowY] and [bottomBoundaryWindowY] are provided (e.g., between Top and Bottom
 *   Floating Control Islands in Edit Mode), centers vertically right between the two islands so it NEVER
 *   overlaps either island!
 * - Otherwise positions safely below the top bar with generous clearance.
 */
@Composable
fun TopFloatingPillToast(
    event: FloatingToastEvent?,
    onExpired: () -> Unit,
    modifier: Modifier = Modifier,
    topBoundaryWindowY: Float = 0f,
    bottomBoundaryWindowY: Float = 0f,
    containerTopWindowY: Float = 0f
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var visible by remember { mutableStateOf(false) }
    var displayedText by remember { mutableStateOf("") }

    LaunchedEffect(event?.id) {
        if (event != null) {
            displayedText = event.message
            visible = true
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            delay(1350L)
            visible = false
            delay(220L)
            onExpired()
        } else {
            visible = false
        }
    }

    val hasValidIslandBounds = topBoundaryWindowY > 0f && bottomBoundaryWindowY > topBoundaryWindowY + with(density) { 56.dp.toPx() }
    val halfPillPx = with(density) { 20.dp.toPx() }
    val centeredOffsetY = if (hasValidIslandBounds) {
        val midWindowY = (topBoundaryWindowY + bottomBoundaryWindowY) * 0.5f
        (midWindowY - containerTopWindowY - halfPillPx).roundToInt().coerceAtLeast(0)
    } else {
        null
    }

    val positioningModifier = if (centeredOffsetY != null) {
        modifier
            .zIndex(70f)
            .offset { IntOffset(0, centeredOffsetY) }
    } else {
        modifier
            .zIndex(70f)
            .statusBarsPadding()
            .padding(top = 86.dp)
    }

    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(initialScale = 0.88f, animationSpec = MistMotion.smoothSpring()) + fadeIn(),
        exit = scaleOut(targetScale = 0.90f, animationSpec = MistMotion.gentleNoBounceSpring()) + fadeOut(),
        modifier = positioningModifier
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.34f)),
            shadowElevation = 8.dp,
            tonalElevation = 6.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = MistIcons.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = displayedText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
