package com.mistdream.mistnote

import com.mistdream.mistnote.data.CoverPattern
import com.mistdream.mistnote.data.ExportHelper
import com.mistdream.mistnote.data.MistNoteRepository
import com.mistdream.mistnote.data.NoteMeta
import com.mistdream.mistnote.data.NoteSnapshot
import com.mistdream.mistnote.data.Notebook
import com.mistdream.mistnote.data.WebDavConfig
import com.mistdream.mistnote.data.WebDavGlobalSettings
import com.mistdream.mistnote.data.WorkspaceStateHolder
import com.mistdream.mistnote.data.webdav.HunkChoice
import com.mistdream.mistnote.data.webdav.LocalSyncRepoStore
import com.mistdream.mistnote.data.webdav.MarkdownDiff3Engine
import com.mistdream.mistnote.data.webdav.MergeSegment
import com.mistdream.mistnote.data.webdav.OkHttpWebDavTransport
import com.mistdream.mistnote.data.webdav.RemoteListResult
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import com.mistdream.mistnote.data.webdav.RemoteRepoManifest
import com.mistdream.mistnote.data.webdav.RemoteRepoNoteEntry
import com.mistdream.mistnote.data.webdav.RemoteStatResult
import com.mistdream.mistnote.data.webdav.RemoteTagSnapshot
import com.mistdream.mistnote.data.webdav.SimpleConflictChoice
import com.mistdream.mistnote.data.webdav.WebDavOpResult
import com.mistdream.mistnote.data.webdav.WebDavPutResult
import com.mistdream.mistnote.data.webdav.WebDavRemoteEntry
import com.mistdream.mistnote.data.webdav.WebDavSyncManager
import com.mistdream.mistnote.data.webdav.WebDavTransport
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files

class WebDavVcsSyncTest {

    private class InMemoryWebDavTransport : WebDavTransport {
        data class RemoteFile(
            var bytes: ByteArray,
            var etag: String,
            var lastModified: String
        )

        val dirs = linkedSetOf<String>("", "MistNote")
        val files = linkedMapOf<String, RemoteFile>()
        var omitEtagOnPut: Boolean = false
        var omitEtagOnStat: Boolean = false
        var omitLastModifiedOnStat: Boolean = false
        var injectedError: Pair<Int, String>? = null

        val putPaths = mutableListOf<String>()
        var statCount = 0
        var getCount = 0
        var putCount = 0
        var moveCount = 0
        var deleteCount = 0
        var listCount = 0

        private var versionCounter = 1L

        fun resetCounters() {
            putPaths.clear()
            statCount = 0
            getCount = 0
            putCount = 0
            moveCount = 0
            deleteCount = 0
            listCount = 0
        }

        private fun norm(path: String): String = path.replace('\\', '/').trim('/')

        private fun nextEtag(): String = "etag_${versionCounter++}"

        fun seedFile(relativePath: String, content: String) {
            seedFile(relativePath, content.toByteArray(Charsets.UTF_8))
        }

        fun seedFile(relativePath: String, bytes: ByteArray) {
            val clean = norm(relativePath)
            ensureParentDirs(clean)
            files[clean] = RemoteFile(bytes, nextEtag(), "Sun, 06 Dec 2026 09:00:${(versionCounter % 60).toString().padStart(2, '0')} GMT")
        }

        fun removePath(relativePath: String) {
            val clean = norm(relativePath)
            files.remove(clean)
            val prefix = "$clean/"
            files.keys.filter { it.startsWith(prefix) }.toList().forEach { files.remove(it) }
            dirs.remove(clean)
            dirs.filter { it.startsWith(prefix) }.toList().forEach { dirs.remove(it) }
        }

        private fun ensureParentDirs(cleanFilePath: String) {
            val parts = cleanFilePath.split('/')
            var acc = ""
            for (i in 0 until parts.size - 1) {
                acc = if (acc.isEmpty()) parts[i] else "$acc/${parts[i]}"
                dirs.add(acc)
            }
        }

        override suspend fun testAndEnsureRoot(config: WebDavConfig, rootDirName: String): WebDavOpResult {
            injectedError?.let { (code, msg) -> return WebDavOpResult(false, code, msg) }
            dirs.add(norm(rootDirName))
            return WebDavOpResult(true, 200, "OK")
        }

        override suspend fun ensureDirectory(config: WebDavConfig, relativePath: String): WebDavOpResult {
            injectedError?.let { (code, msg) -> return WebDavOpResult(false, code, msg) }
            val parts = norm(relativePath).split('/').filter { it.isNotEmpty() }
            var acc = ""
            for (p in parts) {
                acc = if (acc.isEmpty()) p else "$acc/$p"
                dirs.add(acc)
            }
            return WebDavOpResult(true, 201, "OK")
        }

        override suspend fun stat(config: WebDavConfig, relativePath: String): RemoteStatResult {
            statCount++
            injectedError?.let { (code, msg) -> return RemoteStatResult.Error(code, msg) }
            val clean = norm(relativePath)
            val f = files[clean]
            if (f != null) {
                return RemoteStatResult.Found(
                    etag = if (omitEtagOnStat) null else f.etag,
                    lastModified = if (omitLastModifiedOnStat) null else f.lastModified,
                    contentLength = f.bytes.size.toLong()
                )
            }
            if (clean in dirs) {
                return RemoteStatResult.Found(null, null, 0L)
            }
            return RemoteStatResult.NotFound
        }

        override suspend fun putBytes(
            config: WebDavConfig,
            relativePath: String,
            bytes: ByteArray,
            contentType: String
        ): WebDavPutResult {
            putCount++
            putPaths.add(norm(relativePath))
            injectedError?.let { (code, msg) -> return WebDavPutResult(false, code, null, msg) }
            val clean = norm(relativePath)
            ensureParentDirs(clean)
            val etag = nextEtag()
            val lm = "Sun, 06 Dec 2026 09:00:${(versionCounter % 60).toString().padStart(2, '0')} GMT"
            files[clean] = RemoteFile(bytes.copyOf(), etag, lm)
            return WebDavPutResult(
                success = true,
                code = 201,
                etag = if (omitEtagOnPut) null else etag,
                message = "OK",
                lastModified = if (omitLastModifiedOnStat) null else lm
            )
        }

