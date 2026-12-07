package com.mistdream.mistnote.math

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mistdream.mistnote.ui.components.PhysicsBottomDrawer
import com.mistdream.mistnote.ui.icons.MistIcons
import com.mistdream.mistnote.ui.theme.horizontalEdgeFade

private enum class KeyVisualTier {
    DIGIT_VAR,
    TEMPLATE,
    OPERATOR_ACCENT,
    PRIMARY_CONFIRM
}

private data class MathKeySpec(
    val label: String,
    val subHint: String = "",
    val tier: KeyVisualTier = KeyVisualTier.TEMPLATE,
    val action: (MathEditorSnapshot) -> MathEditorSnapshot
)

private data class FormulaPreset(
    val title: String,
    val subtitle: String,
    val latex: String
)

private val presetLibrary = listOf(
    FormulaPreset("推导演化链 (\\implies)", "A ⟹ B ⟹ C", "A \\implies B \\implies C"),
    FormulaPreset("带条件长箭头", "A ──条件──▶ B", "A \\xrightarrow{条件} B"),
    FormulaPreset("牛顿-莱布尼茨定积分", "∫ₐᵇ f(x) dx = F(b) − F(a)", "\\int_{a}^{b} f(x) \\, dx = F(b) - F(a)"),
    FormulaPreset("一元二次求根公式", "x = (−b ± √(b²−4ac)) / 2a", "x = \\frac{-b \\pm \\sqrt{b^{2} - 4ac}}{2a}"),
    FormulaPreset("泰勒级数展开", "∑ f⁽ⁿ⁾(x₀)/n! · (x−x₀)ⁿ", "\\sum_{n=0}^{\\infty} \\frac{f^{(n)}(x_{0})}{n!}(x - x_{0})^{n}"),
    FormulaPreset("高斯正态分布", "1/(√(2π)σ) · exp(…)", "f(x) = \\frac{1}{\\sigma \\sqrt{2\\pi}} e^{-\\frac{(x - \\mu)^{2}}{2\\sigma^{2}}}"),
    FormulaPreset("二阶旋转矩阵", "2×2 三角旋转矩阵", "\\begin{pmatrix} \\cos(\\theta) & -\\sin(\\theta) \\\\ \\sin(\\theta) & \\cos(\\theta) \\end{pmatrix}"),
    FormulaPreset("双分支分段函数", "{ x² (x≥0) ; −x (x<0)", "f(x) = \\begin{cases} x^{2} & x \\ge 0 \\\\ -x & x < 0 \\end{cases}"),
    FormulaPreset("样本标准差公式", "√(1/(n−1) ∑(xᵢ − x̄)²)", "s = \\sqrt{\\frac{1}{n - 1} \\sum_{i=1}^{n} (x_{i} - \\overline{x})^{2}}"),
    FormulaPreset("二项式定理", "(a+b)ⁿ = ∑ C(n,k) aⁿ⁻ᵏbᵏ", "(a + b)^{n} = \\sum_{k=0}^{n} \\binom{n}{k} a^{n - k} b^{k}")
)

/**
 * Refactored 120Hz Desmos-Style Visual Formula Drawer:
 * - Un-crushable single-line header with prominent "✓ 确认插入" primary button.
 * - Formula preview viewport with dynamic Left/Right Edge Fade and zero micro-copy clutter.
 * - Iconified navigation bar (←, →, ↶, ↷, ⌫) + compact "下一空槽" & "清空" pills.
 * - 6 concise category tabs with Edge Fade, including dedicated "符号·箭头" (\implies, \iff, \xrightarrow).
 * - Deterministic 5-row × 40dp keypad (220dp exact height) with unified 3-tier MD3 tonal hierarchy.
 */
