package com.mistdream.mistnote.markdown

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.mistdream.mistnote.math.LatexCodec
import com.mistdream.mistnote.math.MathFormulaCanvas
import com.mistdream.mistnote.math.measureMathSlotMetrics
import com.mistdream.mistnote.ui.theme.horizontalEdgeFade

data class InlineMathMatch(
    val range: IntRange,
    val latex: String
)

private val inlineMathRegex = Regex("(?<!\\$)\\$([^$\\n]+)\\$(?!\\$)")

fun findInlineMathAtCursor(text: String, cursorIndex: Int): InlineMathMatch? {
    return inlineMathRegex.findAll(text).map { m ->
        InlineMathMatch(m.range, m.groupValues[1])
    }.firstOrNull { cursorIndex in it.range.first..(it.range.last + 1) }
}

/**
 * Memoized Typora Live-Preview VisualTransformation:
 * - Pre-compiles all 10 inline Regex patterns once at class load (zero per-frame Regex allocation).
 * - Caches styled [AnnotatedString] results in a thread-safe [LruCache] keyed by raw line text so
 *   switching focus between lines reuses pre-styled spans with ZERO redundant regex matching!
 */
class TyporaLiveVisualTransformation(
    private val markerColor: Color,
    private val codeBgColor: Color,
    private val codeTextColor: Color,
    private val highlightBgColor: Color,
    private val highlightTextColor: Color,
    private val linkColor: Color,
    private val mathColor: Color,
    private val mathBgColor: Color
) : VisualTransformation {

    private val styledCache = object {
        private val map = LinkedHashMap<String, AnnotatedString>(128, 0.75f, true)
        @Synchronized
        fun get(key: String): AnnotatedString? = map[key]
        @Synchronized
        fun put(key: String, value: AnnotatedString) {
            map[key] = value
            if (map.size > 128) {
                val oldest = map.entries.iterator().next().key
                map.remove(oldest)
            }
        }
    }

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val cached = styledCache.get(raw)
        if (cached != null) return TransformedText(cached, OffsetMapping.Identity)

        val styled = buildAnnotatedString {
            append(raw)

            fun dimRange(start: Int, endExclusive: Int) {
                if (start < endExclusive) {
                    addStyle(SpanStyle(color = markerColor), start, endExclusive)
                }
            }

            boldRegex.findAll(raw).forEach { m ->
                dimRange(m.range.first, m.range.first + 2)
                addStyle(SpanStyle(fontWeight = FontWeight.Bold), m.range.first + 2, m.range.last - 1)
                dimRange(m.range.last - 1, m.range.last + 1)
            }

            italicRegex.findAll(raw).forEach { m ->
                dimRange(m.range.first, m.range.first + 1)
                addStyle(SpanStyle(fontStyle = FontStyle.Italic), m.range.first + 1, m.range.last)
                dimRange(m.range.last, m.range.last + 1)
            }

            strikeRegex.findAll(raw).forEach { m ->
                dimRange(m.range.first, m.range.first + 2)
                addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), m.range.first + 2, m.range.last - 1)
                dimRange(m.range.last - 1, m.range.last + 1)
            }

            underlineRegex.findAll(raw).forEach { m ->
                dimRange(m.range.first, m.range.first + 3)
                addStyle(SpanStyle(textDecoration = TextDecoration.Underline), m.range.first + 3, m.range.last - 3)
                dimRange(m.range.last - 3, m.range.last + 1)
            }

            highlightRegex.findAll(raw).forEach { m ->
                dimRange(m.range.first, m.range.first + 2)
                addStyle(
                    SpanStyle(background = highlightBgColor, color = highlightTextColor),
                    m.range.first + 2,
                    m.range.last - 1
                )
                dimRange(m.range.last - 1, m.range.last + 1)
            }

            superscriptRegex.findAll(raw).forEach { m ->
                dimRange(m.range.first, m.range.first + 1)
                addStyle(SpanStyle(baselineShift = BaselineShift.Superscript), m.range.first + 1, m.range.last)
                dimRange(m.range.last, m.range.last + 1)
            }

            subscriptRegex.findAll(raw).forEach { m ->
                dimRange(m.range.first, m.range.first + 1)
                addStyle(SpanStyle(baselineShift = BaselineShift.Subscript), m.range.first + 1, m.range.last)
                dimRange(m.range.last, m.range.last + 1)
            }

            codeRegex.findAll(raw).forEach { m ->
                dimRange(m.range.first, m.range.first + 1)
                addStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBgColor,
                        color = codeTextColor
                    ),
                    m.range.first + 1,
                    m.range.last
                )
                dimRange(m.range.last, m.range.last + 1)
            }

            linkRegex.findAll(raw).forEach { m ->
                val textGroup = m.groups[1]!!
                dimRange(m.range.first, textGroup.range.first)
                addStyle(
                    SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
                    textGroup.range.first,
                    textGroup.range.last + 1
                )
                dimRange(textGroup.range.last + 1, m.range.last + 1)
            }

            inlineMathRegex.findAll(raw).forEach { m ->
                dimRange(m.range.first, m.range.first + 1)
                addStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic,
                        color = mathColor,
                        background = mathBgColor
                    ),
                    m.range.first + 1,
                    m.range.last
                )
                dimRange(m.range.last, m.range.last + 1)
            }
        }
        styledCache.put(raw, styled)
        return TransformedText(styled, OffsetMapping.Identity)
    }

    private companion object {
        val boldRegex = Regex("\\*\\*([^*\\n]+)\\*\\*")
        val italicRegex = Regex("(?<!\\*)\\*([^*\\n]+)\\*(?!\\*)")
        val strikeRegex = Regex("~~([^~\\n]+)~~")
        val underlineRegex = Regex("<u>([^<\\n]+)</u>")
        val highlightRegex = Regex("==([^=\\n]+)==")
        val superscriptRegex = Regex("(?<!\\[)\\^([^^\\]\\n]+)\\^")
        val subscriptRegex = Regex("(?<!~)~([^~\\n]+)~(?!~)")
        val codeRegex = Regex("`([^`\\n]+)`")
        val linkRegex = Regex("\\[([^]\\n]+)]\\(([^)\\n]+)\\)")
    }
}