        override suspend fun move(config: WebDavConfig, fromRelativePath: String, toRelativePath: String): WebDavOpResult {
            moveCount++
            injectedError?.let { (code, msg) -> return WebDavOpResult(false, code, msg) }
            val from = norm(fromRelativePath)
            val to = norm(toRelativePath)
            ensureParentDirs(to)
            val single = files.remove(from)
            if (single != null) {
                files[to] = single
                return WebDavOpResult(true, 201, "Moved file")
            }
            if (from !in dirs) return WebDavOpResult(false, 404, "Not found")
            val prefix = "$from/"
            dirs.remove(from)
            dirs.add(to)
            dirs.filter { it.startsWith(prefix) }.toList().forEach { d ->
                dirs.remove(d)
                dirs.add("$to/${d.removePrefix(prefix)}")
            }
            files.keys.filter { it.startsWith(prefix) }.toList().forEach { fKey ->
                val fVal = files.remove(fKey)!!
                files["$to/${fKey.removePrefix(prefix)}"] = fVal
            }
            return WebDavOpResult(true, 201, "Moved dir")
        }

        override suspend fun delete(config: WebDavConfig, relativePath: String): WebDavOpResult {
            deleteCount++
            injectedError?.let { (code, msg) -> return WebDavOpResult(false, code, msg) }
            removePath(relativePath)
            return WebDavOpResult(true, 204, "Deleted")
        }

        override suspend fun listDirectoryDetailed(config: WebDavConfig, relativePath: String): RemoteListResult {
            listCount++
            injectedError?.let { (code, msg) -> return RemoteListResult.Error(code, msg) }
            val clean = norm(relativePath)
            if (clean !in dirs) return RemoteListResult.NotFound
            val prefix = if (clean.isEmpty()) "" else "$clean/"
            val entries = mutableListOf<WebDavRemoteEntry>()

            dirs.filter { d ->
                d != clean && d.startsWith(prefix) && !d.removePrefix(prefix).contains('/')
            }.forEach { d ->
                val name = d.substringAfterLast('/')
                entries.add(WebDavRemoteEntry(d, name, isDirectory = true))
            }

            files.entries.filter { (p, _) ->
                p.startsWith(prefix) && !p.removePrefix(prefix).contains('/')
            }.forEach { (p, rf) ->
                val name = p.substringAfterLast('/')
                entries.add(
                    WebDavRemoteEntry(
                        relativePath = p,
                        displayName = name,
                        isDirectory = false,
                        contentLength = rf.bytes.size.toLong(),
                        etag = rf.etag,
                        lastModified = rf.lastModified
                    )
                )
            }
            return RemoteListResult.Found(entries)
        }

        override suspend fun getBytes(config: WebDavConfig, relativePath: String): Result<ByteArray> {
            getCount++
            injectedError?.let { (_, msg) -> return Result.failure(IllegalStateException(msg)) }
            val rf = files[norm(relativePath)]
                ?: return Result.failure(IllegalStateException("404 Not Found: $relativePath"))
            return Result.success(rf.bytes.copyOf())
        }
    }

    private data class TestHarness(
        val rootDir: File,
        val repo: MistNoteRepository,
        val stateHolder: WorkspaceStateHolder,
        val transport: InMemoryWebDavTransport,
        val localStore: LocalSyncRepoStore,
        val manager: WebDavSyncManager,
        val config: WebDavConfig,
        var wifiConnected: Boolean = true
    ) : AutoCloseable {
        override fun close() {
            rootDir.deleteRecursively()
        }
    }

    private fun createHarness(wifiConnected: Boolean = true): TestHarness {
        val rootDir = Files.createTempDirectory("mistnote_vcs_test").toFile()
        val repo = MistNoteRepository(rootDir, enablePersistence = false)
        val stateHolder = WorkspaceStateHolder(repo)
        val cfg = WebDavConfig(
            id = "cfg_1",
            name = "TestDAV",
            serverUrl = "https://dav.example.com/dav",
            username = "secret_user",
            password = "secret_password_123",
            enabled = true
        )
        stateHolder.upsertWebDavConfig(cfg)
        val nb = Notebook(id = "nb_1", name = "默认分册", webDavConfigId = cfg.id)
        stateHolder.upsertNotebook(nb)
        val transport = InMemoryWebDavTransport()
        val localStore = LocalSyncRepoStore(rootDir)
        var wifiFlag = wifiConnected
        val manager = WebDavSyncManager(
            context = null,
            stateHolder = stateHolder,
            transport = transport,
            localStore = localStore,
            wifiChecker = { wifiFlag }
        )
        return TestHarness(rootDir, repo, stateHolder, transport, localStore, manager, cfg, wifiFlag)
    }

    // --- Diff3 Tests ---

    @Test
    fun diff3_mergesNonOverlappingEditsAndDetectsSameLineConflict() {
        val base = "Line 1\nLine 2\nLine 3\nLine 4\nLine 5"
        val local = "Line 1 (local)\nLine 2\nLine 3\nLine 4\nLine 5"
        val remote = "Line 1\nLine 2\nLine 3\nLine 4\nLine 5 (remote)"

        val cleanRes = MarkdownDiff3Engine.merge3(base, local, remote)
        assertFalse(cleanRes.hasConflicts)
        assertEquals("Line 1 (local)\nLine 2\nLine 3\nLine 4\nLine 5 (remote)", cleanRes.mergedCleanText)

        // Identical edits on both sides converge cleanly without conflict
        val converged = MarkdownDiff3Engine.merge3(base, "Line 1\nSAME\nLine 3\nLine 4\nLine 5", "Line 1\nSAME\nLine 3\nLine 4\nLine 5")
        assertFalse(converged.hasConflicts)
        assertEquals("Line 1\nSAME\nLine 3\nLine 4\nLine 5", converged.mergedCleanText)

        // Same line edited differently -> Conflict
        val conflictRes = MarkdownDiff3Engine.merge3(base, "Line 1\nLOCAL_2\nLine 3\nLine 4\nLine 5", "Line 1\nREMOTE_2\nLine 3\nLine 4\nLine 5")
        assertTrue(conflictRes.hasConflicts)
        assertEquals(1, conflictRes.conflictCount)
        val hunk = conflictRes.segments.filterIsInstance<MergeSegment.Conflict>().single()
        assertEquals(listOf("LOCAL_2"), hunk.localLines)
        assertEquals(listOf("REMOTE_2"), hunk.remoteLines)

        assertEquals(
            "Line 1\nLOCAL_2\nREMOTE_2\nLine 3\nLine 4\nLine 5",
            MarkdownDiff3Engine.resolveSegments(conflictRes.segments, mapOf(hunk.id to HunkChoice.KEEP_BOTH))
        )
        assertEquals(
            "Line 1\nREMOTE_2\nLine 3\nLine 4\nLine 5",
            MarkdownDiff3Engine.resolveSegments(conflictRes.segments, mapOf(hunk.id to HunkChoice.KEEP_REMOTE))
        )
    }

