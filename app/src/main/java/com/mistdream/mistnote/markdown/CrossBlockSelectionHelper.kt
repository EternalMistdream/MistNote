package com.mistdream.mistnote.markdown

data class CrossBlockSelection(
    val anchorIndex: Int,
    val focusIndex: Int
) {
    val startIndex: Int get() = minOf(anchorIndex, focusIndex)
    val endIndex: Int get() = maxOf(anchorIndex, focusIndex)
    val range: IntRange get() = startIndex..endIndex
    val blockCount: Int get() = (endIndex - startIndex + 1).coerceAtLeast(0)
}

object CrossBlockSelectionHelper {

    fun deleteSelectedBlocks(blocks: List<EditorBlock>, range: IntRange): List<EditorBlock> {
        if (blocks.isEmpty()) return listOf(EditorBlock.Paragraph())
        val start = range.first.coerceIn(0, blocks.lastIndex)
        val end = range.last.coerceIn(start, blocks.lastIndex)
        val remaining = buildList {
            for (i in blocks.indices) {
                if (i !in start..end) add(blocks[i])
            }
        }
        return remaining.ifEmpty { listOf(EditorBlock.Paragraph()) }
    }

    fun serializeSelectedBlocks(blocks: List<EditorBlock>, range: IntRange): String {
        if (blocks.isEmpty()) return ""
        val start = range.first.coerceIn(0, blocks.lastIndex)
        val end = range.last.coerceIn(start, blocks.lastIndex)
        return MarkdownCodec.serialize(blocks.subList(start, end + 1))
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

    fun adjustSelectionOnTap(
        current: CrossBlockSelection,
        tappedIndex: Int,
        blockCount: Int
    ): CrossBlockSelection? {
        if (blockCount <= 0 || tappedIndex !in 0 until blockCount) return current
        val start = current.startIndex.coerceIn(0, blockCount - 1)
        val end = current.endIndex.coerceIn(start, blockCount - 1)

        return when {
            start == end && tappedIndex == start -> null
            tappedIndex < start -> CrossBlockSelection(anchorIndex = end, focusIndex = tappedIndex)
            tappedIndex > end -> CrossBlockSelection(anchorIndex = start, focusIndex = tappedIndex)
            tappedIndex == start -> CrossBlockSelection(anchorIndex = end, focusIndex = start + 1)
            tappedIndex == end -> CrossBlockSelection(anchorIndex = start, focusIndex = end - 1)
            else -> CrossBlockSelection(anchorIndex = current.anchorIndex.coerceIn(0, blockCount - 1), focusIndex = tappedIndex)
        }
    }

    fun countSelectedCharacters(blocks: List<EditorBlock>, range: IntRange): Int {
        return serializeSelectedBlocks(blocks, range).count { !it.isWhitespace() }
    }
}
