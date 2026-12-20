package com.mistdream.mistnote.markdown

data class CrossBlockSelection(
    val selectedIndices: Set<Int>,
    val dragAnchorIndex: Int? = null,
    val dragFocusIndex: Int? = null
) {
    constructor(anchorIndex: Int, focusIndex: Int) : this(
        selectedIndices = (minOf(anchorIndex, focusIndex)..maxOf(anchorIndex, focusIndex)).toSet(),
        dragAnchorIndex = anchorIndex,
        dragFocusIndex = focusIndex
    )

    val sortedIndices: List<Int> get() = selectedIndices.sorted()
    val startIndex: Int get() = selectedIndices.minOrNull() ?: 0
    val endIndex: Int get() = selectedIndices.maxOrNull() ?: 0
    val includesTitle: Boolean get() = CrossBlockSelectionHelper.TITLE_INDEX in selectedIndices
    val blockCount: Int get() = selectedIndices.size
    val isEmpty: Boolean get() = selectedIndices.isEmpty()

    operator fun contains(index: Int): Boolean = index in selectedIndices

    fun selectedBodyIndices(bodyBlockCount: Int): List<Int> {
        if (bodyBlockCount <= 0) return emptyList()
        return selectedIndices.filter { it in 0 until bodyBlockCount }.sorted()
    }

    fun isContiguousBodySelection(bodyBlockCount: Int): Boolean {
        val body = selectedBodyIndices(bodyBlockCount)
        if (body.isEmpty()) return false
        return body.last() - body.first() + 1 == body.size
    }

    fun bodyBlockRangeOrNull(bodyBlockCount: Int): IntRange? {
        val body = selectedBodyIndices(bodyBlockCount)
        if (body.isEmpty()) return null
        return body.first()..body.last()
    }
}

data class VisibleListItemBounds(
    val index: Int,
    val offsetPx: Int,
    val sizePx: Int
)

data class DeletedContentResult(
    val newTitle: String?,
    val remainingBlocks: List<EditorBlock>
)

data class ReorderedBlocksResult(
    val blocks: List<EditorBlock>,
    val newSelection: CrossBlockSelection,
    val moved: Boolean
)

object CrossBlockSelectionHelper {

    /**
     * Sentinel index representing the document Title (rendered inside LazyColumn item index 0).
     * Body blocks use indices 0..blocks.lastIndex (LazyColumn item indices 1..blocks.size).
     */
    const val TITLE_INDEX = -1

    /**
     * Maps a pointer Y coordinate to either [TITLE_INDEX], a body block index in `0 until bodyBlockCount`,
     * or `null`. Subtracts [beforeContentPaddingPx] from [pointerYInContainer] because Compose
     * `LazyListItemInfo.offset` is relative to content start after top `contentPadding`.
     */
    fun resolveBlockSelectionTargetAtY(
        pointerYInContainer: Float,
        pointerYInWindow: Float,
        beforeContentPaddingPx: Int,
        visibleItems: List<VisibleListItemBounds>,
        bodyBlockCount: Int,
        hasTitle: Boolean,
        titleTopInWindow: Float,
        titleBottomInWindow: Float,
        clampToNearest: Boolean
    ): Int? {
        if (visibleItems.isEmpty() || (!hasTitle && bodyBlockCount <= 0)) return null
        val yInList = pointerYInContainer - beforeContentPaddingPx.toFloat()

        val exactItem = visibleItems.firstOrNull { item ->
            val top = item.offsetPx.toFloat()
            val bot = (item.offsetPx + item.sizePx).toFloat()
            yInList in top..bot
        }
        val hasValidTitleBounds = hasTitle && titleBottomInWindow > titleTopInWindow
        if (hasValidTitleBounds &&
            pointerYInWindow in titleTopInWindow..titleBottomInWindow &&
            (exactItem == null || exactItem.index == 0)
        ) {
            return TITLE_INDEX
        }

        if (exactItem != null) {
            when {
                exactItem.index == 0 -> {
                    if (!clampToNearest) {
                        return if (hasValidTitleBounds && pointerYInWindow in titleTopInWindow..titleBottomInWindow) {
                            TITLE_INDEX
                        } else {
                            null
                        }
                    }
                    // During active drag over header item: select Title if present, unless user is strictly in empty metadata/no-title state
                    return if (hasTitle && (!hasValidTitleBounds || pointerYInWindow >= titleTopInWindow || bodyBlockCount == 0)) {
                        TITLE_INDEX
                    } else if (hasTitle) {
                        TITLE_INDEX
                    } else if (bodyBlockCount > 0) {
                        0
                    } else {
                        null
                    }
                }
                exactItem.index in 1..bodyBlockCount -> {
                    return (exactItem.index - 1).coerceIn(0, bodyBlockCount - 1)
                }
                !clampToNearest -> {
                    // Blank trailing zone below all blocks should not start a selection on long-press
                    return null
                }
            }
        }

        if (!clampToNearest) return null

        val firstSelectable = visibleItems.firstOrNull { item ->
            (item.index == 0 && hasTitle) || item.index in 1..bodyBlockCount
        }
        val lastSelectableBody = visibleItems.lastOrNull { item ->
            item.index in 1..bodyBlockCount
        }

        return when {
            firstSelectable != null && yInList < firstSelectable.offsetPx.toFloat() -> {
                if (firstSelectable.index == 0) {
                    TITLE_INDEX
                } else {
                    (firstSelectable.index - 1).coerceIn(0, bodyBlockCount - 1)
                }
            }
            lastSelectableBody != null -> {
                (lastSelectableBody.index - 1).coerceIn(0, bodyBlockCount - 1)
            }
            hasTitle -> TITLE_INDEX
            else -> null
        }
    }

