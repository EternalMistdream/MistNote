package com.mistdream.mistnote.markdown

data class OutlineItem(
    val id: String,
    val title: String,
    val level: Int,
    val lazyListItemIndex: Int
)

object OutlineBuilder {
    const val DOC_TITLE_OUTLINE_ID = "__doc_title_h1__"

    /**
     * Builds the document outline including the note's top H1 title (which MistNote stores
     * as `NoteMeta.title` and strips from the body markdown on load) followed by all body headings.
     */
    fun buildDocumentOutline(noteTitle: String, blocks: List<EditorBlock>): List<OutlineItem> {
        val items = mutableListOf<OutlineItem>()
        val cleanTitle = noteTitle.trim()
        if (cleanTitle.isNotBlank()) {
            items.add(
                OutlineItem(
                    id = DOC_TITLE_OUTLINE_ID,
                    title = cleanTitle,
                    level = 1,
                    lazyListItemIndex = 0
                )
            )
        }
        blocks.forEachIndexed { idx, block ->
            if (block is EditorBlock.Heading) {
                items.add(
                    OutlineItem(
                        id = block.id,
                        title = block.text,
                        level = block.level,
                        lazyListItemIndex = idx + 1
                    )
                )
            }
        }
        return items
    }
}
