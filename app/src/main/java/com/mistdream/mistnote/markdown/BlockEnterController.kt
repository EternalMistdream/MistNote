package com.mistdream.mistnote.markdown

data class BlockEnterResult(
    val blocks: List<EditorBlock>,
    val focusBlockId: String,
    val cursorIndex: Int
)

/**
 * Pure, deterministic Enter-key & cursor dispatcher for all Typora block types.
 *
 * Guarantees:
 * 1. Line-start Enter (`nlIdx == 0 && after.isNotEmpty()`) on ANY block (Heading, ListItem,
 *    Quote, Alert, FootnoteDef, Paragraph) inserts a clean empty Paragraph ABOVE, shifts the
 *    original block downward intact with its full prefix & styling, and keeps cursor at index 0
 *    of the shifted-down block.
 * 2. Empty ListItem or Quote + Enter exits list/quote formatting into a plain Paragraph.
 * 3. ListItem middle/end Enter respects `autoContinueListOnEnter`:
 *    - When ON: spawns strictly ONE next list item (incrementing ordered number and cascading
 *      adjacent ordered items at the same indent).
 *    - When OFF: inserts a plain Paragraph without repeating any list prefix.
 */
object BlockEnterController {

    fun applyEnter(
        currentBlocks: List<EditorBlock>,
        index: Int,
        nlIdx: Int,
        before: String,
        after: String,
        autoContinueListOnEnter: Boolean
    ): BlockEnterResult {
        if (index !in currentBlocks.indices) {
            val fallbackId = currentBlocks.firstOrNull()?.id ?: ""
            return BlockEnterResult(currentBlocks, fallbackId, 0)
        }

        val mutable = currentBlocks.toMutableList()
        val block = mutable[index]

        // 1. Cursor at very start of ANY non-empty block:
        // Insert an empty plain Paragraph ABOVE; shift original formatted block DOWN intact;
        // keep cursor at start (0) of the moved-down formatted block!
        if (nlIdx == 0 && after.isNotEmpty()) {
            val emptyAbove = EditorBlock.Paragraph(text = "")
            val intactBlock = block.withUpdatedText(after)
            mutable[index] = intactBlock
            mutable.add(index, emptyAbove)
            return BlockEnterResult(
                blocks = mutable,
                focusBlockId = intactBlock.id,
                cursorIndex = 0
            )
        }

        // 2. Empty ListItem or Quote -> exit list / quote cleanly into a normal Paragraph
        if (before.isEmpty() && after.isEmpty() && (block is EditorBlock.ListItem || block is EditorBlock.Quote)) {
            val exited = EditorBlock.Paragraph(text = "")
            mutable[index] = exited
            if (block is EditorBlock.ListItem && block.kind == ListKind.ORDERED) {
                renumberOrderedRunFrom(mutable, startIndex = index + 1, indent = block.indent, firstNumber = 1)
            }
            return BlockEnterResult(
                blocks = mutable,
                focusBlockId = exited.id,
                cursorIndex = 0
            )
        }

        // 3. ListItem middle or end Enter
        if (block is EditorBlock.ListItem) {
            mutable[index] = block.copy(text = before)
            val nextBlock: EditorBlock = if (autoContinueListOnEnter) {
                when (block.kind) {
                    ListKind.BULLET -> EditorBlock.ListItem(
                        kind = ListKind.BULLET,
                        indent = block.indent,
                        text = after
                    )
                    ListKind.ORDERED -> EditorBlock.ListItem(
                        kind = ListKind.ORDERED,
                        orderNumber = block.orderNumber + 1,
                        indent = block.indent,
                        text = after
                    )
                    ListKind.TASK -> EditorBlock.ListItem(
                        kind = ListKind.TASK,
                        checked = false,
                        indent = block.indent,
                        text = after
                    )
                }
            } else {
                EditorBlock.Paragraph(text = after)
            }

            mutable.add(index + 1, nextBlock)

            // Cascade sequential renumbering to any immediately adjacent ordered list items
            if (block.kind == ListKind.ORDERED && nextBlock is EditorBlock.ListItem && nextBlock.kind == ListKind.ORDERED) {
                renumberOrderedRunFrom(
                    blocks = mutable,
                    startIndex = index + 2,
                    indent = block.indent,
                    firstNumber = nextBlock.orderNumber + 1
                )
            }

            return BlockEnterResult(
                blocks = mutable,
                focusBlockId = nextBlock.id,
                cursorIndex = 0
            )
        }

        // 4. Heading, Quote, Alert, FootnoteDef, Paragraph middle/end Enter -> plain Paragraph below
        mutable[index] = block.withUpdatedText(before)
        val nextParagraph = EditorBlock.Paragraph(text = after)
        mutable.add(index + 1, nextParagraph)
        return BlockEnterResult(
            blocks = mutable,
            focusBlockId = nextParagraph.id,
            cursorIndex = 0
        )
    }

    /**
     * Deterministic Backspace-at-start handler:
     * - Unwraps non-Paragraph blocks into plain Paragraphs.
     * - When immediately below a Divider, deletes the Divider above while keeping focus on the current block!
     * - Merges into the previous editable block when available.
     * - Refocuses the nearest editable block when removing an empty trailing paragraph after non-text blocks.
     */
    fun applyBackspaceAtStart(
        currentBlocks: List<EditorBlock>,
        index: Int
    ): BlockEnterResult? {
        if (index !in currentBlocks.indices) return null
        val mutable = currentBlocks.toMutableList()
        val block = mutable[index]
        val currentText = block.editableTextOrNull().orEmpty()

        if (block !is EditorBlock.Paragraph) {
            val unwrapped = EditorBlock.Paragraph(text = currentText)
            mutable[index] = unwrapped
            return BlockEnterResult(mutable, unwrapped.id, 0)
        }

        if (index > 0) {
            val prev = mutable[index - 1]
            if (prev is EditorBlock.Divider) {
                mutable.removeAt(index - 1)
                return BlockEnterResult(mutable, block.id, 0)
            }
            val prevText = prev.editableTextOrNull()
            if (prevText != null) {
                val joinCursor = prevText.length
                val merged = prev.withUpdatedText(prevText + currentText)
                mutable[index - 1] = merged
                mutable.removeAt(index)
                return BlockEnterResult(mutable, merged.id, joinCursor)
            } else if (currentText.isEmpty() && mutable.size > 1) {
                mutable.removeAt(index)
                val fallback = (index - 2 downTo 0).firstNotNullOfOrNull { idx ->
                    mutable[idx].takeIf { it.editableTextOrNull() != null }
                } ?: mutable.firstOrNull { it.editableTextOrNull() != null }
                return BlockEnterResult(
                    blocks = mutable,
                    focusBlockId = fallback?.id ?: "",
                    cursorIndex = fallback?.editableTextOrNull()?.length ?: 0
                )
            }
        }
        return null
    }

    private fun renumberOrderedRunFrom(
        blocks: MutableList<EditorBlock>,
        startIndex: Int,
        indent: Int,
        firstNumber: Int
    ) {
        var num = firstNumber
        var i = startIndex
        while (i < blocks.size) {
            val item = blocks[i]
            if (item is EditorBlock.ListItem && item.kind == ListKind.ORDERED && item.indent == indent) {
                if (item.orderNumber != num) {
                    blocks[i] = item.copy(orderNumber = num)
                }
                num++
                i++
            } else {
                break
            }
        }
    }
}
