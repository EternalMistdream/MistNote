package com.mistdream.mistnote.math

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.max

data class SlotHitTarget(
    val slotId: String,
    val depth: Int,
    val bounds: Rect,
    val boundaryXs: List<Float>,
    val isEmptyPlaceholder: Boolean = false
)

private val vectorArrowSymbols = setOf(
    "⇒", "⟹", "⇐", "⟸", "⇔", "⟺",
    "→", "⟶", "←", "⟵", "↔", "⟷",
    "↦", "⟼", "⇌"
)

private val vectorDotSymbols = setOf(
    "·", "⋯", "…", "⋮", "⋱", "⋰"
)

private fun distanceToRectSquared(rect: Rect, p: Offset): Float {
    val cx = p.x.coerceIn(rect.left, rect.right)
    val cy = p.y.coerceIn(rect.top, rect.bottom)
    val dx = p.x - cx
    val dy = p.y - cy
    return dx * dx + dy * dy
}

internal fun resolveTapCursor(hitTargets: List<SlotHitTarget>, tapOffset: Offset): MathCursor? {
    if (hitTargets.isEmpty()) return null

    val strictInner = hitTargets.filter { it.depth > 0 && it.bounds.contains(tapOffset) }
    val matching = if (strictInner.isNotEmpty()) {
        strictInner.minWithOrNull(
            compareByDescending<SlotHitTarget> { it.depth }
                .thenBy { if (it.isEmptyPlaceholder) 0 else 1 }
                .thenBy { it.bounds.width * it.bounds.height }
                .thenBy { (it.bounds.center - tapOffset).getDistanceSquared() }
        )
    } else {
        val nearInner = hitTargets.filter { it.depth > 0 && it.bounds.inflate(10f).contains(tapOffset) }
        if (nearInner.isNotEmpty()) {
            nearInner.minWithOrNull(
                compareBy<SlotHitTarget> { distanceToRectSquared(it.bounds, tapOffset) }
                    .thenByDescending { it.depth }
                    .thenBy { if (it.isEmptyPlaceholder) 0 else 1 }
            )
        } else {
            val nearAll = hitTargets.filter { it.bounds.inflate(10f).contains(tapOffset) }
            if (nearAll.isNotEmpty()) {
                nearAll.minWithOrNull(
                    compareByDescending<SlotHitTarget> { it.depth }
                        .thenBy { distanceToRectSquared(it.bounds, tapOffset) }
                )
            } else {
                hitTargets.minByOrNull { distanceToRectSquared(it.bounds, tapOffset) }
            }
        }
    } ?: return null

    var bestIdx = 0
    var bestDist = Float.MAX_VALUE
    matching.boundaryXs.forEachIndexed { idx, bx ->
        val dist = abs(tapOffset.x - bx)
        if (dist < bestDist) {
            bestDist = dist
            bestIdx = idx
        }
    }
    return MathCursor(matching.slotId, bestIdx)
}

private sealed class PlacedItem {
    abstract val width: Float
    abstract val ascent: Float
    abstract val descent: Float
    val height: Float get() = ascent + descent

    data class SlotBox(
        val slot: MathSlot,
        val depth: Int,
        val fontPx: Float,
        val children: List<PlacedChild>,
        override val width: Float,
        override val ascent: Float,
        override val descent: Float,
        val isEmptyPlaceholder: Boolean
    ) : PlacedItem()

    data class PlacedChild(
        val xOffset: Float,
        val item: PlacedItem
    )

    data class TextGlyph(
        val layoutResult: TextLayoutResult,
        override val width: Float,
        override val ascent: Float,
        override val descent: Float
    ) : PlacedItem()

    data class VectorArrowGlyph(
        val symbol: String,
        val fontPx: Float,
        override val width: Float,
        override val ascent: Float,
        override val descent: Float
    ) : PlacedItem()

    data class VectorDotsGlyph(
        val symbol: String,
        val fontPx: Float,
        override val width: Float,
        override val ascent: Float,
        override val descent: Float
    ) : PlacedItem()

    data class ExtensibleArrowBox(
        val kind: ExtArrowKind,
        val fontPx: Float,
        val above: SlotBox,
        val below: SlotBox?,
        override val width: Float,
        override val ascent: Float,
        override val descent: Float
    ) : PlacedItem()

    data class FractionBox(
        val num: SlotBox,
        val den: SlotBox,
        val fontPx: Float,
        override val width: Float,
        override val ascent: Float,
        override val descent: Float
    ) : PlacedItem()

    data class RadicalBox(
        val deg: SlotBox?,
        val rad: SlotBox,
        val fontPx: Float,
        val hookWidth: Float,
        val degOffsetX: Float,
        val radOffsetX: Float,
        val overbarGap: Float,
        override val width: Float,
        override val ascent: Float,
        override val descent: Float
    ) : PlacedItem()

    data class ScriptsBox(
        val base: SlotBox,
        val sup: SlotBox?,
        val sub: SlotBox?,
        val scriptX: Float,
        val supBaselineShift: Float,
        val subBaselineShift: Float,
        override val width: Float,
        override val ascent: Float,
        override val descent: Float
    ) : PlacedItem()

    data class IntegralBox(
        val style: IntegralStyle,
        val fontPx: Float,
        val signWidth: Float,
        val signAscent: Float,
        val signDescent: Float,
        val lower: SlotBox?,
        val upper: SlotBox?,
        val integrand: SlotBox,
        val diffD: TextGlyph?,
        val diffVar: SlotBox?,
        val limitsX: Float,
        val bodyX: Float,
        val diffX: Float,
        override val width: Float,
        override val ascent: Float,
        override val descent: Float
    ) : PlacedItem()

    data class BigOpBox(
        val op: BigOpType,
        val fontPx: Float,
        val symbolSize: Float,
        val lower: SlotBox,
        val upper: SlotBox,
        val body: SlotBox,
        val stackWidth: Float,
        val bodyX: Float,
        override val width: Float,
        override val ascent: Float,
        override val descent: Float
    ) : PlacedItem()

    data class LimitBox(
        val fontPx: Float,
        val limGlyph: TextGlyph,
        val varBox: SlotBox,
        val arrowGlyph: VectorArrowGlyph,
        val targetBox: SlotBox,
        val body: SlotBox,
        val stackWidth: Float,
        val subRowWidth: Float,
        val bodyX: Float,
        override val width: Float,
        override val ascent: Float,
        override val descent: Float
    ) : PlacedItem()

    data class DelimitedBox(
        val left: String,
        val right: String,
        val body: SlotBox,
        val fontPx: Float,
        val leftW: Float,
        val rightW: Float,
        override val width: Float,
        override val ascent: Float,
        override val descent: Float
    ) : PlacedItem()

    data class FuncBox(
        val fontPx: Float,
        val nameGlyph: TextGlyph,
        val sub: SlotBox?,
        val argDelimited: DelimitedBox,
        val argX: Float,
        override val width: Float,
        override val ascent: Float,
        override val descent: Float
    ) : PlacedItem()

    data class MatrixBox(
        val bracket: MatrixBracket,
        val fontPx: Float,
        val cells: List<List<SlotBox>>,
        val colWidths: List<Float>,
        val rowAscents: List<Float>,
        val rowDescents: List<Float>,
        val bracketWidth: Float,
        val colGap: Float,
        val rowGap: Float,
        override val width: Float,
        override val ascent: Float,
        override val descent: Float
    ) : PlacedItem()