internal sealed interface InlineToken {
    val rawStart: Int
    val rawEndExclusive: Int

    data class Plain(val text: String, override val rawStart: Int, override val rawEndExclusive: Int) : InlineToken
    data class Bold(val text: String, val contentRawStart: Int, override val rawStart: Int, override val rawEndExclusive: Int) : InlineToken
    data class Italic(val text: String, val contentRawStart: Int, override val rawStart: Int, override val rawEndExclusive: Int) : InlineToken
    data class Strike(val text: String, val contentRawStart: Int, override val rawStart: Int, override val rawEndExclusive: Int) : InlineToken
    data class Underline(val text: String, val contentRawStart: Int, override val rawStart: Int, override val rawEndExclusive: Int) : InlineToken
    data class Highlight(val text: String, val contentRawStart: Int, override val rawStart: Int, override val rawEndExclusive: Int) : InlineToken
    data class Superscript(val text: String, val contentRawStart: Int, override val rawStart: Int, override val rawEndExclusive: Int) : InlineToken
    data class Subscript(val text: String, val contentRawStart: Int, override val rawStart: Int, override val rawEndExclusive: Int) : InlineToken
    data class Code(val text: String, val contentRawStart: Int, override val rawStart: Int, override val rawEndExclusive: Int) : InlineToken
    data class Link(val label: String, val url: String, val labelRawStart: Int, override val rawStart: Int, override val rawEndExclusive: Int) : InlineToken
    data class FootnoteRef(val label: String, override val rawStart: Int, override val rawEndExclusive: Int) : InlineToken
    data class Math(val latex: String, val rawRange: IntRange) : InlineToken {
        override val rawStart: Int get() = rawRange.first
        override val rawEndExclusive: Int get() = rawRange.last + 1
    }
}

private val combinedInlineRegex = Regex(
    "(?<!\\$)\\$([^$\\n]+)\\$(?!\\$)" +        // 1: Math $...$
        "|`([^`\\n]+)`" +                       // 2: Code `...`
        "|\\*\\*([^*\\n]+)\\*\\*" +             // 3: Bold **...**
        "|~~([^~\\n]+)~~" +                     // 4: Strike ~~...~~
        "|<u>([^<\\n]+)</u>" +                  // 5: Underline <u>...</u>
        "|==([^=\\n]+)==" +                     // 6: Highlight ==...==
        "|\\[\\^([^]\\n]+)]" +                  // 7: Footnote [^1]
        "|\\[([^]\\n]+)]\\(([^)\\n]+)\\)" +     // 8,9: Link [label](url)
        "|(?<!\\[)\\^([^^\\]\\n]+)\\^" +        // 10: Superscript ^...^
        "|(?<!~)~([^~\\n]+)~(?!~)" +            // 11: Subscript ~...~
        "|(?<!\\*)\\*([^*\\n]+)\\*(?!\\*)"      // 12: Italic *...*
)