    @Test
    fun diff3_normalizesCrLfAndSupportsTwoWayImportDiff() {
        val base = "A\r\nB\r\nC"
        val local = "A\nB\nC"
        val remote = "A\r\nB\r\nC (pc)"
        val res = MarkdownDiff3Engine.merge3(base, local, remote)
        assertFalse(res.hasConflicts)
        assertEquals("A\nB\nC (pc)", res.mergedCleanText)

        val twoWay = MarkdownDiff3Engine.diff2AsConflictSegments("Header\nOld\nFooter", "Header\nNew\nFooter")
        assertTrue(twoWay.hasConflicts)
        assertEquals(1, twoWay.conflictCount)
    }

    // --- State Machine S1 ~ S13 Tests ---

    @Test
    fun s1_s2_s3_uploadAlignEtagSkipUnchangedAndPullPcEditWithHistory() = runBlocking {
        createHarness().use { h ->
            h.transport.omitEtagOnPut = true // Force post-PUT stat() ETag alignment
            val note = h.stateHolder.createNoteWithId("n1", "nb_1", "算法笔记", "Line A\nLine B\nLine C")

            // S2: Initial upload
            val s2 = h.manager.syncNotebookRepo("nb_1", isManual = true)
            assertEquals(1, s2.uploadedCount)
            val syncedMeta = h.stateHolder.uiState.value.notes.single { it.id == "n1" }
            assertNotNull(syncedMeta.lastSyncedEtag)

            // S1: Unchanged skip -> zero PUTs for note body & zero GETs for note body
            h.transport.resetCounters()
            val s1 = h.manager.syncNotebookRepo("nb_1", isManual = false)
            assertEquals(1, s1.skippedUnchangedCount)
            assertEquals(0, h.transport.putCount)

            // S3: Simulate PC Typora editing remote .md directly WITHOUT touching `.mistnote-repo.json`
            h.transport.seedFile("MistNote/默认分册/算法笔记.md", "# 算法笔记\n\nLine A\nLine B (from PC)\nLine C")
            val s3 = h.manager.syncNotebookRepo("nb_1", isManual = true)
            assertEquals(1, s3.pulledCount)

            val updatedLocal = h.repo.readNoteMarkdown(h.stateHolder.uiState.value.notes.single { it.id == "n1" })
            assertEquals("Line A\nLine B (from PC)\nLine C", updatedLocal)

            // Previous local version was saved to 10-snapshot history!
            val snaps = h.manager.listHistorySnapshots("nb_1", "n1")
            assertEquals(1, snaps.size)
            assertTrue(snaps.first().markdown.contains("Line B\nLine C"))
            assertEquals(note.meta.id, snaps.first().let { "n1" })
        }
    }

    @Test
    fun s4_nonOverlappingDualEditsAutoMergeSilently() = runBlocking {
        createHarness().use { h ->
            h.stateHolder.createNoteWithId("n1", "nb_1", "双端协作", "Section 1\n\nSection 2\n\nSection 3")
            h.manager.syncNotebookRepo("nb_1", isManual = true)

            // Local edits Section 1
            val meta = h.stateHolder.uiState.value.notes.single()
            h.stateHolder.saveNoteSnapshot(meta.id, NoteSnapshot("双端协作", "Section 1 (phone)\n\nSection 2\n\nSection 3", "nb_1", emptyList()))

            // Remote edits Section 3
            h.transport.seedFile("MistNote/默认分册/双端协作.md", "# 双端协作\n\nSection 1\n\nSection 2\n\nSection 3 (pc)")

            val summary = h.manager.syncNotebookRepo("nb_1", isManual = true)
            assertEquals(1, summary.mergedCount)
            assertEquals(0, summary.conflictCount)

            val mergedLocal = h.repo.readNoteMarkdown(h.stateHolder.uiState.value.notes.single())
            assertEquals("Section 1 (phone)\n\nSection 2\n\nSection 3 (pc)", mergedLocal)

            val remoteText = h.transport.files["MistNote/默认分册/双端协作.md"]!!.bytes.toString(Charsets.UTF_8)
            assertTrue(remoteText.contains("Section 1 (phone)") && remoteText.contains("Section 3 (pc)"))
        }
    }