    data class CasesBox(
        val fontPx: Float,
        val branches: List<Pair<SlotBox, SlotBox>>,
        val exprColWidth: Float,
        val condColWidth: Float,
        val rowAscents: List<Float>,
        val rowDescents: List<Float>,
        val braceWidth: Float,
        val colGap: Float,
        val rowGap: Float,
        override val width: Float,
        override val ascent: Float,
        override val descent: Float
    ) : PlacedItem()

    data class AccentBox(
        val kind: AccentKind,
        val fontPx: Float,
        val base: SlotBox,
        val accentHeight: Float,
        override val width: Float,
        override val ascent: Float,
        override val descent: Float
    ) : PlacedItem()
}

data class MathMetrics(
    val widthPx: Float,
    val heightPx: Float,
    val ascentPx: Float,
    val descentPx: Float
)

fun measureMathSlotMetrics(
    slot: MathSlot,
    measurer: TextMeasurer,
    baseFontPx: Float,
    densityScale: Float
): MathMetrics {
    val box = MathTypesetter(measurer, densityScale, interactive = false).layoutRoot(slot, baseFontPx)
    return MathMetrics(
        widthPx = box.width + 4f,
        heightPx = box.height + 4f,
        ascentPx = box.ascent + 2f,
        descentPx = box.descent + 2f
    )
}