// Thread-safe LRU cache for tokenized inline Markdown lines (eliminates repeated regex work on focus switch)
private val inlineTokenCache = object {
    private val map = LinkedHashMap<String, List<InlineToken>>(256, 0.75f, true)
    @Synchronized
    fun get(key: String): List<InlineToken>? = map[key]
    @Synchronized
    fun put(key: String, value: List<InlineToken>) {
        map[key] = value
        if (map.size > 256) {
            val oldest = map.entries.iterator().next().key
            map.remove(oldest)
        }
    }
}

internal fun tokenizeInline(raw: String): List<InlineToken> {
    if (raw.isEmpty()) return emptyList()
    inlineTokenCache.get(raw)?.let { return it }

    val tokens = mutableListOf<InlineToken>()
    var lastIdx = 0
    for (m in combinedInlineRegex.findAll(raw)) {
        if (m.range.first > lastIdx) {
            tokens.add(InlineToken.Plain(raw.substring(lastIdx, m.range.first), lastIdx, m.range.first))
        }
        val rStart = m.range.first
        val rEndExcl = m.range.last + 1
        when {
            m.groups[1] != null -> tokens.add(InlineToken.Math(m.groupValues[1], m.range))
            m.groups[2] != null -> tokens.add(InlineToken.Code(m.groupValues[2], m.groups[2]!!.range.first, rStart, rEndExcl))
            m.groups[3] != null -> tokens.add(InlineToken.Bold(m.groupValues[3], m.groups[3]!!.range.first, rStart, rEndExcl))
            m.groups[4] != null -> tokens.add(InlineToken.Strike(m.groupValues[4], m.groups[4]!!.range.first, rStart, rEndExcl))
            m.groups[5] != null -> tokens.add(InlineToken.Underline(m.groupValues[5], m.groups[5]!!.range.first, rStart, rEndExcl))
            m.groups[6] != null -> tokens.add(InlineToken.Highlight(m.groupValues[6], m.groups[6]!!.range.first, rStart, rEndExcl))
            m.groups[7] != null -> tokens.add(InlineToken.FootnoteRef(m.groupValues[7], rStart, rEndExcl))
            m.groups[8] != null -> tokens.add(
                InlineToken.Link(m.groupValues[8], m.groupValues[9], m.groups[8]!!.range.first, rStart, rEndExcl)
            )
            m.groups[10] != null -> tokens.add(InlineToken.Superscript(m.groupValues[10], m.groups[10]!!.range.first, rStart, rEndExcl))
            m.groups[11] != null -> tokens.add(InlineToken.Subscript(m.groupValues[11], m.groups[11]!!.range.first, rStart, rEndExcl))
            m.groups[12] != null -> tokens.add(InlineToken.Italic(m.groupValues[12], m.groups[12]!!.range.first, rStart, rEndExcl))
        }
        lastIdx = rEndExcl
    }
    if (lastIdx < raw.length) {
        tokens.add(InlineToken.Plain(raw.substring(lastIdx), lastIdx, raw.length))
    }
    inlineTokenCache.put(raw, tokens)
    return tokens
}

/**
 * Builds an exact index map from every rendered [AnnotatedString] character offset `0..renderedLen`
 * to its corresponding raw Markdown source index, compensating for hidden inline markers (`**`, `*`,
 * `` ` ``, `~~`, `==`, `<u></u>`, `[label](url)`, `$math$`) as well as any optional hidden block prefix.
 */
