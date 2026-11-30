package com.mistdream.mistnote.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.mistdream.mistnote.data.NoteTag
import com.mistdream.mistnote.ui.components.PhysicsBottomDrawer
import com.mistdream.mistnote.ui.icons.MistIcons
import com.mistdream.mistnote.ui.settings.TAG_COLOR_SWATCHES
import com.mistdream.mistnote.ui.settings.TagColorPickerSection
import kotlin.math.roundToInt

/**
 * Displays a note's bound tags in order.
 * - In Read-Only mode: clean non-interactive tag pills.
 * - In Edit mode: supports long-press horizontal drag-and-drop reordering, tap `×` to remove,
 *   and `+ 标签` chip to bind from Global Tag Library or create a new reusable tag.
 */
@Composable
fun NoteTagReorderBar(
    boundTagIds: List<String>,
    globalTags: List<NoteTag>,
    isEditMode: Boolean,
    onUpdateOrderedTagIds: (List<String>) -> Unit,
    onOpenTagPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val tagMap = remember(globalTags) { globalTags.associateBy { it.id } }
    val orderedTags = remember(boundTagIds, tagMap) { boundTagIds.mapNotNull { tagMap[it] } }

    if (!isEditMode && orderedTags.isEmpty()) return

    var draggingTagId by remember { mutableStateOf<String?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var avgChipWidthPx by remember { mutableIntStateOf(200) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        orderedTags.forEach { tag ->
            val isDragging = draggingTagId == tag.id
            val tagColor = Color(tag.colorArgb)

            Surface(
                shape = CircleShape,
                color = tagColor.copy(alpha = if (isDragging) 0.28f else 0.14f),
                border = BorderStroke(
                    width = if (isDragging) 1.6.dp else 1.dp,
                    color = tagColor.copy(alpha = if (isDragging) 0.85f else 0.42f)
                ),
                shadowElevation = if (isDragging) 6.dp else 0.dp,
                modifier = Modifier
                    .zIndex(if (isDragging) 10f else 0f)
                    .offset { IntOffset(if (isDragging) dragOffsetX.roundToInt() else 0, 0) }
                    .onSizeChanged { sz ->
                        if (sz.width > 40) avgChipWidthPx = sz.width
                    }
                    .then(
                        if (isEditMode) {
                            Modifier.pointerInput(boundTagIds, tag.id) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        draggingTagId = tag.id
                                        dragOffsetX = 0f
                                    },
                                    onDragEnd = {
                                        draggingTagId = null
                                        dragOffsetX = 0f
                                    },
                                    onDragCancel = {
                                        draggingTagId = null
                                        dragOffsetX = 0f
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetX += dragAmount.x
                                        val stepThreshold = (avgChipWidthPx * 0.72f).coerceAtLeast(70f)
                                        val currentIdx = boundTagIds.indexOf(tag.id)
                                        if (currentIdx >= 0) {
                                            if (dragOffsetX > stepThreshold && currentIdx < boundTagIds.lastIndex) {
                                                val mutable = boundTagIds.toMutableList()
                                                val item = mutable.removeAt(currentIdx)
                                                mutable.add(currentIdx + 1, item)
                                                onUpdateOrderedTagIds(mutable)
                                                dragOffsetX -= stepThreshold
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            } else if (dragOffsetX < -stepThreshold && currentIdx > 0) {
                                                val mutable = boundTagIds.toMutableList()
                                                val item = mutable.removeAt(currentIdx)
                                                mutable.add(currentIdx - 1, item)
                                                onUpdateOrderedTagIds(mutable)
                                                dragOffsetX += stepThreshold
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    }
                                )
                            }
                        } else {
                            Modifier
                        }
                    )
            ) {
                Row(
                    modifier = Modifier.padding(
                        start = 10.dp,
                        end = if (isEditMode) 7.dp else 10.dp,
                        top = 4.dp,
                        bottom = 4.dp
                    ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(tagColor)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = tag.name,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    if (isEditMode) {
                        Spacer(Modifier.width(5.dp))
                        Icon(
                            imageVector = MistIcons.Close,
                            contentDescription = "移除标签",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(14.dp)
                                .clickable {
                                    onUpdateOrderedTagIds(boundTagIds.filterNot { it == tag.id })
                                }
                        )
                    }
                }
            }
        }

        if (isEditMode) {
            Surface(
                onClick = onOpenTagPicker,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(MistIcons.Tag, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (orderedTags.isEmpty()) "添加标签" else "+ 标签 (长按可拖拽排序)",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteTagPickerDrawer(
    visible: Boolean,
    noteTitle: String? = null,
    boundTagIds: List<String>,
    globalTags: List<NoteTag>,
    recentTagIds: List<String> = emptyList(),
    onToggleBindTag: (String) -> Unit,
    onCreateAndBindTag: (name: String, colorArgb: Long) -> Unit,
    onMoveTagLeft: (String) -> Unit,
    onMoveTagRight: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var draftName by remember { mutableStateOf("") }
    var draftColor by remember { mutableLongStateOf(TAG_COLOR_SWATCHES.first()) }

    val orderedRecentAndAllTags = remember(globalTags, recentTagIds) {
        val tagMap = globalTags.associateBy { it.id }
        val recentFirst = recentTagIds.mapNotNull { tagMap[it] }
        val recentSet = recentFirst.mapTo(HashSet()) { it.id }
        recentFirst + globalTags.filterNot { it.id in recentSet }
    }

    fun submitDraftTag() {
        val clean = draftName.trim()
        if (clean.isNotEmpty()) {
            onCreateAndBindTag(clean, draftColor)
            draftName = ""
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    PhysicsBottomDrawer(
        visible = visible,
        onDismissRequest = onDismiss,
        dragDistanceThreshold = 156.dp,
        velocityThresholdDpPerSec = 1650.dp
    ) { requestClose ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "管理笔记标签",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (!noteTitle.isNullOrBlank()) {
                        Text(
                            text = noteTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    onClick = requestClose,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        "完成",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                    )
                }
            }

            if (boundTagIds.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = if (boundTagIds.size >= 2) "已绑定标签与顺序（◀ ▶ 调序，× 移除）" else "当前已绑定标签（点击 × 移除）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    boundTagIds.forEachIndexed { idx, tid ->
                        val t = globalTags.find { it.id == tid } ?: return@forEachIndexed
                        val tagColor = Color(t.colorArgb)
                        Surface(
                            shape = CircleShape,
                            color = tagColor.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, tagColor.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(tagColor)
                                )
                                if (boundTagIds.size >= 2 && idx > 0) {
                                    Text(
                                        text = "◀",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onMoveTagLeft(tid)
                                        }
                                    )
                                }
                                Text(
                                    text = t.name,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                if (boundTagIds.size >= 2 && idx < boundTagIds.lastIndex) {
                                    Text(
                                        text = "▶",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onMoveTagRight(tid)
                                        }
                                    )
                                }
                                Icon(
                                    imageVector = MistIcons.Close,
                                    contentDescription = "移除标签",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onToggleBindTag(tid)
                                        }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // 1. Custom Tag Name Input (auto-creates & archives into Global Tag Library if new)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    placeholder = { Text("输入自定义标签名（未建将自动留档）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitDraftTag() }),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { submitDraftTag() },
                    enabled = draftName.isNotBlank(),
                    shape = CircleShape
                ) {
                    Text("添加", maxLines = 1, softWrap = false)
                }
            }

            // 2. Recently Used Tags below the input box (adaptive-length capsule pills)
            if (orderedRecentAndAllTags.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "最近使用的标签",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    orderedRecentAndAllTags.forEach { tag ->
                        val selected = tag.id in boundTagIds
                        val tagColor = Color(tag.colorArgb)
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleBindTag(tag.id)
                            },
                            shape = CircleShape,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            border = BorderStroke(
                                width = if (selected) 1.4.dp else 1.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                }
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(tagColor)
                                )
                                Text(
                                    text = tag.name,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    softWrap = false
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = MistIcons.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Tag Color Customization (Preset swatches + Hex input)
            Spacer(Modifier.height(16.dp))
            Text(
                text = "自定义新标签颜色",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            TagColorPickerSection(
                selectedColorArgb = draftColor,
                onColorSelected = { draftColor = it }
            )

            Spacer(Modifier.height(14.dp))
        }
    }
}
