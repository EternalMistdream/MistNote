package com.mistdream.mistnote.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mistdream.mistnote.ui.components.PhysicsBottomDrawer
import com.mistdream.mistnote.ui.icons.MistIcons
import com.mistdream.mistnote.ui.theme.MistMotion

enum class FormatInlineAction {
    BOLD,
    ITALIC,
    STRIKE,
    UNDERLINE,
    HIGHLIGHT,
    TEXT_SUP,
    TEXT_SUB,
    INLINE_CODE,
    QUOTE,
    BULLET_LIST,
    ORDERED_LIST,
    INDENT,
    OUTDENT,
    LINK
}

enum class InsertTileAction {
    GALLERY_IMAGE,
    CAMERA_PHOTO,
    MATH_BLOCK,
    MATH_INLINE,
    TABLE,
    CODE_BLOCK,
    MERMAID_DIAGRAM,
    BULLET_LIST,
    QUOTE_BLOCK,
    ALERT_TIP,
    TOC,
    DIVIDER,
    HYPERLINK,
    FOOTNOTE
}

private val ISLAND_BUTTON_SIZE = 40.dp
private val ISLAND_ICON_SIZE = 20.dp

/**
 * Floating Control Island ("控件岛"):
 * - Direct shortcuts for Math (∑), Heading (H), Bullet List (•), Task List (☑), Blockquote (❝),
 *   Format strip ("格式"), and More Insert (+).
 * - Every icon button (including `+`) strictly shares 40.dp × 40.dp size, 0.dp padding, 20.dp icon.
 */
@Composable
fun FloatingControlIsland(
    showHeadingBar: Boolean,
    showFormatBar: Boolean,
    activeHeadingLevel: Int?,
    isBulletActive: Boolean,
    isTaskActive: Boolean,
    isQuoteActive: Boolean,
    onToggleHeadingBar: () -> Unit,
    onToggleFormatBar: () -> Unit,
    onSelectHeading: (Int?) -> Unit,
    onToggleBulletList: () -> Unit,
    onToggleTask: () -> Unit,
    onToggleQuote: () -> Unit,
    onOpenMath: () -> Unit,
    onInlineFormat: (FormatInlineAction) -> Unit,
    onOpenAddSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Sub-island 1: Heading Level Picker (H1 - H6 + 正文)
        AnimatedVisibility(
            visible = showHeadingBar,
            enter = fadeIn() + expandVertically(MistMotion.smoothSpring()) + scaleIn(initialScale = 0.92f, animationSpec = MistMotion.smoothSpring()),
            exit = fadeOut() + shrinkVertically(MistMotion.gentleNoBounceSpring()) + scaleOut(targetScale = 0.92f)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
                shadowElevation = 6.dp,
                tonalElevation = 3.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier.padding(bottom = 8.dp, start = 16.dp, end = 16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SubIslandChip(
                        label = "正文",
                        selected = activeHeadingLevel == null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectHeading(null)
                        }
                    )
                    for (lv in 1..6) {
                        SubIslandChip(
                            label = "H$lv",
                            selected = activeHeadingLevel == lv,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectHeading(lv)
                            }
                        )
                    }
                }
            }
        }

        // Sub-island 2: Typora Inline & List Formatting Strip
        AnimatedVisibility(
            visible = showFormatBar,
            enter = fadeIn() + expandVertically(MistMotion.smoothSpring()) + scaleIn(initialScale = 0.92f, animationSpec = MistMotion.smoothSpring()),
            exit = fadeOut() + shrinkVertically(MistMotion.gentleNoBounceSpring()) + scaleOut(targetScale = 0.92f)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
                shadowElevation = 6.dp,
                tonalElevation = 3.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier.padding(bottom = 8.dp, start = 12.dp, end = 12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FormatGlyphBtn("B", bold = true) { onInlineFormat(FormatInlineAction.BOLD) }
                    FormatGlyphBtn("I", italic = true) { onInlineFormat(FormatInlineAction.ITALIC) }
                    FormatGlyphBtn("U̲") { onInlineFormat(FormatInlineAction.UNDERLINE) }
                    FormatGlyphBtn("S̶") { onInlineFormat(FormatInlineAction.STRIKE) }
                    FormatGlyphBtn("高亮") { onInlineFormat(FormatInlineAction.HIGHLIGHT) }
                    FormatGlyphBtn("`<>`", mono = true) { onInlineFormat(FormatInlineAction.INLINE_CODE) }
                    FormatGlyphBtn("x²") { onInlineFormat(FormatInlineAction.TEXT_SUP) }
                    FormatGlyphBtn("x₂") { onInlineFormat(FormatInlineAction.TEXT_SUB) }
                    FormatGlyphBtn("• 无序") { onInlineFormat(FormatInlineAction.BULLET_LIST) }
                    FormatGlyphBtn("1. 有序") { onInlineFormat(FormatInlineAction.ORDERED_LIST) }
                    FormatGlyphBtn("⇥ 缩进") { onInlineFormat(FormatInlineAction.INDENT) }
                    FormatGlyphBtn("⇤ 减缩") { onInlineFormat(FormatInlineAction.OUTDENT) }
                    FormatGlyphBtn("❝ 引用") { onInlineFormat(FormatInlineAction.QUOTE) }
                    FormatGlyphBtn("🔗 链接") { onInlineFormat(FormatInlineAction.LINK) }
                }
            }
        }

        // Main Floating Control Island Capsule
        val hasOpenSubBar = showHeadingBar || showFormatBar
        val headingBtnActive = showHeadingBar || (!hasOpenSubBar && activeHeadingLevel != null)
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
            shadowElevation = 8.dp,
            tonalElevation = 3.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. Math Formula Button (40.dp × 40.dp, 20.dp icon)
                IslandIconPill(
                    icon = MistIcons.MathSigma,
                    contentDesc = "数学公式",
                    selected = false,
                    accentTint = true,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenMath()
                    }
                )

                // 2. Heading Toggle Button (40.dp × 40.dp)
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleHeadingBar()
                    },
                    shape = CircleShape,
                    color = if (headingBtnActive) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier.size(ISLAND_BUTTON_SIZE)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = activeHeadingLevel?.let { "H$it" } ?: "H",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            color = if (headingBtnActive) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }

                // 3. Bullet List ("- ") Shortcut (40.dp × 40.dp, 20.dp icon)
                IslandIconPill(
                    icon = MistIcons.FormatListBulleted,
                    contentDesc = "无序列表",
                    selected = !hasOpenSubBar && isBulletActive,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleBulletList()
                    }
                )

                // 4. Task Checklist ("- [ ] ") Shortcut (40.dp × 40.dp, 20.dp icon)
                IslandIconPill(
                    icon = MistIcons.CheckCircle,
                    contentDesc = "待办清单",
                    selected = !hasOpenSubBar && isTaskActive,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleTask()
                    }
                )

                // 5. Blockquote ("> ") Shortcut (40.dp × 40.dp, 20.dp icon)
                IslandIconPill(
                    icon = MistIcons.FormatQuote,
                    contentDesc = "引用块",
                    selected = !hasOpenSubBar && isQuoteActive,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleQuote()
                    }
                )

                // 6. "格式" Pill (Exact 40.dp height)
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleFormatBar()
                    },
                    shape = CircleShape,
                    color = if (showFormatBar) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier.height(ISLAND_BUTTON_SIZE)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    ) {
                        Text(
                            text = "格式",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            color = if (showFormatBar) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }

                // 7. "+" More Insert Button — STRICTLY identical 40.dp × 40.dp size, 0.dp padding, 20.dp icon!
                IslandIconPill(
                    icon = MistIcons.Add,
                    contentDesc = "查看更多插入内容",
                    selected = false,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenAddSheet()
                    }
                )
            }
        }
    }
}