internal fun buildRenderedToRawOffsetMap(
    tokens: List<InlineToken>,
    hiddenBlockPrefixLen: Int = 0
): IntArray {
    if (tokens.isEmpty()) return intArrayOf(hiddenBlockPrefixLen)
    val out = ArrayList<Int>(64)
    for (token in tokens) {
        when (token) {
            is InlineToken.Plain -> {
                for (i in token.text.indices) out.add(hiddenBlockPrefixLen + token.rawStart + i)
            }
            is InlineToken.Bold -> {
                for (i in token.text.indices) out.add(hiddenBlockPrefixLen + token.contentRawStart + i)
            }
            is InlineToken.Italic -> {
                for (i in token.text.indices) out.add(hiddenBlockPrefixLen + token.contentRawStart + i)
            }
            is InlineToken.Strike -> {
                for (i in token.text.indices) out.add(hiddenBlockPrefixLen + token.contentRawStart + i)
            }
            is InlineToken.Underline -> {
                for (i in token.text.indices) out.add(hiddenBlockPrefixLen + token.contentRawStart + i)
            }
            is InlineToken.Superscript -> {
                for (i in token.text.indices) out.add(hiddenBlockPrefixLen + token.contentRawStart + i)
            }
            is InlineToken.Subscript -> {
                for (i in token.text.indices) out.add(hiddenBlockPrefixLen + token.contentRawStart + i)
            }
            is InlineToken.Highlight -> {
                // Rendered as " ${token.text} "
                out.add(hiddenBlockPrefixLen + token.contentRawStart)
                for (i in token.text.indices) out.add(hiddenBlockPrefixLen + token.contentRawStart + i)
                out.add(hiddenBlockPrefixLen + token.contentRawStart + token.text.length)
            }
            is InlineToken.Code -> {
                // Rendered as " ${token.text} "
                out.add(hiddenBlockPrefixLen + token.contentRawStart)
                for (i in token.text.indices) out.add(hiddenBlockPrefixLen + token.contentRawStart + i)
                out.add(hiddenBlockPrefixLen + token.contentRawStart + token.text.length)
            }
            is InlineToken.Link -> {
                for (i in token.label.indices) out.add(hiddenBlockPrefixLen + token.labelRawStart + i)
            }
            is InlineToken.FootnoteRef -> {
                // Rendered as "[${token.label}]"
                val renderedLen = token.label.length + 2
                for (i in 0 until renderedLen) {
                    val mapped = (token.rawStart + i).coerceAtMost(token.rawEndExclusive)
                    out.add(hiddenBlockPrefixLen + mapped)
                }
            }
            is InlineToken.Math -> {
                // appendInlineContent("math_inline_$idx", token.latex) inserts token.latex.length chars
                val altLen = token.latex.length.coerceAtLeast(1)
                for (i in 0 until altLen) {
                    val mapped = (token.rawRange.first + 1 + i).coerceAtMost(token.rawEndExclusive)
                    out.add(hiddenBlockPrefixLen + mapped)
                }
            }
        }
    }
    // End-of-segment sentinel offset -> maps to rawEndExclusive of last token
    out.add(hiddenBlockPrefixLen + tokens.last().rawEndExclusive)
    return IntArray(out.size) { out[it] }
}

/**
 * Pure helper exposed for unit testing rendered-offset -> raw-source-offset cursor mapping.
 */
fun mapRenderedOffsetToRawCursor(
    rawMarkdown: String,
    renderedOffset: Int,
    hiddenBlockPrefixLen: Int = 0
): Int {
    val tokens = tokenizeInline(rawMarkdown)
    val map = buildRenderedToRawOffsetMap(tokens, hiddenBlockPrefixLen)
    if (map.isEmpty()) return hiddenBlockPrefixLen
    return map[renderedOffset.coerceIn(0, map.lastIndex)]
}

/**
 * Pure Typora WYSIWYG paragraph renderer:
 * - Supports Read-Only mode (single tap opens links only; Double-Tap or Long-Press enters Edit mode).
 * - In Edit mode (unfocused line), single-tap computes the exact tapped character offset via
 *   [TextLayoutResult.getOffsetForPosition] + [buildRenderedToRawOffsetMap] and passes it to
 *   [onFocusBlock] with ZERO double-tap timeout delay!
 * - Automatically renders wide inline formulas in a horizontally scrollable Edge-Fade strip.
 */
