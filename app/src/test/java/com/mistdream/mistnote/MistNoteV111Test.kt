package com.mistdream.mistnote

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.mistdream.mistnote.data.ExportHelper
import com.mistdream.mistnote.data.MistNoteRepository
import com.mistdream.mistnote.data.WorkspaceStateHolder
import com.mistdream.mistnote.markdown.CrossBlockSelection
import com.mistdream.mistnote.markdown.CrossBlockSelectionHelper
import com.mistdream.mistnote.markdown.EditorBlock
import com.mistdream.mistnote.markdown.ListKind
import com.mistdream.mistnote.markdown.MarkdownCodec
import com.mistdream.mistnote.markdown.OutlineBuilder
import com.mistdream.mistnote.math.AccentKind
import com.mistdream.mistnote.math.LatexCodec
import com.mistdream.mistnote.math.MathNode
import com.mistdream.mistnote.math.SlotHitTarget
import com.mistdream.mistnote.math.resolveTapCursor
import com.mistdream.mistnote.ui.editor.isMermaidLanguage
import com.mistdream.mistnote.ui.perf.DisplayModeCandidate
import com.mistdream.mistnote.ui.perf.selectOptimalHighRefreshMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class MistNoteV111Test {

    @Test
    fun mathCanvas_resolveTapCursorPrioritizesInnerEmptySlotOverRoot() {
        val targets = listOf(
            SlotHitTarget(
                slotId = "root",
                depth = 0,
                bounds = Rect(0f, 0f, 300f, 100f),
                boundaryXs = listOf(10f, 80f, 220f, 290f),
                isEmptyPlaceholder = false
            ),
            SlotHitTarget(
                slotId = "frac_num",
                depth = 1,
                bounds = Rect(15f, 10f, 55f, 45f),
                boundaryXs = listOf(20f, 50f),
                isEmptyPlaceholder = false
            ),
            SlotHitTarget(
                slotId = "integrand_empty",
                depth = 1,
                bounds = Rect(140f, 25f, 185f, 75f),
                boundaryXs = listOf(162.5f),
                isEmptyPlaceholder = true
            ),
            SlotHitTarget(
                slotId = "nested_sup",
                depth = 2,
                bounds = Rect(170f, 20f, 195f, 42f),
                boundaryXs = listOf(182.5f),
                isEmptyPlaceholder = true
            )
        )

        // Direct tap inside empty integrand slot (depth 1) must select integrand, NOT root (depth 0)
        val hitIntegrand = resolveTapCursor(targets, Offset(150f, 50f))
        assertNotNull(hitIntegrand)
        assertEquals("integrand_empty", hitIntegrand!!.slotId)
        assertEquals(0, hitIntegrand.index)

        // Tap just outside empty integrand within 10px inflate margin still prefers inner slot over root
        val nearIntegrand = resolveTapCursor(targets, Offset(134f, 50f))
        assertNotNull(nearIntegrand)
        assertEquals("integrand_empty", nearIntegrand!!.slotId)

        // Tap inside overlapping depth-2 slot picks deeper slot over depth-1
        val nested = resolveTapCursor(targets, Offset(178f, 32f))
        assertNotNull(nested)
        assertEquals("nested_sup", nested!!.slotId)

        // Tap on root region far from any inner slot selects root
        val rootTap = resolveTapCursor(targets, Offset(285f, 50f))
        assertNotNull(rootTap)
        assertEquals("root", rootTap!!.slotId)
        assertEquals(3, rootTap.index)
    }

    @Test
    fun latexCodec_supportsDivDotsAndDoubleTripleDotAccents() {
        val parsed = LatexCodec.parseLatex("a \\div b + x \\cdot y + \\cdots + \\ldots + \\vdots + \\vdot + \\ddots + \\iddots")
        val displays = parsed.nodes.filterIsInstance<MathNode.Sym>().map { it.display }
        assertTrue("÷" in displays)
        assertTrue("·" in displays)
        assertTrue("⋯" in displays)
        assertTrue("…" in displays)
        assertTrue("⋮" in displays)
        assertTrue("⋱" in displays)
        assertTrue("⋰" in displays)

        val accents = LatexCodec.parseLatex("\\dot{x} + \\ddot{y} + \\dddot{z}")
        val accentKinds = accents.nodes.filterIsInstance<MathNode.Accent>().map { it.kind }
        assertEquals(listOf(AccentKind.DOT, AccentKind.DDOT, AccentKind.DDDOT), accentKinds)
        val roundTripped = LatexCodec.toLatex(accents)
        assertTrue(roundTripped.contains("\\dot{x}"))
        assertTrue(roundTripped.contains("\\ddot{y}"))
        assertTrue(roundTripped.contains("\\dddot{z}"))
    }

    @Test
    fun outlineBuilder_includesFirstH1NoteTitleAtIndexZero() {
        val blocks = listOf(
            EditorBlock.Paragraph(id = "p1", text = "正文"),
            EditorBlock.Heading(id = "h2", level = 2, text = "第二节"),
            EditorBlock.Heading(id = "h3", level = 3, text = "子节")
        )

        val outline = OutlineBuilder.buildDocumentOutline("第一章 绪论", blocks)
        assertEquals(3, outline.size)
        assertEquals(OutlineBuilder.DOC_TITLE_OUTLINE_ID, outline[0].id)
        assertEquals(1, outline[0].level)
        assertEquals("第一章 绪论", outline[0].title)
        assertEquals(0, outline[0].lazyListItemIndex)

        assertEquals("h2", outline[1].id)
        assertEquals(2, outline[1].lazyListItemIndex)
        assertEquals("h3", outline[2].id)
        assertEquals(3, outline[2].lazyListItemIndex)

        val blankTitleOutline = OutlineBuilder.buildDocumentOutline("   ", blocks)
        assertEquals(2, blankTitleOutline.size)
        assertEquals("h2", blankTitleOutline[0].id)
    }

    @Test
    fun crossBlockSelectionHelper_deletesCrossHeadingRangesAndComputesExactSourceSlice() {
        val blocks = listOf(
            EditorBlock.Heading(id = "h1", level = 1, text = "标题一"),
            EditorBlock.Paragraph(id = "p1", text = "第一段"),
            EditorBlock.ListItem(id = "l1", kind = ListKind.BULLET, text = "列表A"),
            EditorBlock.ListItem(id = "l2", kind = ListKind.BULLET, text = "列表B"),
            EditorBlock.Heading(id = "h2", level = 2, text = "标题二")
        )

        // Delete across Heading + Paragraph + first ListItem
        val remaining = CrossBlockSelectionHelper.deleteSelectedBlocks(blocks, 0..2)
        assertEquals(2, remaining.size)
        assertEquals("l2", remaining[0].id)
        assertEquals("h2", remaining[1].id)

        // Deleting all blocks falls back to single empty Paragraph
        val emptied = CrossBlockSelectionHelper.deleteSelectedBlocks(blocks, 0..blocks.lastIndex)
        assertEquals(1, emptied.size)
        assertTrue(emptied[0] is EditorBlock.Paragraph)
        assertEquals("", (emptied[0] as EditorBlock.Paragraph).text)

        // Exact substring mapping in serialized markdown
        val serialized = MarkdownCodec.serialize(blocks)
        val range = CrossBlockSelectionHelper.computeCharacterRangeInSerializedMarkdown(blocks, 1..3)
        val expectedSlice = CrossBlockSelectionHelper.serializeSelectedBlocks(blocks, 1..3)
        assertEquals(expectedSlice, serialized.substring(range.first, range.last + 1))

        // Tap-to-adjust extends, shrinks, and toggles off single selection
        val single = CrossBlockSelection(1, 1)
        assertNull(CrossBlockSelectionHelper.adjustSelectionOnTap(single, 1, blocks.size))
        val extended = CrossBlockSelectionHelper.adjustSelectionOnTap(single, 3, blocks.size)!!
        assertEquals(1..3, extended.range)
        val shrunkTop = CrossBlockSelectionHelper.adjustSelectionOnTap(extended, 1, blocks.size)!!
        assertEquals(2..3, shrunkTop.range)
    }

    @Test
    fun stateHolder_updatesSuppressStartupUpdatePromptFlag() {
        val tmpDir = Files.createTempDirectory("mistnote_v111_repo").toFile()
        try {
            val repo = MistNoteRepository(rootDir = tmpDir, enablePersistence = false)
            val holder = WorkspaceStateHolder(repo)
            assertFalse(holder.uiState.value.suppressStartupUpdatePrompt)

            holder.updateSuppressStartupUpdatePrompt(true)
            assertTrue(holder.uiState.value.suppressStartupUpdatePrompt)

            holder.updateSuppressStartupUpdatePrompt(false)
            assertFalse(holder.uiState.value.suppressStartupUpdatePrompt)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun mermaid_languageDetectionAndHtmlExportWork() {
        assertTrue(isMermaidLanguage("mermaid"))
        assertTrue(isMermaidLanguage("  Mermaid "))
        assertFalse(isMermaidLanguage("kotlin"))

        val md = "```mermaid\nflowchart TD\n    A --> B\n```"
        val html = ExportHelper.buildStyledHtml("流程图测试", md)
        assertTrue(html.contains("<div class=\"mermaid\">"))
        assertTrue(html.contains("mermaid.initialize"))
    }

    @Test
    fun highRefreshRate_selectsHighestRefreshAtCurrentResolution() {
        assertNull(selectOptimalHighRefreshMode(emptyList(), 1080, 2400))

        val modes = listOf(
            DisplayModeCandidate(modeId = 1, width = 1080, height = 2400, refreshRate = 60f),
            DisplayModeCandidate(modeId = 2, width = 1080, height = 2400, refreshRate = 90f),
            DisplayModeCandidate(modeId = 3, width = 1080, height = 2400, refreshRate = 120f),
            DisplayModeCandidate(modeId = 4, width = 1440, height = 3200, refreshRate = 60f)
        )
        val picked = selectOptimalHighRefreshMode(modes, 1080, 2400)
        assertNotNull(picked)
        assertEquals(3, picked!!.modeId)
        assertEquals(120f, picked.refreshRate)

        val modesWith144 = modes + DisplayModeCandidate(modeId = 5, width = 1080, height = 2400, refreshRate = 144f)
        val picked144 = selectOptimalHighRefreshMode(modesWith144, 1080, 2400)
        assertEquals(5, picked144!!.modeId)
        assertEquals(144f, picked144.refreshRate)

        // Fallback to max resolution when current resolution is absent
        val fallback = selectOptimalHighRefreshMode(
            listOf(
                DisplayModeCandidate(modeId = 10, width = 720, height = 1600, refreshRate = 120f),
                DisplayModeCandidate(modeId = 11, width = 1080, height = 2400, refreshRate = 90f),
                DisplayModeCandidate(modeId = 12, width = 1080, height = 2400, refreshRate = 120f)
            ),
            currentWidth = 1440,
            currentHeight = 3200
        )
        assertEquals(12, fallback!!.modeId)
    }
}
