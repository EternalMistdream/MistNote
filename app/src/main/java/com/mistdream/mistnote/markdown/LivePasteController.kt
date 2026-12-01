package com.mistdream.mistnote.markdown

data class LivePasteResult(
    val blocks: List<EditorBlock>,
    val focusBlockId: String,
    val cursorIndex: Int
)

/**
 * Handles pasting Markdown text in Real-Time Render Mode as if pasted in Markdown Source Mode:
 * - Multi-line pastes (containing '\n' with >1 inserted chars or multiple newlines) are parsed
 *   through [MarkdownCodec.parse] into structured headings, lists, code blocks, math, tables, etc.
 * - Single-line pastes containing Markdown block syntax (e.g. "## Title", "- [ ] Task", "![img](...)",
 *   "$$E=mc^2$$", "---") are likewise parsed into the corresponding structured block.
 */
object LivePasteController {

    fun tryApplyPaste(
        currentBlocks: List<EditorBlock>,
        index: Int,
        previousText: String,
        newText: String
    ): LivePasteResult? {
        if (index !in currentBlocks.indices) return null
        val targetBlock = currentBlocks[index]
        val deltaLen = newText.length - previousText.length

        val hasNewline = newText.contains('\n')
        val newlineCount = if (hasNewline) newText.count { it == '\n' } else 0

        // Distinguish a genuine single-Enter keypress (inserts exactly one '\n', deltaLen == 1)
        // from a paste that contains newlines!
        val isMultiLinePaste = hasNewline && (deltaLen > 1 || newlineCount > 1 || !isSingleEnterInsert(previousText, newText))

        // Detect single-line paste into a Paragraph (or empty block) that contains Markdown block syntax
        val isSingleLineBlockSyntaxPaste = !hasNewline &&
            deltaLen >= 2 &&
            targetBlock is EditorBlock.Paragraph &&
            looksLikeMarkdownBlockSyntax(newText.trim())

        if (!isMultiLinePaste && !isSingleLineBlockSyntaxPaste) {
            return null
        }

        // Preserve block prefix if pasting into a non-Paragraph editable block (e.g., Heading/ListItem/Quote)
        // while still letting subsequent pasted lines parse as full Markdown source!
        val markdownFragment = buildMarkdownFragmentForBlock(targetBlock, newText)
        val parsedRaw = MarkdownCodec.parse(markdownFragment)
        if (parsedRaw.isEmpty()) return null

        // Stabilize first block ID if class didn't change to avoid unnecessary LazyColumn item churn
        val parsed = parsedRaw.mapIndexed { idx, blk ->
            if (idx == 0 && blk::class == targetBlock::class) blk.withId(targetBlock.id) else blk
        }

        val updatedBlocks = currentBlocks.toMutableList()
        updatedBlocks.removeAt(index)
        updatedBlocks.addAll(index, parsed)

        // Focus the last editable block produced by the paste (or append a trailing paragraph if non-editable)
        val lastParsed = parsed.last()
        val lastEditableText = lastParsed.editableTextOrNull()
        return if (lastEditableText != null) {
            LivePasteResult(
                blocks = updatedBlocks,
                focusBlockId = lastParsed.id,
                cursorIndex = lastEditableText.length
            )
        } else {
            val trail = EditorBlock.Paragraph()
            updatedBlocks.add(index + parsed.size, trail)
            LivePasteResult(
                blocks = updatedBlocks,
                focusBlockId = trail.id,
                cursorIndex = 0
            )
        }
    }

    private fun isSingleEnterInsert(previousText: String, newText: String): Boolean {
        if (newText.length != previousText.length + 1) return false
        var diffIdx = 0
        while (diffIdx < previousText.length && previousText[diffIdx] == newText[diffIdx]) {
            diffIdx++
        }
        if (newText[diffIdx] != '\n') return false
        return previousText.substring(diffIdx) == newText.substring(diffIdx + 1)
    }

    private fun looksLikeMarkdownBlockSyntax(trimmed: String): Boolean {
        if (trimmed.isEmpty()) return false
        return trimmed == "---" ||
            trimmed == "***" ||
            trimmed == "___" ||
            trimmed.equals("[TOC]", ignoreCase = true) ||
            Regex("^#{1,6}\\s+.*$").matches(trimmed) ||
            Regex("^[-*+]\\s+\\[[ xX]]\\s*.*$").matches(trimmed) ||
            Regex("^[-*+]\\s+.*$").matches(trimmed) ||
            Regex("^\\d+\\.\\s+.*$").matches(trimmed) ||
            trimmed.startsWith("> ") ||
            trimmed.startsWith("```") ||
            (trimmed.startsWith("$$") && trimmed.endsWith("$$") && trimmed.length > 4) ||
            Regex("^!\\[[^]]*]\\([^)]+\\)$").matches(trimmed) ||
            Regex("^\\[\\^[^]]+]:\\s*.*$").matches(trimmed)
    }

    private fun buildMarkdownFragmentForBlock(block: EditorBlock, newText: String): String {
        val normalized = newText.replace("\r\n", "\n").replace('\r', '\n')
        return when (block) {
            is EditorBlock.Paragraph -> normalized
            is EditorBlock.Heading -> {
                val firstLine = normalized.substringBefore('\n')
                val rest = normalized.substringAfter('\n', "")
                val prefix = "#".repeat(block.level.coerceIn(1, 6)) + " "
                val line1 = if (firstLine.trimStart().startsWith("#")) firstLine else "$prefix$firstLine"
                if (rest.isEmpty()) line1 else "$line1\n$rest"
            }
            is EditorBlock.ListItem -> {
                val firstLine = normalized.substringBefore('\n')
                val rest = normalized.substringAfter('\n', "")
                val indentStr = "  ".repeat(block.indent)
                val prefix = when (block.kind) {
                    ListKind.BULLET -> "$indentStr- "
                    ListKind.ORDERED -> "$indentStr${block.orderNumber}. "
                    ListKind.TASK -> "$indentStr- [${if (block.checked) "x" else " "}] "
                }
                val line1 = if (looksLikeMarkdownBlockSyntax(firstLine.trim())) firstLine else "$prefix$firstLine"
                if (rest.isEmpty()) line1 else "$line1\n$rest"
            }
            is EditorBlock.Quote -> {
                val firstLine = normalized.substringBefore('\n')
                val rest = normalized.substringAfter('\n', "")
                val line1 = if (firstLine.trimStart().startsWith(">")) firstLine else "> $firstLine"
                if (rest.isEmpty()) line1 else "$line1\n$rest"
            }
            else -> normalized
        }
    }
}