@Composable
fun RenderedInlineMarkdownText(
    markdown: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    allowSingleTapFocus: Boolean = true,
    onFocusBlock: (cursorIndex: Int) -> Unit = {},
    onDoubleTapBlock: (() -> Unit)? = null,
    onLongPressBlock: (() -> Unit)? = null,
    onEditInlineMath: ((IntRange, String) -> Unit)? = null
) {
    if (markdown.isEmpty() && placeholder.isNotEmpty()) {
        Text(
            text = placeholder,
            style = style.copy(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)),
            modifier = modifier.pointerInput(allowSingleTapFocus, onDoubleTapBlock, onLongPressBlock) {
                detectTapGestures(
                    onDoubleTap = if (onDoubleTapBlock != null) { _ -> onDoubleTapBlock() } else null,
                    onLongPress = if (onLongPressBlock != null) { _ -> onLongPressBlock() } else null,
                    onTap = { if (allowSingleTapFocus) onFocusBlock(0) }
                )
            }
        )
        return
    }

    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val tokens = remember(markdown) { tokenizeInline(markdown) }
    val mathFontSize = style.fontSize * 1.04f
    val mathFontPx = with(density) { mathFontSize.toPx() }
    val densityScale = density.density * density.fontScale

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val maxContainerWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(180f)

        val hasOverflowingMath = remember(tokens, mathFontPx, maxContainerWidthPx, densityScale) {
            tokens.any { tk ->
                tk is InlineToken.Math &&
                    measureMathSlotMetrics(LatexCodec.parseLatex(tk.latex), measurer, mathFontPx, densityScale).widthPx > maxContainerWidthPx * 0.88f
            }
        }

        if (hasOverflowingMath) {
            Column(modifier = Modifier.fillMaxWidth()) {
                val textBuffer = mutableListOf<InlineToken>()
                @Composable
                fun FlushTextBuffer() {
                    if (textBuffer.isNotEmpty()) {
                        val copy = textBuffer.toList()
                        textBuffer.clear()
                        StandardInlineSegment(
                            tokens = copy,
                            style = style,
                            mathFontSize = mathFontSize,
                            mathFontPx = mathFontPx,
                            densityScale = densityScale,
                            allowSingleTapFocus = allowSingleTapFocus,
                            onFocusBlock = onFocusBlock,
                            onDoubleTapBlock = onDoubleTapBlock,
                            onLongPressBlock = onLongPressBlock,
                            onEditInlineMath = onEditInlineMath
                        )
                    }
                }

                for (tk in tokens) {
                    if (tk is InlineToken.Math) {
                        val slot = LatexCodec.parseLatex(tk.latex)
                        val m = measureMathSlotMetrics(slot, measurer, mathFontPx, densityScale)
                        if (m.widthPx > maxContainerWidthPx * 0.88f) {
                            FlushTextBuffer()
                            val hScroll = rememberScrollState()
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .horizontalEdgeFade(hScroll, fadeWidth = 22.dp)
                                    .horizontalScroll(hScroll)
                                    .pointerInput(allowSingleTapFocus, onDoubleTapBlock, onLongPressBlock, tk.latex) {
                                        detectTapGestures(
                                            onDoubleTap = if (onDoubleTapBlock != null) { _ -> onDoubleTapBlock() } else null,
                                            onLongPress = if (onLongPressBlock != null) { _ -> onLongPressBlock() } else null,
                                            onTap = {
                                                if (allowSingleTapFocus && onEditInlineMath != null) {
                                                    onEditInlineMath(tk.rawRange, tk.latex)
                                                } else if (allowSingleTapFocus) {
                                                    onFocusBlock(tk.rawEndExclusive)
                                                }
                                            }
                                        )
                                    }
                            ) {
                                MathFormulaCanvas(
                                    slot = slot,
                                    fontSize = mathFontSize,
                                    textColor = MaterialTheme.colorScheme.onSurface,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    interactive = false
                                )
                            }
                            continue
                        }
                    }
                    textBuffer.add(tk)
                }
                FlushTextBuffer()
            }
        } else {
            StandardInlineSegment(
                tokens = tokens,
                style = style,
                mathFontSize = mathFontSize,
                mathFontPx = mathFontPx,
                densityScale = densityScale,
                allowSingleTapFocus = allowSingleTapFocus,
                onFocusBlock = onFocusBlock,
                onDoubleTapBlock = onDoubleTapBlock,
                onLongPressBlock = onLongPressBlock,
                onEditInlineMath = onEditInlineMath
            )
        }
    }
}

/**
 * Lightweight intrinsic-measurement-safe inline Markdown renderer for table cells (no BoxWithConstraints).
 */
