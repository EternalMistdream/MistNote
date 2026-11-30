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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.mistdream.mistnote.data.NoteTag
import com.mistdream.mistnote.ui.components.PhysicsBottomDrawer
import com.mistdream.mistnote.ui.icons.MistIcons
import com.mistdream.mistnote.ui.settings.TAG_COLOR_SWATCHES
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
    boundTagIds: List<String>,
    globalTags: List<NoteTag>,
    onToggleBindTag: (String) -> Unit,
    onCreateAndBindTag: (name: String, colorArgb: Long) -> Unit,
    onMoveTagLeft: (String) -> Unit,
    onMoveTagRight: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draftName by remember { mutableStateOf("") }
    var draftColor by remember { mutableLongStateOf(TAG_COLOR_SWATCHES.first()) }

    PhysicsBottomDrawer(
        visible = visible,
        onDismissRequest = onDismiss,
        dragDistanceThreshold = 156.dp,
        velocityThresholdDpPerSec = 1650.dp
    ) { requestClose ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "绑定与排序标签",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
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

            Spacer(Modifier.height(12.dp))

            // Quick Create & Auto-Persist into Global Tag Library
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    placeholder = { Text("新建标签（自动存入全局标签库）") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (draftName.isNotBlank()) {
                            onCreateAndBindTag(draftName.trim(), draftColor)
                            draftName = ""
                        }
                    },
                    enabled = draftName.isNotBlank(),
                    shape = CircleShape
                ) {
                    Text("新建并添加")
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TAG_COLOR_SWATCHES.forEach { argb ->
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(
                                width = if (draftColor == argb) 2.4.dp else 0.8.dp,
                                color = if (draftColor == argb) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                shape = CircleShape
                            )
                            .clickable { draftColor = argb }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Text("从全局历史标签库点选复用", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                globalTags.forEach { tag ->
                    val selected = tag.id in boundTagIds
                    FilterChip(
                        selected = selected,
                        onClick = { onToggleBindTag(tag.id) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(Color(tag.colorArgb))
                            )
                        },
                        label = { Text(tag.name) }
                    )
                }
            }

            if (boundTagIds.size >= 2) {
                Spacer(Modifier.height(14.dp))
                Text("当前笔记已绑标签顺序（点击箭头或在正文长按拖拽调序）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    boundTagIds.forEachIndexed { idx, tid ->
                        val t = globalTags.find { it.id == tid } ?: return@forEachIndexed
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (idx > 0) {
                                    Text("◀", fontSize = 11.sp, modifier = Modifier.clickable { onMoveTagLeft(tid) })
                                }
                                Text("${idx + 1}. ${t.name}", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                if (idx < boundTagIds.lastIndex) {
                                    Text("▶", fontSize = 11.sp, modifier = Modifier.clickable { onMoveTagRight(tid) })
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
        }
    }
}