private class MathTypesetter(
    private val measurer: TextMeasurer,
    private val densityScale: Float,
    private val interactive: Boolean
) {
    fun layoutRoot(root: MathSlot, baseFontPx: Float): PlacedItem.SlotBox =
        layoutSlot(root, baseFontPx, nestingDepth = 0, scaleDepth = 0)

    private fun scaleForDepth(basePx: Float, scaleDepth: Int): Float = when (scaleDepth) {
        0 -> basePx
        1 -> basePx * 0.74f
        else -> basePx * 0.60f
    }

    private fun measureText(
        text: String,
        fontPx: Float,
        italic: Boolean = false,
        bold: Boolean = false,
        isCjk: Boolean = false
    ): PlacedItem.TextGlyph {
        val spVal = (fontPx / densityScale).sp
        val style = TextStyle(
            fontSize = spVal,
            // Use Monospace/Serif cleanly for ASCII math to stay immune to casual OEM SansSerif handwriting overrides
            fontFamily = if (isCjk) FontFamily.SansSerif else FontFamily.Serif,
            fontStyle = if (italic && !isCjk) FontStyle.Italic else FontStyle.Normal,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal
        )
        val res = measurer.measure(text, style)
        val baseline = res.firstBaseline.takeIf { it > 0f } ?: (res.size.height * 0.78f)
        return PlacedItem.TextGlyph(
            layoutResult = res,
            width = res.size.width.toFloat(),
            ascent = baseline,
            descent = max(2f, res.size.height - baseline)
        )
    }

    private fun layoutSlot(
        slot: MathSlot,
        fontPx: Float,
        nestingDepth: Int,
        scaleDepth: Int
    ): PlacedItem.SlotBox {
        if (slot.nodes.isEmpty()) {
            val boxW = fontPx * if (interactive) 0.76f else 0.52f
            val asc = fontPx * 0.72f
            val desc = fontPx * 0.20f
            return PlacedItem.SlotBox(
                slot = slot,
                depth = nestingDepth,
                fontPx = fontPx,
                children = emptyList(),
                width = boxW,
                ascent = asc,
                descent = desc,
                isEmptyPlaceholder = true
            )
        }

        val placedChildren = mutableListOf<PlacedItem.PlacedChild>()
        var cursorX = 0f
        var maxAsc = fontPx * 0.70f
        var maxDesc = fontPx * 0.18f

        for ((idx, node) in slot.nodes.withIndex()) {
            val leftPad = if (idx > 0) spacingBefore(node, fontPx) else 0f
            val rightPad = if (idx < slot.nodes.lastIndex) spacingAfter(node, fontPx) else 0f
            cursorX += leftPad
            val item = layoutNode(node, fontPx, nestingDepth, scaleDepth)
            placedChildren.add(PlacedItem.PlacedChild(cursorX, item))
            cursorX += item.width + rightPad
            maxAsc = max(maxAsc, item.ascent)
            maxDesc = max(maxDesc, item.descent)
        }

        return PlacedItem.SlotBox(
            slot = slot,
            depth = nestingDepth,
            fontPx = fontPx,
            children = placedChildren,
            width = max(cursorX, fontPx * 0.35f),
            ascent = maxAsc,
            descent = maxDesc,
            isEmptyPlaceholder = false
        )
    }

    private fun spacingBefore(node: MathNode, fontPx: Float): Float = when (node) {
        is MathNode.Sym -> when (node.kind) {
            SymKind.OPERATOR -> fontPx * 0.15f
            SymKind.RELATION -> fontPx * 0.22f
            else -> fontPx * 0.015f
        }
        is MathNode.ExtensibleArrow -> fontPx * 0.20f
        is MathNode.Fraction, is MathNode.Integral, is MathNode.BigOperator, is MathNode.Limit -> fontPx * 0.10f
        else -> fontPx * 0.03f
    }

    private fun spacingAfter(node: MathNode, fontPx: Float): Float = when (node) {
        is MathNode.Sym -> when (node.kind) {
            SymKind.OPERATOR -> fontPx * 0.15f
            SymKind.RELATION -> fontPx * 0.22f
            SymKind.SYMBOL -> if (node.display == ",") fontPx * 0.16f else fontPx * 0.015f
            else -> fontPx * 0.015f
        }
        is MathNode.ExtensibleArrow -> fontPx * 0.20f
        is MathNode.Fraction -> fontPx * 0.10f
        else -> fontPx * 0.03f
    }

    private fun layoutNode(
        node: MathNode,
        fontPx: Float,
        nestingDepth: Int,
        scaleDepth: Int
    ): PlacedItem {
        val childPx = scaleForDepth(fontPx, scaleDepth + 1)
        val childNest = nestingDepth + 1
        val axis = fontPx * 0.28f

        return when (node) {
            is MathNode.Sym -> {
                if (node.display in vectorArrowSymbols) {
                    val isLong = node.display in setOf("⟹", "⟸", "⟺", "⟶", "⟵", "⟷", "⟼")
                    val arrowW = fontPx * (if (isLong) 1.32f else 0.94f)
                    PlacedItem.VectorArrowGlyph(
                        symbol = node.display,
                        fontPx = fontPx,
                        width = arrowW,
                        ascent = fontPx * 0.68f,
                        descent = fontPx * 0.18f
                    )
                } else if (node.display in vectorDotSymbols) {
                    val (w, asc, desc) = when (node.display) {
                        "·" -> Triple(fontPx * 0.42f, fontPx * 0.65f, fontPx * 0.16f)
                        "⋮" -> Triple(fontPx * 0.46f, fontPx * 0.78f, fontPx * 0.22f)
                        else -> Triple(fontPx * 1.08f, fontPx * 0.74f, fontPx * 0.20f)
                    }
                    PlacedItem.VectorDotsGlyph(
                        symbol = node.display,
                        fontPx = fontPx,
                        width = w,
                        ascent = asc,
                        descent = desc
                    )
                } else {
                    val isCjk = node.display.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HAN }
                    val effectivePx = if (isCjk) fontPx * 0.85f else fontPx
                    val italic = !isCjk && (node.kind == SymKind.VARIABLE ||
                        (node.kind == SymKind.GREEK && node.display.firstOrNull()?.isLowerCase() == true))
                    measureText(node.display, effectivePx, italic = italic, isCjk = isCjk)
                }
            }
            is MathNode.ExtensibleArrow -> {
                val above = layoutSlot(node.above, childPx, childNest, scaleDepth + 1)
                val below = node.below?.let { layoutSlot(it, childPx, childNest, scaleDepth + 1) }
                val contentW = max(above.width, below?.width ?: 0f)
                val totalW = max(fontPx * 1.4f, contentW + fontPx * 0.65f)
                val asc = axis + fontPx * 0.18f + above.height
                val desc = max(fontPx * 0.20f, (below?.height ?: 0f) + fontPx * 0.18f - axis)
                PlacedItem.ExtensibleArrowBox(node.kind, fontPx, above, below, totalW, asc, desc)
            }
            is MathNode.Fraction -> {
                val fracChildPx = if (scaleDepth == 0) fontPx * 0.86f else childPx
                val num = layoutSlot(node.numerator, fracChildPx, childNest, scaleDepth + 1)
                val den = layoutSlot(node.denominator, fracChildPx, childNest, scaleDepth + 1)
                val padH = fontPx * 0.22f
                val gap = fontPx * 0.14f
                val w = max(num.width, den.width) + padH * 2
                val asc = axis + gap + num.height
                val desc = max(fontPx * 0.2f, den.height + gap - axis)
                PlacedItem.FractionBox(num, den, fontPx, w, asc, desc)
            }
            is MathNode.Radical -> {
                val rad = layoutSlot(node.radicand, fontPx, childNest, scaleDepth)
                val deg = node.degree?.let { layoutSlot(it, fontPx * 0.58f, childNest, scaleDepth + 2) }
                val hookW = fontPx * 0.54f
                val overGap = fontPx * 0.15f
                val degLead = if (deg != null) max(0f, deg.width - hookW * 0.38f) else 0f
                val radX = degLead + hookW
                val w = radX + rad.width + fontPx * 0.14f
                val asc = max(rad.ascent + overGap + fontPx * 0.08f, (deg?.height ?: 0f) + fontPx * 0.30f)
                val desc = rad.descent + fontPx * 0.06f
                PlacedItem.RadicalBox(deg, rad, fontPx, hookW, degLead, radX, overGap, w, asc, desc)
            }
            is MathNode.Scripts -> {
                val base = layoutSlot(node.base, fontPx, childNest, scaleDepth)
                val sup = node.superscript?.let { layoutSlot(it, childPx, childNest, scaleDepth + 1) }
                val sub = node.subscript?.let { layoutSlot(it, childPx, childNest, scaleDepth + 1) }
                val scriptX = base.width + fontPx * 0.05f
                val supShift = max(base.ascent * 0.58f, fontPx * 0.42f)
                val subShift = max(base.descent * 0.55f + fontPx * 0.22f, fontPx * 0.26f)
                val scriptW = max(sup?.width ?: 0f, sub?.width ?: 0f)
                val asc = max(base.ascent, if (sup != null) supShift + sup.ascent else 0f)
                val desc = max(base.descent, if (sub != null) subShift + sub.descent else 0f)
                PlacedItem.ScriptsBox(base, sup, sub, scriptX, supShift, subShift, scriptX + scriptW, asc, desc)
            }
            is MathNode.Integral -> {
                val integrand = layoutSlot(node.integrand, fontPx, childNest, scaleDepth)
                val lower = node.lower?.let { layoutSlot(it, childPx, childNest, scaleDepth + 1) }
                val upper = node.upper?.let { layoutSlot(it, childPx, childNest, scaleDepth + 1) }
                val diffVar = node.diffVar?.let { layoutSlot(it, fontPx, childNest, scaleDepth) }
                val diffD = if (diffVar != null) measureText("d", fontPx, italic = false) else null

                val signW = when (node.style) {
                    IntegralStyle.DOUBLE -> fontPx * 0.90f
                    IntegralStyle.CONTOUR -> fontPx * 0.66f
                    else -> fontPx * 0.54f
                }
                val signAsc = max(fontPx * 1.15f, integrand.ascent + fontPx * 0.16f)
                val signDesc = max(fontPx * 0.58f, integrand.descent + fontPx * 0.16f)
                val limitsX = signW + fontPx * 0.04f
                val limitsW = max(lower?.width ?: 0f, upper?.width ?: 0f)
                val bodyX = limitsX + (if (limitsW > 0f) limitsW + fontPx * 0.14f else fontPx * 0.08f)
                val diffX = bodyX + integrand.width + fontPx * 0.18f
                val totalW = if (diffVar != null && diffD != null) {
                    diffX + diffD.width + fontPx * 0.03f + diffVar.width
                } else {
                    bodyX + integrand.width
                }
                val asc = max(
                    max(signAsc, integrand.ascent),
                    if (upper != null) signAsc - fontPx * 0.25f + upper.ascent else 0f
                )
                val desc = max(
                    max(signDesc, integrand.descent),
                    if (lower != null) signDesc - fontPx * 0.20f + lower.descent else 0f
                )
                PlacedItem.IntegralBox(
                    node.style, fontPx, signW, signAsc, signDesc,
                    lower, upper, integrand, diffD, diffVar,
                    limitsX, bodyX, diffX, totalW, asc, desc
                )
            }
            is MathNode.BigOperator -> {
                val lower = layoutSlot(node.lower, childPx, childNest, scaleDepth + 1)
                val upper = layoutSlot(node.upper, childPx, childNest, scaleDepth + 1)
                val body = layoutSlot(node.body, fontPx, childNest, scaleDepth)
                val symSize = fontPx * 1.16f
                val stackW = max(symSize, max(lower.width, upper.width))
                val bodyX = stackW + fontPx * 0.18f
                val symHalf = symSize * 0.52f
                val asc = max(body.ascent, axis + symHalf + fontPx * 0.10f + upper.height)
                val desc = max(body.descent, symHalf - axis + fontPx * 0.10f + lower.height)
                PlacedItem.BigOpBox(node.op, fontPx, symSize, lower, upper, body, stackW, bodyX, bodyX + body.width, asc, desc)
            }
            is MathNode.Limit -> {
                val limGlyph = measureText("lim", fontPx, italic = false)
                val varBox = layoutSlot(node.variable, childPx, childNest, scaleDepth + 1)
                val arrow = PlacedItem.VectorArrowGlyph("→", childPx, childPx * 0.85f, childPx * 0.62f, childPx * 0.15f)
                val targetBox = layoutSlot(node.target, childPx, childNest, scaleDepth + 1)
                val body = layoutSlot(node.body, fontPx, childNest, scaleDepth)
                val subRowW = varBox.width + arrow.width + targetBox.width + childPx * 0.16f
                val stackW = max(limGlyph.width, subRowW)
                val bodyX = stackW + fontPx * 0.16f
                val subH = max(varBox.height, max(arrow.height, targetBox.height))
                val asc = max(limGlyph.ascent, body.ascent)
                val desc = max(body.descent, limGlyph.descent + fontPx * 0.08f + subH)
                PlacedItem.LimitBox(fontPx, limGlyph, varBox, arrow, targetBox, body, stackW, subRowW, bodyX, bodyX + body.width, asc, desc)
            }
            is MathNode.Delimited -> {
                val body = layoutSlot(node.body, fontPx, childNest, scaleDepth)
                val leftW = if (node.left.isEmpty()) 0f else fontPx * 0.30f
                val rightW = if (node.right.isEmpty()) 0f else fontPx * 0.30f
                val asc = max(body.ascent, fontPx * 0.78f) + fontPx * 0.05f
                val desc = max(body.descent, fontPx * 0.24f) + fontPx * 0.05f
                PlacedItem.DelimitedBox(
                    node.left, node.right, body, fontPx,
                    leftW, rightW,
                    leftW + body.width + rightW,
                    asc, desc
                )
            }
            is MathNode.FuncApply -> {
                val nameGlyph = measureText(node.funcName, fontPx, italic = false)
                val sub = node.subscript?.let { layoutSlot(it, childPx, childNest, scaleDepth + 1) }
                val argBody = layoutSlot(node.argument, fontPx, childNest, scaleDepth)
                val dW = fontPx * 0.28f
                val argDelim = PlacedItem.DelimitedBox(
                    "(", ")", argBody, fontPx, dW, dW,
                    dW * 2 + argBody.width,
                    max(argBody.ascent, fontPx * 0.76f) + fontPx * 0.04f,
                    max(argBody.descent, fontPx * 0.22f) + fontPx * 0.04f
                )
                val argX = nameGlyph.width + (sub?.let { it.width + fontPx * 0.05f } ?: (fontPx * 0.05f))
                val asc = max(nameGlyph.ascent, argDelim.ascent)
                val desc = max(
                    max(nameGlyph.descent, argDelim.descent),
                    if (sub != null) fontPx * 0.24f + sub.descent else 0f
                )
                PlacedItem.FuncBox(fontPx, nameGlyph, sub, argDelim, argX, argX + argDelim.width, asc, desc)
            }
            is MathNode.Matrix -> {
                val cellPx = if (node.bracket == MatrixBracket.BINOM) childPx else fontPx * 0.90f
                val cells = node.rows.map { row ->
                    row.map { slot -> layoutSlot(slot, cellPx, childNest, scaleDepth + 1) }
                }
                val numRows = cells.size.coerceAtLeast(1)
                val numCols = cells.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
                val colWidths = List(numCols) { c ->
                    cells.maxOf { r -> r.getOrNull(c)?.width ?: 0f }
                }
                val rowAscents = cells.map { r -> r.maxOfOrNull { it.ascent } ?: (cellPx * 0.7f) }
                val rowDescents = cells.map { r -> r.maxOfOrNull { it.descent } ?: (cellPx * 0.2f) }
                val colGap = fontPx * 0.45f
                val rowGap = fontPx * 0.26f
                val bW = fontPx * 0.34f
                val innerW = colWidths.sum() + colGap * (numCols - 1).coerceAtLeast(0)
                val totalH = rowAscents.sum() + rowDescents.sum() + rowGap * (numRows - 1).coerceAtLeast(0) + fontPx * 0.16f
                val asc = axis + totalH * 0.5f
                val desc = max(fontPx * 0.22f, totalH * 0.5f - axis)
                PlacedItem.MatrixBox(
                    node.bracket, fontPx, cells, colWidths, rowAscents, rowDescents,
                    bW, colGap, rowGap, innerW + bW * 2, asc, desc
                )
            }
            is MathNode.PiecewiseCases -> {
                val cellPx = fontPx * 0.90f
                val laid = node.branches.map { (e, c) ->
                    layoutSlot(e, cellPx, childNest, scaleDepth + 1) to layoutSlot(c, cellPx, childNest, scaleDepth + 1)
                }
                val exprW = laid.maxOfOrNull { it.first.width } ?: cellPx
                val condW = laid.maxOfOrNull { it.second.width } ?: cellPx
                val rowAscents = laid.map { max(it.first.ascent, it.second.ascent) }
                val rowDescents = laid.map { max(it.first.descent, it.second.descent) }
                val colGap = fontPx * 0.60f
                val rowGap = fontPx * 0.28f
                val braceW = fontPx * 0.42f
                val totalW = braceW + exprW + colGap + condW + fontPx * 0.14f
                val totalH = rowAscents.sum() + rowDescents.sum() + rowGap * (laid.size - 1).coerceAtLeast(0) + fontPx * 0.16f
                val asc = axis + totalH * 0.5f
                val desc = max(fontPx * 0.22f, totalH * 0.5f - axis)
                PlacedItem.CasesBox(
                    fontPx, laid, exprW, condW, rowAscents, rowDescents,
                    braceW, colGap, rowGap, totalW, asc, desc
                )
            }
            is MathNode.Accent -> {
                val base = layoutSlot(node.base, fontPx, childNest, scaleDepth)
                val accH = fontPx * 0.26f
                PlacedItem.AccentBox(node.kind, fontPx, base, accH, base.width + fontPx * 0.08f, base.ascent + accH, base.descent)
            }
        }
    }
}