@Composable
fun RenderedInlineMarkdownCellText(
    markdown: String,
    style: TextStyle,
    modifier: Modifier = Modifier
) {
    val tokens = remember(markdown) { tokenizeInline(markdown) }
    val density = LocalDensity.current
    val mathFontSize = style.fontSize * 1.02f
    val mathFontPx = with(density) { mathFontSize.toPx() }
    val densityScale = density.density * density.fontScale
    val colorScheme = MaterialTheme.colorScheme

    val inlineContentMap = rememberInlineMathContentMap(
        tokens = tokens,
        mathFontSize = mathFontSize,
        mathFontPx = mathFontPx,
        densityScale = densityScale,
        allowSingleTapFocus = false,
        onFocusBlock = {},
        onDoubleTapBlock = null,
        onLongPressBlock = null,
        onEditInlineMath = null
    )
    val annotated = rememberInlineAnnotatedString(tokens = tokens, style = style, colorScheme = colorScheme)

    Text(
        text = annotated,
        style = style,
        inlineContent = inlineContentMap,
        modifier = modifier
    )
}

@Composable
private fun rememberInlineMathContentMap(
    tokens: List<InlineToken>,
    mathFontSize: androidx.compose.ui.unit.TextUnit,
    mathFontPx: Float,
    densityScale: Float,
    allowSingleTapFocus: Boolean,
    onFocusBlock: (cursorIndex: Int) -> Unit,
    onDoubleTapBlock: (() -> Unit)?,
    onLongPressBlock: (() -> Unit)?,
    onEditInlineMath: ((IntRange, String) -> Unit)?
): Map<String, InlineTextContent> {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val colorScheme = MaterialTheme.colorScheme
    return remember(tokens, mathFontPx, colorScheme.onSurface, colorScheme.primary, allowSingleTapFocus) {
        val map = mutableMapOf<String, InlineTextContent>()
        tokens.forEachIndexed { idx, token ->
            if (token is InlineToken.Math) {
                val id = "math_inline_$idx"
                val slot = LatexCodec.parseLatex(token.latex)
                val metrics = measureMathSlotMetrics(slot, measurer, mathFontPx, densityScale)
                val widthSp = with(density) { metrics.widthPx.toSp() }
                val heightSp = with(density) { metrics.heightPx.toSp() }
                map[id] = InlineTextContent(
                    placeholder = Placeholder(
                        width = widthSp,
                        height = heightSp,
                        placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                    )
                ) {
                    val tapMod = if (allowSingleTapFocus || onDoubleTapBlock != null || onLongPressBlock != null) {
                        Modifier.pointerInput(allowSingleTapFocus, onDoubleTapBlock, onLongPressBlock) {
                            detectTapGestures(
                                onDoubleTap = if (onDoubleTapBlock != null) { _ -> onDoubleTapBlock() } else null,
                                onLongPress = if (onLongPressBlock != null) { _ -> onLongPressBlock() } else null,
                                onTap = {
                                    if (allowSingleTapFocus && onEditInlineMath != null) {
                                        onEditInlineMath(token.rawRange, token.latex)
                                    } else if (allowSingleTapFocus) {
                                        onFocusBlock(token.rawEndExclusive)
                                    }
                                }
                            )
                        }
                    } else {
                        Modifier
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(tapMod),
                        contentAlignment = Alignment.Center
                    ) {
                        MathFormulaCanvas(
                            slot = slot,
                            fontSize = mathFontSize,
                            textColor = colorScheme.onSurface,
                            accentColor = colorScheme.primary,
                            interactive = false
                        )
                    }
                }
            }
        }
        map
    }
}