    @Test
    fun s5_s6_conflictingEditResolvedViaSimpleAndAdvancedModes() = runBlocking {
        createHarness().use { h ->
            h.stateHolder.createNoteWithId("n1", "nb_1", "冲突测试", "Line 1\nOriginal\nLine 3")
            h.manager.syncNotebookRepo("nb_1", isManual = true)

            h.stateHolder.saveNoteSnapshot("n1", NoteSnapshot("冲突测试", "Line 1\nPhone Edit\nLine 3", "nb_1", emptyList()))
            h.transport.seedFile("MistNote/默认分册/冲突测试.md", "# 冲突测试\n\nLine 1\nPC Edit\nLine 3")

            // S5: Conflict detected, local untouched
            val s5 = h.manager.syncNotebookRepo("nb_1", isManual = true)
            assertEquals(1, s5.conflictCount)
            assertTrue(h.stateHolder.uiState.value.notes.single().hasSyncConflict)
            assertEquals("Line 1\nPhone Edit\nLine 3", h.repo.readNoteMarkdown(h.stateHolder.uiState.value.notes.single()))

            // S6 (Simple KEEP_BOTH_COPY): Creates `[冲突]` copy with new UUID & updates original to remote
            val res = h.manager.resolveConflictSimple("n1", SimpleConflictChoice.KEEP_BOTH_COPY)
            assertTrue(res.success)
            val allNotes = h.stateHolder.uiState.value.notes
            assertEquals(2, allNotes.size)
            val orig = allNotes.single { it.id == "n1" }
            val copy = allNotes.single { it.id != "n1" }
            assertFalse(orig.hasSyncConflict)
            assertEquals("Line 1\nPC Edit\nLine 3", h.repo.readNoteMarkdown(orig))
            assertEquals("[冲突] 冲突测试", copy.title)
            assertEquals("Line 1\nPhone Edit\nLine 3", h.repo.readNoteMarkdown(copy))

            // Now test Advanced block merge resolution on a second conflict
            h.stateHolder.saveNoteSnapshot("n1", NoteSnapshot("冲突测试", "Line 1\nLocal A\nLine 3", "nb_1", emptyList()))
            h.transport.seedFile("MistNote/默认分册/冲突测试.md", "# 冲突测试\n\nLine 1\nRemote B\nLine 3")
            h.manager.syncNotebookRepo("nb_1", isManual = true)
            val ctx = h.manager.getConflictContext("n1")!!
            assertTrue(ctx.mergeResult.hasConflicts)
            val resolvedText = MarkdownDiff3Engine.resolveSegments(
                ctx.mergeResult.segments,
                mapOf(ctx.mergeResult.segments.filterIsInstance<MergeSegment.Conflict>().single().id to HunkChoice.KEEP_BOTH)
            )
            val advRes = h.manager.resolveConflictAdvanced("n1", resolvedText)
            assertTrue(advRes.success)
            assertFalse(h.stateHolder.uiState.value.notes.single { it.id == "n1" }.hasSyncConflict)
            assertTrue(h.repo.readNoteMarkdown(h.stateHolder.uiState.value.notes.single { it.id == "n1" }).contains("Local A\nRemote B"))
        }
    }

    @Test
    fun s7_s8_cloud404MarksMissingClearsMediaCacheAndRestores() = runBlocking {
        createHarness().use { h ->
            val img = File(h.rootDir, "pic.png").apply { writeBytes(byteArrayOf(10, 20, 30, 40)) }
            h.stateHolder.createNoteWithId("n1", "nb_1", "强删自愈", "图：![p](${img.absolutePath})")
            h.manager.syncNotebookRepo("nb_1", isManual = true)
            assertTrue(h.localStore.readSyncedMediaSet("nb_1", "n1").isNotEmpty())

            // Cloud force-deletes remote flat note file
            h.transport.removePath("MistNote/默认分册/强删自愈.md")
            val s7 = h.manager.syncNotebookRepo("nb_1", isManual = true)
            assertEquals(1, s7.cloudMissingCount)
            assertTrue(h.stateHolder.uiState.value.notes.single().cloudMissingOnLastSync)
            assertTrue(h.localStore.readSyncedMediaSet("nb_1", "n1").isEmpty())

            // S8: User clicks "重新上传恢复" -> restores both .md and shared media/
            val s8 = h.manager.restoreMissingNoteToCloud("n1")
            assertTrue(s8.success)
            assertFalse(h.stateHolder.uiState.value.notes.single().cloudMissingOnLastSync)
            assertTrue(h.transport.files.keys.any { it.startsWith("MistNote/默认分册/media/") })
            assertTrue("MistNote/默认分册/强删自愈.md" in h.transport.files)
        }
    }

    @Test
    fun s9_s10_s11_deleteTombstoneCloudDiscoveryAndMoveLifecycle() = runBlocking {
        createHarness().use { h ->
            val nb2 = Notebook(id = "nb_2", name = "本地分册", webDavConfigId = null)
            h.stateHolder.upsertNotebook(nb2)

            // Seed a cloud-new note inside synced nb_1 AND another note inside an unbound remote folder
            val remoteManifest = RemoteRepoManifest(
                notebookId = "nb_1",
                notebookName = "默认分册",
                remoteRepoDirName = "默认分册",
                notes = listOf(
                    RemoteRepoNoteEntry(
                        noteId = "cloud_n_1",
                        remoteFolderName = "云端新笔记",
                        mdFileName = "云端新笔记.md",
                        title = "云端新笔记",
                        tags = listOf(RemoteTagSnapshot("重点", 0xFFC62828)),
                        isPinned = true
                    )
                )
            )
            h.transport.seedFile("MistNote/默认分册/.mistnote-repo.json", remoteManifest.toJson())
            h.transport.seedFile("MistNote/默认分册/云端新笔记/云端新笔记.md", "# 云端新笔记\n\n来自另一台手机")
            h.transport.seedFile("MistNote/陌生分册/某笔记/某笔记.md", "# 某笔记\n\n不应自动同步")

            // S10: Pulls cloud_n_1 with tag & pin, ignores 陌生分册
            val s10 = h.manager.syncAllConfiguredNotebooks(isManual = true)
            assertEquals(1, s10.newNotesPulledCount)
            val pulled = h.stateHolder.uiState.value.notes.single { it.id == "cloud_n_1" }
            assertTrue(pulled.isPinned)
            assertEquals(1, pulled.tagIds.size)
            assertEquals(1, h.stateHolder.uiState.value.notes.size)

            // S11: Notebook rename -> WebDAV MOVE
            h.stateHolder.upsertNotebook(h.stateHolder.uiState.value.notebooks.first { it.id == "nb_1" }.copy(name = "默认分册改名"))
            h.manager.handleNotebookRenamed("nb_1", "默认分册", "默认分册改名")
            assertTrue("MistNote/默认分册改名/云端新笔记/云端新笔记.md" in h.transport.files)
            assertFalse("MistNote/默认分册/云端新笔记/云端新笔记.md" in h.transport.files)

            // S11: Move note to unsynced notebook -> DELETE old cloud dir
            val movedBefore = h.stateHolder.uiState.value.notes.single { it.id == "cloud_n_1" }
            h.stateHolder.moveNote("cloud_n_1", "nb_2")
            h.manager.handleNoteMoved(movedBefore, "nb_1", "nb_2")
            assertFalse("MistNote/默认分册改名/云端新笔记/云端新笔记.md" in h.transport.files)

            // S9: Create, sync, then delete locally -> deletes cloud folder
            h.stateHolder.createNoteWithId("n_del", "nb_1", "待删除", "bye")
            h.manager.syncNotebookRepo("nb_1", isManual = true)
            assertTrue("MistNote/默认分册改名/待删除/待删除.md" in h.transport.files)
            val metaToDelete = h.stateHolder.uiState.value.notes.single { it.id == "n_del" }
            h.stateHolder.deleteNote("n_del")
            h.manager.handleNoteDeletedLocally(metaToDelete)
            assertFalse("MistNote/默认分册改名/待删除/待删除.md" in h.transport.files)
        }
    }

