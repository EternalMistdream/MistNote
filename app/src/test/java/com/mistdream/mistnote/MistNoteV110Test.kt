package com.mistdream.mistnote

import com.mistdream.mistnote.data.NoteMeta
import com.mistdream.mistnote.data.Notebook
import com.mistdream.mistnote.data.UpdateChecker
import com.mistdream.mistnote.data.WebDavConfig
import com.mistdream.mistnote.data.webdav.OkHttpWebDavTransport
import com.mistdream.mistnote.data.webdav.WebDavSyncManager
import com.mistdream.mistnote.markdown.EditorBlock
import com.mistdream.mistnote.markdown.ListKind
import com.mistdream.mistnote.markdown.LivePasteController
import com.mistdream.mistnote.markdown.NoteSearchEngine
import com.mistdream.mistnote.markdown.NoteSearchOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MistNoteV110Test {

    @Test
    fun webDavHierarchicalRule_notebookOverridesAndRestoresNoteOwnConfig() {
        val cfgA = WebDavConfig(id = "wd_a", name = "坚果云", serverUrl = "https://dav.jianguoyun.com/dav", username = "u", password = "p", enabled = true)
        val cfgB = WebDavConfig(id = "wd_b", name = "Nextcloud", serverUrl = "https://nc.example.com/dav", username = "u", password = "p", enabled = true)
        val configs = listOf(cfgA, cfgB)

        // 1. Notebook sync ON (cfgA), note has its own preserved config (cfgB)
        val nbEnabled = Notebook(id = "nb1", name = "分册A", webDavConfigId = "wd_a")
        val note = NoteMeta(id = "n1", notebookId = "nb1", title = "测试笔记", webDavConfigId = "wd_b")
        val r1 = WebDavSyncManager.resolveEffectiveSync(note, listOf(nbEnabled), configs)
        assertEquals("wd_a", r1.effectiveConfig?.id)
        assertTrue(r1.inheritedFromNotebook)
        assertEquals("wd_b", r1.noteOwnConfigId) // Preserved!

        // 2. Notebook sync turned OFF -> note's preserved independent config (cfgB) immediately resumes!
        val nbDisabled = nbEnabled.copy(webDavConfigId = null)
        val r2 = WebDavSyncManager.resolveEffectiveSync(note, listOf(nbDisabled), configs)
        assertEquals("wd_b", r2.effectiveConfig?.id)
        assertFalse(r2.inheritedFromNotebook)

        // 3. Cross-notebook move: moved to Notebook B (no sync) -> uses note's own cfgB; moved to Notebook C (cfgA) -> inherits cfgA
        val nbNoSync = Notebook(id = "nb2", name = "分册B", webDavConfigId = null)
        val nbWithSync = Notebook(id = "nb3", name = "分册C", webDavConfigId = "wd_a")
        val movedToNoSync = note.copy(notebookId = "nb2")
        val r3 = WebDavSyncManager.resolveEffectiveSync(movedToNoSync, listOf(nbEnabled, nbNoSync, nbWithSync), configs)
        assertEquals("wd_b", r3.effectiveConfig?.id)
        assertFalse(r3.inheritedFromNotebook)

        val movedToSync = note.copy(notebookId = "nb3")
        val r4 = WebDavSyncManager.resolveEffectiveSync(movedToSync, listOf(nbEnabled, nbNoSync, nbWithSync), configs)
        assertEquals("wd_a", r4.effectiveConfig?.id)
        assertTrue(r4.inheritedFromNotebook)
    }

    @Test
    fun webDavPayload_deduplicatesAttachmentsBySha256AndSkipsOversize() {
        val tmpDir = java.nio.file.Files.createTempDirectory("mistnote_wd_test").toFile()
        try {
            val img1 = File(tmpDir, "a.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5)) }
            val img2Dup = File(tmpDir, "b.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5)) }
            val bigFile = File(tmpDir, "huge.bin").apply { writeBytes(ByteArray(2 * 1024 * 1024)) }

            val md = "![图1](${img1.absolutePath})\n![图2](${img2Dup.absolutePath})\n![大文件](${bigFile.absolutePath})"
            val payload = WebDavSyncManager.prepareNotePayload("附件测试", md, maxAttachmentSizeMb = 1)

            // img1 and img2Dup have identical bytes -> deduplicated into 1 attachment!
            assertEquals(1, payload.attachmentsToUpload.size)
            assertEquals(1, payload.skippedOversizeCount)
            assertTrue(payload.fullMarkdown.contains("media/${payload.attachmentsToUpload.first().sha256Hex.take(24)}.jpg"))
            assertEquals(64, payload.contentSha256.length)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun webDavPropfindXmlParsing_extractsDirectoriesAndMarkdownFiles() {
        val xml = """<?xml version="1.0" encoding="utf-8"?>
<d:multistatus xmlns:d="DAV:">
  <d:response>
    <d:href>/dav/MistNote/</d:href>
    <d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat>
  </d:response>
  <d:response>
    <d:href>/dav/MistNote/%E9%BB%98%E8%AE%A4%E5%88%86%E5%86%8C/</d:href>
    <d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat>
  </d:response>
  <d:response>
    <d:href>/dav/MistNote/readme.md</d:href>
    <d:propstat><d:prop><d:resourcetype/><d:getcontentlength>1024</d:getcontentlength><d:getetag>"abc123"</d:getetag></d:prop></d:propstat>
  </d:response>
</d:multistatus>""".toByteArray(Charsets.UTF_8)

        val entries = OkHttpWebDavTransport.parsePropfindXml(
            xmlBytes = xml,
            baseUrl = "https://dav.jianguoyun.com/dav",
            requestedRelativePath = "MistNote"
        )
        assertEquals(2, entries.size)
        assertTrue(entries[0].isDirectory)
        assertEquals("默认分册", entries[0].displayName)
        assertFalse(entries[1].isDirectory)
        assertEquals("readme.md", entries[1].displayName)
        assertEquals(1024L, entries[1].contentLength)
        assertEquals("abc123", entries[1].etag)
    }

    @Test
    fun livePasteController_parsesMultiLineMarkdownAsSourceAndIgnoresSingleEnter() {
        val initialBlocks = listOf(EditorBlock.Paragraph(id = "p1", text = "hello"))

        // Single Enter keypress must NOT be intercepted as paste
        val enterAttempt = LivePasteController.tryApplyPaste(
            currentBlocks = initialBlocks,
            index = 0,
            previousText = "hello",
            newText = "hello\n"
        )
        assertNull(enterAttempt)

        // Multi-line Markdown paste should parse into Heading + Task + Bullet!
        val pasted = "# 标题一\n- [ ] 待办项\n- 普通列表"
        val res = LivePasteController.tryApplyPaste(
            currentBlocks = listOf(EditorBlock.Paragraph(id = "p1", text = "")),
            index = 0,
            previousText = "",
            newText = pasted
        )
        assertNotNull(res)
        assertEquals(3, res!!.blocks.size)
        assertTrue(res.blocks[0] is EditorBlock.Heading)
        assertEquals(1, (res.blocks[0] as EditorBlock.Heading).level)
        assertEquals(ListKind.TASK, (res.blocks[1] as EditorBlock.ListItem).kind)
        assertEquals(ListKind.BULLET, (res.blocks[2] as EditorBlock.ListItem).kind)
    }

    @Test
    fun noteSearchEngine_supportsCaseSensitivityRegexAndErrorHandling() {
        val blocks = listOf(
            EditorBlock.Heading(id = "h1", level = 1, text = "WebDAV Sync"),
            EditorBlock.Paragraph(id = "p1", text = "webdav sync 2026 and WebDAV 123")
        )

        val insensitive = NoteSearchEngine.searchBlocks(blocks, "webdav", NoteSearchOptions(caseSensitive = false, useRegex = false))
        assertEquals(3, insensitive.matches.size)

        val sensitive = NoteSearchEngine.searchBlocks(blocks, "WebDAV", NoteSearchOptions(caseSensitive = true, useRegex = false))
        assertEquals(2, sensitive.matches.size)

        val regex = NoteSearchEngine.searchBlocks(blocks, "\\d{3,4}", NoteSearchOptions(caseSensitive = false, useRegex = true))
        assertEquals(2, regex.matches.size)
        assertNull(regex.regexError)

        val badRegex = NoteSearchEngine.searchBlocks(blocks, "[unclosed", NoteSearchOptions(caseSensitive = false, useRegex = true))
        assertNotNull(badRegex.regexError)
        assertTrue(badRegex.matches.isEmpty())
    }

    @Test
    fun webDavRemoteLayout_usesPerNoteFolderWithEmbeddedMedia() {
        assertEquals(
            "MistNote/MistNote开发/v1.1.0 更新待办",
            WebDavSyncManager.buildRemoteNoteDir("MistNote开发", "v1.1.0 更新待办")
        )
        assertEquals(
            "MistNote/MistNote开发/v1.1.0 更新待办/v1.1.0 更新待办.md",
            WebDavSyncManager.buildRemoteNotePath("MistNote开发", "v1.1.0 更新待办")
        )
    }

    @Test
    fun updateChecker_semanticVersionComparison() {
        assertTrue(UpdateChecker.compareSemanticVersions("1.0.4", "v1.1.0") < 0)
        assertEquals(0, UpdateChecker.compareSemanticVersions("1.1.0", "v1.1.0"))
        assertTrue(UpdateChecker.compareSemanticVersions("1.2.0", "v1.1.9") > 0)
        assertTrue(UpdateChecker.compareSemanticVersions("1.1.0", "v2.0.0-beta.1") < 0)
    }
}
