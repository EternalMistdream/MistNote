package com.mistdream.mistnote

import android.content.Intent
import android.provider.DocumentsContract
import com.mistdream.mistnote.data.ExternalMarkdownHelper
import com.mistdream.mistnote.markdown.CrossBlockSelection
import com.mistdream.mistnote.markdown.CrossBlockSelectionHelper
import com.mistdream.mistnote.markdown.EditorBlock
import com.mistdream.mistnote.markdown.VisibleListItemBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MistNoteV113Test {

    // --- Task 2: Cross-block drag reordering ---

    @Test
    fun crossBlockReorder_movesSingleTableOrImageUpDownAndToEdges() {
        val blocks = listOf(
            EditorBlock.Paragraph(id = "p0", text = "开头段落"),
            EditorBlock.Table(id = "tbl1"),
            EditorBlock.Paragraph(id = "p2", text = "中间段落"),
            EditorBlock.Image(id = "img3", alt = "图", uriOrPath = "/tmp/a.png"),
            EditorBlock.Paragraph(id = "p4", text = "结尾段落")
        )

        // Move table (index 1) down to end (slot 5)
        val tblToEnd = CrossBlockSelectionHelper.moveSelectedBlocks(
            blocks = blocks,
            selection = CrossBlockSelection(setOf(1)),
            targetSlot = 5
        )
        assertTrue(tblToEnd.moved)
        assertEquals(listOf("p0", "p2", "img3", "p4", "tbl1"), tblToEnd.blocks.map { it.id })
        assertEquals(setOf(4), tblToEnd.newSelection.selectedIndices)

        // Move image (index 3) up to top (slot 0)
        val imgToTop = CrossBlockSelectionHelper.moveSelectedBlocks(
            blocks = blocks,
            selection = CrossBlockSelection(setOf(3)),
            targetSlot = 0
        )
        assertTrue(imgToTop.moved)
        assertEquals(listOf("img3", "p0", "tbl1", "p2", "p4"), imgToTop.blocks.map { it.id })
        assertEquals(setOf(0), imgToTop.newSelection.selectedIndices)

        // Drop single block onto its own before/after slots -> no-op
        assertFalse(CrossBlockSelectionHelper.moveSelectedBlocks(blocks, CrossBlockSelection(setOf(1)), 1).moved)
        assertFalse(CrossBlockSelectionHelper.moveSelectedBlocks(blocks, CrossBlockSelection(setOf(1)), 2).moved)
    }

    @Test
    fun crossBlockReorder_movesContiguousAndNonContiguousSelectionsPreservingOrder() {
        val blocks = listOf(
            EditorBlock.Paragraph(id = "b0", text = "0"),
            EditorBlock.Paragraph(id = "b1", text = "1"),
            EditorBlock.Paragraph(id = "b2", text = "2"),
            EditorBlock.Paragraph(id = "b3", text = "3"),
            EditorBlock.Paragraph(id = "b4", text = "4")
        )

        // Contiguous {1, 2} -> after b3 (slot 4)
        val contig = CrossBlockSelectionHelper.moveSelectedBlocks(
            blocks = blocks,
            selection = CrossBlockSelection(setOf(1, 2)),
            targetSlot = 4
        )
        assertTrue(contig.moved)
        assertEquals(listOf("b0", "b3", "b1", "b2", "b4"), contig.blocks.map { it.id })
        assertEquals(setOf(2, 3), contig.newSelection.selectedIndices)

        // Non-contiguous {0, 2, 4} -> before b3 (slot 3)
        val nonContig = CrossBlockSelectionHelper.moveSelectedBlocks(
            blocks = blocks,
            selection = CrossBlockSelection(setOf(0, 2, 4)),
            targetSlot = 3
        )
        assertTrue(nonContig.moved)
        assertEquals(listOf("b1", "b0", "b2", "b4", "b3"), nonContig.blocks.map { it.id })
        assertEquals(setOf(1, 2, 3), nonContig.newSelection.selectedIndices)

        // Selection including TITLE_INDEX keeps title selected without touching body count
        val withTitle = CrossBlockSelectionHelper.moveSelectedBlocks(
            blocks = blocks,
            selection = CrossBlockSelection(setOf(CrossBlockSelectionHelper.TITLE_INDEX, 3, 4)),
            targetSlot = 1
        )
        assertTrue(withTitle.moved)
        assertEquals(listOf("b0", "b3", "b4", "b1", "b2"), withTitle.blocks.map { it.id })
        assertEquals(setOf(CrossBlockSelectionHelper.TITLE_INDEX, 1, 2), withTitle.newSelection.selectedIndices)
        assertTrue(withTitle.newSelection.includesTitle)

        // Only title selected -> no-op
        val onlyTitle = CrossBlockSelectionHelper.moveSelectedBlocks(
            blocks = blocks,
            selection = CrossBlockSelection(setOf(CrossBlockSelectionHelper.TITLE_INDEX)),
            targetSlot = 3
        )
        assertFalse(onlyTitle.moved)
        assertEquals(blocks.map { it.id }, onlyTitle.blocks.map { it.id })
    }

    @Test
    fun crossBlockReorder_resolveDragInsertSlotUsesMidpointForTallBlocks() {
        val visible = listOf(
            VisibleListItemBounds(index = 0, offsetPx = 0, sizePx = 220),   // Header/title
            VisibleListItemBounds(index = 1, offsetPx = 240, sizePx = 600), // Tall image (mid = 540)
            VisibleListItemBounds(index = 2, offsetPx = 860, sizePx = 500), // Tall table (mid = 1110)
            VisibleListItemBounds(index = 3, offsetPx = 1380, sizePx = 120) // Paragraph (mid = 1440)
        )
        val beforePad = 100

        // Above tall image midpoint -> slot 0
        assertEquals(0, CrossBlockSelectionHelper.resolveDragInsertSlotAtY(pointerYInContainer = 600f, beforePad, visible, bodyBlockCount = 3))
        // Below tall image midpoint, above table midpoint -> slot 1
        assertEquals(1, CrossBlockSelectionHelper.resolveDragInsertSlotAtY(pointerYInContainer = 700f, beforePad, visible, bodyBlockCount = 3))
        // Below table midpoint, above paragraph midpoint -> slot 2
        assertEquals(2, CrossBlockSelectionHelper.resolveDragInsertSlotAtY(pointerYInContainer = 1300f, beforePad, visible, bodyBlockCount = 3))
        // Below last block midpoint -> slot 3
        assertEquals(3, CrossBlockSelectionHelper.resolveDragInsertSlotAtY(pointerYInContainer = 1600f, beforePad, visible, bodyBlockCount = 3))
        // Empty body -> null
        assertNull(CrossBlockSelectionHelper.resolveDragInsertSlotAtY(pointerYInContainer = 200f, beforePad, visible, bodyBlockCount = 0))
    }

    // --- Task 3: External Markdown helper ---

    @Test
    fun externalMarkdownHelper_extractsNameStripsExtensionAndNormalizesText() {
        assertEquals("笔记.md", ExternalMarkdownHelper.extractDisplayName("  笔记.md  ", "primary:Docs/fallback.md"))
        assertEquals("fallback.md", ExternalMarkdownHelper.extractDisplayName(null, "primary:Docs/fallback.md"))
        assertEquals("外部文档.md", ExternalMarkdownHelper.extractDisplayName("", null))

        assertEquals("设计稿", ExternalMarkdownHelper.stripMarkdownExtension("设计稿.md"))
        assertEquals("README", ExternalMarkdownHelper.stripMarkdownExtension("README.MARKDOWN"))
        assertEquals("notes", ExternalMarkdownHelper.stripMarkdownExtension("notes.txt"))

        val bomCrLf = "\uFEFF# 标题\r\n第一行\r第二行\n".toByteArray(Charsets.UTF_8)
        assertEquals("# 标题\n第一行\n第二行\n", ExternalMarkdownHelper.normalizeLoadedText(bomCrLf).getOrThrow())

        val binary = byteArrayOf(0x50, 0x4B, 0x00, 0x04)
        assertTrue(ExternalMarkdownHelper.normalizeLoadedText(binary).isFailure)
    }

    @Test
    fun externalMarkdownHelper_preparesImportTitleAndDetectsWritability() {
        val (h1Title, h1Body) = ExternalMarkdownHelper.prepareImportTitleAndBody("# 真实标题\n\n正文内容", "文件名.md")
        assertEquals("真实标题", h1Title)
        assertEquals("正文内容", h1Body)

        val (fbTitle, fbBody) = ExternalMarkdownHelper.prepareImportTitleAndBody("无标题正文", "我的记录.markdown")
        assertEquals("我的记录", fbTitle)
        assertEquals("无标题正文", fbBody)

        // file:// scheme
        assertTrue(ExternalMarkdownHelper.detectWritableFromFlags(0, "file", fileCanWrite = true))
        assertFalse(ExternalMarkdownHelper.detectWritableFromFlags(0, "file", fileCanWrite = false))

        // content:// scheme
        assertFalse(ExternalMarkdownHelper.detectWritableFromFlags(0, "content", fileCanWrite = null))
        assertTrue(
            ExternalMarkdownHelper.detectWritableFromFlags(
                intentFlags = Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                uriScheme = "content",
                fileCanWrite = null,
                documentFlags = null
            )
        )
        assertTrue(
            ExternalMarkdownHelper.detectWritableFromFlags(
                intentFlags = Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                uriScheme = "content",
                fileCanWrite = null,
                documentFlags = DocumentsContract.Document.FLAG_SUPPORTS_WRITE
            )
        )
        assertFalse(
            ExternalMarkdownHelper.detectWritableFromFlags(
                intentFlags = Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                uriScheme = "content",
                fileCanWrite = null,
                documentFlags = 0
            )
        )
    }
}