    fun deleteSelectedBlocks(blocks: List<EditorBlock>, selectedIndices: Set<Int>): List<EditorBlock> {
        if (blocks.isEmpty()) return listOf(EditorBlock.Paragraph())
        val remaining = buildList {
            for (i in blocks.indices) {
                if (i !in selectedIndices) add(blocks[i])
            }
        }
        return remaining.ifEmpty { listOf(EditorBlock.Paragraph()) }
    }

    fun deleteSelectedBlocks(blocks: List<EditorBlock>, range: IntRange): List<EditorBlock> {
        if (blocks.isEmpty()) return listOf(EditorBlock.Paragraph())
        val start = range.first.coerceIn(0, blocks.lastIndex)
        val end = range.last.coerceIn(start, blocks.lastIndex)
        return deleteSelectedBlocks(blocks, (start..end).toSet())
    }

    fun deleteSelectedContent(
        title: String,
        blocks: List<EditorBlock>,
        selection: CrossBlockSelection
    ): DeletedContentResult {
        val newTitle = if (selection.includesTitle) "" else null
        val bodySet = selection.selectedBodyIndices(blocks.size).toSet()
        val remaining = if (bodySet.isNotEmpty()) {
            deleteSelectedBlocks(blocks, bodySet)
        } else {
            blocks.ifEmpty { listOf(EditorBlock.Paragraph()) }
        }
        return DeletedContentResult(newTitle = newTitle, remainingBlocks = remaining)
    }

    fun serializeSelectedBlocks(blocks: List<EditorBlock>, selectedIndices: Set<Int>): String {
        if (blocks.isEmpty()) return ""
        val chosen = selectedIndices
            .filter { it in blocks.indices }
            .sorted()
            .map { blocks[it] }
        if (chosen.isEmpty()) return ""
        return MarkdownCodec.serialize(chosen)
    }

    fun serializeSelectedBlocks(blocks: List<EditorBlock>, range: IntRange): String {
        if (blocks.isEmpty()) return ""
        val start = range.first.coerceIn(0, blocks.lastIndex)
        val end = range.last.coerceIn(start, blocks.lastIndex)
        return serializeSelectedBlocks(blocks, (start..end).toSet())
    }

    fun serializeSelectedContent(
        title: String,
        blocks: List<EditorBlock>,
        selection: CrossBlockSelection
    ): String {
        val parts = buildList {
            if (selection.includesTitle && title.isNotBlank()) {
                add("# ${title.trim()}")
            }
            val bodyMd = serializeSelectedBlocks(blocks, selection.selectedIndices)
            if (bodyMd.isNotEmpty()) add(bodyMd)
        }
        return parts.joinToString("\n\n")
    }

    /**
     * Computes the exact character range [start..endExclusive) corresponding to `blocks[range]`
     * within `MarkdownCodec.serialize(blocks)`.
     */
    fun computeCharacterRangeInSerializedMarkdown(blocks: List<EditorBlock>, range: IntRange): IntRange {
        if (blocks.isEmpty()) return 0 until 0
        val startIdx = range.first.coerceIn(0, blocks.lastIndex)
        val endIdx = range.last.coerceIn(startIdx, blocks.lastIndex)

        var offset = 0
        var targetStart = 0
        var targetEndExclusive = 0

        for (i in blocks.indices) {
            val partLen = MarkdownCodec.serialize(listOf(blocks[i])).length
            if (i == startIdx) targetStart = offset
            offset += partLen
            if (i == endIdx) {
                targetEndExclusive = offset
                break
            }
            if (i < blocks.lastIndex) {
                val sepLen = if (blocks[i] is EditorBlock.ListItem && blocks[i + 1] is EditorBlock.ListItem) 1 else 2
                offset += sepLen
            }
        }
        return targetStart until targetEndExclusive
    }