@Composable
private fun rememberInlineAnnotatedString(
    tokens: List<InlineToken>,
    style: TextStyle,
    colorScheme: androidx.compose.material3.ColorScheme
): AnnotatedString {
    val highlightBg = colorScheme.tertiaryContainer
    val highlightFg = colorScheme.onTertiaryContainer
    return remember(tokens, style.fontSize, colorScheme, highlightBg, highlightFg) {
        buildAnnotatedString {
            tokens.forEachIndexed { idx, token ->
                when (token) {
                    is InlineToken.Plain -> append(token.text)
                    is InlineToken.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(token.text) }
                    is InlineToken.Italic -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(token.text) }
                    is InlineToken.Strike -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = colorScheme.onSurfaceVariant)) { append(token.text) }
                    is InlineToken.Underline -> withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) { append(token.text) }
                    is InlineToken.Highlight -> withStyle(SpanStyle(background = highlightBg, color = highlightFg)) { append(" ${token.text} ") }
                    is InlineToken.Superscript -> withStyle(SpanStyle(fontSize = style.fontSize * 0.75f, baselineShift = BaselineShift.Superscript)) { append(token.text) }
                    is InlineToken.Subscript -> withStyle(SpanStyle(fontSize = style.fontSize * 0.75f, baselineShift = BaselineShift.Subscript)) { append(token.text) }
                    is InlineToken.Code -> withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = colorScheme.surfaceContainerHighest,
                            color = colorScheme.primary,
                            fontSize = style.fontSize * 0.90f
                        )
                    ) { append(" ${token.text} ") }
                    is InlineToken.FootnoteRef -> withStyle(
                        SpanStyle(
                            color = colorScheme.primary,
                            fontSize = style.fontSize * 0.75f,
                            baselineShift = BaselineShift.Superscript,
                            fontWeight = FontWeight.SemiBold
                        )
                    ) { append("[${token.label}]") }
                    is InlineToken.Link -> {
                        pushStringAnnotation(tag = "URL", annotation = token.url)
                        withStyle(SpanStyle(color = colorScheme.primary, textDecoration = TextDecoration.Underline, fontWeight = FontWeight.Medium)) {
                            append(token.label)
                        }
                        pop()
                    }
                    is InlineToken.Math -> appendInlineContent("math_inline_$idx", token.latex)
                }
            }
        }
    }
}

@Composable
private fun StandardInlineSegment(
    tokens: List<InlineToken>,
    style: TextStyle,
    mathFontSize: androidx.compose.ui.unit.TextUnit,
    mathFontPx: Float,
    densityScale: Float,
    allowSingleTapFocus: Boolean,
    onFocusBlock: (cursorIndex: Int) -> Unit,
    onDoubleTapBlock: (() -> Unit)?,
    onLongPressBlock: (() -> Unit)?,
    onEditInlineMath: ((IntRange, String) -> Unit)?
) {
    val uriHandler = LocalUriHandler.current
    val colorScheme = MaterialTheme.colorScheme

    val inlineContentMap = rememberInlineMathContentMap(
        tokens = tokens,
        mathFontSize = mathFontSize,
        mathFontPx = mathFontPx,
        densityScale = densityScale,
        allowSingleTapFocus = allowSingleTapFocus,
        onFocusBlock = onFocusBlock,
        onDoubleTapBlock = onDoubleTapBlock,
        onLongPressBlock = onLongPressBlock,
        onEditInlineMath = onEditInlineMath
    )

    val renderedToRawMap = remember(tokens) { buildRenderedToRawOffsetMap(tokens) }
    val annotated = rememberInlineAnnotatedString(tokens = tokens, style = style, colorScheme = colorScheme)

    val layoutResult = remember { mutableStateOf<TextLayoutResult?>(null) }

    Text(
        text = annotated,
        style = style,
        inlineContent = inlineContentMap,
        onTextLayout = { layoutResult.value = it },
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(annotated, renderedToRawMap, allowSingleTapFocus, onDoubleTapBlock, onLongPressBlock) {
                // Passing null for onDoubleTap when not in Read-Only mode eliminates the 300ms double-tap delay,
                // making cross-line cursor placement instant on single tap!
                detectTapGestures(
                    onDoubleTap = if (onDoubleTapBlock != null) { _ -> onDoubleTapBlock() } else null,
                    onLongPress = if (onLongPressBlock != null) { _ -> onLongPressBlock() } else null,
                    onTap = { pos ->
                        val layout = layoutResult.value
                        val mappedRawCursor = if (layout != null) {
                            val renderedOffset = layout.getOffsetForPosition(pos)
                            val urlAnn = annotated.getStringAnnotations("URL", renderedOffset, renderedOffset).firstOrNull()
                            if (urlAnn != null) {
                                try {
                                    uriHandler.openUri(urlAnn.item)
                                } catch (_: Exception) {
                                    if (allowSingleTapFocus) {
                                        val idx = renderedToRawMap[renderedOffset.coerceIn(0, renderedToRawMap.lastIndex)]
                                        onFocusBlock(idx)
                                    }
                                }
                                return@detectTapGestures
                            }
                            renderedToRawMap[renderedOffset.coerceIn(0, renderedToRawMap.lastIndex)]
                        } else {
                            renderedToRawMap.lastOrNull() ?: 0
                        }
                        if (allowSingleTapFocus) onFocusBlock(mappedRawCursor)
                    }
                )
            }
    )
}

fun Color.luminanceApprox(): Float =
    0.299f * red + 0.587f * green + 0.114f * blue
