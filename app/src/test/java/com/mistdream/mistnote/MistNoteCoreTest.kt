package com.mistdream.mistnote

import com.mistdream.mistnote.data.NoteSnapshot
import com.mistdream.mistnote.data.Notebook
import com.mistdream.mistnote.data.SampleData
import com.mistdream.mistnote.markdown.AlertKind
import com.mistdream.mistnote.markdown.BlockEnterController
import com.mistdream.mistnote.markdown.EditorBlock
import com.mistdream.mistnote.markdown.ListKind
import com.mistdream.mistnote.markdown.MarkdownCodec
import com.mistdream.mistnote.markdown.TableAlign
import com.mistdream.mistnote.markdown.findInlineMathAtCursor
import com.mistdream.mistnote.markdown.withId
import com.mistdream.mistnote.math.IntegralStyle
import com.mistdream.mistnote.math.LatexCodec
import com.mistdream.mistnote.math.MathCursor
import com.mistdream.mistnote.math.MathEditorSnapshot
import com.mistdream.mistnote.math.MathNode
import com.mistdream.mistnote.math.MathSlot
import com.mistdream.mistnote.math.MathTreeOps
import com.mistdream.mistnote.math.MatrixBracket
import com.mistdream.mistnote.math.StructureEditAction
import com.mistdream.mistnote.math.SymKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MistNoteCoreTest {

    @Test
    fun impliesAndCjkEvolutionChainParsesAndRoundTripsCleanly() {
        val raw = "藻类植物 \\implies 苔藓植物 \\implies 蕨类植物"
        val parsed = LatexCodec.parseLatex(raw)

        // Ensure \implies was parsed into '⟹' relation symbol, NEVER literal "implies"
        val displays = parsed.nodes.mapNotNull { (it as? MathNode.Sym)?.display }
        assertTrue("Expected ⟹ in $displays", "⟹" in displays)
        assertFalse("Should not contain literal 'implies'", displays.any { it.contains("implies") })

        // Filled formula must report 0 empty placeholder slots!
        assertEquals(0, MathTreeOps.countEmptySlots(parsed))

        // Re-serializing and re-parsing preserves exact node structure
        val serialized = LatexCodec.toLatex(parsed)
        assertTrue("Serialized was: $serialized", serialized.contains("\\implies "))
        val reparsed = LatexCodec.parseLatex(serialized)
        assertEquals(parsed.nodes.size, reparsed.nodes.size)
    }

    @Test
    fun extendedLatexArrowsBlackboardBoldAndLogicSymbolsWork() {
        val slot = LatexCodec.parseLatex("x \\in \\mathbb{R} \\iff x \\xrightarrow[T]{k} y \\therefore a \\leqslant b")
        val syms = slot.nodes.filterIsInstance<MathNode.Sym>().map { it.display }
        assertTrue("∈" in syms)
        assertTrue("ℝ" in syms)
        assertTrue("⟺" in syms)
        assertTrue("∴" in syms)
        assertTrue("⩽" in syms)
        assertTrue(slot.nodes.any { it is MathNode.ExtensibleArrow })
    }

    @Test
    fun notebookThemeColorAndCoverImageUriAreStrictlyDecoupled() {
        val nbWithCover = Notebook(
            name = "植物学",
            themeColor = 0xFF335594,
            coverImageUri = "/data/user/0/com.mistdream.mistnote/files/covers/cover_1.jpg"
        )
        // Changing themeColor must never clear coverImageUri
        val recolored = nbWithCover.copy(themeColor = 0xFFC62828)
        assertEquals(0xFFC62828L, recolored.themeColor)
        assertEquals(nbWithCover.coverImageUri, recolored.coverImageUri)
    }

    @Test
    fun noteSnapshotDetectsDirtyEditsIncludingTagReordering() {
        val baseline = NoteSnapshot(
            title = "植物界进化",
            markdownBody = "\$A \\implies B\$",
            notebookId = "nb_default",
            tagIds = listOf("tag_a", "tag_b")
        )
        val cleanCopy = baseline.copy(tagIds = listOf("tag_a", "tag_b"))
        assertEquals(baseline, cleanCopy)

        val tagReordered = baseline.copy(tagIds = listOf("tag_b", "tag_a"))
        assertNotEquals(baseline, tagReordered)
    }

    @Test
    fun desmosFractionAndIntegralSlotNavigationWorks() {
        val root = MathSlot()
        assertEquals(0, MathTreeOps.countEmptySlots(root))
        var snap = MathEditorSnapshot(root, MathCursor(root.id, 0))

        val integral = MathNode.Integral(IntegralStyle.DEFINITE)
        snap = MathTreeOps.insertNode(snap, integral)
        assertEquals(integral.lower!!.id, snap.cursor.slotId)
        assertEquals(3, MathTreeOps.countEmptySlots(snap.root))

        snap = MathTreeOps.insertNode(snap, MathNode.Sym("0", "0", SymKind.NUMBER))
        snap = MathTreeOps.jumpNextEmptySlot(snap)
        assertEquals(integral.upper!!.id, snap.cursor.slotId)

        snap = MathTreeOps.insertNode(snap, MathNode.Sym("1", "1", SymKind.NUMBER))
        snap = MathTreeOps.jumpNextEmptySlot(snap)
        assertEquals(integral.integrand.id, snap.cursor.slotId)

        snap = MathTreeOps.insertNode(snap, MathNode.Sym("x", "x", SymKind.VARIABLE))
        snap = MathTreeOps.insertSmartScript(
            snap,
            withSup = true,
            withSub = false,
            presetSupNodes = listOf(MathNode.Sym("2", "2", SymKind.NUMBER))
        )
        assertEquals(0, MathTreeOps.countEmptySlots(snap.root))

        val latex = LatexCodec.toLatex(snap.root)
        assertTrue("Generated LaTeX was: $latex", latex.contains("\\int_{0}^{1}") && latex.contains("x^{2}"))
    }

    @Test
    fun desmosSmartWrapFractionAndMatrixResizeWorks() {
        val root = MathSlot()
        var snap = MathEditorSnapshot(root, MathCursor(root.id, 0))
        snap = MathTreeOps.insertNode(snap, MathNode.Sym("2", "2", SymKind.NUMBER))
        snap = MathTreeOps.insertNode(snap, MathNode.Sym("x", "x", SymKind.VARIABLE))

        snap = MathTreeOps.insertSmartFraction(snap, wrapPrecedingTerm = true)
        snap = MathTreeOps.insertNode(snap, MathNode.Sym("3", "3", SymKind.NUMBER))
        assertEquals("\\frac{2x}{3}", LatexCodec.toLatex(snap.root))

        val matRoot = MathSlot()
        var matSnap = MathEditorSnapshot(matRoot, MathCursor(matRoot.id, 0))
        matSnap = MathTreeOps.insertNode(
            matSnap,
            MathNode.Matrix(MatrixBracket.PAREN, List(2) { List(2) { MathSlot() } })
        )
        matSnap = MathTreeOps.modifyEnclosingStructure(matSnap, StructureEditAction.ADD_ROW)
        matSnap = MathTreeOps.modifyEnclosingStructure(matSnap, StructureEditAction.ADD_COL)
        val matrixNode = matSnap.root.nodes.single() as MathNode.Matrix
        assertEquals(3, matrixNode.rows.size)
        assertEquals(3, matrixNode.rows.first().size)
    }

    @Test
    fun latexRoundTripCoversComplexCalculusAndCases() {
        val samples = listOf(
            "\\int_{a}^{b} \\frac{x^{2} + 1}{\\sqrt{x}} dx",
            "\\sum_{k=0}^{\\infty} \\frac{1}{k!}",
            "\\lim_{n \\to \\infty} (1 + \\frac{1}{n})^{n}",
            "\\begin{pmatrix} \\cos(\\theta) & -\\sin(\\theta) \\\\ \\sin(\\theta) & \\cos(\\theta) \\end{pmatrix}",
            "\\begin{cases} x^{2} & x \\ge 0 \\\\ -x & x < 0 \\end{cases}"
        )
        for (src in samples) {
            val slot = LatexCodec.parseLatex(src)
            assertTrue("Parsed nodes empty for: $src", slot.nodes.isNotEmpty())
            val reSerialized = LatexCodec.toLatex(slot)
            assertTrue("Re-serialized empty for: $src", reSerialized.isNotBlank())
            val reparsed = LatexCodec.parseLatex(reSerialized)
            assertEquals(slot.nodes.size, reparsed.nodes.size)
        }
    }

    @Test
    fun markdownCodecRoundTripsAllTyporaBlocks() {
        val parsedWelcome = MarkdownCodec.parse(SampleData.welcomeMarkdown)
        assertTrue(parsedWelcome.any { it is EditorBlock.Toc })
        assertTrue(parsedWelcome.any { it is EditorBlock.Heading })
        assertTrue(parsedWelcome.any { it is EditorBlock.Alert && it.kind == AlertKind.TIP })
        assertTrue(parsedWelcome.any { it is EditorBlock.ListItem && it.kind == ListKind.TASK })
        assertTrue(parsedWelcome.any { it is EditorBlock.Table })
        assertTrue(parsedWelcome.any { it is EditorBlock.MathDisplay })

        val reEncoded = MarkdownCodec.serialize(parsedWelcome)
        val reparsed = MarkdownCodec.parse(reEncoded)
        assertEquals(parsedWelcome.size, reparsed.size)

        val table = reparsed.filterIsInstance<EditorBlock.Table>().single()
        assertEquals(listOf(TableAlign.LEFT, TableAlign.CENTER, TableAlign.LEFT), table.alignments)
    }

    @Test
    fun inlineMathDetectionFindsActiveFormulaAtCursor() {
        val line = "欧拉公式 \$e^{i\\pi} + 1 = 0\$ 非常优美"
        val hit = findInlineMathAtCursor(line, cursorIndex = 8)
        assertNotNull(hit)
        assertEquals("e^{i\\pi} + 1 = 0", hit!!.latex)
    }

    @Test
    fun limitExponentAndMultiIntegralSplitAccurately() {
        val limSlot = LatexCodec.parseLatex("\\lim_{n \\to \\infty} (1 + \\frac{1}{n})^{n}")
        val limNode = limSlot.nodes.single() as MathNode.Limit
        assertTrue(limNode.body.nodes.single() is MathNode.Scripts)

        val multiInt = LatexCodec.parseLatex("\\int_{0}^{1} x dx + \\int_{1}^{2} y dy")
        val integrals = multiInt.nodes.filterIsInstance<MathNode.Integral>()
        assertEquals(2, integrals.size)
        assertEquals("x", (integrals[0].diffVar!!.nodes.single() as MathNode.Sym).display)
        assertEquals("y", (integrals[1].diffVar!!.nodes.single() as MathNode.Sym).display)
    }

    @Test
    fun lineStartEnterPushesFormattedBlocksDownIntactAndKeepsCursorOnShiftedBlock() {
        // Heading at line start -> empty Paragraph above, Heading intact below, cursor at 0 of Heading!
        val h1 = EditorBlock.Heading(level = 1, text = "一级标题")
        val hRes = BlockEnterController.applyEnter(
            currentBlocks = listOf(h1),
            index = 0,
            nlIdx = 0,
            before = "",
            after = "一级标题",
            autoContinueListOnEnter = true
        )
        assertEquals(2, hRes.blocks.size)
        assertTrue(hRes.blocks[0] is EditorBlock.Paragraph && (hRes.blocks[0] as EditorBlock.Paragraph).text.isEmpty())
        assertTrue(hRes.blocks[1] is EditorBlock.Heading)
        assertEquals(1, (hRes.blocks[1] as EditorBlock.Heading).level)
        assertEquals("一级标题", (hRes.blocks[1] as EditorBlock.Heading).text)
        assertEquals(h1.id, hRes.focusBlockId)
        assertEquals(0, hRes.cursorIndex)

        // Quote at line start -> empty Paragraph above, Quote intact below, cursor at 0 of Quote!
        val quote = EditorBlock.Quote(text = "引用正文")
        val qRes = BlockEnterController.applyEnter(
            currentBlocks = listOf(quote),
            index = 0,
            nlIdx = 0,
            before = "",
            after = "引用正文",
            autoContinueListOnEnter = true
        )
        assertEquals(2, qRes.blocks.size)
        assertTrue(qRes.blocks[0] is EditorBlock.Paragraph)
        assertTrue(qRes.blocks[1] is EditorBlock.Quote)
        assertEquals("引用正文", (qRes.blocks[1] as EditorBlock.Quote).text)
        assertEquals(quote.id, qRes.focusBlockId)
        assertEquals(0, qRes.cursorIndex)

        // Bullet list at line start -> empty Paragraph above, Bullet intact below!
        val bullet = EditorBlock.ListItem(kind = ListKind.BULLET, text = "列表项")
        val bRes = BlockEnterController.applyEnter(
            currentBlocks = listOf(bullet),
            index = 0,
            nlIdx = 0,
            before = "",
            after = "列表项",
            autoContinueListOnEnter = true
        )
        assertEquals(2, bRes.blocks.size)
        assertTrue(bRes.blocks[0] is EditorBlock.Paragraph)
        assertTrue(bRes.blocks[1] is EditorBlock.ListItem && (bRes.blocks[1] as EditorBlock.ListItem).kind == ListKind.BULLET)
        assertEquals(bullet.id, bRes.focusBlockId)
        assertEquals(0, bRes.cursorIndex)
    }

    @Test
    fun orderedListEnterGeneratesStrictlyOneNextItemCascadesNumbersAndRespectsToggle() {
        val item1 = EditorBlock.ListItem(kind = ListKind.ORDERED, orderNumber = 1, text = "第一项")
        val item2 = EditorBlock.ListItem(kind = ListKind.ORDERED, orderNumber = 2, text = "原第二项")

        // Enter at end of item1 -> strictly ONE new item with orderNumber = 2, original item2 cascades to 3!
        val r1 = BlockEnterController.applyEnter(
            currentBlocks = listOf(item1, item2),
            index = 0,
            nlIdx = 3,
            before = "第一项",
            after = "",
            autoContinueListOnEnter = true
        )
        assertEquals(3, r1.blocks.size)
        assertEquals(1, (r1.blocks[0] as EditorBlock.ListItem).orderNumber)
        assertEquals(2, (r1.blocks[1] as EditorBlock.ListItem).orderNumber)
        assertEquals(3, (r1.blocks[2] as EditorBlock.ListItem).orderNumber)
        assertEquals(r1.blocks[1].id, r1.focusBlockId)

        // Pressing Enter again on the newly created empty item2 -> exits list into plain Paragraph!
        val rExit = BlockEnterController.applyEnter(
            currentBlocks = r1.blocks,
            index = 1,
            nlIdx = 0,
            before = "",
            after = "",
            autoContinueListOnEnter = true
        )
        assertTrue(rExit.blocks[1] is EditorBlock.Paragraph)

        // When autoContinueListOnEnter is OFF -> Enter at end of task item yields plain Paragraph!
        val task = EditorBlock.ListItem(kind = ListKind.TASK, checked = false, text = "待办")
        val rDisabled = BlockEnterController.applyEnter(
            currentBlocks = listOf(task),
            index = 0,
            nlIdx = 2,
            before = "待办",
            after = "",
            autoContinueListOnEnter = false
        )
        assertEquals(2, rDisabled.blocks.size)
        assertTrue(rDisabled.blocks[1] is EditorBlock.Paragraph)
    }

    @Test
    fun renderedOffsetMapsAccuratelyToRawSourceCursor() {
        // Raw:  你(0) 好(1) *(2) *(3) 世(4) 界(5) *(6) *(7) ！(8)
        // Rend: 你(0) 好(1) 世(2) 界(3) ！(4) [end=5]
        val boldLine = "你好**世界**！"
        assertEquals(0, com.mistdream.mistnote.markdown.mapRenderedOffsetToRawCursor(boldLine, 0))
        assertEquals(1, com.mistdream.mistnote.markdown.mapRenderedOffsetToRawCursor(boldLine, 1))
        assertEquals(4, com.mistdream.mistnote.markdown.mapRenderedOffsetToRawCursor(boldLine, 2))
        assertEquals(5, com.mistdream.mistnote.markdown.mapRenderedOffsetToRawCursor(boldLine, 3))
        assertEquals(8, com.mistdream.mistnote.markdown.mapRenderedOffsetToRawCursor(boldLine, 4))
        assertEquals(9, com.mistdream.mistnote.markdown.mapRenderedOffsetToRawCursor(boldLine, 5))

        // Link: 见(0) [(1) 官(2) 网(3) ](4) ((5)...)(19) 吧(20)
        // Rend: 见(0) 官(1) 网(2) 吧(3)
        val linkLine = "见[官网](https://a.com)吧"
        assertEquals(2, com.mistdream.mistnote.markdown.mapRenderedOffsetToRawCursor(linkLine, 1))
        assertEquals(3, com.mistdream.mistnote.markdown.mapRenderedOffsetToRawCursor(linkLine, 2))
        assertEquals(linkLine.indexOf('吧'), com.mistdream.mistnote.markdown.mapRenderedOffsetToRawCursor(linkLine, 3))

        // With optional hidden block prefix compensation (e.g. "# " = 2 chars)
        assertEquals(2 + 4, com.mistdream.mistnote.markdown.mapRenderedOffsetToRawCursor(boldLine, 2, hiddenBlockPrefixLen = 2))
    }

    @Test
    fun hexColorParserAndFormatterWorkAccurately() {
        assertEquals(0xFF3B64B0L, com.mistdream.mistnote.ui.settings.parseHexColorArgb("#3b64b0"))
        assertEquals(0xFF3B64B0L, com.mistdream.mistnote.ui.settings.parseHexColorArgb("3B64B0"))
        assertEquals(0xFFFF6600L, com.mistdream.mistnote.ui.settings.parseHexColorArgb("#f60"))
        assertEquals(0x80112233L, com.mistdream.mistnote.ui.settings.parseHexColorArgb("#80112233"))
        assertEquals(null, com.mistdream.mistnote.ui.settings.parseHexColorArgb("#GGGGGG"))
        assertEquals(null, com.mistdream.mistnote.ui.settings.parseHexColorArgb("#12345"))

        assertEquals("#3B64B0", com.mistdream.mistnote.ui.settings.formatHexColor(0xFF3B64B0L))
        assertEquals("#80112233", com.mistdream.mistnote.ui.settings.formatHexColor(0x80112233L))
    }

    @Test
    fun editorBlockWithIdPreservesContentWhileSwappingId() {
        val blocks = listOf(
            EditorBlock.Heading(id = "a", level = 2, text = "标题"),
            EditorBlock.Paragraph(id = "b", text = "正文"),
            EditorBlock.ListItem(id = "c", kind = ListKind.TASK, checked = true, text = "任务"),
            EditorBlock.MathDisplay(id = "d", latex = "E=mc^{2}"),
            EditorBlock.Table(id = "e", headers = listOf("A"), alignments = listOf(TableAlign.LEFT), rows = listOf(listOf("1"))),
            EditorBlock.Divider(id = "f")
        )
        blocks.forEachIndexed { idx, block ->
            val targetId = "stable_$idx"
            val updated = block.withId(targetId)
            assertEquals(targetId, updated.id)
            assertEquals(block::class, updated::class)
        }
        assertEquals("E=mc^{2}", (blocks[3].withId("stable_math") as EditorBlock.MathDisplay).latex)
    }

    @Test
    fun backspaceAfterDividerDeletesDividerAndKeepsFocus() {
        val above = EditorBlock.Paragraph(text = "上一段")
        val divider = EditorBlock.Divider()
        val taskBelow = EditorBlock.ListItem(kind = ListKind.TASK, checked = false, text = "")

        // Step 1: Backspace at start of Task below Divider unwraps Task -> Paragraph
        val unwrappedRes = BlockEnterController.applyBackspaceAtStart(
            currentBlocks = listOf(above, divider, taskBelow),
            index = 2
        )
        assertNotNull(unwrappedRes)
        assertEquals(3, unwrappedRes!!.blocks.size)
        assertTrue(unwrappedRes.blocks[1] is EditorBlock.Divider)
        assertTrue(unwrappedRes.blocks[2] is EditorBlock.Paragraph)
        val unwrappedParagraphId = unwrappedRes.focusBlockId
        assertEquals(0, unwrappedRes.cursorIndex)

        // Step 2: Second Backspace at start of that Paragraph deletes the Divider above and keeps focus!
        val delDividerRes = BlockEnterController.applyBackspaceAtStart(
            currentBlocks = unwrappedRes.blocks,
            index = 2
        )
        assertNotNull(delDividerRes)
        assertEquals(2, delDividerRes!!.blocks.size)
        assertFalse(delDividerRes.blocks.any { it is EditorBlock.Divider })
        assertEquals(unwrappedParagraphId, delDividerRes.focusBlockId)
        assertEquals(0, delDividerRes.cursorIndex)

        // Non-empty paragraph immediately below Divider also deletes the Divider above cleanly
        val nonEmptyBelow = EditorBlock.Paragraph(text = "正文")
        val delAboveNonEmpty = BlockEnterController.applyBackspaceAtStart(
            currentBlocks = listOf(above, divider, nonEmptyBelow),
            index = 2
        )
        assertNotNull(delAboveNonEmpty)
        assertEquals(2, delAboveNonEmpty!!.blocks.size)
        assertEquals(nonEmptyBelow.id, delAboveNonEmpty.focusBlockId)
        assertEquals(0, delAboveNonEmpty.cursorIndex)
    }

    @Test
    fun exportBundleUsesZipWithRelativePathsAndNoteTitle() {
        val tempRoot = java.nio.file.Files.createTempDirectory("mistnote_export_test").toFile()
        try {
            val dirA = java.io.File(tempRoot, "a").apply { mkdirs() }
            val dirB = java.io.File(tempRoot, "b").apply { mkdirs() }
            val img1 = java.io.File(dirA, "photo.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
            val img2 = java.io.File(dirB, "photo.jpg").apply { writeBytes(byteArrayOf(5, 6, 7, 8)) }

            val md = """
                第一张：
                ![图1](${img1.absolutePath})

                重复引用第一张：
                ![图1副本](${img1.absolutePath})

                同名不同目录第二张：
                ![图2](${img2.absolutePath})

                网络链接不变：
                [官网](https://example.com/a.png)
            """.trimIndent()

            val bundle = com.mistdream.mistnote.data.ExportHelper.prepareBundleExport("植物学: 第一章?", md)
            assertEquals("植物学_ 第一章_", bundle.safeTitle)
            assertEquals(2, bundle.resources.size)
            assertTrue(bundle.markdownContent.contains("![图1](media/photo.jpg)"))
            assertTrue(bundle.markdownContent.contains("![图1副本](media/photo.jpg)"))
            assertTrue(bundle.markdownContent.contains("![图2](media/photo_1.jpg)"))
            assertTrue(bundle.markdownContent.contains("[官网](https://example.com/a.png)"))

            val baos = java.io.ByteArrayOutputStream()
            com.mistdream.mistnote.data.ExportHelper.writeZipBundleToStream(baos, bundle)

            val entries = linkedMapOf<String, ByteArray>()
            java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(baos.toByteArray())).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    entries[entry.name] = zis.readBytes()
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            assertTrue("${bundle.safeTitle}.md" in entries)
            assertTrue("media/photo.jpg" in entries)
            assertTrue("media/photo_1.jpg" in entries)
            assertEquals(listOf<Byte>(1, 2, 3, 4), entries["media/photo.jpg"]!!.toList())
            assertEquals(listOf<Byte>(5, 6, 7, 8), entries["media/photo_1.jpg"]!!.toList())
            assertEquals(bundle.markdownContent, String(entries["${bundle.safeTitle}.md"]!!, Charsets.UTF_8))

            val plainBundle = com.mistdream.mistnote.data.ExportHelper.prepareBundleExport("纯文本笔记", "只有文字和[链接](https://example.com)")
            assertTrue(plainBundle.resources.isEmpty())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun zipImportRewritesRelativeAssetsAndRejectsPathTraversal() {
        assertEquals(null, com.mistdream.mistnote.data.MistNoteRepository.normalizeZipEntryPath("../evil.png"))
        assertEquals(null, com.mistdream.mistnote.data.MistNoteRepository.normalizeZipEntryPath("a/../../b.md"))
        assertEquals("media/pic.jpg", com.mistdream.mistnote.data.MistNoteRepository.normalizeZipEntryPath("./media\\pic.jpg"))

        val md = """
            # 测试笔记

            ![图A](media/a.jpg)
            ![图B](./media/b%201.png)
            [远程](https://example.com/a.jpg)
        """.trimIndent()

        val rewritten = com.mistdream.mistnote.data.MistNoteRepository.rewriteImportedMarkdownAssetPaths(
            markdown = md,
            mdBaseDir = "",
            savedAssetMap = mapOf(
                "media/a.jpg" to "/local/media/imp_a.jpg",
                "media/b 1.png" to "/local/media/imp_b.png"
            )
        )
        assertTrue(rewritten.contains("![图A](/local/media/imp_a.jpg)"))
        assertTrue(rewritten.contains("![图B](/local/media/imp_b.png)"))
        assertTrue(rewritten.contains("[远程](https://example.com/a.jpg)"))

        val (title, body) = com.mistdream.mistnote.data.MistNoteRepository.splitImportedTitleAndBody(rewritten, "fallback")
        assertEquals("测试笔记", title)
        assertTrue(body.startsWith("![图A](/local/media/imp_a.jpg)"))
    }

    @Test
    fun customSeedColorSchemeMaintainsHighContrastInLightAndDark() {
        val lightScheme = com.mistdream.mistnote.ui.theme.buildCustomSeedColorScheme(0xFF00BCD4L, darkTheme = false)
        val darkScheme = com.mistdream.mistnote.ui.theme.buildCustomSeedColorScheme(0xFF00BCD4L, darkTheme = true)

        assertTrue("Light mode text must be dark", lightScheme.onBackground.red < 0.25f)
        assertTrue("Light mode background must be bright", lightScheme.background.red > 0.85f)
        assertTrue("Dark mode text must be bright", darkScheme.onBackground.red > 0.80f)
        assertTrue("Dark mode background must be dark", darkScheme.background.red < 0.20f)
    }
}