    fun toggleSelectionOnTap(
        current: CrossBlockSelection,
        tappedIndex: Int,
        blockCount: Int,
        minSelectableIndex: Int = 0
    ): CrossBlockSelection? {
        val maxIndex = blockCount - 1
        if (maxIndex < minSelectableIndex || tappedIndex !in minSelectableIndex..maxIndex) return current
        val nextSet = current.selectedIndices
            .filterTo(mutableSetOf()) { it in minSelectableIndex..maxIndex }
        if (!nextSet.remove(tappedIndex)) {
            nextSet.add(tappedIndex)
        }
        return if (nextSet.isEmpty()) null else CrossBlockSelection(selectedIndices = nextSet)
    }

    fun adjustSelectionOnTap(
        current: CrossBlockSelection,
        tappedIndex: Int,
        blockCount: Int,
        minSelectableIndex: Int = 0
    ): CrossBlockSelection? = toggleSelectionOnTap(current, tappedIndex, blockCount, minSelectableIndex)

    fun withDragSweep(
        baseSelection: Set<Int>,
        anchorIndex: Int,
        focusIndex: Int
    ): CrossBlockSelection {
        val dragRange = (minOf(anchorIndex, focusIndex)..maxOf(anchorIndex, focusIndex)).toSet()
        return CrossBlockSelection(
            selectedIndices = baseSelection + dragRange,
            dragAnchorIndex = anchorIndex,
            dragFocusIndex = focusIndex
        )
    }

    fun countSelectedCharacters(blocks: List<EditorBlock>, range: IntRange): Int {
        return serializeSelectedBlocks(blocks, range).count { !it.isWhitespace() }
    }

    fun countSelectedCharacters(
        title: String,
        blocks: List<EditorBlock>,
        selection: CrossBlockSelection
    ): Int {
        val titleChars = if (selection.includesTitle && title.isNotBlank()) {
            title.trim().count { !it.isWhitespace() }
        } else {
            0
        }
        val bodyChars = serializeSelectedBlocks(blocks, selection.selectedIndices).count { !it.isWhitespace() }
        return titleChars + bodyChars
    }

    /**
     * Resolves the insertion slot in `0..bodyBlockCount` by comparing pointer Y against
     * each visible body item's vertical midpoint (avoiding real-time swaps of tall blocks).
     */
    fun resolveDragInsertSlotAtY(
        pointerYInContainer: Float,
        beforeContentPaddingPx: Int,
        visibleItems: List<VisibleListItemBounds>,
        bodyBlockCount: Int
    ): Int? {
        if (bodyBlockCount <= 0) return null
        val yInList = pointerYInContainer - beforeContentPaddingPx.toFloat()
        val visibleBody = visibleItems.filter { it.index in 1..bodyBlockCount }.sortedBy { it.index }
        if (visibleBody.isEmpty()) return null
        for (item in visibleBody) {
            val midY = item.offsetPx + item.sizePx * 0.5f
            if (yInList < midY) {
                return item.index - 1
            }
        }
        return visibleBody.last().index.coerceIn(0, bodyBlockCount)
    }

    /**
     * Moves all selected body blocks (preserving their relative order and original [EditorBlock.id])
     * to [targetSlot] (`0..blocks.size`). If [TITLE_INDEX] is part of [selection], the title stays
     * pinned at top and remains selected in the returned [ReorderedBlocksResult.newSelection].
     */
    fun moveSelectedBlocks(
        blocks: List<EditorBlock>,
        selection: CrossBlockSelection,
        targetSlot: Int
    ): ReorderedBlocksResult {
        val selectedBody = selection.selectedBodyIndices(blocks.size)
        if (blocks.size <= 1 || selectedBody.isEmpty() || selectedBody.size == blocks.size) {
            return ReorderedBlocksResult(blocks = blocks, newSelection = selection, moved = false)
        }
        val clampedSlot = targetSlot.coerceIn(0, blocks.size)
        val selectedSet = selectedBody.toSet()
        val moving = selectedBody.map { blocks[it] }
        val remaining = blocks.filterIndexed { idx, _ -> idx !in selectedSet }
        val insertPos = (0 until clampedSlot).count { it !in selectedSet }.coerceIn(0, remaining.size)
        val reordered = buildList(blocks.size) {
            addAll(remaining.subList(0, insertPos))
            addAll(moving)
            addAll(remaining.subList(insertPos, remaining.size))
        }
        val moved = reordered.indices.any { reordered[it].id != blocks[it].id }
        val newBodyIndices = (insertPos until (insertPos + moving.size)).toSet()
        val finalIndices = if (selection.includesTitle) newBodyIndices + TITLE_INDEX else newBodyIndices
        return ReorderedBlocksResult(
            blocks = reordered,
            newSelection = CrossBlockSelection(selectedIndices = finalIndices),
            moved = moved
        )
    }
}