@Composable
private fun IslandIconPill(
    icon: ImageVector,
    contentDesc: String,
    selected: Boolean,
    accentTint: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = when {
            selected -> MaterialTheme.colorScheme.primaryContainer
            accentTint -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        modifier = Modifier.size(ISLAND_BUTTON_SIZE)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = when {
                    selected -> MaterialTheme.colorScheme.onPrimaryContainer
                    accentTint -> MaterialTheme.colorScheme.onSecondaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.size(ISLAND_ICON_SIZE)
            )
        }
    }
}

@Composable
private fun SubIslandChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun FormatGlyphBtn(
    label: String,
    bold: Boolean = false,
    italic: Boolean = false,
    mono: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.SansSerif,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

private data class AddSheetTile(
    val title: String,
    val badge: String? = null,
    val icon: ImageVector? = null,
    val action: InsertTileAction
)

@Composable
fun TyporaInsertBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    onSelectAction: (InsertTileAction) -> Unit
) {
    val tiles = listOf(
        AddSheetTile("相册", icon = MistIcons.ImageGallery, action = InsertTileAction.GALLERY_IMAGE),
        AddSheetTile("拍摄", icon = MistIcons.Camera, action = InsertTileAction.CAMERA_PHOTO),
        AddSheetTile("公式块", badge = "∫dx", action = InsertTileAction.MATH_BLOCK),
        AddSheetTile("表格", icon = MistIcons.TableGrid, action = InsertTileAction.TABLE),
        AddSheetTile("代码块", icon = MistIcons.CodeBrackets, action = InsertTileAction.CODE_BLOCK),
        AddSheetTile("Mermaid", badge = "◇→", action = InsertTileAction.MERMAID_DIAGRAM),
        AddSheetTile("行内公式", badge = "\$x²\$", action = InsertTileAction.MATH_INLINE),
        AddSheetTile("无序列表", icon = MistIcons.FormatListBulleted, action = InsertTileAction.BULLET_LIST),
        AddSheetTile("引用块", icon = MistIcons.FormatQuote, action = InsertTileAction.QUOTE_BLOCK),
        AddSheetTile("提示卡片", badge = "TIP", action = InsertTileAction.ALERT_TIP),
        AddSheetTile("目录大纲", icon = MistIcons.OutlineToc, action = InsertTileAction.TOC),
        AddSheetTile("分割线", badge = "—", action = InsertTileAction.DIVIDER),
        AddSheetTile("超链接", icon = MistIcons.Link, action = InsertTileAction.HYPERLINK),
        AddSheetTile("脚注", badge = "[^1]", action = InsertTileAction.FOOTNOTE)
    )

    PhysicsBottomDrawer(
        visible = visible,
        onDismissRequest = onDismiss,
        showDragHandle = true,
        dragDistanceThreshold = 165.dp,
        velocityThresholdDpPerSec = 1700.dp,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) { requestAnimatedClose ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    onClick = requestAnimatedClose,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 1.dp,
                    modifier = Modifier.align(Alignment.CenterStart)
                ) {
                    Text(
                        text = "关闭",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                    )
                }

                Text(
                    text = "添加内容",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            Spacer(Modifier.height(18.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(292.dp)
            ) {
                items(tiles) { tile ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            onClick = {
                                requestAnimatedClose()
                                onSelectAction(tile.action)
                            },
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.58f),
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (tile.icon != null) {
                                    Icon(
                                        imageVector = tile.icon,
                                        contentDescription = tile.title,
                                        modifier = Modifier.size(26.dp),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                } else {
                                    Text(
                                        text = tile.badge.orEmpty(),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                        Text(
                            text = tile.title,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
