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
import com.mistdream.mistnote.markdown.VisibleListItemBounds
import com.mistdream.mistnote.markdown.editableTextOrNull
import com.mistdream.mistnote.math.AccentKind
import com.mistdream.mistnote.math.LatexCodec
import com.mistdream.mistnote.math.MathNode
import com.mistdream.mistnote.math.SlotHitTarget
import com.mistdream.mistnote.math.resolveTapCursor
import com.mistdream.mistnote.ui.editor.computeCursorSafeScrollDelta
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

        // Direct tap-to-toggle adds/removes ONLY the tapped item (no Shift-like range fill)
        val single = CrossBlockSelection(1, 1)
        assertNull(CrossBlockSelectionHelper.adjustSelectionOnTap(single, 1, blocks.size))
        val toggledPair = CrossBlockSelectionHelper.adjustSelectionOnTap(single, 3, blocks.size)!!
        assertEquals(setOf(1, 3), toggledPair.selectedIndices)
        assertFalse(2 in toggledPair)
        val removedFirst = CrossBlockSelectionHelper.adjustSelectionOnTap(toggledPair, 1, blocks.size)!!
        assertEquals(setOf(3), removedFirst.selectedIndices)
        assertNull(CrossBlockSelectionHelper.adjustSelectionOnTap(removedFirst, 3, blocks.size))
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

    @Test
    fun crossBlockSelection_resolveTargetAtYAccountsForBeforeContentPaddingAndTitle() {
        val itemsAtTop = listOf(
            VisibleListItemBounds(index = 0, offsetPx = 0, sizePx = 420),
            VisibleListItemBounds(index = 1, offsetPx = 450, sizePx = 180),
            VisibleListItemBounds(index = 2, offsetPx = 660, sizePx = 200),
            VisibleListItemBounds(index = 3, offsetPx = 890, sizePx = 400)
        )
        val beforePadding = 330
        val titleTopWin = 610f
        val titleBotWin = 730f

        // Long-pressing on metadata/tag row above Title must not trigger selection
        assertNull(
            CrossBlockSelectionHelper.resolveBlockSelectionTargetAtY(
                pointerYInContainer = 450f,
                pointerYInWindow = 450f,
                beforeContentPaddingPx = beforePadding,
                visibleItems = itemsAtTop,
                bodyBlockCount = 2,
                hasTitle = true,
                titleTopInWindow = titleTopWin,
                titleBottomInWindow = titleBotWin,
                clampToNearest = false
            )
        )

        // Long-pressing on Title must hit TITLE_INDEX (-1), including bottom margin gap inside Title window bounds
        assertEquals(
            CrossBlockSelectionHelper.TITLE_INDEX,
            CrossBlockSelectionHelper.resolveBlockSelectionTargetAtY(
                pointerYInContainer = 670f,
                pointerYInWindow = 670f,
                beforeContentPaddingPx = beforePadding,
                visibleItems = itemsAtTop,
                bodyBlockCount = 2,
                hasTitle = true,
                titleTopInWindow = titleTopWin,
                titleBottomInWindow = titleBotWin,
                clampToNearest = false
            )
        )
        assertEquals(
            CrossBlockSelectionHelper.TITLE_INDEX,
            CrossBlockSelectionHelper.resolveBlockSelectionTargetAtY(
                pointerYInContainer = 760f, // 760 - 330 = 430 (gap between item 0 and item 1, inside live Title bounds)
                pointerYInWindow = 728f,
                beforeContentPaddingPx = beforePadding,
                visibleItems = itemsAtTop,
                bodyBlockCount = 2,
                hasTitle = true,
                titleTopInWindow = titleTopWin,
                titleBottomInWindow = titleBotWin,
                clampToNearest = false
            )
        )

        // Long-pressing on block 0 must hit 0 (not shifted +1 to block 1 by top contentPadding)
        assertEquals(
            0,
            CrossBlockSelectionHelper.resolveBlockSelectionTargetAtY(
                pointerYInContainer = 850f, // 850 - 330 = 520 in item 1 (450..630)
                pointerYInWindow = 850f,
                beforeContentPaddingPx = beforePadding,
                visibleItems = itemsAtTop,
                bodyBlockCount = 2,
                hasTitle = true,
                titleTopInWindow = titleTopWin,
                titleBottomInWindow = titleBotWin,
                clampToNearest = false
            )
        )

        // Long-pressing trailing blank zone returns null when !clampToNearest, and last body block when dragging
        assertNull(
            CrossBlockSelectionHelper.resolveBlockSelectionTargetAtY(
                pointerYInContainer = 1280f,
                pointerYInWindow = 1280f,
                beforeContentPaddingPx = beforePadding,
                visibleItems = itemsAtTop,
                bodyBlockCount = 2,
                hasTitle = true,
                titleTopInWindow = titleTopWin,
                titleBottomInWindow = titleBotWin,
                clampToNearest = false
            )
        )
        assertEquals(
            1,
            CrossBlockSelectionHelper.resolveBlockSelectionTargetAtY(
                pointerYInContainer = 1280f,
                pointerYInWindow = 1280f,
                beforeContentPaddingPx = beforePadding,
                visibleItems = itemsAtTop,
                bodyBlockCount = 2,
                hasTitle = true,
                titleTopInWindow = titleTopWin,
                titleBottomInWindow = titleBotWin,
                clampToNearest = true
            )
        )

        // Scrolled partially past header: dragging into top auto-scroll zone clamps to TITLE_INDEX
        val scrolledItems = listOf(
            VisibleListItemBounds(index = 0, offsetPx = -200, sizePx = 420),
            VisibleListItemBounds(index = 1, offsetPx = 250, sizePx = 180)
        )
        assertEquals(
            CrossBlockSelectionHelper.TITLE_INDEX,
            CrossBlockSelectionHelper.resolveBlockSelectionTargetAtY(
                pointerYInContainer = 60f, // 60 - 330 = -270 < -200
                pointerYInWindow = 60f,
                beforeContentPaddingPx = beforePadding,
                visibleItems = scrolledItems,
                bodyBlockCount = 2,
                hasTitle = true,
                titleTopInWindow = 410f,
                titleBottomInWindow = 530f,
                clampToNearest = true
            )
        )
    }

    @Test
    fun crossBlockSelection_supportsTitleSerializationDeletionAndTapAdjustment() {
        val blocks = listOf(
            EditorBlock.Paragraph(text = "第一段"),
            EditorBlock.Paragraph(text = "第二段")
        )
        val selWithTitleAndFirst = CrossBlockSelection(
            anchorIndex = CrossBlockSelectionHelper.TITLE_INDEX,
            focusIndex = 0
        )
        assertTrue(selWithTitleAndFirst.includesTitle)
        assertEquals(2, selWithTitleAndFirst.blockCount)
        assertEquals(0..0, selWithTitleAndFirst.bodyBlockRangeOrNull(blocks.size))

        val md = CrossBlockSelectionHelper.serializeSelectedContent("笔记标题", blocks, selWithTitleAndFirst)
        assertEquals("# 笔记标题\n\n第一段", md)
        assertEquals(
            4,
            CrossBlockSelectionHelper.countSelectedCharacters(
                "笔记标题",
                blocks,
                CrossBlockSelection(CrossBlockSelectionHelper.TITLE_INDEX, CrossBlockSelectionHelper.TITLE_INDEX)
            )
        )

        // Tap Title from block 1 directly toggles Title + block 1 (skipping block 0!), then tap Title again to remove it
        val bodySecondOnly = CrossBlockSelection(1, 1)
        val nonContiguousWithTitle = CrossBlockSelectionHelper.adjustSelectionOnTap(
            current = bodySecondOnly,
            tappedIndex = CrossBlockSelectionHelper.TITLE_INDEX,
            blockCount = blocks.size,
            minSelectableIndex = CrossBlockSelectionHelper.TITLE_INDEX
        )!!
        assertEquals(setOf(CrossBlockSelectionHelper.TITLE_INDEX, 1), nonContiguousWithTitle.selectedIndices)
        assertFalse(0 in nonContiguousWithTitle)
        assertEquals("# 笔记标题\n\n第二段", CrossBlockSelectionHelper.serializeSelectedContent("笔记标题", blocks, nonContiguousWithTitle))

        val deletedNonContiguous = CrossBlockSelectionHelper.deleteSelectedContent("笔记标题", blocks, nonContiguousWithTitle)
        assertEquals("", deletedNonContiguous.newTitle)
        assertEquals(listOf("第一段"), deletedNonContiguous.remainingBlocks.mapNotNull { it.editableTextOrNull() })

        val untoggledTitle = CrossBlockSelectionHelper.adjustSelectionOnTap(
            current = nonContiguousWithTitle,
            tappedIndex = CrossBlockSelectionHelper.TITLE_INDEX,
            blockCount = blocks.size,
            minSelectableIndex = CrossBlockSelectionHelper.TITLE_INDEX
        )!!
        assertEquals(setOf(1), untoggledTitle.selectedIndices)

        // Delete Title + first paragraph keeps second paragraph and clears title
        val deletedPartial = CrossBlockSelectionHelper.deleteSelectedContent("笔记标题", blocks, selWithTitleAndFirst)
        assertEquals("", deletedPartial.newTitle)
        assertEquals(listOf("第二段"), deletedPartial.remainingBlocks.mapNotNull { it.editableTextOrNull() })

        // Delete all (Title + all paragraphs) clears title and falls back to empty paragraph
        val deletedAll = CrossBlockSelectionHelper.deleteSelectedContent(
            "笔记标题",
            blocks,
            CrossBlockSelection(CrossBlockSelectionHelper.TITLE_INDEX, blocks.lastIndex)
        )
        assertEquals("", deletedAll.newTitle)
        assertEquals(1, deletedAll.remainingBlocks.size)
        assertEquals("", deletedAll.remainingBlocks.first().editableTextOrNull())
    }

    @Test
    fun crossBlockSelection_nonContiguousCountingContiguityAndDragSweep() {
        val threeBlocks = listOf(
            EditorBlock.Paragraph(text = "甲乙"),
            EditorBlock.Paragraph(text = "丙丁戊"),
            EditorBlock.Paragraph(text = "己庚辛壬")
        )
        val disjoined = CrossBlockSelection(setOf(0, 2))
        assertFalse(disjoined.isContiguousBodySelection(threeBlocks.size))
        assertEquals(listOf(0, 2), disjoined.selectedBodyIndices(threeBlocks.size))
        assertEquals(6, CrossBlockSelectionHelper.countSelectedCharacters("", threeBlocks, disjoined))

        val contiguousWithTitle = CrossBlockSelection(setOf(CrossBlockSelectionHelper.TITLE_INDEX, 0, 1))
        assertTrue(contiguousWithTitle.isContiguousBodySelection(threeBlocks.size))

        val swept = CrossBlockSelectionHelper.withDragSweep(
            baseSelection = setOf(0),
            anchorIndex = 2,
            focusIndex = 3
        )
        assertEquals(setOf(0, 2, 3), swept.selectedIndices)
        assertEquals(2, swept.dragAnchorIndex)
        assertEquals(3, swept.dragFocusIndex)

        // Starting explicit multi-select with an empty set allows tapping any block to select it
        val fromEmpty = CrossBlockSelectionHelper.adjustSelectionOnTap(
            current = CrossBlockSelection(emptySet()),
            tappedIndex = 1,
            blockCount = threeBlocks.size
        )
        assertNotNull(fromEmpty)
        assertEquals(setOf(1), fromEmpty!!.selectedIndices)
    }

    @Test
    fun cursorSafeScrollDelta_keepsCursorStrictlyBetweenTopAndBottomIslands() {
        // Inside safe zone -> no scroll
        assertEquals(
            0f,
            computeCursorSafeScrollDelta(
                cursorTopInWindow = 400f,
                cursorBottomInWindow = 440f,
                safeTopInWindow = 220f,
                safeBottomInWindow = 1000f,
                nudgeExtraPx = 20f
            ),
            0.01f
        )

        // Below bottom island -> positive scroll delta to push cursor upward into safe zone
        assertEquals(
            80f,
            computeCursorSafeScrollDelta(
                cursorTopInWindow = 1020f,
                cursorBottomInWindow = 1060f,
                safeTopInWindow = 220f,
                safeBottomInWindow = 1000f,
                nudgeExtraPx = 20f
            ),
            0.01f
        )

        // Above top island -> negative scroll delta to pull cursor downward into safe zone
        assertEquals(
            -60f,
            computeCursorSafeScrollDelta(
                cursorTopInWindow = 180f,
                cursorBottomInWindow = 220f,
                safeTopInWindow = 220f,
                safeBottomInWindow = 1000f,
                nudgeExtraPx = 20f
            ),
            0.01f
        )

        // Invalid/collapsed viewport or NaN coordinates -> no scroll
        assertEquals(0f, computeCursorSafeScrollDelta(Float.NaN, 400f, 220f, 1000f, 20f), 0.01f)
        assertEquals(0f, computeCursorSafeScrollDelta(400f, 440f, 900f, 900f, 20f), 0.01f)
    }
}