@Composable
fun DesmosMathBottomSheet(
    visible: Boolean = true,
    initialLatex: String,
    initialIsBlock: Boolean,
    allowModeSwitch: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (latex: String, isBlock: Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var isBlock by remember(initialIsBlock) { mutableStateOf(initialIsBlock) }
    var snapshot by remember(initialLatex) {
        val parsed = LatexCodec.parseLatex(initialLatex)
        val firstEmpty = MathTreeOps.collectAllSlots(parsed).firstOrNull { it.id != parsed.id && it.nodes.isEmpty() }
        val startCursor = if (firstEmpty != null) {
            MathCursor(firstEmpty.id, 0)
        } else {
            MathCursor(parsed.id, parsed.nodes.size)
        }
        mutableStateOf(MathEditorSnapshot(parsed, startCursor))
    }

    val undoStack = remember { mutableStateListOf<MathEditorSnapshot>() }
    val redoStack = remember { mutableStateListOf<MathEditorSnapshot>() }
    var showRawLatex by remember { mutableStateOf(false) }
    var rawLatexDraft by remember(snapshot.root) { mutableStateOf(LatexCodec.toLatex(snapshot.root)) }
    var selectedTab by remember { mutableIntStateOf(0) }

    val previewHScroll = rememberScrollState()
    val tabHScroll = rememberScrollState()
    val currentSnapshotState = rememberUpdatedState(snapshot)

    fun applyEdit(next: MathEditorSnapshot) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        undoStack.add(snapshot)
        if (undoStack.size > 60) undoStack.removeAt(0)
        redoStack.clear()
        snapshot = next
        rawLatexDraft = LatexCodec.toLatex(next.root)
    }

    // Keep end of formula visible when appending nodes at root tail
    LaunchedEffect(snapshot.root.nodes.size) {
        if (snapshot.cursor.slotId == snapshot.root.id && snapshot.cursor.index >= snapshot.root.nodes.size - 1) {
            previewHScroll.animateScrollTo(previewHScroll.maxValue)
        }
    }

    val enclosingStruct = remember(snapshot) {
        MathTreeOps.findEnclosingMatrixOrCases(snapshot.root, snapshot.cursor.slotId)
    }
    val enclosingMatrix = (enclosingStruct?.parentNode as? MathNode.Matrix)?.takeIf { it.bracket != MatrixBracket.BINOM }
    val enclosingCases = enclosingStruct?.parentNode as? MathNode.PiecewiseCases
    val hasEditableStructure = enclosingMatrix != null || enclosingCases != null

    PhysicsBottomDrawer(
        visible = visible,
        onDismissRequest = onDismiss,
        showDragHandle = true,
        dragDistanceThreshold = 156.dp,
        velocityThresholdDpPerSec = 1650.dp,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) { requestAnimatedClose ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        ) {
            // 1. Clean Spacious Header Bar (unified 34.dp pill height, zero 48dp minimumInteractiveComponentSize bloat)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable {
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            requestAnimatedClose()
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(MistIcons.Close, contentDescription = "关闭公式面板", modifier = Modifier.size(17.dp))
                    }
                }

                Spacer(Modifier.width(8.dp))

                if (allowModeSwitch) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.height(34.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ModeTogglePill(label = "行内 \$", selected = !isBlock) { isBlock = false }
                            ModeTogglePill(label = "独立块 \$\$", selected = isBlock) { isBlock = true }
                        }
                    }
                } else {
                    Text(
                        text = if (isBlock) "编辑公式块" else "编辑行内公式",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Spacer(Modifier.width(8.dp))
                Spacer(Modifier.weight(1f))

                Surface(
                    shape = CircleShape,
                    color = if (showRawLatex) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .height(34.dp)
                        .clip(CircleShape)
                        .clickable { showRawLatex = !showRawLatex }
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 9.dp)
                    ) {
                        Text(
                            text = "LaTeX",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = if (showRawLatex) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                val canConfirm = snapshot.root.nodes.isNotEmpty()
                val confirmContentColor = if (canConfirm) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                }
                Surface(
                    shape = CircleShape,
                    color = if (canConfirm) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                    },
                    modifier = Modifier
                        .height(34.dp)
                        .clip(CircleShape)
                        .clickable(enabled = canConfirm) {
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            val finalLatex = LatexCodec.toLatex(snapshot.root).trim()
                            if (finalLatex.isNotEmpty()) {
                                onConfirm(finalLatex, isBlock)
                            }
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 11.dp)
                    ) {
                        Icon(
                            MistIcons.Check,
                            contentDescription = null,
                            tint = confirmContentColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "确认插入",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = confirmContentColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 2. Formula Preview Box with Dynamic Horizontal Edge Fade & Dedicated Non-Overlapping Structure Bar
            val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f),
                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 78.dp, max = if (hasEditableStructure) 144.dp else 122.dp)
                            .drawBehind {
                                val step = 22.dp.toPx()
                                var x = step
                                while (x < size.width) {
                                    drawLine(gridLineColor, Offset(x, 0f), Offset(x, size.height), 1f)
                                    x += step
                                }
                                var y = step
                                while (y < size.height) {
                                    drawLine(gridLineColor, Offset(0f, y), Offset(size.width, y), 1f)
                                    y += step
                                }
                            }
                            .horizontalEdgeFade(previewHScroll, fadeWidth = 22.dp)
                            .pointerInput(Unit) {
                                val leftPadPx = with(density) { 18.dp.toPx() }
                                detectTapGestures { tapOffset ->
                                    val cur = currentSnapshotState.value
                                    val targetIdx = if (tapOffset.x < leftPadPx && previewHScroll.value == 0) {
                                        0
                                    } else {
                                        cur.root.nodes.size
                                    }
                                    val targetCursor = MathCursor(cur.root.id, targetIdx)
                                    if (cur.cursor != targetCursor) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        snapshot = cur.copy(cursor = targetCursor)
                                    }
                                }
                            }
                            .horizontalScroll(previewHScroll)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        MathFormulaCanvas(
                            slot = snapshot.root,
                            fontSize = 23.sp,
                            cursor = snapshot.cursor,
                            interactive = true,
                            onCursorChange = { newCursor ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                snapshot = snapshot.copy(cursor = newCursor)
                            }
                        )
                    }

                    // Dedicated Matrix / Piecewise Cases Editing Strip (never covers formula content!)
                    AnimatedVisibility(
                        visible = hasEditableStructure,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            HorizontalDivider(
                                thickness = 0.8.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f))
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val statusLabel = when {
                                    enclosingMatrix != null -> {
                                        val r = enclosingMatrix.rows.size
                                        val c = enclosingMatrix.rows.firstOrNull()?.size ?: 1
                                        "矩阵 ${r}×${c}"
                                    }
                                    enclosingCases != null -> "分段 ${enclosingCases.branches.size} 行"
                                    else -> ""
                                }
                                Text(
                                    text = statusLabel,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Spacer(Modifier.weight(1f))
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val rowCount = enclosingMatrix?.rows?.size ?: enclosingCases?.branches?.size ?: 1
                                    val colCount = enclosingMatrix?.rows?.firstOrNull()?.size ?: 1
                                    MiniStructChip(
                                        label = if (enclosingMatrix != null) "+行" else "+分支",
                                        enabled = true
                                    ) {
                                        applyEdit(MathTreeOps.modifyEnclosingStructure(snapshot, StructureEditAction.ADD_ROW))
                                    }
                                    MiniStructChip(
                                        label = if (enclosingMatrix != null) "-行" else "-分支",
                                        enabled = rowCount > 1
                                    ) {
                                        applyEdit(MathTreeOps.modifyEnclosingStructure(snapshot, StructureEditAction.REMOVE_ROW))
                                    }
                                    if (enclosingMatrix != null) {
                                        MiniStructChip(label = "+列", enabled = true) {
                                            applyEdit(MathTreeOps.modifyEnclosingStructure(snapshot, StructureEditAction.ADD_COL))
                                        }
                                        MiniStructChip(label = "-列", enabled = colCount > 1) {
                                            applyEdit(MathTreeOps.modifyEnclosingStructure(snapshot, StructureEditAction.REMOVE_COL))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Optional Bidirectional LaTeX Source Bar
            AnimatedVisibility(
                visible = showRawLatex,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = rawLatexDraft,
                        onValueChange = { updated ->
                            rawLatexDraft = updated
                            val reparsed = LatexCodec.parseLatex(updated)
                            snapshot = MathEditorSnapshot(reparsed, MathCursor(reparsed.id, reparsed.nodes.size))
                        },
                        placeholder = { Text("输入 LaTeX，例如 A \\implies B", fontFamily = FontFamily.Monospace, fontSize = 13.sp) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    IconButton(
                        onClick = {
                            context.getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(ClipData.newPlainText("LaTeX", LatexCodec.toLatex(snapshot.root)))
                        }
                    ) {
                        Icon(MistIcons.Copy, contentDescription = "复制 LaTeX", modifier = Modifier.size(19.dp))
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // 3. Balanced Navigation Strip aligned cleanly with key matrix
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconNavButton(
                    icon = MistIcons.ArrowBack,
                    desc = "上一位",
                    modifier = Modifier.weight(1f)
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    snapshot = MathTreeOps.moveLeft(snapshot)
                }
                IconNavButton(
                    icon = MistIcons.ArrowForward,
                    desc = "下一位",
                    modifier = Modifier.weight(1f)
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    snapshot = MathTreeOps.moveRight(snapshot)
                }
                IconNavButton(
                    icon = MistIcons.Undo,
                    desc = "撤销",
                    enabled = undoStack.isNotEmpty(),
                    modifier = Modifier.weight(1f)
                ) {
                    if (undoStack.isNotEmpty()) {
                        val prev = undoStack.removeAt(undoStack.lastIndex)
                        redoStack.add(snapshot)
                        snapshot = prev
                        rawLatexDraft = LatexCodec.toLatex(prev.root)
                    }
                }
                IconNavButton(
                    icon = MistIcons.Redo,
                    desc = "重做",
                    enabled = redoStack.isNotEmpty(),
                    modifier = Modifier.weight(1f)
                ) {
                    if (redoStack.isNotEmpty()) {
                        val nxt = redoStack.removeAt(redoStack.lastIndex)
                        undoStack.add(snapshot)
                        snapshot = nxt
                        rawLatexDraft = LatexCodec.toLatex(nxt.root)
                    }
                }

                Surface(
                    onClick = {
                        if (snapshot.root.nodes.isNotEmpty()) {
                            val fresh = MathSlot()
                            applyEdit(MathEditorSnapshot(fresh, MathCursor(fresh.id, 0)))
                        }
                    },
                    shape = RoundedCornerShape(11.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .weight(1.3f)
                        .height(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(text = "清空", fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
                    }
                }

                IconNavButton(
                    icon = MistIcons.Backspace,
                    desc = "退格删除",
                    isDelete = true,
                    modifier = Modifier.weight(1.15f)
                ) {
                    applyEdit(MathTreeOps.deleteBackward(snapshot))
                }
            }

            Spacer(Modifier.height(8.dp))

            // 4. Concise Category Tab Row with Horizontal Edge Fade
            val tabTitles = listOf("常用", "字母", "符号·箭头", "微积分", "矩阵", "函数", "公式模板")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalEdgeFade(tabHScroll, fadeWidth = 20.dp)
                    .horizontalScroll(tabHScroll)
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tabTitles.forEachIndexed { index, title ->
                    val selected = selectedTab == index
                    Surface(
                        onClick = { selectedTab = index },
                        shape = CircleShape,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Text(
                            text = title,
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // 5. Compact 5-Row × 40dp Unclipped Keypad (220dp exact budget!)
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "mathKeyboardTab"
            ) { tab ->
                when (tab) {
                    0 -> FixedMathKeyMatrix(keys = remember { buildBasicDesmosKeys() }, columns = 6, current = snapshot, onPress = ::applyEdit)
                    1 -> LettersAndGreekKeyboard(current = snapshot, onPress = ::applyEdit)
                    2 -> FixedMathKeyMatrix(keys = remember { buildArrowsAndLogicKeys() }, columns = 6, current = snapshot, onPress = ::applyEdit)
                    3 -> FixedMathKeyMatrix(keys = remember { buildCalculusKeys() }, columns = 4, current = snapshot, onPress = ::applyEdit)
                    4 -> FixedMathKeyMatrix(keys = remember { buildMatrixAndCasesKeys() }, columns = 4, current = snapshot, onPress = ::applyEdit)
                    5 -> FixedMathKeyMatrix(keys = remember { buildFunctionsOnlyKeys() }, columns = 5, current = snapshot, onPress = ::applyEdit)
                    else -> PresetFormulaGrid(
                        onInsertPreset = { presetLatex ->
                            val parsedPreset = LatexCodec.parseLatex(presetLatex)
                            if (snapshot.root.nodes.isEmpty()) {
                                val firstSlot = MathTreeOps.collectAllSlots(parsedPreset).firstOrNull { it.id != parsedPreset.id } ?: parsedPreset
                                applyEdit(MathEditorSnapshot(parsedPreset, MathCursor(firstSlot.id, firstSlot.nodes.size)))
                            } else {
                                var cur = snapshot
                                parsedPreset.nodes.forEach { n -> cur = MathTreeOps.insertNode(cur, n) }
                                applyEdit(cur)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeTogglePill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxHeight()
            .clip(CircleShape)
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun IconNavButton(
    icon: ImageVector,
    desc: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isDelete: Boolean = false,
    onClick: () -> Unit
) {
    val bg = when {
        isDelete -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f)
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val fg = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
        isDelete -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(11.dp),
        color = bg,
        modifier = modifier.height(40.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = desc, tint = fg, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun MiniStructChip(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        color = if (enabled) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f)
        }
    ) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
            },
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun LettersAndGreekKeyboard(
    current: MathEditorSnapshot,
    onPress: (MathEditorSnapshot) -> Unit
) {
    var uppercaseLatin by remember { mutableStateOf(false) }
    val latinKeys = remember(uppercaseLatin) {
        val letters = if (uppercaseLatin) ('A'..'Z') else ('a'..'z')
        letters.map { ch ->
            val s = ch.toString()
            symKey(s, s, SymKind.VARIABLE, tier = KeyVisualTier.DIGIT_VAR)
        }
    }
    val greekKeys = remember { buildGreekLettersKeys() }
    val latinRows = remember(latinKeys) { latinKeys.chunked(7) }
    val greekRows = remember(greekKeys) { greekKeys.chunked(7) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        latinRows.forEachIndexed { rowIdx, rowKeys ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                rowKeys.forEach { key ->
                    MathKeyButton(key = key, current = current, onPress = onPress, modifier = Modifier.weight(1f))
                }
                if (rowIdx == latinRows.lastIndex) {
                    val toggleKey = MathKeySpec(
                        label = if (uppercaseLatin) "a..z" else "A..Z",
                        subHint = if (uppercaseLatin) "小写" else "大写",
                        tier = KeyVisualTier.OPERATOR_ACCENT
                    ) { s -> s }
                    Surface(
                        onClick = { uppercaseLatin = !uppercaseLatin },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .weight(2f)
                            .height(40.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        ) {
                            Text(
                                text = toggleKey.label,
                                fontSize = 12.5.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = toggleKey.subHint,
                                fontSize = 8.5.sp,
                                lineHeight = 9.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp),
            thickness = 0.8.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        )

        greekRows.forEach { rowKeys ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                rowKeys.forEach { key ->
                    MathKeyButton(key = key, current = current, onPress = onPress, modifier = Modifier.weight(1f))
                }
                repeat((7 - rowKeys.size).coerceAtLeast(0)) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MathKeyButton(
    key: MathKeySpec,
    current: MathEditorSnapshot,
    onPress: (MathEditorSnapshot) -> Unit,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when (key.tier) {
        KeyVisualTier.DIGIT_VAR -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurface
        KeyVisualTier.TEMPLATE -> MaterialTheme.colorScheme.surfaceContainer to MaterialTheme.colorScheme.onSurface
        KeyVisualTier.OPERATOR_ACCENT -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        KeyVisualTier.PRIMARY_CONFIRM -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }
    Surface(
        onClick = { onPress(key.action(current)) },
        shape = RoundedCornerShape(10.dp),
        color = bg,
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier.height(40.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 2.dp)
        ) {
            Text(
                text = key.label,
                fontSize = if (key.label.length <= 3) 15.sp else 12.5.sp,
                fontFamily = FontFamily.Serif,
                fontStyle = if (key.label.length == 1 && key.label[0] in 'a'..'z') FontStyle.Italic else FontStyle.Normal,
                fontWeight = if (key.tier == KeyVisualTier.OPERATOR_ACCENT || key.tier == KeyVisualTier.PRIMARY_CONFIRM) {
                    FontWeight.SemiBold
                } else {
                    FontWeight.Medium
                },
                color = fg,
                maxLines = 1,
                softWrap = false
            )
            if (key.subHint.isNotEmpty()) {
                Text(
                    text = key.subHint,
                    fontSize = 8.5.sp,
                    lineHeight = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun FixedMathKeyMatrix(
    keys: List<MathKeySpec>,
    columns: Int,
    current: MathEditorSnapshot,
    onPress: (MathEditorSnapshot) -> Unit
) {
    val rows = remember(keys, columns) { keys.chunked(columns) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        rows.forEach { rowKeys ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                rowKeys.forEach { key ->
                    MathKeyButton(key = key, current = current, onPress = onPress, modifier = Modifier.weight(1f))
                }
                repeat((columns - rowKeys.size).coerceAtLeast(0)) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PresetFormulaGrid(onInsertPreset: (String) -> Unit) {
    val rows = remember { presetLibrary.chunked(2) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { preset ->
                    Surface(
                        onClick = { onInsertPreset(preset.latex) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Text(
                                text = preset.title,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = preset.subtitle,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Serif,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private fun symKey(
    label: String,
    latex: String = label,
    kind: SymKind,
    hint: String = "",
    tier: KeyVisualTier = KeyVisualTier.TEMPLATE
) = MathKeySpec(label, hint, tier) { s -> MathTreeOps.insertNode(s, MathNode.Sym(label, latex, kind)) }

private fun buildBasicDesmosKeys(): List<MathKeySpec> = listOf(
    // Row 1 (6 cols)
    MathKeySpec("□/□", "分式", KeyVisualTier.TEMPLATE) { s -> MathTreeOps.insertSmartFraction(s, wrapPrecedingTerm = false) },
    MathKeySpec("√□", "根号", KeyVisualTier.TEMPLATE) { s -> MathTreeOps.insertNode(s, MathNode.Radical()) },
    symKey("7", "7", SymKind.NUMBER, tier = KeyVisualTier.DIGIT_VAR),
    symKey("8", "8", SymKind.NUMBER, tier = KeyVisualTier.DIGIT_VAR),
    symKey("9", "9", SymKind.NUMBER, tier = KeyVisualTier.DIGIT_VAR),
    symKey("÷", "\\div", SymKind.OPERATOR, tier = KeyVisualTier.OPERATOR_ACCENT),

    // Row 2
    MathKeySpec("a²", "平方", KeyVisualTier.TEMPLATE) { s ->
        MathTreeOps.insertSmartScript(s, withSup = true, withSub = false, presetSupNodes = listOf(MathNode.Sym("2", "2", SymKind.NUMBER)))
    },
    MathKeySpec("aᵇ", "上标", KeyVisualTier.TEMPLATE) { s -> MathTreeOps.insertSmartScript(s, withSup = true, withSub = false) },
    symKey("4", "4", SymKind.NUMBER, tier = KeyVisualTier.DIGIT_VAR),
    symKey("5", "5", SymKind.NUMBER, tier = KeyVisualTier.DIGIT_VAR),
    symKey("6", "6", SymKind.NUMBER, tier = KeyVisualTier.DIGIT_VAR),
    symKey("×", "\\times", SymKind.OPERATOR, tier = KeyVisualTier.OPERATOR_ACCENT),

    // Row 3
    MathKeySpec("aₙ", "下标", KeyVisualTier.TEMPLATE) { s -> MathTreeOps.insertSmartScript(s, withSup = false, withSub = true) },
    MathKeySpec("( □ )", "括号", KeyVisualTier.TEMPLATE) { s -> MathTreeOps.insertNode(s, MathNode.Delimited("(", ")")) },
    symKey("1", "1", SymKind.NUMBER, tier = KeyVisualTier.DIGIT_VAR),
    symKey("2", "2", SymKind.NUMBER, tier = KeyVisualTier.DIGIT_VAR),
    symKey("3", "3", SymKind.NUMBER, tier = KeyVisualTier.DIGIT_VAR),
    symKey("−", "-", SymKind.OPERATOR, tier = KeyVisualTier.OPERATOR_ACCENT),

    // Row 4
    MathKeySpec("| □ |", "绝对值", KeyVisualTier.TEMPLATE) { s -> MathTreeOps.insertNode(s, MathNode.Delimited("|", "|")) },
    symKey("x", "x", SymKind.VARIABLE, tier = KeyVisualTier.DIGIT_VAR),
    symKey("y", "y", SymKind.VARIABLE, tier = KeyVisualTier.DIGIT_VAR),
    symKey("0", "0", SymKind.NUMBER, tier = KeyVisualTier.DIGIT_VAR),
    symKey(".", ".", SymKind.NUMBER, tier = KeyVisualTier.DIGIT_VAR),
    symKey("+", "+", SymKind.OPERATOR, tier = KeyVisualTier.OPERATOR_ACCENT),

    // Row 5 (All 5 rows fit completely unclipped!)
    MathKeySpec("ⁿ√□", "n次根", KeyVisualTier.TEMPLATE) { s -> MathTreeOps.insertNode(s, MathNode.Radical(degree = MathSlot())) },
    symKey("a", "a", SymKind.VARIABLE, tier = KeyVisualTier.DIGIT_VAR),
    symKey("b", "b", SymKind.VARIABLE, tier = KeyVisualTier.DIGIT_VAR),
    symKey("n", "n", SymKind.VARIABLE, tier = KeyVisualTier.DIGIT_VAR),
    symKey("π", "\\pi", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("=", "=", SymKind.RELATION, tier = KeyVisualTier.PRIMARY_CONFIRM)
)

private fun buildArrowsAndLogicKeys(): List<MathKeySpec> = listOf(
    // Row 1 (6 cols): Core Implication & Evolution Arrows
    symKey("⟹", "\\implies", SymKind.RELATION, "推出", KeyVisualTier.OPERATOR_ACCENT),
    symKey("⟺", "\\iff", SymKind.RELATION, "当且仅当", KeyVisualTier.OPERATOR_ACCENT),
    symKey("⟸", "\\impliedby", SymKind.RELATION, "被推出", KeyVisualTier.OPERATOR_ACCENT),
    symKey("⟶", "\\longrightarrow", SymKind.RELATION, "演化/长箭", KeyVisualTier.OPERATOR_ACCENT),
    MathKeySpec("─□─▶", "条件箭头", KeyVisualTier.OPERATOR_ACCENT) { s ->
        MathTreeOps.insertNode(s, MathNode.ExtensibleArrow(ExtArrowKind.RIGHT_SINGLE))
    },
    symKey("·", "\\cdot", SymKind.OPERATOR, "点乘", KeyVisualTier.OPERATOR_ACCENT),

    // Row 2: Equilibrium, Arrows & Ellipsis
    symKey("⇌", "\\rightleftharpoons", SymKind.RELATION, "可逆平衡"),
    symKey("→", "\\to", SymKind.RELATION, "趋近"),
    symKey("↦", "\\mapsto", SymKind.RELATION, "映射"),
    symKey("↑", "\\uparrow", SymKind.SYMBOL, "上升/气体"),
    symKey("↓", "\\downarrow", SymKind.SYMBOL, "沉淀/下降"),
    symKey("⋯", "\\cdots", SymKind.SYMBOL, "中省略"),

    // Row 3: Comparisons, Approximations & Ellipsis
    symKey("≤", "\\le", SymKind.RELATION),
    symKey("≥", "\\ge", SymKind.RELATION),
    symKey("≠", "\\neq", SymKind.RELATION),
    symKey("≈", "\\approx", SymKind.RELATION),
    symKey("≡", "\\equiv", SymKind.RELATION),
    symKey("…", "\\ldots", SymKind.SYMBOL, "底省略"),

    // Row 4: Logic, Proof & Vertical Ellipsis
    symKey("∵", "\\because", SymKind.RELATION, "因为"),
    symKey("∴", "\\therefore", SymKind.RELATION, "所以"),
    symKey("∀", "\\forall", SymKind.SYMBOL, "任意"),
    symKey("∃", "\\exists", SymKind.SYMBOL, "存在"),
    symKey("±", "\\pm", SymKind.OPERATOR),
    symKey("⋮", "\\vdots", SymKind.SYMBOL, "竖省略"),

    // Row 5: Set Theory, Geometry & Diagonal Ellipsis
    symKey("∈", "\\in", SymKind.RELATION),
    symKey("∉", "\\notin", SymKind.RELATION),
    symKey("⊆", "\\subseteq", SymKind.RELATION),
    symKey("∪", "\\cup", SymKind.OPERATOR),
    symKey("∩", "\\cap", SymKind.OPERATOR),
    symKey("⋱", "\\ddots", SymKind.SYMBOL, "斜省略")
)

private fun buildCalculusKeys(): List<MathKeySpec> = listOf(
    // 4 cols × 5 rows = 20 keys
    MathKeySpec("∫ₐᵇ □ dx", "定积分", KeyVisualTier.OPERATOR_ACCENT) { s ->
        MathTreeOps.insertNode(s, MathNode.Integral(IntegralStyle.DEFINITE))
    },
    MathKeySpec("∫ □ dx", "不定积分", KeyVisualTier.OPERATOR_ACCENT) { s ->
        MathTreeOps.insertNode(s, MathNode.Integral(IntegralStyle.INDEFINITE, lower = null, upper = null))
    },
    MathKeySpec("∬ □", "二重积分", KeyVisualTier.TEMPLATE) { s ->
        MathTreeOps.insertNode(s, MathNode.Integral(IntegralStyle.DOUBLE, lower = MathSlot(), upper = null, diffVar = null))
    },
    MathKeySpec("∮ □", "曲线积分", KeyVisualTier.TEMPLATE) { s ->
        MathTreeOps.insertNode(s, MathNode.Integral(IntegralStyle.CONTOUR, lower = MathSlot(), upper = null, diffVar = null))
    },

    MathKeySpec("∑ □", "求和", KeyVisualTier.OPERATOR_ACCENT) { s ->
        MathTreeOps.insertNode(
            s,
            MathNode.BigOperator(
                BigOpType.SUM,
                lower = MathSlot(nodes = listOf(MathNode.Sym("i", "i", SymKind.VARIABLE), MathNode.Sym("=", "=", SymKind.RELATION), MathNode.Sym("1", "1", SymKind.NUMBER))),
                upper = MathSlot(nodes = listOf(MathNode.Sym("n", "n", SymKind.VARIABLE))),
                body = MathSlot()
            )
        )
    },
    MathKeySpec("∏ □", "求积", KeyVisualTier.OPERATOR_ACCENT) { s ->
        MathTreeOps.insertNode(
            s,
            MathNode.BigOperator(
                BigOpType.PROD,
                lower = MathSlot(nodes = listOf(MathNode.Sym("i", "i", SymKind.VARIABLE), MathNode.Sym("=", "=", SymKind.RELATION), MathNode.Sym("1", "1", SymKind.NUMBER))),
                upper = MathSlot(nodes = listOf(MathNode.Sym("n", "n", SymKind.VARIABLE))),
                body = MathSlot()
            )
        )
    },
    MathKeySpec("lim", "极限槽位", KeyVisualTier.OPERATOR_ACCENT) { s ->
        MathTreeOps.insertNode(s, MathNode.Limit())
    },
    MathKeySpec("d/dx", "全导数", KeyVisualTier.TEMPLATE) { s ->
        MathTreeOps.insertNode(
            s,
            MathNode.Fraction(
                numerator = MathSlot(nodes = listOf(MathNode.Sym("d", "d", SymKind.VARIABLE))),
                denominator = MathSlot(nodes = listOf(MathNode.Sym("d", "d", SymKind.VARIABLE), MathNode.Sym("x", "x", SymKind.VARIABLE)))
            )
        )
    },

    MathKeySpec("∂/∂x", "偏导数", KeyVisualTier.TEMPLATE) { s ->
        MathTreeOps.insertNode(
            s,
            MathNode.Fraction(
                numerator = MathSlot(nodes = listOf(MathNode.Sym("∂", "\\partial", SymKind.SYMBOL))),
                denominator = MathSlot(nodes = listOf(MathNode.Sym("∂", "\\partial", SymKind.SYMBOL), MathNode.Sym("x", "x", SymKind.VARIABLE)))
            )
        )
    },
    symKey("∞", "\\infty", SymKind.SYMBOL, "无穷"),
    symKey("∂", "\\partial", SymKind.SYMBOL, "偏微"),
    symKey("∇", "\\nabla", SymKind.SYMBOL, "梯度"),

    symKey("Δ", "\\Delta", SymKind.GREEK, "增量"),
    symKey("e", "e", SymKind.VARIABLE, "底数", KeyVisualTier.DIGIT_VAR),
    symKey("!", "!", SymKind.SYMBOL, "阶乘"),
    symKey("′", "\\prime", SymKind.SYMBOL, "导撇"),

    symKey("ℝ", "\\mathbb{R}", SymKind.SYMBOL, "实数集"),
    symKey("ℤ", "\\mathbb{Z}", SymKind.SYMBOL, "整数集"),
    symKey("ℕ", "\\mathbb{N}", SymKind.SYMBOL, "自然数"),
    symKey("∅", "\\emptyset", SymKind.SYMBOL, "空集")
)

private fun buildMatrixAndCasesKeys(): List<MathKeySpec> = listOf(
    // 4 cols × 4 rows = 16 keys
    MathKeySpec("(2×2)", "圆括矩阵", KeyVisualTier.OPERATOR_ACCENT) { s ->
        MathTreeOps.insertNode(s, MathNode.Matrix(MatrixBracket.PAREN, List(2) { List(2) { MathSlot() } }))
    },
    MathKeySpec("(3×3)", "三阶矩阵", KeyVisualTier.OPERATOR_ACCENT) { s ->
        MathTreeOps.insertNode(s, MathNode.Matrix(MatrixBracket.PAREN, List(3) { List(3) { MathSlot() } }))
    },
    MathKeySpec("[2×2]", "方括矩阵", KeyVisualTier.TEMPLATE) { s ->
        MathTreeOps.insertNode(s, MathNode.Matrix(MatrixBracket.SQUARE, List(2) { List(2) { MathSlot() } }))
    },
    MathKeySpec("|2×2|", "行列式", KeyVisualTier.TEMPLATE) { s ->
        MathTreeOps.insertNode(s, MathNode.Matrix(MatrixBracket.PIPE, List(2) { List(2) { MathSlot() } }))
    },

    MathKeySpec("{ 分段2", "双分支", KeyVisualTier.OPERATOR_ACCENT) { s ->
        MathTreeOps.insertNode(s, MathNode.PiecewiseCases(List(2) { MathSlot() to MathSlot() }))
    },
    MathKeySpec("{ 分段3", "三分支", KeyVisualTier.OPERATOR_ACCENT) { s ->
        MathTreeOps.insertNode(s, MathNode.PiecewiseCases(List(3) { MathSlot() to MathSlot() }))
    },
    MathKeySpec("C(n,k)", "组合数", KeyVisualTier.TEMPLATE) { s ->
        MathTreeOps.insertNode(s, MathNode.Matrix(MatrixBracket.BINOM, listOf(listOf(MathSlot()), listOf(MathSlot()))))
    },
    MathKeySpec("aₙᵇ", "上下标", KeyVisualTier.TEMPLATE) { s ->
        MathTreeOps.insertSmartScript(s, withSup = true, withSub = true)
    },

    MathKeySpec("x⃗", "向量箭头") { s -> MathTreeOps.insertNode(s, MathNode.Accent(AccentKind.VEC)) },
    MathKeySpec("x̄", "上划线") { s -> MathTreeOps.insertNode(s, MathNode.Accent(AccentKind.BAR)) },
    MathKeySpec("x̂", "尖帽") { s -> MathTreeOps.insertNode(s, MathNode.Accent(AccentKind.HAT)) },
    MathKeySpec("x̃", "波浪") { s -> MathTreeOps.insertNode(s, MathNode.Accent(AccentKind.TILDE)) },

    MathKeySpec("ẋ", "点导") { s -> MathTreeOps.insertNode(s, MathNode.Accent(AccentKind.DOT)) },
    MathKeySpec("[ □ ]", "中括号") { s -> MathTreeOps.insertNode(s, MathNode.Delimited("[", "]")) },
    MathKeySpec("{ □ }", "花括号") { s -> MathTreeOps.insertNode(s, MathNode.Delimited("{", "}")) },
    MathKeySpec("‖ □ ‖", "范数") { s -> MathTreeOps.insertNode(s, MathNode.Delimited("‖", "‖")) },

    MathKeySpec("ẍ", "二阶点") { s -> MathTreeOps.insertNode(s, MathNode.Accent(AccentKind.DDOT)) },
    MathKeySpec("x⃛", "三阶点") { s -> MathTreeOps.insertNode(s, MathNode.Accent(AccentKind.DDDOT)) },
    symKey("⋮", "\\vdots", SymKind.SYMBOL, "竖省略"),
    symKey("⋱", "\\ddots", SymKind.SYMBOL, "斜省略")
)

private fun buildGreekLettersKeys(): List<MathKeySpec> = listOf(
    // Lowercase Greek (24 common letters)
    symKey("α", "\\alpha", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("β", "\\beta", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("γ", "\\gamma", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("δ", "\\delta", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("ε", "\\varepsilon", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("ζ", "\\zeta", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("η", "\\eta", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("θ", "\\theta", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("ι", "\\iota", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("κ", "\\kappa", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("λ", "\\lambda", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("μ", "\\mu", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("ν", "\\nu", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("ξ", "\\xi", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("π", "\\pi", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("ρ", "\\rho", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("σ", "\\sigma", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("τ", "\\tau", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("υ", "\\upsilon", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("φ", "\\varphi", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("χ", "\\chi", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("ψ", "\\psi", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),
    symKey("ω", "\\omega", SymKind.GREEK, tier = KeyVisualTier.DIGIT_VAR),

    // Uppercase Greek
    symKey("Γ", "\\Gamma", SymKind.GREEK, tier = KeyVisualTier.TEMPLATE),
    symKey("Δ", "\\Delta", SymKind.GREEK, tier = KeyVisualTier.TEMPLATE),
    symKey("Θ", "\\Theta", SymKind.GREEK, tier = KeyVisualTier.TEMPLATE),
    symKey("Λ", "\\Lambda", SymKind.GREEK, tier = KeyVisualTier.TEMPLATE),
    symKey("Ξ", "\\Xi", SymKind.GREEK, tier = KeyVisualTier.TEMPLATE),
    symKey("Π", "\\Pi", SymKind.GREEK, tier = KeyVisualTier.TEMPLATE),
    symKey("Σ", "\\Sigma", SymKind.GREEK, tier = KeyVisualTier.TEMPLATE),
    symKey("Φ", "\\Phi", SymKind.GREEK, tier = KeyVisualTier.TEMPLATE),
    symKey("Ψ", "\\Psi", SymKind.GREEK, tier = KeyVisualTier.TEMPLATE),
    symKey("Ω", "\\Omega", SymKind.GREEK, tier = KeyVisualTier.TEMPLATE)
)

private fun buildFunctionsOnlyKeys(): List<MathKeySpec> = listOf(
    // 5 cols × 5 rows = 25 keys
    MathKeySpec("sin", tier = KeyVisualTier.OPERATOR_ACCENT) { s -> MathTreeOps.insertNode(s, MathNode.FuncApply("sin")) },
    MathKeySpec("cos", tier = KeyVisualTier.OPERATOR_ACCENT) { s -> MathTreeOps.insertNode(s, MathNode.FuncApply("cos")) },
    MathKeySpec("tan", tier = KeyVisualTier.OPERATOR_ACCENT) { s -> MathTreeOps.insertNode(s, MathNode.FuncApply("tan")) },
    MathKeySpec("cot", tier = KeyVisualTier.OPERATOR_ACCENT) { s -> MathTreeOps.insertNode(s, MathNode.FuncApply("cot")) },
    MathKeySpec("sec", tier = KeyVisualTier.OPERATOR_ACCENT) { s -> MathTreeOps.insertNode(s, MathNode.FuncApply("sec")) },

    MathKeySpec("arcsin") { s -> MathTreeOps.insertNode(s, MathNode.FuncApply("arcsin")) },
    MathKeySpec("arccos") { s -> MathTreeOps.insertNode(s, MathNode.FuncApply("arccos")) },
    MathKeySpec("arctan") { s -> MathTreeOps.insertNode(s, MathNode.FuncApply("arctan")) },
    MathKeySpec("csc") { s -> MathTreeOps.insertNode(s, MathNode.FuncApply("csc")) },
    MathKeySpec("exp") { s -> MathTreeOps.insertNode(s, MathNode.FuncApply("exp")) },

    MathKeySpec("sinh") { s -> MathTreeOps.insertNode(s, MathNode.FuncApply("sinh")) },
    MathKeySpec("cosh") { s -> MathTreeOps.insertNode(s, MathNode.FuncApply("cosh")) },
    MathKeySpec("tanh") { s -> MathTreeOps.insertNode(s, MathNode.FuncApply("tanh")) },
    MathKeySpec("ln", tier = KeyVisualTier.OPERATOR_ACCENT) { s -> MathTreeOps.insertNode(s, MathNode.FuncApply("ln")) },
    MathKeySpec("logₐ", tier = KeyVisualTier.OPERATOR_ACCENT) { s -> MathTreeOps.insertNode(s, MathNode.FuncApply("log", subscript = MathSlot())) },

    MathKeySpec("max") { s -> MathTreeOps.insertNode(s, MathNode.FuncApply("max")) },
    MathKeySpec("min") { s -> MathTreeOps.insertNode(s, MathNode.FuncApply("min")) },
    MathKeySpec("det") { s -> MathTreeOps.insertNode(s, MathNode.FuncApply("det")) },
    MathKeySpec("arg") { s -> MathTreeOps.insertNode(s, MathNode.FuncApply("arg")) },
    MathKeySpec("gcd") { s -> MathTreeOps.insertNode(s, MathNode.FuncApply("gcd")) },

    symKey("⊥", "\\perp", SymKind.RELATION),
    symKey("∥", "\\parallel", SymKind.RELATION),
    symKey("∠", "\\angle", SymKind.SYMBOL),
    symKey("△", "\\triangle", SymKind.SYMBOL),
    symKey("°", "\\degree", SymKind.SYMBOL)
)