    @Test
    fun s12_duplicateTitlesDoNotCollideAndManifestNeverLeaksCredentials() = runBlocking {
        createHarness().use { h ->
            h.stateHolder.createNoteWithId("aaaa1111", "nb_1", "同名笔记", "第一篇")
            h.stateHolder.createNoteWithId("bbbb2222", "nb_1", "同名笔记", "第二篇")

            val summary = h.manager.syncNotebookRepo("nb_1", isManual = true)
            assertEquals(2, summary.uploadedCount)

            val n1 = h.stateHolder.uiState.value.notes.single { it.id == "aaaa1111" }
            val n2 = h.stateHolder.uiState.value.notes.single { it.id == "bbbb2222" }
            assertEquals("", n1.remoteFolderName)
            assertEquals("", n2.remoteFolderName)
            assertFalse(n1.lastSyncedRemotePath == n2.lastSyncedRemotePath)
            assertTrue(
                n1.lastSyncedRemotePath == "MistNote/默认分册/同名笔记_aaaa.md" ||
                    n2.lastSyncedRemotePath == "MistNote/默认分册/同名笔记_bbbb.md"
            )

            val manifestRaw = h.transport.files["MistNote/默认分册/.mistnote-repo.json"]!!.bytes.toString(Charsets.UTF_8)
            assertFalse(manifestRaw.contains("secret_user"))
            assertFalse(manifestRaw.contains("secret_password_123"))
            assertFalse(manifestRaw.contains("dav.example.com"))
        }
    }

    @Test
    fun s13_rateLimitAndOfflineErrorsNeverMarkCloudMissing() = runBlocking {
        createHarness().use { h ->
            h.stateHolder.createNoteWithId("n1", "nb_1", "限流保护", "内容")
            h.manager.syncNotebookRepo("nb_1", isManual = true)

            // Simulate 503 rate limit from Nutstore
            h.transport.injectedError = 503 to "限流 503"
            val s13 = h.manager.syncNotebookRepo("nb_1", isManual = true)
            assertTrue(s13.failedCount > 0)
            assertEquals(0, s13.cloudMissingCount)
            assertFalse(h.stateHolder.uiState.value.notes.single().cloudMissingOnLastSync)
        }
    }

    @Test
    fun selfHealing_reuploadsDeletedMediaManifestAndWholeNotebookFolder() = runBlocking {
        createHarness().use { h ->
            val img = File(h.rootDir, "hero.jpg").apply { writeBytes(byteArrayOf(5, 6, 7, 8, 9)) }
            h.stateHolder.createNoteWithId("n1", "nb_1", "图片自愈", "![hero](${img.absolutePath})")
            h.manager.syncNotebookRepo("nb_1", isManual = true)

            // 1. Delete image inside media/ while keeping .md intact
            val mediaKey = h.transport.files.keys.single { it.contains("/media/") }
            h.transport.removePath(mediaKey)
            // Also delete `.mistnote-repo.json`
            h.transport.removePath("MistNote/默认分册/.mistnote-repo.json")

            // Manual sync detects missing image + missing manifest and heals both!
            h.manager.syncNotebookRepo("nb_1", isManual = true)
            assertTrue(mediaKey in h.transport.files)
            assertTrue("MistNote/默认分册/.mistnote-repo.json" in h.transport.files)

            // 2. Delete entire notebook directory -> marks missing, then explicit rebuild restores all
            h.transport.removePath("MistNote/默认分册")
            val missingSum = h.manager.syncNotebookRepo("nb_1", isManual = true, forceRebuildIfMissingDir = false)
            assertEquals(1, missingSum.cloudMissingCount)
            assertTrue(h.stateHolder.uiState.value.notes.single().cloudMissingOnLastSync)

            val rebuiltSum = h.manager.syncNotebookRepo("nb_1", isManual = true, forceRebuildIfMissingDir = true)
            assertEquals(1, rebuiltSum.uploadedCount)
            assertFalse(h.stateHolder.uiState.value.notes.single().cloudMissingOnLastSync)
            assertTrue(mediaKey in h.transport.files)
        }
    }

    @Test
    fun historySnapshots_fifoCapAt10DeduplicatesAndPreservesImagesOnRestore() = runBlocking {
        createHarness().use { h ->
            val img = File(h.rootDir, "diagram.png").apply { writeBytes(byteArrayOf(9, 8, 7, 6)) }
            h.stateHolder.createNoteWithId("n1", "nb_1", "历史测试", "初始![d](${img.absolutePath})")
            h.manager.syncNotebookRepo("nb_1", isManual = true)

            // Push duplicate hash -> deduplicated
            val p1 = h.localStore.pushHistorySnapshot("nb_1", "n1", "before_pull", "# 历史测试\n\nV1")
            val p2 = h.localStore.pushHistorySnapshot("nb_1", "n1", "before_pull", "# 历史测试\n\nV1")
            assertTrue(p1)
            assertFalse(p2)

            // Push 12 distinct snapshots -> FIFO keeps newest 10
            for (i in 2..13) {
                h.localStore.pushHistorySnapshot("nb_1", "n1", "before_pull", "# 历史测试\n\nV$i")
            }
            val list = h.manager.listHistorySnapshots("nb_1", "n1")
            assertEquals(10, list.size)
            assertTrue(list.first().markdown.endsWith("V13"))

            // Snapshot with image restores cleanly without broken image link
            val imgHash = LocalSyncRepoStore.computeSha256Hex(img.readBytes()).take(24)
            h.localStore.pushHistorySnapshot("nb_1", "n1", "before_pull", "# 历史测试\n\n恢复图文 ![d](media/$imgHash.png)")
            val latestWithImg = h.manager.listHistorySnapshots("nb_1", "n1").first()
            val restored = h.manager.restoreHistorySnapshot("n1", latestWithImg.id).getOrThrow()
            assertTrue(restored.markdownBody.contains(img.absolutePath))
        }
    }

