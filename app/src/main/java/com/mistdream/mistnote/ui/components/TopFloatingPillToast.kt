package com.mistdream.mistnote.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.mistdream.mistnote.ui.icons.MistIcons
import com.mistdream.mistnote.ui.theme.MistMotion
import kotlinx.coroutines.delay

data class FloatingToastEvent(
    val id: Long,
    val message: String
)

/**
 * Non-intrusive Top Floating Pill Toast ("顶部悬浮微胶囊提示"):
 * - Anchored below the top status bar & toolbar, safely avoiding top-right floating buttons,
 *   the soft keyboard, and the bottom Floating Control Island.
 * - Triggers subtle haptic feedback (TextHandleMove), enters with smooth spring + fade,
 *   auto-dismisses after 1.2s, and immediately overwrites + resets timer on rapid insertions.
 */
@Composable
fun TopFloatingPillToast(
    event: FloatingToastEvent?,
    onExpired: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var visible by remember { mutableStateOf(false) }
    var displayedText by remember { mutableStateOf("") }

    LaunchedEffect(event?.id) {
        if (event != null) {
            displayedText = event.message
            visible = true
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            delay(1200L)
            visible = false
            delay(220L)
            onExpired()
        } else {
            visible = false
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            initialOffsetY = { -it / 2 },
            animationSpec = MistMotion.smoothSpring()
        ) + fadeIn(),
        exit = slideOutVertically(
            targetOffsetY = { -it / 2 },
            animationSpec = MistMotion.gentleNoBounceSpring()
        ) + fadeOut(),
        modifier = modifier
            .zIndex(70f)
            .statusBarsPadding()
            .padding(top = 68.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.92f),
            shadowElevation = 6.dp,
            tonalElevation = 4.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = MistIcons.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.inversePrimary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = displayedText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
