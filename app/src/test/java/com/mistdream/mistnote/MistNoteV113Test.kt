package com.mistdream.mistnote

import android.content.Intent
import android.provider.DocumentsContract
import com.mistdream.mistnote.data.ExportHelper
import com.mistdream.mistnote.data.ExternalMarkdownHelper
import com.mistdream.mistnote.data.MistNoteRepository
import com.mistdream.mistnote.data.RelativeImageResolver
import com.mistdream.mistnote.data.WebDavConfig
import com.mistdream.mistnote.data.WorkspaceStateHolder
import com.mistdream.mistnote.data.webdav.LocalSyncRepoStore
import com.mistdream.mistnote.data.webdav.RemoteListResult
import com.mistdream.mistnote.data.webdav.RemoteStatResult
import com.mistdream.mistnote.data.webdav.WebDavOpResult
import com.mistdream.mistnote.data.webdav.WebDavPutResult
import com.mistdream.mistnote.data.webdav.WebDavSyncManager
import com.mistdream.mistnote.data.webdav.WebDavTransport
import com.mistdream.mistnote.markdown.CrossBlockSelection
import com.mistdream.mistnote.markdown.CrossBlockSelectionHelper
import com.mistdream.mistnote.markdown.EditorBlock
import com.mistdream.mistnote.markdown.MarkdownCodec
import com.mistdream.mistnote.markdown.VisibleListItemBounds
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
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

    // --- Task 4: Relative images & Obsidian WikiLink syntax (L2) ---

    @Test
    fun markdownCodec_roundTripsStandardAngleTitleAndObsidianWikiLinkImages() {
        val md = listOf(
            """![图一](./assets/hello%20world.png)""",
            """![图二](<../attachments/my photo.png> "标题")""",
            """![[a.png]]""",
            """![[attachments/b.png|300]]""",
            """![[attachments/c.png|自定义图注]]""",
            """![[普通笔记嵌入]]"""
        ).joinToString("\n\n")

        val parsed = MarkdownCodec.parse(md)
        assertEquals(6, parsed.size)
        assertTrue(parsed[0] is EditorBlock.Image)
        assertTrue(parsed[1] is EditorBlock.Image)
        assertEquals("标题", (parsed[1] as EditorBlock.Image).title?.trim('"'))
        assertTrue((parsed[1] as EditorBlock.Image).angleBracketPath)
        assertEquals(EditorBlock.ImageSyntaxKind.OBSIDIAN_WIKILINK, (parsed[2] as EditorBlock.Image).syntaxKind)
        assertEquals("300", (parsed[3] as EditorBlock.Image).wikiAliasOrWidth)
        assertEquals("b.png", (parsed[3] as EditorBlock.Image).alt)
        assertEquals("自定义图注", (parsed[4] as EditorBlock.Image).alt)
        // Non-image wikilink MUST stay Paragraph
        assertTrue(parsed[5] is EditorBlock.Paragraph)

        assertEquals(md, MarkdownCodec.serialize(parsed))
    }

    @Test
    fun relativeImageResolver_normalizesPathsAndMatchesExternalStorageTrees() {
        assertEquals("assets/a.png", RelativeImageResolver.normalizeRelativePath("notes", "../assets/a.png"))
        assertEquals("shared/img.png", RelativeImageResolver.normalizeRelativePath("a/b", "../../shared/img.png"))
        assertNull(RelativeImageResolver.normalizeRelativePath("a", "../../escape.png"))
        assertEquals("dir/a b+c.png", RelativeImageResolver.unwrapAndDecodeImagePath("<dir\\a%20b+c.png>"))
        assertEquals("笔记/图 1.png", RelativeImageResolver.unwrapAndDecodeImagePath("%E7%AC%94%E8%AE%B0/%E5%9B%BE%201.png"))

        val treeVol = RelativeImageResolver.extractExternalStorageVolumeAndPath(
            "content://com.android.externalstorage.documents/tree/primary%3AObsidian%2FVault"
        )
        val docVol = RelativeImageResolver.extractExternalStorageVolumeAndPath(
            "content://com.android.externalstorage.documents/tree/primary%3AObsidian%2FVault/document/primary%3AObsidian%2FVault%2FNotes%2FSub%2Fdemo.md"
        )
        assertEquals("primary" to "Obsidian/Vault", treeVol)
        assertEquals("primary" to "Obsidian/Vault/Notes/Sub/demo.md", docVol)
        assertEquals("Notes/Sub", RelativeImageResolver.computeRelativeDirWithinTree(docVol!!, treeVol!!))

        val outsideDoc = "primary" to "Downloads/demo.md"
        assertNull(RelativeImageResolver.computeRelativeDirWithinTree(outsideDoc, treeVol))
    }

    @Test
    fun importRewrites_supportParentTraversalAndObsidianWikiLinks() = runBlocking {
        val rewritten = MistNoteRepository.rewriteImportedMarkdownAssetPaths(
            markdown = "![a](../attachments/pic%201.png)\n\n![[../attachments/pic 2.png|300]]\n\n![[普通笔记]]",
            mdBaseDir = "Notes/Sub",
            savedAssetMap = mapOf(
                "Notes/attachments/pic 1.png" to "/local/pic1.png",
                "Notes/attachments/pic 2.png" to "/local/pic2.png"
            )
        )
        assertTrue(rewritten.contains("![a](/local/pic1.png)"))
        assertTrue(rewritten.contains("![pic 2.png](/local/pic2.png)"))
        assertTrue(rewritten.contains("![[普通笔记]]"))

        // WebDAV single-file import with ../ and ![[...]]
        val tmpDir = Files.createTempDirectory("mistnote_wd_obsidian").toFile()
        try {
            val repo = MistNoteRepository(tmpDir, enablePersistence = false)
            val holder = WorkspaceStateHolder(repo)
            val remoteFiles = mapOf(
                "Vault/Notes/demo.md" to "# Demo\n\n![fig](../attachments/a.png)\n\n![[b.png|240]]".toByteArray(Charsets.UTF_8),
                "Vault/attachments/a.png" to byteArrayOf(1, 2, 3, 4),
                "Vault/Notes/b.png" to byteArrayOf(5, 6, 7, 8)
            )
            val fakeTransport = object : WebDavTransport {
                override suspend fun testAndEnsureRoot(config: WebDavConfig, rootDirName: String) = WebDavOpResult(true, 200, "OK")
                override suspend fun ensureDirectory(config: WebDavConfig, relativePath: String) = WebDavOpResult(true, 200, "OK")
                override suspend fun stat(config: WebDavConfig, relativePath: String) = RemoteStatResult.NotFound
                override suspend fun putBytes(config: WebDavConfig, relativePath: String, bytes: ByteArray, contentType: String) =
                    WebDavPutResult(true, 201, null, "OK")
                override suspend fun move(config: WebDavConfig, fromRelativePath: String, toRelativePath: String) = WebDavOpResult(true, 200, "OK")
                override suspend fun delete(config: WebDavConfig, relativePath: String) = WebDavOpResult(true, 204, "OK")
                override suspend fun listDirectoryDetailed(config: WebDavConfig, relativePath: String) = RemoteListResult.NotFound
                override suspend fun getBytes(config: WebDavConfig, relativePath: String): Result<ByteArray> =
                    remoteFiles[relativePath]?.let { Result.success(it) }
                        ?: Result.failure(IllegalStateException("404: $relativePath"))
            }
            val mgr = WebDavSyncManager(null, holder, fakeTransport, LocalSyncRepoStore(tmpDir)) { true }
            val cfg = WebDavConfig(id = "c", name = "test", serverUrl = "https://example.com", username = "u", password = "p")
            val (title, body) = mgr.downloadWebDavImportCandidate(cfg, "Vault/Notes/demo.md").getOrThrow()
            assertEquals("Demo", title)
            assertFalse(body.contains("../attachments/a.png"))
            assertFalse(body.contains("![[b.png|240]]"))
            assertTrue(body.contains("![fig]("))
            assertTrue(body.contains("![b.png]("))
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    // --- Task 5: ExportHelper HTML title toggle & MIME detection ---

    @Test
    fun exportHelper_respectsIncludeTitleHeadingAndDetectsImageMime() {
        val withTitle = ExportHelper.buildStyledHtml("外部标题", "正文段落", includeTitleHeading = true)
        assertTrue(withTitle.contains("<h1>外部标题</h1>"))

        val withoutTitle = ExportHelper.buildStyledHtml("外部标题", "# 原文一级标题\n\n正文段落", includeTitleHeading = false)
        assertFalse(withoutTitle.contains("<h1>外部标题</h1>"))
        assertTrue(withoutTitle.contains("<h1>原文一级标题</h1>"))

        assertEquals("image/png", ExportHelper.guessImageMimeType("a.PNG"))
        assertEquals("image/webp", ExportHelper.guessImageMimeType("dir/photo.webp?v=1"))
        assertEquals("image/svg+xml", ExportHelper.guessImageMimeType("icon.svg"))
        assertEquals("image/gif", ExportHelper.guessImageMimeType("anim.gif"))
        assertEquals("image/jpeg", ExportHelper.guessImageMimeType("pic.jpg"))
    }
}