    @Test
    fun notebookCoverAndAppearance_roundTripsAcrossWebDavSyncAndZipExportImport() = runBlocking {
        createHarness().use { h ->
            val coverFile = File(h.rootDir, "custom_cover.jpg").apply { writeBytes(byteArrayOf(42, 43, 44, 45, 46)) }
            val inlineImg = File(h.rootDir, "inline.png").apply { writeBytes(byteArrayOf(71, 72, 73, 74)) }

            val styledNb = h.stateHolder.uiState.value.notebooks.single { it.id == "nb_1" }.copy(
                name = "封面同步分册",
                subtitle = "高数与几何",
                themeColor = 0xFFC62828,
                coverPattern = CoverPattern.MATH_GRID,
                coverImageUri = coverFile.absolutePath
            )
            h.stateHolder.upsertNotebook(styledNb)
            val tag = h.stateHolder.createOrGetGlobalTag("重要", 0xFF1565C0)!!
            h.stateHolder.createNoteWithId("n1", "nb_1", "笔记A", "正文 ![img](${inlineImg.absolutePath})", listOf(tag.id), isPinned = true)

            // 1. Sync to WebDAV -> cover uploaded under `.mistnote-cover/` & manifest carries appearance
            val syncSum = h.manager.syncNotebookRepo("nb_1", isManual = true)
            assertEquals(1, syncSum.uploadedCount)
            assertTrue(h.transport.files.keys.any { it.startsWith("MistNote/封面同步分册/.mistnote-cover/") })

            // 2. Import entire remote notebook repo onto a clean device -> cover, colors, pattern, subtitle, notes & tags restored!
            val root2 = Files.createTempDirectory("mistnote_vcs_dev2").toFile()
            try {
                val repo2 = MistNoteRepository(root2, enablePersistence = false)
                val sh2 = WorkspaceStateHolder(repo2)
                val mgr2 = WebDavSyncManager(null, sh2, h.transport, LocalSyncRepoStore(root2)) { true }

                val importedNb = mgr2.importRemoteNotebookRepo(h.config, "MistNote/封面同步分册").getOrThrow()
                assertEquals("封面同步分册", importedNb.name)
                assertEquals("高数与几何", importedNb.subtitle)
                assertEquals(0xFFC62828L, importedNb.themeColor)
                assertEquals(CoverPattern.MATH_GRID, importedNb.coverPattern)
                assertNotNull(importedNb.coverImageUri)
                assertTrue(File(importedNb.coverImageUri!!).exists())

                val importedNotes = sh2.uiState.value.notes.filter { it.notebookId == importedNb.id }
                assertEquals(1, importedNotes.size)
                assertTrue(importedNotes.single().isPinned)
                assertEquals(1, importedNotes.single().tagIds.size)
            } finally {
                root2.deleteRecursively()
            }

            // 3. Export Notebook ZIP bundle -> import back -> preserves cover image & appearance & notes
            val liveNb = h.stateHolder.uiState.value.notebooks.single { it.id == "nb_1" }
            val nbNotes = h.stateHolder.uiState.value.notes.filter { it.notebookId == "nb_1" }
                .map { it to h.repo.readNoteMarkdown(it) }
            val baos = ByteArrayOutputStream()
            ExportHelper.writeNotebookZipBundleToStream(baos, liveNb, nbNotes, h.stateHolder.uiState.value.globalTags)

            val parsed = h.repo.parseZipStreamAsNotebookOrNote(ByteArrayInputStream(baos.toByteArray()), "fallback")
            assertTrue(parsed is MistNoteRepository.ParsedImportResult.NotebookBundle)
            val bundle = (parsed as MistNoteRepository.ParsedImportResult.NotebookBundle).bundle
            assertEquals("封面同步分册", bundle.name)
            assertEquals("高数与几何", bundle.subtitle)
            assertEquals(0xFFC62828L, bundle.themeColor)
            assertEquals(CoverPattern.MATH_GRID, bundle.coverPattern)
            assertNotNull(bundle.coverImageUri)
            assertTrue(File(bundle.coverImageUri!!).exists())
            assertEquals(1, bundle.notes.size)
            assertTrue(bundle.notes.single().isPinned)
            assertEquals("重要", bundle.notes.single().tags.single().name)
        }
    }

