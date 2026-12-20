package com.mistdream.mistnote

import android.content.Intent
import android.provider.DocumentsContract
import com.mistdream.mistnote.data.CoverPattern
import com.mistdream.mistnote.data.ExportHelper
import com.mistdream.mistnote.data.ExternalMarkdownHelper
import com.mistdream.mistnote.data.MistNoteRepository
import com.mistdream.mistnote.data.NoteMeta
import com.mistdream.mistnote.data.NoteTag
import com.mistdream.mistnote.data.Notebook
import com.mistdream.mistnote.data.RelativeImageResolver
import com.mistdream.mistnote.data.WebDavConfig
import com.mistdream.mistnote.data.WorkspaceStateHolder
import com.mistdream.mistnote.data.webdav.LocalSyncRepoStore
import com.mistdream.mistnote.data.webdav.RemoteListResult
import com.mistdream.mistnote.data.webdav.RemoteRepoManifest
import com.mistdream.mistnote.data.webdav.RemoteRepoNoteEntry
import com.mistdream.mistnote.data.webdav.RemoteStatResult
import com.mistdream.mistnote.data.webdav.RemoteTagSnapshot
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
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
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

    // --- Task 6: Flattened notebook ZIP export & backward-compatible import ---

    private fun readZipEntries(bytes: ByteArray): Map<String, ByteArray> {
        val result = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) result[entry.name] = zis.readBytes()
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return result
    }

    @Test
    fun notebookZipExport_pureTextNotebookHasFlatRootAndNoMediaDir() {
        val nb = Notebook(id = "nb_txt", name = "纯文本分册")
        val notes = listOf(
            NoteMeta(id = "1111aaaa", notebookId = "nb_txt", title = "笔记一") to "内容一",
            NoteMeta(id = "2222bbbb", notebookId = "nb_txt", title = "笔记二") to "内容二"
        )
        val baos = ByteArrayOutputStream()
        ExportHelper.writeNotebookZipBundleToStream(baos, nb, notes, emptyList())
        val entries = readZipEntries(baos.toByteArray())

        assertEquals(setOf("笔记一.md", "笔记二.md", ".mistnote-repo.json"), entries.keys)
        assertTrue(entries.keys.none { it.contains('/') })
        assertTrue(entries.keys.none { it.startsWith("media/") })
        val manifest = RemoteRepoManifest.fromJson(entries[".mistnote-repo.json"]!!.toString(Charsets.UTF_8))!!
        assertEquals(2, manifest.notes.size)
        assertTrue(manifest.notes.all { it.remoteFolderName.isEmpty() })
    }

    @Test
    fun notebookZipExport_flattensDeduplicatesSharedMediaAndHandlesDuplicateTitles() {
        val tmpDir = Files.createTempDirectory("mistnote_flat_zip").toFile()
        try {
            val sharedImg = File(tmpDir, "shared.png").apply { writeBytes(byteArrayOf(10, 20, 30, 40)) }
            val coverImg = File(tmpDir, "cover.jpg").apply { writeBytes(byteArrayOf(50, 60, 70, 80)) }
            val tag = NoteTag(id = "t1", name = "核心", colorArgb = 0xFF1565C0L)
            val nb = Notebook(
                id = "nb_img",
                name = "图文分册",
                subtitle = "平铺导出测试",
                themeColor = 0xFF2B6B51L,
                coverPattern = CoverPattern.DOT_MATRIX,
                coverImageUri = coverImg.absolutePath
            )
            val notes = listOf(
                NoteMeta(id = "aaaa1111", notebookId = "nb_img", title = "同名", tagIds = listOf("t1"), isPinned = true) to
                    "![图](${sharedImg.absolutePath})",
                NoteMeta(id = "bbbb2222", notebookId = "nb_img", title = "同名") to
                    "![同一张图](${sharedImg.absolutePath})"
            )
            val baos = ByteArrayOutputStream()
            ExportHelper.writeNotebookZipBundleToStream(baos, nb, notes, listOf(tag))
            val zipBytes = baos.toByteArray()
            val entries = readZipEntries(zipBytes)

            assertTrue("同名.md" in entries.keys)
            assertTrue("同名_bbbb.md" in entries.keys)
            val mediaKeys = entries.keys.filter { it.startsWith("media/") }
            assertEquals("Shared image must be deduplicated to 1 entry", 1, mediaKeys.size)
            assertTrue(entries.keys.any { it.startsWith(".mistnote-cover/") })

            // Round-trip import of new flat ZIP
            val repo = MistNoteRepository(File(tmpDir, "import_flat"), enablePersistence = false)
            val parsed = repo.parseZipStreamAsNotebookOrNote(ByteArrayInputStream(zipBytes), "fallback")
            assertTrue(parsed is MistNoteRepository.ParsedImportResult.NotebookBundle)
            val bundle = (parsed as MistNoteRepository.ParsedImportResult.NotebookBundle).bundle
            assertEquals("图文分册", bundle.name)
            assertEquals("平铺导出测试", bundle.subtitle)
            assertEquals(CoverPattern.DOT_MATRIX, bundle.coverPattern)
            assertTrue(File(bundle.coverImageUri!!).exists())
            assertEquals(2, bundle.notes.size)
            assertTrue(bundle.notes[0].isPinned)
            assertEquals("核心", bundle.notes[0].tags.single().name)
            assertFalse(bundle.notes[0].bodyMarkdown.contains("(media/"))
            assertFalse(bundle.notes[1].bodyMarkdown.contains("(media/"))
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun notebookZipImport_remainsBackwardCompatibleWithLegacyNestedFolders() {
        val tmpDir = Files.createTempDirectory("mistnote_legacy_zip").toFile()
        try {
            val baos = ByteArrayOutputStream()
            val manifest = RemoteRepoManifest(
                schemaVersion = 1,
                notebookId = "legacy_nb",
                notebookName = "旧版分册",
                remoteRepoDirName = "旧版分册",
                notes = listOf(
                    RemoteRepoNoteEntry(
                        noteId = "legacy_n1",
                        remoteFolderName = "旧笔记",
                        mdFileName = "旧笔记.md",
                        title = "旧笔记",
                        tags = listOf(RemoteTagSnapshot("历史", 0xFF6A1B9AL)),
                        isPinned = true
                    )
                )
            )
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry(".mistnote-repo.json"))
                zos.write(manifest.toJson().toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("旧笔记/旧笔记.md"))
                zos.write("# 旧笔记\n\n![老图](media/old.png)".toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("旧笔记/media/old.png"))
                zos.write(byteArrayOf(9, 8, 7, 6))
                zos.closeEntry()
            }

            val repo = MistNoteRepository(tmpDir, enablePersistence = false)
            val parsed = repo.parseZipStreamAsNotebookOrNote(ByteArrayInputStream(baos.toByteArray()), "fallback")
            assertTrue(parsed is MistNoteRepository.ParsedImportResult.NotebookBundle)
            val bundle = (parsed as MistNoteRepository.ParsedImportResult.NotebookBundle).bundle
            assertEquals("旧版分册", bundle.name)
            assertEquals(1, bundle.notes.size)
            val n = bundle.notes.single()
            assertEquals("旧笔记", n.title)
            assertTrue(n.isPinned)
            assertEquals("历史", n.tags.single().name)
            assertFalse(n.bodyMarkdown.contains("(media/old.png)"))
            val localImgPath = n.bodyMarkdown.substringAfter("![老图](").substringBefore(")")
            assertTrue(File(localImgPath).exists())
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    // --- All-Files Access URI inference & native File resolution ---

    @Test
    fun relativeImageResolver_infersPathsFromOemAndDocumentUris() {
        assertEquals(
            "/storage/emulated/0/Obsidian/Vault/demo.md",
            RelativeImageResolver.inferExternalFilePathFromUriString(
                "file:///storage/emulated/0/Obsidian/Vault/demo.md"
            )
        )
        assertEquals(
            "/storage/emulated/0/Obsidian/Vault/Notes/demo.md",
            RelativeImageResolver.inferExternalFilePathFromUriString(
                "content://com.android.externalstorage.documents/document/primary%3AObsidian%2FVault%2FNotes%2Fdemo.md"
            )
        )
        assertEquals(
            "/storage/emulated/0/Download/未命名.md",
            RelativeImageResolver.inferExternalFilePathFromUriString(
                "content://com.android.fileexplorer.myprovider/external_files/Download/%E6%9C%AA%E5%91%BD%E5%90%8D.md"
            )
        )
        assertEquals(
            "/storage/emulated/0/Docs/a.md",
            RelativeImageResolver.inferExternalFilePathFromUriString(
                "content://com.example.files/root/storage/emulated/0/Docs/a.md"
            )
        )
        assertEquals(
            "/storage/emulated/0/Notes/b.md",
            RelativeImageResolver.inferExternalFilePathFromUriString(
                "content://com.example.files/external_storage_root/Notes/b.md"
            )
        )
        assertNull(
            RelativeImageResolver.inferExternalFilePathFromUriString(
                "content://com.tencent.mm.external.fileprovider/opaque/token123"
            )
        )
    }

    @Test
    fun relativeImageResolver_resolvesLocalFilesInsideNoMediaObsidianVault() {
        val vault = Files.createTempDirectory("mistnote_local_vault").toFile()
        try {
            File(vault, ".obsidian").mkdirs()
            File(vault, ".nomedia").writeText("")
            val notesDir = File(vault, "Notes/Sub").apply { mkdirs() }
            val attachDir = File(vault, "attachments").apply { mkdirs() }
            val pastedImg = File(attachDir, "Pasted image 20261220203534.png").apply {
                writeBytes(byteArrayOf(1, 2, 3, 4))
            }
            val imagesDir = File(vault, "Notes/images").apply { mkdirs() }
            val relImg = File(imagesDir, "fig.png").apply {
                writeBytes(byteArrayOf(5, 6, 7, 8))
            }

            // Direct relative ../ path from Notes/Sub -> Notes/images/fig.png
            val foundRel = RelativeImageResolver.resolveInLocalFileSystem(
                decodedPath = "../images/fig.png",
                mdFileDir = notesDir,
                storageRootDir = vault
            )
            assertEquals(relImg.canonicalFile, foundRel?.canonicalFile)

            // Obsidian WikiLink bare filename inside .nomedia vault
            val foundWiki = RelativeImageResolver.resolveInLocalFileSystem(
                decodedPath = "Pasted image 20261220203534.png",
                mdFileDir = notesDir,
                storageRootDir = vault
            )
            assertEquals(pastedImg.canonicalFile, foundWiki?.canonicalFile)

            // Fallback storage-root search when mdFileDir is unknown (opaque FileProvider)
            val foundOpaque = RelativeImageResolver.resolveInLocalFileSystem(
                decodedPath = "Pasted image 20261220203534.png",
                mdFileDir = null,
                storageRootDir = vault
            )
            assertEquals(pastedImg.canonicalFile, foundOpaque?.canonicalFile)
        } finally {
            vault.deleteRecursively()
        }
    }

    // --- Direct PDF page break calculator ---

    @Test
    fun exportHelper_computePdfPageBreaksAvoidsSplittingBlocksAndHandlesOversized() {
        // Single page fits cleanly
        assertEquals(listOf(0, 700), ExportHelper.computePdfPageBreaks(700, 1000, listOf(100 to 300)))

        // Block straddling y=1000 snaps page break cleanly to top=920
        val breaks = ExportHelper.computePdfPageBreaks(
            totalHeight = 2100,
            pageHeight = 1000,
            blockBounds = listOf(100 to 400, 920 to 1220, 1800 to 1950)
        )
        assertEquals(listOf(0, 920, 1800, 2100), breaks)

        // Oversized block taller than one page falls back to idealEnd without infinite loop
        val oversized = ExportHelper.computePdfPageBreaks(
            totalHeight = 2500,
            pageHeight = 1000,
            blockBounds = listOf(200 to 1600)
        )
        assertEquals(listOf(0, 1000, 2000, 2500), oversized)
    }
}