@Composable
fun MathFormulaCanvas(
    slot: MathSlot,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 20.sp,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    cursor: MathCursor? = null,
    interactive: Boolean = false,
    onCursorChange: ((MathCursor) -> Unit)? = null
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val baseFontPx = with(density) { fontSize.toPx() }
    val densityScale = density.density * density.fontScale

    val rootBox = remember(slot, baseFontPx, interactive, densityScale) {
        MathTypesetter(measurer, densityScale, interactive).layoutRoot(slot, baseFontPx)
    }

    val blinkAlpha by if (interactive && cursor != null) {
        val infinite = rememberInfiniteTransition(label = "mathCursorBlink")
        infinite.animateFloat(
            initialValue = 1f,
            targetValue = 0.12f,
            animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
            label = "cursorAlpha"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val hitTargets = remember(rootBox) { mutableListOf<SlotHitTarget>() }
    val padH = if (interactive) 10f else 2f
    val padV = if (interactive) 8f else 2f
    val widthDp = with(density) { (rootBox.width + padH * 2).toDp() }
    val heightDp = with(density) { (rootBox.height + padV * 2).toDp() }

    val tapMod = if (interactive && onCursorChange != null) {
        Modifier.pointerInput(rootBox) {
            detectTapGestures { tapOffset ->
                resolveTapCursor(hitTargets, tapOffset)?.let { onCursorChange(it) }
            }
        }
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .size(widthDp, heightDp)
            .then(tapMod)
    ) {
        hitTargets.clear()
        drawPlacedItem(
            item = rootBox,
            left = padH,
            baselineY = padV + rootBox.ascent,
            textColor = textColor,
            accentColor = accentColor,
            cursor = cursor,
            cursorAlpha = blinkAlpha,
            interactive = interactive,
            hitTargets = hitTargets
        )
    }
}

private fun DrawScope.drawPlacedItem(
    item: PlacedItem,
    left: Float,
    baselineY: Float,
    textColor: Color,
    accentColor: Color,
    cursor: MathCursor?,
    cursorAlpha: Float,
    interactive: Boolean,
    hitTargets: MutableList<SlotHitTarget>
) {
    when (item) {
        is PlacedItem.SlotBox -> {
            val top = baselineY - item.ascent
            val rect = Rect(left, top, left + item.width, baselineY + item.descent)
            val boundaries = if (item.children.isEmpty()) {
                listOf(left + item.width * 0.5f)
            } else {
                buildList {
                    add(left + item.children.first().xOffset)
                    item.children.forEach { ch -> add(left + ch.xOffset + ch.item.width) }
                }
            }
            hitTargets.add(SlotHitTarget(item.slot.id, item.depth, rect, boundaries, item.isEmptyPlaceholder))

            val isActiveSlot = interactive && cursor?.slotId == item.slot.id
            if (item.isEmptyPlaceholder) {
                val inset = item.fontPx * 0.06f
                val boxRect = Rect(
                    left + inset,
                    top + inset,
                    left + item.width - inset,
                    baselineY + item.descent - inset
                )
                drawRoundRect(
                    color = if (isActiveSlot) accentColor.copy(alpha = 0.18f) else textColor.copy(alpha = 0.06f),
                    topLeft = boxRect.topLeft,
                    size = boxRect.size,
                    cornerRadius = CornerRadius(5f, 5f)
                )
                drawRoundRect(
                    color = if (isActiveSlot) accentColor else textColor.copy(alpha = 0.36f),
                    topLeft = boxRect.topLeft,
                    size = boxRect.size,
                    cornerRadius = CornerRadius(5f, 5f),
                    style = Stroke(
                        width = if (isActiveSlot) 2.2f else 1.4f,
                        pathEffect = if (isActiveSlot) null else PathEffect.dashPathEffect(floatArrayOf(5f, 4f))
                    )
                )
            } else if (isActiveSlot && item.depth > 0) {
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.09f),
                    topLeft = Offset(rect.left - 2f, rect.top - 1f),
                    size = Size(rect.width + 4f, rect.height + 2f),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }

            item.children.forEach { child ->
                drawPlacedItem(
                    item = child.item,
                    left = left + child.xOffset,
                    baselineY = baselineY,
                    textColor = textColor,
                    accentColor = accentColor,
                    cursor = cursor,
                    cursorAlpha = cursorAlpha,
                    interactive = interactive,
                    hitTargets = hitTargets
                )
            }

            if (isActiveSlot) {
                val safeIdx = cursor.index.coerceIn(0, boundaries.lastIndex)
                val cx = boundaries[safeIdx]
                drawLine(
                    color = accentColor.copy(alpha = cursorAlpha),
                    start = Offset(cx, baselineY - item.ascent * 0.90f),
                    end = Offset(cx, baselineY + item.descent * 0.90f),
                    strokeWidth = 2.6f,
                    cap = StrokeCap.Round
                )
            }
        }

        is PlacedItem.TextGlyph -> {
            drawText(
                textLayoutResult = item.layoutResult,
                color = textColor,
                topLeft = Offset(left, baselineY - item.ascent)
            )
        }

        is PlacedItem.VectorArrowGlyph -> {
            val axisY = baselineY - item.fontPx * 0.28f
            drawPrecisionMathArrow(
                symbol = item.symbol,
                xStart = left + item.fontPx * 0.05f,
                xEnd = left + item.width - item.fontPx * 0.05f,
                axisY = axisY,
                fontPx = item.fontPx,
                color = textColor
            )
        }

        is PlacedItem.VectorDotsGlyph -> {
            drawPrecisionMathDots(
                symbol = item.symbol,
                left = left,
                baselineY = baselineY,
                width = item.width,
                fontPx = item.fontPx,
                color = textColor
            )
        }

        is PlacedItem.ExtensibleArrowBox -> {
            val axisY = baselineY - item.fontPx * 0.28f
            val aboveX = left + (item.width - item.above.width) * 0.5f
            val aboveBase = axisY - item.fontPx * 0.16f - item.above.descent
            drawPlacedItem(item.above, aboveX, aboveBase, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)

            if (item.below != null) {
                val belowX = left + (item.width - item.below.width) * 0.5f
                val belowBase = axisY + item.fontPx * 0.18f + item.below.ascent
                drawPlacedItem(item.below, belowX, belowBase, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)
            }

            val sym = when (item.kind) {
                ExtArrowKind.RIGHT_SINGLE -> "⟶"
                ExtArrowKind.LEFT_SINGLE -> "⟵"
                ExtArrowKind.RIGHT_DOUBLE -> "⟹"
            }
            drawPrecisionMathArrow(
                symbol = sym,
                xStart = left + item.fontPx * 0.06f,
                xEnd = left + item.width - item.fontPx * 0.06f,
                axisY = axisY,
                fontPx = item.fontPx,
                color = textColor
            )
        }

        is PlacedItem.FractionBox -> {
            val axisY = baselineY - item.fontPx * 0.28f
            val gap = item.fontPx * 0.14f
            val numX = left + (item.width - item.num.width) * 0.5f
            val denX = left + (item.width - item.den.width) * 0.5f
            val numBase = axisY - gap - item.num.descent
            val denBase = axisY + gap + item.den.ascent

            drawPlacedItem(item.num, numX, numBase, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)
            drawPlacedItem(item.den, denX, denBase, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)

            val strokeW = max(1.6f, item.fontPx * 0.062f)
            drawLine(
                color = textColor,
                start = Offset(left + item.fontPx * 0.06f, axisY),
                end = Offset(left + item.width - item.fontPx * 0.06f, axisY),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }

        is PlacedItem.RadicalBox -> {
            val strokeW = max(1.6f, item.fontPx * 0.062f)
            val radLeft = left + item.radOffsetX
            val overY = baselineY - item.rad.ascent - item.overbarGap
            val bottomY = baselineY + item.rad.descent * 0.88f
            val hookStartX = radLeft - item.hookWidth * 0.92f
            val hookPeakX = radLeft - item.hookWidth * 0.70f
            val hookVertexX = radLeft - item.hookWidth * 0.36f
            val midY = overY + (bottomY - overY) * 0.58f

            if (item.deg != null) {
                val degBase = midY - item.fontPx * 0.08f - item.deg.descent
                drawPlacedItem(item.deg, left + item.degOffsetX, degBase, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)
            }

            val path = Path().apply {
                moveTo(hookStartX, midY + item.fontPx * 0.06f)
                lineTo(hookPeakX, midY - item.fontPx * 0.05f)
                lineTo(hookVertexX, bottomY)
                lineTo(radLeft - strokeW * 0.5f, overY)
                lineTo(left + item.width - item.fontPx * 0.04f, overY)
                lineTo(left + item.width - item.fontPx * 0.04f, overY + item.fontPx * 0.11f)
            }
            drawPath(
                path = path,
                color = textColor,
                style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPlacedItem(item.rad, radLeft, baselineY, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)
        }

        is PlacedItem.ScriptsBox -> {
            drawPlacedItem(item.base, left, baselineY, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)
            if (item.sup != null) {
                drawPlacedItem(
                    item.sup,
                    left + item.scriptX,
                    baselineY - item.supBaselineShift,
                    textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets
                )
            }
            if (item.sub != null) {
                drawPlacedItem(
                    item.sub,
                    left + item.scriptX,
                    baselineY + item.subBaselineShift,
                    textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets
                )
            }
        }

        is PlacedItem.IntegralBox -> {
            val topY = baselineY - item.signAscent + item.fontPx * 0.08f
            val botY = baselineY + item.signDescent - item.fontPx * 0.08f
            val strokeW = max(1.9f, item.fontPx * 0.072f)

            when (item.style) {
                IntegralStyle.DOUBLE -> {
                    drawIntegralCurve(left + item.signWidth * 0.28f, topY, botY, item.fontPx * 0.22f, strokeW, textColor)
                    drawIntegralCurve(left + item.signWidth * 0.68f, topY, botY, item.fontPx * 0.22f, strokeW, textColor)
                }
                IntegralStyle.CONTOUR -> {
                    val cx = left + item.signWidth * 0.50f
                    drawIntegralCurve(cx, topY, botY, item.fontPx * 0.24f, strokeW, textColor)
                    drawCircle(
                        color = textColor,
                        radius = item.fontPx * 0.18f,
                        center = Offset(cx, (topY + botY) * 0.5f),
                        style = Stroke(width = strokeW * 0.85f)
                    )
                }
                else -> {
                    drawIntegralCurve(left + item.signWidth * 0.50f, topY, botY, item.fontPx * 0.24f, strokeW, textColor)
                }
            }

            if (item.upper != null) {
                val upBase = topY + item.upper.ascent * 0.72f
                drawPlacedItem(item.upper, left + item.limitsX, upBase, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)
            }
            if (item.lower != null) {
                val lowBase = botY - item.lower.descent * 0.25f
                drawPlacedItem(item.lower, left + item.limitsX, lowBase, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)
            }
            drawPlacedItem(item.integrand, left + item.bodyX, baselineY, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)
            if (item.diffD != null && item.diffVar != null) {
                drawPlacedItem(item.diffD, left + item.diffX, baselineY, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)
                drawPlacedItem(
                    item.diffVar,
                    left + item.diffX + item.diffD.width + item.fontPx * 0.03f,
                    baselineY,
                    textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets
                )
            }
        }

        is PlacedItem.BigOpBox -> {
            val axisY = baselineY - item.fontPx * 0.28f
            val symHalf = item.symbolSize * 0.48f
            val cx = left + item.stackWidth * 0.5f
            val symLeft = cx - symHalf
            val symRight = cx + symHalf
            val symTop = axisY - symHalf
            val symBot = axisY + symHalf
            val strokeW = max(1.8f, item.fontPx * 0.068f)

            when (item.op) {
                BigOpType.SUM -> {
                    val p = Path().apply {
                        moveTo(symRight, symTop + item.fontPx * 0.12f)
                        lineTo(symRight, symTop)
                        lineTo(symLeft, symTop)
                        lineTo(cx + item.fontPx * 0.06f, axisY)
                        lineTo(symLeft, symBot)
                        lineTo(symRight, symBot)
                        lineTo(symRight, symBot - item.fontPx * 0.12f)
                    }
                    drawPath(p, textColor, style = Stroke(strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                BigOpType.PROD -> {
                    drawLine(textColor, Offset(symLeft, symTop), Offset(symRight, symTop), strokeW, StrokeCap.Round)
                    drawLine(textColor, Offset(symLeft + symHalf * 0.35f, symTop), Offset(symLeft + symHalf * 0.35f, symBot), strokeW, StrokeCap.Round)
                    drawLine(textColor, Offset(symRight - symHalf * 0.35f, symTop), Offset(symRight - symHalf * 0.35f, symBot), strokeW, StrokeCap.Round)
                }
                BigOpType.UNION -> {
                    val p = Path().apply {
                        moveTo(symLeft + 2f, symTop)
                        lineTo(symLeft + 2f, axisY + symHalf * 0.2f)
                        cubicTo(symLeft + 2f, symBot, symRight - 2f, symBot, symRight - 2f, axisY + symHalf * 0.2f)
                        lineTo(symRight - 2f, symTop)
                    }
                    drawPath(p, textColor, style = Stroke(strokeW, cap = StrokeCap.Round))
                }
                BigOpType.INTERSECT -> {
                    val p = Path().apply {
                        moveTo(symLeft + 2f, symBot)
                        lineTo(symLeft + 2f, axisY - symHalf * 0.2f)
                        cubicTo(symLeft + 2f, symTop, symRight - 2f, symTop, symRight - 2f, axisY - symHalf * 0.2f)
                        lineTo(symRight - 2f, symBot)
                    }
                    drawPath(p, textColor, style = Stroke(strokeW, cap = StrokeCap.Round))
                }
            }

            val upX = left + (item.stackWidth - item.upper.width) * 0.5f
            val upBase = symTop - item.fontPx * 0.10f - item.upper.descent
            drawPlacedItem(item.upper, upX, upBase, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)

            val lowX = left + (item.stackWidth - item.lower.width) * 0.5f
            val lowBase = symBot + item.fontPx * 0.10f + item.lower.ascent
            drawPlacedItem(item.lower, lowX, lowBase, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)

            drawPlacedItem(item.body, left + item.bodyX, baselineY, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)
        }

        is PlacedItem.LimitBox -> {
            val limX = left + (item.stackWidth - item.limGlyph.width) * 0.5f
            drawPlacedItem(item.limGlyph, limX, baselineY, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)

            val subStartX = left + (item.stackWidth - item.subRowWidth) * 0.5f
            val subAsc = max(item.varBox.ascent, max(item.arrowGlyph.ascent, item.targetBox.ascent))
            val subBase = baselineY + item.limGlyph.descent + item.fontPx * 0.08f + subAsc
            val gap = item.fontPx * 0.06f

            drawPlacedItem(item.varBox, subStartX, subBase, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)
            val arrowX = subStartX + item.varBox.width + gap
            drawPlacedItem(item.arrowGlyph, arrowX, subBase, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)
            val targetX = arrowX + item.arrowGlyph.width + gap
            drawPlacedItem(item.targetBox, targetX, subBase, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)

            drawPlacedItem(item.body, left + item.bodyX, baselineY, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)
        }

        is PlacedItem.DelimitedBox -> {
            val top = baselineY - item.ascent + item.fontPx * 0.04f
            val bot = baselineY + item.descent - item.fontPx * 0.04f
            val strokeW = max(1.6f, item.fontPx * 0.06f)
            if (item.left.isNotEmpty()) {
                drawStretchyDelimiter(item.left, left, top, bot, item.leftW, isLeft = true, strokeW = strokeW, color = textColor)
            }
            drawPlacedItem(item.body, left + item.leftW, baselineY, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)
            if (item.right.isNotEmpty()) {
                drawStretchyDelimiter(item.right, left + item.leftW + item.body.width, top, bot, item.rightW, isLeft = false, strokeW = strokeW, color = textColor)
            }
        }

        is PlacedItem.FuncBox -> {
            drawPlacedItem(item.nameGlyph, left, baselineY, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)
            if (item.sub != null) {
                drawPlacedItem(
                    item.sub,
                    left + item.nameGlyph.width + item.fontPx * 0.02f,
                    baselineY + item.fontPx * 0.25f,
                    textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets
                )
            }
            drawPlacedItem(item.argDelimited, left + item.argX, baselineY, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)
        }

        is PlacedItem.MatrixBox -> {
            val top = baselineY - item.ascent + item.fontPx * 0.05f
            val bot = baselineY + item.descent - item.fontPx * 0.05f
            val strokeW = max(1.7f, item.fontPx * 0.062f)
            val leftSymbol = when (item.bracket) {
                MatrixBracket.PAREN, MatrixBracket.BINOM -> "("
                MatrixBracket.SQUARE -> "["
                MatrixBracket.PIPE -> "|"
                MatrixBracket.BRACE -> "{"
            }
            val rightSymbol = when (item.bracket) {
                MatrixBracket.PAREN, MatrixBracket.BINOM -> ")"
                MatrixBracket.SQUARE -> "]"
                MatrixBracket.PIPE -> "|"
                MatrixBracket.BRACE -> "}"
            }
            drawStretchyDelimiter(leftSymbol, left, top, bot, item.bracketWidth, isLeft = true, strokeW = strokeW, color = textColor)
            drawStretchyDelimiter(rightSymbol, left + item.width - item.bracketWidth, top, bot, item.bracketWidth, isLeft = false, strokeW = strokeW, color = textColor)

            var curY = top + item.fontPx * 0.06f
            for ((rIdx, row) in item.cells.withIndex()) {
                val rAsc = item.rowAscents[rIdx]
                val rDesc = item.rowDescents[rIdx]
                val rowBase = curY + rAsc
                var colX = left + item.bracketWidth
                for ((cIdx, cell) in row.withIndex()) {
                    val colW = item.colWidths[cIdx]
                    val cellX = colX + (colW - cell.width) * 0.5f
                    drawPlacedItem(cell, cellX, rowBase, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)
                    colX += colW + item.colGap
                }
                curY += rAsc + rDesc + item.rowGap
            }
        }

        is PlacedItem.CasesBox -> {
            val top = baselineY - item.ascent + item.fontPx * 0.05f
            val bot = baselineY + item.descent - item.fontPx * 0.05f
            val strokeW = max(1.7f, item.fontPx * 0.062f)
            drawStretchyDelimiter("{", left, top, bot, item.braceWidth, isLeft = true, strokeW = strokeW, color = textColor)

            var curY = top + item.fontPx * 0.06f
            val exprLeft = left + item.braceWidth + item.fontPx * 0.06f
            val condLeft = exprLeft + item.exprColWidth + item.colGap
            for ((rIdx, pair) in item.branches.withIndex()) {
                val rAsc = item.rowAscents[rIdx]
                val rDesc = item.rowDescents[rIdx]
                val rowBase = curY + rAsc
                drawPlacedItem(pair.first, exprLeft, rowBase, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)
                drawPlacedItem(pair.second, condLeft, rowBase, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)
                curY += rAsc + rDesc + item.rowGap
            }
        }

        is PlacedItem.AccentBox -> {
            val baseX = left + item.fontPx * 0.04f
            drawPlacedItem(item.base, baseX, baselineY, textColor, accentColor, cursor, cursorAlpha, interactive, hitTargets)
            val strokeW = max(1.6f, item.fontPx * 0.06f)
            val accY = baselineY - item.base.ascent - item.fontPx * 0.11f
            val x1 = baseX + item.fontPx * 0.03f
            val x2 = baseX + item.base.width - item.fontPx * 0.03f
            val midX = (x1 + x2) * 0.5f

            when (item.kind) {
                AccentKind.BAR -> {
                    drawLine(textColor, Offset(x1, accY), Offset(x2, accY), strokeW, StrokeCap.Round)
                }
                AccentKind.VEC -> {
                    drawLine(textColor, Offset(x1, accY), Offset(x2, accY), strokeW, StrokeCap.Round)
                    val head = item.fontPx * 0.14f
                    drawLine(textColor, Offset(x2 - head, accY - head * 0.7f), Offset(x2, accY), strokeW, StrokeCap.Round)
                    drawLine(textColor, Offset(x2 - head, accY + head * 0.7f), Offset(x2, accY), strokeW, StrokeCap.Round)
                }
                AccentKind.HAT -> {
                    val p = Path().apply {
                        moveTo(x1, accY + item.fontPx * 0.07f)
                        lineTo(midX, accY - item.fontPx * 0.08f)
                        lineTo(x2, accY + item.fontPx * 0.07f)
                    }
                    drawPath(p, textColor, style = Stroke(strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                AccentKind.TILDE -> {
                    val p = Path().apply {
                        moveTo(x1, accY)
                        cubicTo(
                            x1 + (x2 - x1) * 0.33f, accY - item.fontPx * 0.12f,
                            x1 + (x2 - x1) * 0.66f, accY + item.fontPx * 0.12f,
                            x2, accY
                        )
                    }
                    drawPath(p, textColor, style = Stroke(strokeW, cap = StrokeCap.Round))
                }
                AccentKind.DOT -> {
                    drawCircle(textColor, radius = strokeW * 1.15f, center = Offset(midX, accY))
                }
                AccentKind.DDOT -> {
                    val r = strokeW * 1.05f
                    val dx = max(strokeW * 1.7f, item.fontPx * 0.095f)
                    drawCircle(textColor, radius = r, center = Offset(midX - dx, accY))
                    drawCircle(textColor, radius = r, center = Offset(midX + dx, accY))
                }
                AccentKind.DDDOT -> {
                    val r = strokeW * 0.96f
                    val dx = max(strokeW * 2.3f, item.fontPx * 0.13f)
                    drawCircle(textColor, radius = r, center = Offset(midX - dx, accY))
                    drawCircle(textColor, radius = r, center = Offset(midX, accY))
                    drawCircle(textColor, radius = r, center = Offset(midX + dx, accY))
                }
            }
        }
    }
}

private fun DrawScope.drawPrecisionMathDots(
    symbol: String,
    left: Float,
    baselineY: Float,
    width: Float,
    fontPx: Float,
    color: Color
) {
    val r = max(1.4f, fontPx * 0.058f)
    val cx = left + width * 0.5f
    val axisY = baselineY - fontPx * 0.28f
    when (symbol) {
        "·" -> {
            drawCircle(color, radius = r * 1.15f, center = Offset(cx, axisY))
        }
        "⋯" -> {
            val step = fontPx * 0.26f
            drawCircle(color, radius = r, center = Offset(cx - step, axisY))
            drawCircle(color, radius = r, center = Offset(cx, axisY))
            drawCircle(color, radius = r, center = Offset(cx + step, axisY))
        }
        "…" -> {
            val step = fontPx * 0.26f
            val baseDotY = baselineY - r
            drawCircle(color, radius = r, center = Offset(cx - step, baseDotY))
            drawCircle(color, radius = r, center = Offset(cx, baseDotY))
            drawCircle(color, radius = r, center = Offset(cx + step, baseDotY))
        }
        "⋮" -> {
            val step = fontPx * 0.24f
            drawCircle(color, radius = r, center = Offset(cx, axisY - step))
            drawCircle(color, radius = r, center = Offset(cx, axisY))
            drawCircle(color, radius = r, center = Offset(cx, axisY + step))
        }
        "⋱" -> {
            val dx = fontPx * 0.24f
            val dy = fontPx * 0.22f
            drawCircle(color, radius = r, center = Offset(cx - dx, axisY - dy))
            drawCircle(color, radius = r, center = Offset(cx, axisY))
            drawCircle(color, radius = r, center = Offset(cx + dx, axisY + dy))
        }
        "⋰" -> {
            val dx = fontPx * 0.24f
            val dy = fontPx * 0.22f
            drawCircle(color, radius = r, center = Offset(cx - dx, axisY + dy))
            drawCircle(color, radius = r, center = Offset(cx, axisY))
            drawCircle(color, radius = r, center = Offset(cx + dx, axisY - dy))
        }
    }
}

/**
 * Draws crisp geometric mathematical arrows (\implies, \iff, \to, \longrightarrow, \mapsto, \rightleftharpoons)
 * completely independent of OEM system fonts.
 */
private fun DrawScope.drawPrecisionMathArrow(
    symbol: String,
    xStart: Float,
    xEnd: Float,
    axisY: Float,
    fontPx: Float,
    color: Color
) {
    val sw = max(1.6f, fontPx * 0.062f)
    val headLen = fontPx * 0.24f
    val headHalfH = fontPx * 0.20f
    val doubleGap = fontPx * 0.095f

    if (symbol == "⇌") {
        // Reversible chemical/biological equilibrium harpoons
        val topY = axisY - doubleGap
        val botY = axisY + doubleGap
        drawLine(color, Offset(xStart, topY), Offset(xEnd, topY), sw, StrokeCap.Round)
        drawLine(color, Offset(xEnd - headLen * 0.85f, topY - headHalfH * 0.85f), Offset(xEnd, topY), sw, StrokeCap.Round)
        drawLine(color, Offset(xStart, botY), Offset(xEnd, botY), sw, StrokeCap.Round)
        drawLine(color, Offset(xStart + headLen * 0.85f, botY + headHalfH * 0.85f), Offset(xStart, botY), sw, StrokeCap.Round)
        return
    }

    val isDouble = symbol in setOf("⇒", "⟹", "⇐", "⟸", "⇔", "⟺")
    val hasRightHead = symbol in setOf("⇒", "⟹", "⇔", "⟺", "→", "⟶", "↔", "⟷", "↦", "⟼")
    val hasLeftHead = symbol in setOf("⇐", "⟸", "⇔", "⟺", "←", "⟵", "↔", "⟷")
    val hasMapstoBar = symbol in setOf("↦", "⟼")

    val shaftLeft = if (hasLeftHead && isDouble) xStart + headLen * 0.45f else xStart
    val shaftRight = if (hasRightHead && isDouble) xEnd - headLen * 0.45f else xEnd

    if (isDouble) {
        drawLine(color, Offset(shaftLeft, axisY - doubleGap), Offset(shaftRight, axisY - doubleGap), sw, StrokeCap.Round)
        drawLine(color, Offset(shaftLeft, axisY + doubleGap), Offset(shaftRight, axisY + doubleGap), sw, StrokeCap.Round)
    } else {
        drawLine(color, Offset(xStart, axisY), Offset(xEnd, axisY), sw, StrokeCap.Round)
    }

    if (hasMapstoBar) {
        drawLine(color, Offset(xStart, axisY - headHalfH * 0.9f), Offset(xStart, axisY + headHalfH * 0.9f), sw, StrokeCap.Round)
    }

    if (hasRightHead) {
        val hH = if (isDouble) headHalfH * 1.15f else headHalfH
        val p = Path().apply {
            moveTo(xEnd - headLen, axisY - hH)
            lineTo(xEnd, axisY)
            lineTo(xEnd - headLen, axisY + hH)
        }
        drawPath(p, color, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

    if (hasLeftHead) {
        val hH = if (isDouble) headHalfH * 1.15f else headHalfH
        val p = Path().apply {
            moveTo(xStart + headLen, axisY - hH)
            lineTo(xStart, axisY)
            lineTo(xStart + headLen, axisY + hH)
        }
        drawPath(p, color, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private fun DrawScope.drawIntegralCurve(
    centerX: Float,
    topY: Float,
    botY: Float,
    hookRadius: Float,
    strokeWidth: Float,
    color: Color
) {
    val path = Path().apply {
        moveTo(centerX + hookRadius * 0.95f, topY + hookRadius * 0.55f)
        cubicTo(
            centerX + hookRadius * 0.95f, topY - hookRadius * 0.25f,
            centerX + hookRadius * 0.08f, topY - hookRadius * 0.20f,
            centerX + hookRadius * 0.06f, topY + (botY - topY) * 0.22f
        )
        lineTo(centerX - hookRadius * 0.06f, topY + (botY - topY) * 0.78f)
        cubicTo(
            centerX - hookRadius * 0.08f, botY + hookRadius * 0.20f,
            centerX - hookRadius * 0.95f, botY + hookRadius * 0.25f,
            centerX - hookRadius * 0.95f, botY - hookRadius * 0.55f
        )
    }
    drawPath(path, color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
}

private fun DrawScope.drawStretchyDelimiter(
    symbol: String,
    left: Float,
    top: Float,
    bottom: Float,
    width: Float,
    isLeft: Boolean,
    strokeW: Float,
    color: Color
) {
    val midY = (top + bottom) * 0.5f
    val xOuter = if (isLeft) left + width * 0.22f else left + width * 0.78f
    val xInner = if (isLeft) left + width * 0.85f else left + width * 0.15f
    val midX = (xOuter + xInner) * 0.5f

    when (symbol) {
        "(", ")" -> {
            val p = Path().apply {
                moveTo(xInner, top)
                cubicTo(xOuter, top + (bottom - top) * 0.22f, xOuter, bottom - (bottom - top) * 0.22f, xInner, bottom)
            }
            drawPath(p, color, style = Stroke(strokeW, cap = StrokeCap.Round))
        }
        "[", "]" -> {
            val p = Path().apply {
                moveTo(xInner, top)
                lineTo(xOuter, top)
                lineTo(xOuter, bottom)
                lineTo(xInner, bottom)
            }
            drawPath(p, color, style = Stroke(strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        "{", "}" -> {
            val tipX = if (isLeft) left + width * 0.10f else left + width * 0.90f
            val spineX = midX
            val curve = minOf(width * 0.45f, (bottom - top) * 0.12f)
            val p = Path().apply {
                moveTo(xInner, top)
                quadraticTo(spineX, top, spineX, top + curve)
                lineTo(spineX, midY - curve)
                quadraticTo(spineX, midY, tipX, midY)
                quadraticTo(spineX, midY, spineX, midY + curve)
                lineTo(spineX, bottom - curve)
                quadraticTo(spineX, bottom, xInner, bottom)
            }
            drawPath(p, color, style = Stroke(strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        "‖" -> {
            val d = width * 0.18f
            drawLine(color, Offset(midX - d, top), Offset(midX - d, bottom), strokeW, StrokeCap.Round)
            drawLine(color, Offset(midX + d, top), Offset(midX + d, bottom), strokeW, StrokeCap.Round)
        }
        else -> {
            drawLine(color, Offset(midX, top), Offset(midX, bottom), strokeW, StrokeCap.Round)
        }
    }
}