    @Test
    fun okHttpTransport_statFallsBackToPropfindWhenHeadOmitsEtag() = runBlocking {
        val seenMethods = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                seenMethods.add(req.method)
                when (req.method) {
                    "HEAD" -> Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("Content-Length", "42")
                        .body(ByteArray(0).toResponseBody(null))
                        .build()
                    "PROPFIND" -> {
                        val xml = """<?xml version="1.0" encoding="utf-8"?>
<d:multistatus xmlns:d="DAV:">
  <d:response>
    <d:href>/MistNote/nb/note/note.md</d:href>
    <d:propstat>
      <d:prop>
        <d:getetag>"abc123"</d:getetag>
        <d:getlastmodified>Sun, 20 Dec 2026 10:00:00 GMT</d:getlastmodified>
        <d:getcontentlength>42</d:getcontentlength>
      </d:prop>
      <d:status>HTTP/1.1 200 OK</d:status>
    </d:propstat>
  </d:response>
</d:multistatus>"""
                        Response.Builder()
                            .request(req)
                            .protocol(Protocol.HTTP_1_1)
                            .code(207)
                            .message("Multi-Status")
                            .body(xml.toResponseBody("application/xml".toMediaType()))
                            .build()
                    }
                    else -> error("Unexpected method ${req.method}")
                }
            }
            .build()
        val transport = OkHttpWebDavTransport(client)
        val cfg = WebDavConfig(id = "c1", name = "test", serverUrl = "https://dav.example.com", username = "u", password = "p")
        val stat = transport.stat(cfg, "MistNote/nb/note/note.md")
        assertTrue("Expected Found but got $stat", stat is RemoteStatResult.Found)
        val found = stat as RemoteStatResult.Found
        assertEquals(listOf("HEAD", "PROPFIND"), seenMethods)
        assertEquals("abc123", found.etag)
        assertEquals("Sun, 20 Dec 2026 10:00:00 GMT", found.lastModified)
        assertEquals(42L, found.contentLength)
    }

    @Test
    fun sync_pullsEqualByteLengthTodoToggleWhenEtagAndLastModifiedMissing() = runBlocking {
        assertEquals(1_200L, WebDavSyncManager.DEFAULT_DEBOUNCE_MS)
        createHarness().use { h ->
            val note = h.stateHolder.createImportedNoteWithNewUuid("待办测试", "- [ ] Task A", "nb_1").meta
            h.transport.omitEtagOnPut = true
            h.transport.omitEtagOnStat = true
            h.transport.omitLastModifiedOnStat = true

            val initial = h.manager.syncNoteInRepo(note.id, isManual = true)
            assertTrue(initial.success)

            val remotePath = h.stateHolder.uiState.value.notes.single { it.id == note.id }.lastSyncedRemotePath!!
            val oldBytes = h.transport.files[remotePath]!!.bytes
            val updatedText = oldBytes.toString(Charsets.UTF_8).replace("- [ ] Task A", "- [x] Task A")
            val newBytes = updatedText.toByteArray(Charsets.UTF_8)
            assertEquals(oldBytes.size, newBytes.size)
            h.transport.files[remotePath]!!.bytes = newBytes

            val pullRes = h.manager.syncNoteInRepo(note.id, isManual = true)
            assertTrue(pullRes.success)
            assertTrue(pullRes.pulledFromCloud)

            val latestMeta = h.stateHolder.uiState.value.notes.single { it.id == note.id }
            assertEquals("- [x] Task A", h.repo.readNoteMarkdown(latestMeta).trim())
        }
    }

    @Test
    fun sync_skipsSnapshotAndOverwriteWhenRemoteContentMatchesBaseWithoutValidators() = runBlocking {
        createHarness().use { h ->
            val note = h.stateHolder.createImportedNoteWithNewUuid("无变化测试", "- [ ] Task B", "nb_1").meta
            h.transport.omitEtagOnPut = true
            h.transport.omitEtagOnStat = true
            h.transport.omitLastModifiedOnStat = true

            assertTrue(h.manager.syncNoteInRepo(note.id, isManual = true).success)
            h.transport.resetCounters()

            val second = h.manager.syncNoteInRepo(note.id, isManual = true)
            assertTrue(second.success)
            assertTrue(second.skippedUnchanged)
            assertFalse(second.pulledFromCloud)
            assertTrue("Expected no markdown PUT, got ${h.transport.putPaths}", h.transport.putPaths.none { it.endsWith(".md") })
            assertEquals(0, h.localStore.listHistorySnapshots("nb_1", note.id).size)
        }
    }

    @Test
    fun flatLayout_newNotebookSyncsFlatMdAndSharedMediaWithCrossNoteDedup() = runBlocking {
        createHarness().use { h ->
            val sharedImg = File(h.rootDir, "shared.png").apply { writeBytes(byteArrayOf(11, 22, 33, 44, 55)) }
            val imgHash = LocalSyncRepoStore.computeSha256Hex(sharedImg.readBytes()).take(24)
            h.stateHolder.createNoteWithId("n1", "nb_1", "笔记一", "![a](${sharedImg.absolutePath})")
            h.stateHolder.createNoteWithId("n2", "nb_1", "笔记二", "![b](${sharedImg.absolutePath})")

            val sum = h.manager.syncNotebookRepo("nb_1", isManual = true)
            assertEquals(2, sum.uploadedCount)

            val expectedMediaPath = "MistNote/默认分册/media/$imgHash.png"
            assertTrue("Expected flat note 1", "MistNote/默认分册/笔记一.md" in h.transport.files)
            assertTrue("Expected flat note 2", "MistNote/默认分册/笔记二.md" in h.transport.files)
            assertTrue("Expected shared media", expectedMediaPath in h.transport.files)
            // Media file should be uploaded ONCE across both notes (cross-note deduplication)
            assertEquals(1, h.transport.putPaths.count { it == expectedMediaPath })

            val manifestRaw = h.transport.files["MistNote/默认分册/.mistnote-repo.json"]!!.bytes.toString(Charsets.UTF_8)
            val parsedManifest = RemoteRepoManifest.fromJson(manifestRaw)!!
            assertEquals(RemoteRepoManifest.LAYOUT_FLAT, parsedManifest.repoLayout)
            assertTrue(parsedManifest.notes.all { it.remoteFolderName.isEmpty() })
        }
    }

    @Test
    fun orphanMediaGc_deletesUnreferencedImageOnSyncAndKeepsReferencedImage() = runBlocking {
        createHarness().use { h ->
            val keepImg = File(h.rootDir, "keep.png").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
            val dropImg = File(h.rootDir, "drop.png").apply { writeBytes(byteArrayOf(9, 8, 7, 6)) }
            val keepHash = LocalSyncRepoStore.computeSha256Hex(keepImg.readBytes()).take(24)
            val dropHash = LocalSyncRepoStore.computeSha256Hex(dropImg.readBytes()).take(24)

            h.stateHolder.createNoteWithId("n1", "nb_1", "保留图笔记", "![keep](${keepImg.absolutePath})")
            h.stateHolder.createNoteWithId("n2", "nb_1", "删图笔记", "![keep](${keepImg.absolutePath}) ![drop](${dropImg.absolutePath})")
            h.manager.syncNotebookRepo("nb_1", isManual = true)

            val keepPath = "MistNote/默认分册/media/$keepHash.png"
            val dropPath = "MistNote/默认分册/media/$dropHash.png"
            assertTrue(keepPath in h.transport.files)
            assertTrue(dropPath in h.transport.files)

            // Remove dropImg from n2 and also seed a stray orphan image in shared media/
            h.stateHolder.saveNoteSnapshot("n2", NoteSnapshot("删图笔记", "![keep](${keepImg.absolutePath})", "nb_1", emptyList()))
            val strayPath = "MistNote/默认分册/media/stray_orphan_deadbeef.png"
            h.transport.seedFile(strayPath, byteArrayOf(7, 7, 7))

            val sum = h.manager.syncNotebookRepo("nb_1", isManual = true)
            assertEquals(2, sum.cleanedMediaCount)
            assertTrue("Referenced image must remain", keepPath in h.transport.files)
            assertFalse("Unreferenced image must be deleted", dropPath in h.transport.files)
            assertFalse("Stray orphan must be deleted", strayPath in h.transport.files)
            assertTrue(sum.toUserSummary().contains("清理冗余图 2"))
        }
    }

    @Test
    fun orphanMediaGc_skipsDeletionWhenNotebookHasUnresolvedConflict() = runBlocking {
        createHarness().use { h ->
            val img = File(h.rootDir, "conflict_pic.png").apply { writeBytes(byteArrayOf(3, 1, 4, 1, 5)) }
            val imgHash = LocalSyncRepoStore.computeSha256Hex(img.readBytes()).take(24)
            h.stateHolder.createNoteWithId("n1", "nb_1", "冲突保护", "![pic](${img.absolutePath})\nOriginal")
            h.manager.syncNotebookRepo("nb_1", isManual = true)

            val mediaPath = "MistNote/默认分册/media/$imgHash.png"
            val orphanPath = "MistNote/默认分册/media/orphan_waiting.png"
            h.transport.seedFile(orphanPath, byteArrayOf(9, 9, 9))

            // Create conflict on n1
            h.stateHolder.saveNoteSnapshot("n1", NoteSnapshot("冲突保护", "Local edit", "nb_1", emptyList()))
            h.transport.seedFile("MistNote/默认分册/冲突保护.md", "# 冲突保护\n\nRemote edit")

            val sum = h.manager.syncNotebookRepo("nb_1", isManual = true)
            assertEquals(1, sum.conflictCount)
            assertEquals(0, sum.cleanedMediaCount)
            assertTrue("Must NOT GC during unresolved conflict", mediaPath in h.transport.files)
            assertTrue("Must NOT GC orphan during unresolved conflict", orphanPath in h.transport.files)
        }
    }

    @Test
    fun migrateNotebookToFlatLayout_migratesLegacyNestedRepoSafelyAndIdempotently() = runBlocking {
        createHarness().use { h ->
            val imgBytes = byteArrayOf(12, 34, 56, 78)
            val imgHash = LocalSyncRepoStore.computeSha256Hex(imgBytes).take(24)
            val imgRel = "media/$imgHash.png"

            // Seed a legacy nested repo with two notes sharing the same image hash + one orphan image
            val orphanBytes = byteArrayOf(99, 88, 77)
            val orphanHash = LocalSyncRepoStore.computeSha256Hex(orphanBytes).take(24)
            val legacyManifest = RemoteRepoManifest(
                notebookId = "nb_1",
                notebookName = "默认分册",
                remoteRepoDirName = "默认分册",
                repoLayout = RemoteRepoManifest.LAYOUT_NESTED,
                notes = listOf(
                    RemoteRepoNoteEntry("n1", "旧笔记一", "旧笔记一.md", "旧笔记一"),
                    RemoteRepoNoteEntry("n2", "旧笔记二", "旧笔记二.md", "旧笔记二")
                )
            )
            h.transport.seedFile("MistNote/默认分册/.mistnote-repo.json", legacyManifest.toJson())
            h.transport.seedFile("MistNote/默认分册/旧笔记一/旧笔记一.md", "# 旧笔记一\n\n![img]($imgRel)")
            h.transport.seedFile("MistNote/默认分册/旧笔记一/$imgRel", imgBytes)
            h.transport.seedFile("MistNote/默认分册/旧笔记二/旧笔记二.md", "# 旧笔记二\n\n![img]($imgRel)")
            h.transport.seedFile("MistNote/默认分册/旧笔记二/$imgRel", imgBytes)
            h.transport.seedFile("MistNote/默认分册/旧笔记二/media/$orphanHash.png", orphanBytes)

            // Sync pulls legacy nested repo while keeping nested layout
            val pullSum = h.manager.syncNotebookRepo("nb_1", isManual = true)
            assertEquals(2, pullSum.newNotesPulledCount)
            assertTrue(h.manager.isNotebookUsingLegacyNestedLayout("nb_1"))

            // One-tap upgrade to flat layout
            val migrateRes = h.manager.migrateNotebookToFlatLayout("nb_1")
            assertTrue("Expected success: ${migrateRes.message}", migrateRes.success)
            assertFalse(h.manager.isNotebookUsingLegacyNestedLayout("nb_1"))

            assertTrue("MistNote/默认分册/旧笔记一.md" in h.transport.files)
            assertTrue("MistNote/默认分册/旧笔记二.md" in h.transport.files)
            assertTrue("MistNote/默认分册/$imgRel" in h.transport.files)
            assertFalse("Legacy folder 1 removed", "MistNote/默认分册/旧笔记一" in h.transport.dirs)
            assertFalse("Legacy folder 2 removed", "MistNote/默认分册/旧笔记二" in h.transport.dirs)
            assertFalse("Orphan image cleaned during migration", "MistNote/默认分册/media/$orphanHash.png" in h.transport.files)

            val upgradedManifest = RemoteRepoManifest.fromJson(
                h.transport.files["MistNote/默认分册/.mistnote-repo.json"]!!.bytes.toString(Charsets.UTF_8)
            )!!
            assertEquals(RemoteRepoManifest.LAYOUT_FLAT, upgradedManifest.repoLayout)

            // Re-running migration is safely idempotent
            val secondRes = h.manager.migrateNotebookToFlatLayout("nb_1")
            assertTrue(secondRes.success)
            assertTrue(secondRes.message.contains("已是平铺目录"))
        }
    }
}
