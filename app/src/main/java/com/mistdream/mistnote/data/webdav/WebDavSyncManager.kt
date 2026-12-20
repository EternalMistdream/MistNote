package com.mistdream.mistnote.data.webdav

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.mistdream.mistnote.data.CoverPattern
import com.mistdream.mistnote.data.CoverPreset
import com.mistdream.mistnote.data.ExportHelper
import com.mistdream.mistnote.data.MistNoteRepository
import com.mistdream.mistnote.data.NoteDocument
import com.mistdream.mistnote.data.NoteMeta
import com.mistdream.mistnote.data.NoteSyncUiState
import com.mistdream.mistnote.data.Notebook
import com.mistdream.mistnote.data.RelativeImageResolver
import com.mistdream.mistnote.data.SyncStatusKind
import com.mistdream.mistnote.data.WebDavConfig
import com.mistdream.mistnote.data.WorkspaceStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.net.URLDecoder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class WebDavAttachmentRef(
    val sourceFile: File,
    val sha256Hex: String,
    val relativeMediaPath: String,
    val contentType: String
)

data class PreparedWebDavNotePayload(
    val fullMarkdown: String,
    val contentSha256: String,
    val attachmentsToUpload: List<WebDavAttachmentRef>,
    val referencedMediaRelPaths: Set<String>,
    val skippedOversizeCount: Int
)

data class NoteSyncResult(
    val success: Boolean,
    val skippedUnchanged: Boolean = false,
    val movedRemotely: Boolean = false,
    val pulledFromCloud: Boolean = false,
    val autoMerged: Boolean = false,
    val conflictDetected: Boolean = false,
    val cloudMissingDetected: Boolean = false,
    val skippedOversizeAttachments: Int = 0,
    val message: String
)

class WebDavSyncManager(
    private val context: Context?,
    private val stateHolder: WorkspaceStateHolder,
    private val transport: WebDavTransport = OkHttpWebDavTransport(),
    private val localStore: LocalSyncRepoStore = LocalSyncRepoStore(stateHolder.repository.workspaceRootDir),
    private val wifiChecker: () -> Boolean = { isWifiConnected(context) }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private val pendingDebounceJobs = ConcurrentHashMap<String, Job>()

    private val _syncStates = MutableStateFlow<Map<String, NoteSyncUiState>>(emptyMap())
    val syncStates: StateFlow<Map<String, NoteSyncUiState>> = _syncStates.asStateFlow()

    companion object {
        const val ROOT_DIR = "MistNote"
        const val MANIFEST_FILE_NAME = ".mistnote-repo.json"
        const val COVER_DIR_NAME = ".mistnote-cover"
        const val DEFAULT_DEBOUNCE_MS = 1_200L

        private val LINK_REGEX = Regex("""(!?)\[([^]]*)]\(([^)\r\n]+)\)""")
        private val TITLE_SUFFIX_REGEX = Regex("""^(.+?)\s+(["'].*["'])$""")

        fun resolveNotebookConfig(
            notebookId: String,
            notebooks: List<Notebook>,
            configs: List<WebDavConfig>
        ): WebDavConfig? {
            val nb = notebooks.find { it.id == notebookId } ?: return null
            val cfgId = nb.webDavConfigId ?: return null
            return configs.find { it.id == cfgId && it.enabled }
        }

        fun resolveNoteConfig(
            note: NoteMeta,
            notebooks: List<Notebook>,
            configs: List<WebDavConfig>
        ): WebDavConfig? = resolveNotebookConfig(note.notebookId, notebooks, configs)

        fun computeSha256Hex(bytes: ByteArray): String =
            LocalSyncRepoStore.computeSha256Hex(bytes)

        fun computeSha256Hex(text: String): String =
            LocalSyncRepoStore.computeSha256Hex(text)

        fun buildRemoteNotebookDir(notebookName: String): String {
            val safeNb = ExportHelper.sanitizeFileName(notebookName.ifBlank { "默认分册" })
            return "$ROOT_DIR/$safeNb"
        }

        fun buildRemoteNoteDir(notebookName: String, noteTitle: String): String {
            val safeNb = ExportHelper.sanitizeFileName(notebookName.ifBlank { "默认分册" })
            val safeTitle = ExportHelper.sanitizeFileName(noteTitle.ifBlank { "未命名笔记" })
            return "$ROOT_DIR/$safeNb/$safeTitle"
        }

        fun buildRemoteNotePath(notebookName: String, noteTitle: String): String {
            val safeTitle = ExportHelper.sanitizeFileName(noteTitle.ifBlank { "未命名笔记" })
            return "${buildRemoteNoteDir(notebookName, noteTitle)}/$safeTitle.md"
        }

        fun isFlatRemotePath(remotePath: String?): Boolean {
            if (remotePath.isNullOrBlank()) return false
            val segs = remotePath.trim('/').split('/').filter { it.isNotEmpty() }
            if (segs.size != 3) return false
            val file = segs.last()
            return file.endsWith(".md", ignoreCase = true) || file.endsWith(".markdown", ignoreCase = true)
        }

        private fun hasLegacyRemoteSubdirs(dirEntries: List<WebDavRemoteEntry>): Boolean =
            dirEntries.any {
                it.isDirectory &&
                    !it.displayName.startsWith(".") &&
                    !it.displayName.equals("media", ignoreCase = true)
            }

        fun prepareNotePayload(
            title: String,
            bodyMarkdown: String,
            maxAttachmentSizeMb: Int,
            localStore: LocalSyncRepoStore? = null
        ): PreparedWebDavNotePayload {
            val cleanTitle = title.trim().ifBlank { "未命名笔记" }
            val maxBytes = if (maxAttachmentSizeMb > 0) maxAttachmentSizeMb.toLong() * 1024L * 1024L else Long.MAX_VALUE
            val attachmentsByHash = linkedMapOf<String, WebDavAttachmentRef>()
            val referencedMediaRelPaths = linkedSetOf<String>()
            var skippedOversize = 0

            val rewrittenBody = LINK_REGEX.replace(MarkdownDiff3Engine.normalizeLineEndings(bodyMarkdown)) { match ->
                val bang = match.groupValues[1]
                val altOrLabel = match.groupValues[2]
                val rawInside = match.groupValues[3].trim()

                val titleMatch = TITLE_SUFFIX_REGEX.matchEntire(rawInside)
                val rawPathPart = (titleMatch?.groupValues?.get(1) ?: rawInside).trim()
                val titleSuffix = titleMatch?.groupValues?.get(2)?.let { " $it" } ?: ""
                val unwrappedPath = if (rawPathPart.startsWith("<") && rawPathPart.endsWith(">") && rawPathPart.length >= 2) {
                    rawPathPart.substring(1, rawPathPart.length - 1).trim()
                } else {
                    rawPathPart
                }

                val lower = unwrappedPath.lowercase()
                if (lower.startsWith("media/")) {
                    referencedMediaRelPaths.add(unwrappedPath)
                    val fileName = unwrappedPath.removePrefix("media/")
                    val hashPrefix = fileName.substringBefore('.').lowercase()
                    val existingLocalPath = localStore?.findLocalMediaByHash(hashPrefix)
                    if (existingLocalPath != null) {
                        val candidateFile = File(existingLocalPath)
                        if (candidateFile.exists() && candidateFile.isFile && candidateFile.length() <= maxBytes) {
                            val bytes = try { candidateFile.readBytes() } catch (_: Exception) { null }
                            if (bytes != null) {
                                val hash = computeSha256Hex(bytes)
                                val ext = extractExt(candidateFile.name)
                                if (hash !in attachmentsByHash) {
                                    attachmentsByHash[hash] = WebDavAttachmentRef(
                                        sourceFile = candidateFile,
                                        sha256Hex = hash,
                                        relativeMediaPath = unwrappedPath,
                                        contentType = guessMimeType(ext)
                                    )
                                }
                            }
                        }
                    }
                    return@replace match.value
                }

                val isRemoteOrSpecial = lower.startsWith("http://") ||
                    lower.startsWith("https://") ||
                    lower.startsWith("mailto:") ||
                    lower.startsWith("tel:") ||
                    lower.startsWith("data:") ||
                    lower.startsWith("content://") ||
                    lower.startsWith("#")

                if (isRemoteOrSpecial || unwrappedPath.isEmpty()) {
                    return@replace match.value
                }

                val normalizedPath = if (lower.startsWith("file://")) unwrappedPath.removePrefix("file://") else unwrappedPath
                val candidateFile = File(normalizedPath)
                if (!candidateFile.exists() || !candidateFile.isFile) {
                    return@replace match.value
                }

                if (candidateFile.length() > maxBytes) {
                    skippedOversize++
                    return@replace match.value
                }

                val fileBytes = try {
                    candidateFile.readBytes()
                } catch (_: Exception) {
                    return@replace match.value
                }
                val hash = computeSha256Hex(fileBytes)
                localStore?.registerLocalMediaHash(hash, candidateFile.absolutePath)
                val ext = extractExt(candidateFile.name)
                val relMedia = "media/${hash.take(24)}$ext"
                referencedMediaRelPaths.add(relMedia)
                if (hash !in attachmentsByHash) {
                    attachmentsByHash[hash] = WebDavAttachmentRef(
                        sourceFile = candidateFile,
                        sha256Hex = hash,
                        relativeMediaPath = relMedia,
                        contentType = guessMimeType(ext)
                    )
                }
                "$bang[$altOrLabel]($relMedia$titleSuffix)"
            }

            val fullMd = MarkdownDiff3Engine.normalizeLineEndings("# $cleanTitle\n\n$rewrittenBody")
            val hash = computeSha256Hex(fullMd)
            return PreparedWebDavNotePayload(
                fullMarkdown = fullMd,
                contentSha256 = hash,
                attachmentsToUpload = attachmentsByHash.values.toList(),
                referencedMediaRelPaths = referencedMediaRelPaths,
                skippedOversizeCount = skippedOversize
            )
        }

        private fun extractExt(fileName: String): String {
            val dotIdx = fileName.lastIndexOf('.')
            return if (dotIdx >= 0) fileName.substring(dotIdx).lowercase().take(10) else ""
        }

        private fun guessMimeType(ext: String): String = when (ext.lowercase()) {
            ".jpg", ".jpeg" -> "image/jpeg"
            ".png" -> "image/png"
            ".webp" -> "image/webp"
            ".gif" -> "image/gif"
            ".svg" -> "image/svg+xml"
            ".pdf" -> "application/pdf"
            else -> "application/octet-stream"
        }

        private fun isWifiConnected(context: Context?): Boolean {
            if (context == null) return true
            return try {
                val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
                val active = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(active) ?: return false
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            } catch (_: Exception) {
                true
            }
        }
    }

    fun getDisplayStatusForNote(note: NoteMeta, notebooks: List<Notebook>, configs: List<WebDavConfig>): NoteSyncUiState {
        if (note.cloudMissingOnLastSync) {
            return NoteSyncUiState(
                SyncStatusKind.FAILED,
                "未同步：云端文件已删除（点击处理）",
                note.lastSyncedAt ?: System.currentTimeMillis()
            )
        }
        if (note.hasSyncConflict) {
            return NoteSyncUiState(
                SyncStatusKind.CONFLICT,
                "存在冲突：点击对比合并",
                note.lastSyncedAt ?: System.currentTimeMillis()
            )
        }
        val live = _syncStates.value[note.id]
        if (live != null && live.status != SyncStatusKind.NONE) return live
        val cfg = resolveNoteConfig(note, notebooks, configs) ?: return NoteSyncUiState(SyncStatusKind.NONE)
        return if (note.lastSyncedConfigId == cfg.id && note.lastSyncedAt != null) {
            NoteSyncUiState(SyncStatusKind.SYNCED, "已同步至 ${cfg.name}", note.lastSyncedAt)
        } else {
            NoteSyncUiState(SyncStatusKind.UNSYNCED, "待同步至 ${cfg.name}")
        }
    }

    private fun setNoteState(noteId: String, status: SyncStatusKind, message: String? = null) {
        _syncStates.update { cur ->
            cur + (noteId to NoteSyncUiState(status, message, System.currentTimeMillis()))
        }
    }

    suspend fun testConnection(config: WebDavConfig): WebDavOpResult =
        transport.testAndEnsureRoot(config, ROOT_DIR)

    /**
     * Schedules a short debounced sync ONLY after an already-committed save (e.g. read-mode checkbox toggle).
     * Draft edits before clicking "完成" are NEVER auto-synced.
     */
    fun scheduleDebouncedAutoSync(noteId: String, delayMs: Long = DEFAULT_DEBOUNCE_MS) {
        val state = stateHolder.uiState.value
        val note = state.notes.find { it.id == noteId } ?: return
        if (resolveNoteConfig(note, state.notebooks, state.webDavConfigs) == null) return

        pendingDebounceJobs.remove(noteId)?.cancel()
        setNoteState(noteId, SyncStatusKind.UNSYNCED, "等待同步…")
        pendingDebounceJobs[noteId] = scope.launch {
            delay(delayMs)
            pendingDebounceJobs.remove(noteId)
            syncNoteInRepo(noteId = noteId, isManual = false)
        }
    }

    fun triggerAutoSyncImmediately(noteId: String) {
        val state = stateHolder.uiState.value
        val note = state.notes.find { it.id == noteId } ?: return
        if (resolveNoteConfig(note, state.notebooks, state.webDavConfigs) == null) return

        pendingDebounceJobs.remove(noteId)?.cancel()
        scope.launch {
            syncNoteInRepo(noteId = noteId, isManual = false)
        }
    }

    fun flushPendingAutoSyncs() {
        val queuedIds = pendingDebounceJobs.keys.toList()
        queuedIds.forEach { noteId ->
            pendingDebounceJobs.remove(noteId)?.cancel()
            scope.launch {
                syncNoteInRepo(noteId = noteId, isManual = false)
            }
        }
    }

    fun syncAllConfiguredNotebooksAsync(isManual: Boolean = false) {
        scope.launch {
            syncAllConfiguredNotebooks(isManual = isManual)
        }
    }

    suspend fun syncAllConfiguredNotebooks(isManual: Boolean = true): RepoSyncSummary {
        val state = stateHolder.uiState.value
        if (state.webDavConfigs.none { it.enabled }) {
            return RepoSyncSummary()
        }
        if (state.webDavSettings.wifiOnly && !wifiChecker()) {
            return RepoSyncSummary(failedCount = 1, errorMessages = listOf("已开启仅 Wi-Fi 同步，当前非 Wi-Fi 网络"))
        }

        var total = RepoSyncSummary()
        for (nb in state.notebooks) {
            val cfg = resolveNotebookConfig(nb.id, state.notebooks, state.webDavConfigs) ?: continue
            // Keep unused variable check clean while verifying cfg is active
            if (!cfg.enabled) continue
            total += syncNotebookRepo(nb.id, isManual = isManual, forceRebuildIfMissingDir = false)
        }
        return total
    }

    suspend fun syncNotebookRepo(
        notebookId: String,
        isManual: Boolean = true,
        forceRebuildIfMissingDir: Boolean = false
    ): RepoSyncSummary = syncMutex.withLock {
        syncNotebookRepoLocked(notebookId, isManual, forceRebuildIfMissingDir)
    }

    fun isNotebookUsingLegacyNestedLayout(notebookId: String): Boolean {
        val repoState = localStore.readRepoState(notebookId)
        if (repoState.repoLayout == RemoteRepoManifest.LAYOUT_FLAT) return false
        if (repoState.repoLayout == RemoteRepoManifest.LAYOUT_NESTED) return true
        val nbNotes = stateHolder.uiState.value.notes.filter { it.notebookId == notebookId }
        return nbNotes.any { n ->
            !n.remoteFolderName.isNullOrBlank() ||
                (!n.lastSyncedRemotePath.isNullOrBlank() && !isFlatRemotePath(n.lastSyncedRemotePath))
        }
    }

    suspend fun syncNoteInRepo(noteId: String, isManual: Boolean = true): NoteSyncResult = syncMutex.withLock {
        val state = stateHolder.uiState.value
        val note = state.notes.find { it.id == noteId }
            ?: return@withLock NoteSyncResult(false, message = "未找到目标笔记")
        val cfg = resolveNoteConfig(note, state.notebooks, state.webDavConfigs)
            ?: return@withLock NoteSyncResult(false, message = "所属分册未绑定 WebDAV 同步账号")

        if (state.webDavSettings.wifiOnly && !wifiChecker()) {
            val msg = "已开启仅 Wi-Fi 同步，当前非 Wi-Fi 网络"
            setNoteState(noteId, SyncStatusKind.FAILED, msg)
            return@withLock NoteSyncResult(false, message = msg)
        }

        val notebook = state.notebooks.find { it.id == note.notebookId }
            ?: return@withLock NoteSyncResult(false, message = "未找到所属分册")
        val repoDirName = resolveOrAllocateRepoDirName(notebook, cfg)
        val remoteNbDir = "$ROOT_DIR/$repoDirName"

        val nbEnsure = transport.ensureDirectory(cfg, remoteNbDir)
        if (!nbEnsure.success) {
            setNoteState(noteId, SyncStatusKind.FAILED, nbEnsure.message)
            return@withLock NoteSyncResult(false, message = nbEnsure.message)
        }

        val manifest = fetchRemoteManifest(cfg, remoteNbDir)
        val siblingNotes = stateHolder.uiState.value.notes.filter { it.notebookId == notebook.id }
        val dirEntries = (transport.listDirectoryDetailed(cfg, remoteNbDir) as? RemoteListResult.Found)?.entries.orEmpty()
        val repoLayout = resolveNotebookLayout(notebook.id, manifest, dirEntries, siblingNotes)
        val result = syncSingleNoteLocked(
            note = note,
            notebook = notebook,
            config = cfg,
            remoteNbDir = remoteNbDir,
            repoLayout = repoLayout,
            siblingNotes = siblingNotes,
            manifest = manifest,
            isManual = isManual,
            forceReuploadIfMissing = isManual && note.cloudMissingOnLastSync,
            maxAttachmentSizeMb = state.webDavSettings.maxAttachmentSizeMb
        )

        // Persist updated manifest & run orphan media GC after single-note sync
        if (result.success && !result.conflictDetected && !result.cloudMissingDetected) {
            val refreshedState = stateHolder.uiState.value
            val refreshedNb = refreshedState.notebooks.find { it.id == notebook.id } ?: notebook
            val refreshedNotes = refreshedState.notes.filter { it.notebookId == notebook.id }
            writeMergedManifest(cfg, remoteNbDir, refreshedNb, repoDirName, refreshedNotes, emptySet(), repoLayout = repoLayout)
            cleanOrphanCloudMediaLocked(
                config = cfg,
                notebookId = notebook.id,
                remoteNbDir = remoteNbDir,
                repoLayout = repoLayout,
                dirEntries = null,
                manifest = fetchRemoteManifest(cfg, remoteNbDir),
                maxAttachmentSizeMb = refreshedState.webDavSettings.maxAttachmentSizeMb
            )
        }
        result
    }

    private suspend fun syncNotebookRepoLocked(
        notebookId: String,
        isManual: Boolean,
        forceRebuildIfMissingDir: Boolean
    ): RepoSyncSummary {
        val state = stateHolder.uiState.value
        val notebook = state.notebooks.find { it.id == notebookId } ?: return RepoSyncSummary()
        val config = resolveNotebookConfig(notebookId, state.notebooks, state.webDavConfigs)
            ?: return RepoSyncSummary()

        if (state.webDavSettings.wifiOnly && !wifiChecker()) {
            return RepoSyncSummary(failedCount = 1, errorMessages = listOf("已开启仅 Wi-Fi 同步，当前非 Wi-Fi 网络"))
        }

        val repoDirName = resolveOrAllocateRepoDirName(notebook, config)
        val remoteNbDir = "$ROOT_DIR/$repoDirName"

        // 1. Drain pending_deletes tombstones (S9)
        var deletedRemotelyCount = 0
        val deletedIdsThisSync = mutableSetOf<String>()
        val pendingDeletes = localStore.readPendingDeletes(notebookId)
        for (del in pendingDeletes) {
            val targetPath = when {
                !del.remoteRelPath.isNullOrBlank() -> del.remoteRelPath
                del.remoteFolderName.isNotBlank() -> "$remoteNbDir/${del.remoteFolderName}"
                else -> continue
            }
            val delRes = transport.delete(config, targetPath)
            if (delRes.success) {
                localStore.removePendingDelete(notebookId, del.noteId)
                deletedIdsThisSync.add(del.noteId)
                deletedRemotelyCount++
            }
        }

        // 2. Probe notebook folder via PROPFIND Depth: 1
        var dirEntries: List<WebDavRemoteEntry> = emptyList()
        var manifest: RemoteRepoManifest? = null
        var manifestNeedsRebuild = false

        when (val listRes = transport.listDirectoryDetailed(config, remoteNbDir)) {
            is RemoteListResult.Error -> {
                return RepoSyncSummary(
                    deletedRemotelyCount = deletedRemotelyCount,
                    failedCount = 1,
                    errorMessages = listOf(listRes.message)
                )
            }
            RemoteListResult.NotFound -> {
                val nbNotes = stateHolder.uiState.value.notes.filter { it.notebookId == notebookId }
                val previouslySynced = nbNotes.filter { it.lastSyncedConfigId == config.id }
                if (previouslySynced.isNotEmpty() && !forceRebuildIfMissingDir) {
                    // Self-healing #3b: entire notebook folder was force-deleted on cloud!
                    transport.invalidateDirCache(config.id, remoteNbDir)
                    localStore.clearNotebookCaches(notebookId)
                    previouslySynced.forEach { n ->
                        stateHolder.markNoteCloudMissing(n.id, true)
                        setNoteState(n.id, SyncStatusKind.FAILED, "未同步：云端分册目录已删除")
                    }
                    return RepoSyncSummary(
                        deletedRemotelyCount = deletedRemotelyCount,
                        cloudMissingCount = previouslySynced.size
                    )
                } else {
                    val ensured = transport.ensureDirectory(config, remoteNbDir)
                    if (!ensured.success) {
                        return RepoSyncSummary(
                            deletedRemotelyCount = deletedRemotelyCount,
                            failedCount = 1,
                            errorMessages = listOf(ensured.message)
                        )
                    }
                    manifestNeedsRebuild = true
                }
            }
            is RemoteListResult.Found -> {
                dirEntries = listRes.entries
                val hasManifestFile = dirEntries.any { !it.isDirectory && it.displayName == MANIFEST_FILE_NAME }
                if (hasManifestFile) {
                    manifest = fetchRemoteManifest(config, remoteNbDir)
                    if (manifest == null) manifestNeedsRebuild = true
                } else {
                    manifestNeedsRebuild = true
                }
            }
        }

        // 2.5 Sync Notebook cover & appearance metadata bidirectionally
        syncNotebookCoverAndMetaLocked(
            config = config,
            remoteNbDir = remoteNbDir,
            notebook = notebook,
            remoteManifest = manifest
        )

        val currentState = stateHolder.uiState.value
        val localNotes = currentState.notes.filter { it.notebookId == notebookId }
        val repoLayout = resolveNotebookLayout(notebookId, manifest, dirEntries, localNotes)
        val isFlat = repoLayout == RemoteRepoManifest.LAYOUT_FLAT

        // 3. Process all local notes in this notebook
        var uploadedCount = 0
        var pulledCount = 0
        var mergedCount = 0
        var newNotesPulledCount = 0
        var conflictCount = 0
        var cloudMissingCount = 0
        var failedCount = 0
        var skippedUnchangedCount = 0
        val errorMessages = mutableListOf<String>()

        val handledRemoteFolders = mutableSetOf<String>()
        val handledRemoteMdFiles = mutableSetOf<String>()
        val handledNoteIds = mutableSetOf<String>()

        for (note in localNotes) {
            val res = syncSingleNoteLocked(
                note = note,
                notebook = notebook,
                config = config,
                remoteNbDir = remoteNbDir,
                repoLayout = repoLayout,
                siblingNotes = stateHolder.uiState.value.notes.filter { it.notebookId == notebookId },
                manifest = manifest,
                isManual = isManual,
                forceReuploadIfMissing = forceRebuildIfMissingDir,
                maxAttachmentSizeMb = currentState.webDavSettings.maxAttachmentSizeMb
            )
            handledNoteIds.add(note.id)
            val updatedNote = stateHolder.uiState.value.notes.find { it.id == note.id }
            if (isFlat) {
                updatedNote?.lastSyncedRemotePath?.takeIf { isFlatRemotePath(it) }?.substringAfterLast('/')?.let {
                    handledRemoteMdFiles.add(it.lowercase())
                }
            } else {
                updatedNote?.remoteFolderName?.takeIf { it.isNotBlank() }?.let {
                    handledRemoteFolders.add(it)
                }
            }

            when {
                res.cloudMissingDetected -> cloudMissingCount++
                res.conflictDetected -> conflictCount++
                res.autoMerged -> mergedCount++
                res.pulledFromCloud -> pulledCount++
                !res.success -> {
                    failedCount++
                    errorMessages.add(res.message)
                }
                res.skippedUnchanged -> skippedUnchangedCount++
                else -> uploadedCount++
            }
        }

        // 4. Discover cloud-new notes inside this synced notebook (S10)
        val remainingDeletes = localStore.readPendingDeletes(notebookId)
        val deleteFolderSet = remainingDeletes.map { it.remoteFolderName }.filter { it.isNotBlank() }.toSet()
        val deleteFileSet = remainingDeletes.mapNotNull { it.remoteRelPath?.substringAfterLast('/')?.lowercase() }.toSet()
        val deleteIdSet = remainingDeletes.map { it.noteId }.toSet()

        if (isFlat) {
            val remoteMdFiles = dirEntries.filter {
                !it.isDirectory &&
                    !it.displayName.startsWith(".") &&
                    (it.displayName.endsWith(".md", true) || it.displayName.endsWith(".markdown", true))
            }
            for (remoteFile in remoteMdFiles) {
                val mdFileName = remoteFile.displayName
                val lowerName = mdFileName.lowercase()
                if (lowerName in handledRemoteMdFiles || lowerName in deleteFileSet) continue

                val manifestEntry = manifest?.notes?.find {
                    it.remoteFolderName.isBlank() && it.mdFileName.equals(mdFileName, ignoreCase = true)
                }
                val candidateNoteId = manifestEntry?.noteId ?: UUID.randomUUID().toString()
                if (candidateNoteId in deleteIdSet || candidateNoteId in handledNoteIds) continue
                if (stateHolder.uiState.value.notes.any { it.id == candidateNoteId }) continue

                val pulledOk = pullNewFlatCloudNoteLocked(
                    config = config,
                    notebookId = notebookId,
                    remoteNbDir = remoteNbDir,
                    mdFileName = mdFileName,
                    manifestEntry = manifestEntry
                )
                if (pulledOk) {
                    newNotesPulledCount++
                    handledRemoteMdFiles.add(lowerName)
                    handledNoteIds.add(candidateNoteId)
                }
            }
        } else {
            val remoteSubDirs = dirEntries.filter {
                it.isDirectory &&
                    !it.displayName.startsWith(".") &&
                    !it.displayName.equals("media", ignoreCase = true)
            }
            for (remoteDir in remoteSubDirs) {
                val folderName = remoteDir.displayName
                if (folderName in handledRemoteFolders || folderName in deleteFolderSet) continue

                val manifestEntry = manifest?.notes?.find { it.remoteFolderName == folderName }
                val candidateNoteId = manifestEntry?.noteId ?: UUID.randomUUID().toString()
                if (candidateNoteId in deleteIdSet || candidateNoteId in handledNoteIds) continue
                if (stateHolder.uiState.value.notes.any { it.id == candidateNoteId }) continue

                val pulledOk = pullNewCloudNoteLocked(
                    config = config,
                    notebookId = notebookId,
                    remoteNbDir = remoteNbDir,
                    folderName = folderName,
                    manifestEntry = manifestEntry
                )
                if (pulledOk) {
                    newNotesPulledCount++
                    handledRemoteFolders.add(folderName)
                    handledNoteIds.add(candidateNoteId)
                }
            }
        }

        // 4.5 Automatic orphan cloud media GC (flat layout only, strictly guarded)
        var cleanedMediaCount = 0
        if (failedCount == 0 && conflictCount == 0 && cloudMissingCount == 0) {
            cleanedMediaCount = cleanOrphanCloudMediaLocked(
                config = config,
                notebookId = notebookId,
                remoteNbDir = remoteNbDir,
                repoLayout = repoLayout,
                dirEntries = if (uploadedCount > 0 || newNotesPulledCount > 0 || deletedRemotelyCount > 0) null else dirEntries,
                manifest = manifest,
                maxAttachmentSizeMb = currentState.webDavSettings.maxAttachmentSizeMb
            )
        }

        // 5. Merge & write back `.mistnote-repo.json` only if repo state or manifest metadata actually changed
        val anyRepoMutation = uploadedCount > 0 || pulledCount > 0 || mergedCount > 0 ||
            newNotesPulledCount > 0 || deletedRemotelyCount > 0 || cleanedMediaCount > 0 || manifestNeedsRebuild
        val finalState = stateHolder.uiState.value
        val finalNb = finalState.notebooks.find { it.id == notebookId } ?: notebook
        val finalNotes = finalState.notes.filter { it.notebookId == notebookId }
        val (coverRelPath, coverSha256) = computeLocalCoverMeta(finalNb)
        if (anyRepoMutation || isManifestOutOfDate(manifest, finalNb, repoDirName, finalNotes, coverSha256, repoLayout)) {
            writeMergedManifest(
                config = config,
                remoteNbDir = remoteNbDir,
                notebook = finalNb,
                repoDirName = repoDirName,
                localNotes = finalNotes,
                deletedNoteIds = deleteIdSet + deletedIdsThisSync,
                coverRelPath = coverRelPath,
                coverSha256 = coverSha256,
                repoLayout = repoLayout
            )
        }

        return RepoSyncSummary(
            uploadedCount = uploadedCount,
            pulledCount = pulledCount,
            mergedCount = mergedCount,
            newNotesPulledCount = newNotesPulledCount,
            deletedRemotelyCount = deletedRemotelyCount,
            cleanedMediaCount = cleanedMediaCount,
            conflictCount = conflictCount,
            cloudMissingCount = cloudMissingCount,
            failedCount = failedCount,
            skippedUnchangedCount = skippedUnchangedCount,
            errorMessages = errorMessages.distinct()
        )
    }

    private suspend fun syncSingleNoteLocked(
        note: NoteMeta,
        notebook: Notebook,
        config: WebDavConfig,
        remoteNbDir: String,
        repoLayout: String,
        siblingNotes: List<NoteMeta>,
        manifest: RemoteRepoManifest?,
        isManual: Boolean,
        forceReuploadIfMissing: Boolean,
        maxAttachmentSizeMb: Int
    ): NoteSyncResult {
        if (note.hasSyncConflict) {
            setNoteState(note.id, SyncStatusKind.CONFLICT, "存在冲突：请先合并解决")
            return NoteSyncResult(
                success = false,
                conflictDetected = true,
                message = "「${note.title}」存在未解决的同步冲突"
            )
        }

        if (note.cloudMissingOnLastSync && !forceReuploadIfMissing) {
            setNoteState(note.id, SyncStatusKind.FAILED, "未同步：云端文件已删除")
            return NoteSyncResult(
                success = false,
                cloudMissingDetected = true,
                message = "「${note.title}」在云端已不存在"
            )
        }

        setNoteState(note.id, SyncStatusKind.SYNCING, "正在同步至 ${config.name}…")

        val bodyMarkdown = stateHolder.repository.readNoteMarkdown(note)
        val prepared = prepareNotePayload(
            title = note.title,
            bodyMarkdown = bodyMarkdown,
            maxAttachmentSizeMb = maxAttachmentSizeMb,
            localStore = localStore
        )

        val sameAccount = note.lastSyncedConfigId == config.id
        val isFlat = repoLayout == RemoteRepoManifest.LAYOUT_FLAT
        val desiredFolderName: String
        val targetNoteDir: String
        val mediaBaseDir: String
        val safeTitleFileName: String
        val targetRemotePath: String
        if (isFlat) {
            desiredFolderName = ""
            targetNoteDir = remoteNbDir
            mediaBaseDir = remoteNbDir
            safeTitleFileName = resolveOrAllocateFlatMdFileName(note, siblingNotes, manifest)
            targetRemotePath = "$remoteNbDir/$safeTitleFileName"
        } else {
            desiredFolderName = resolveOrAllocateNoteFolderName(note, siblingNotes, manifest)
            targetNoteDir = "$remoteNbDir/$desiredFolderName"
            mediaBaseDir = targetNoteDir
            safeTitleFileName = "${ExportHelper.sanitizeFileName(note.title.ifBlank { "未命名笔记" })}.md"
            targetRemotePath = "$targetNoteDir/$safeTitleFileName"
        }

        val prevRemotePath = note.lastSyncedRemotePath
        val hasPreviousSnapshot = sameAccount && !prevRemotePath.isNullOrBlank() && !note.lastSyncedHash.isNullOrBlank()

        // Probe existing remote path (or target path if migrating/first check)
        var remoteStat: RemoteStatResult? = null
        if (hasPreviousSnapshot && !forceReuploadIfMissing) {
            remoteStat = transport.stat(config, prevRemotePath!!)
            when (remoteStat) {
                is RemoteStatResult.Error -> {
                    // S13: Network / 429 / 503 / Auth failure MUST NEVER mark cloudMissing!
                    setNoteState(note.id, SyncStatusKind.FAILED, remoteStat.message)
                    return NoteSyncResult(false, message = remoteStat.message)
                }
                RemoteStatResult.NotFound -> {
                    // S7 & Self-healing #1: Cloud file explicitly returned 404!
                    localStore.clearSyncedMediaSet(notebook.id, note.id)
                    transport.invalidateDirCache(config.id, prevRemotePath.substringBeforeLast('/'))
                    stateHolder.markNoteCloudMissing(note.id, true)
                    val msg = "云端文件已不存在（404），已标红置顶保护本地内容"
                    setNoteState(note.id, SyncStatusKind.FAILED, msg)
                    return NoteSyncResult(false, cloudMissingDetected = true, message = msg)
                }
                is RemoteStatResult.Found -> Unit
            }
        }

        // Handle local title rename via server-side MOVE before content sync
        var movedRemotely = false
        if (sameAccount && !prevRemotePath.isNullOrBlank() && prevRemotePath != targetRemotePath && !forceReuploadIfMissing) {
            if (isFlat && isFlatRemotePath(prevRemotePath)) {
                movedRemotely = transport.move(config, prevRemotePath, targetRemotePath).success
            } else if (!isFlat && !isFlatRemotePath(prevRemotePath)) {
                val prevNoteDir = prevRemotePath.substringBeforeLast('/')
                val prevFileName = prevRemotePath.substringAfterLast('/')
                val prevSegments = prevRemotePath.trim('/').split('/')
                if (prevSegments.size >= 4) {
                    val dirRes = if (prevNoteDir != targetNoteDir) {
                        transport.move(config, prevNoteDir, targetNoteDir)
                    } else {
                        WebDavOpResult(true, 200, "Same dir")
                    }
                    if (dirRes.success) {
                        movedRemotely = if (prevFileName != safeTitleFileName) {
                            transport.move(config, "$targetNoteDir/$prevFileName", targetRemotePath).success
                        } else {
                            true
                        }
                    }
                }
            }
            if (movedRemotely) {
                remoteStat = transport.stat(config, targetRemotePath)
            }
        }

        // Probe target path for newly bound notes (in case cloud already has this file/folder)
        if (remoteStat == null && !forceReuploadIfMissing) {
            remoteStat = transport.stat(config, targetRemotePath)
            if (remoteStat is RemoteStatResult.Error) {
                setNoteState(note.id, SyncStatusKind.FAILED, remoteStat.message)
                return NoteSyncResult(false, message = remoteStat.message)
            }
        }

        val basePortable = localStore.readBase(notebook.id, note.id)
        val localChanged = when {
            forceReuploadIfMissing -> true
            !hasPreviousSnapshot -> true
            basePortable != null -> MarkdownDiff3Engine.normalizeLineEndings(basePortable) != prepared.fullMarkdown
            else -> note.lastSyncedHash != prepared.contentSha256
        }

        val remoteFound = remoteStat as? RemoteStatResult.Found
        val remoteChanged = remoteFound != null && hasPreviousSnapshot && isRemoteChanged(note, remoteFound)

        // S1: Local unchanged AND Cloud unchanged
        if (!localChanged && !remoteChanged && remoteFound != null && !forceReuploadIfMissing) {
            var healedMedia = false
            if (isManual && prepared.referencedMediaRelPaths.isNotEmpty()) {
                healedMedia = repairMissingRemoteMediaIfAny(
                    config = config,
                    notebookId = notebook.id,
                    noteId = note.id,
                    mediaBaseDir = mediaBaseDir,
                    payload = prepared
                )
            }

            if (movedRemotely || healedMedia || note.remoteFolderName != desiredFolderName || note.lastSyncedRemotePath != targetRemotePath || note.cloudMissingOnLastSync) {
                stateHolder.updateNoteSyncMetadata(
                    noteId = note.id,
                    configId = config.id,
                    contentHash = prepared.contentSha256,
                    etag = remoteFound.etag ?: note.lastSyncedEtag,
                    remotePath = targetRemotePath,
                    syncedAt = System.currentTimeMillis(),
                    cloudMissing = false,
                    remoteFolderName = desiredFolderName,
                    lastModified = remoteFound.lastModified ?: note.lastSyncedLastModified,
                    contentLength = remoteFound.contentLength ?: note.lastSyncedContentLength,
                    hasConflict = false
                )
            }

            val msg = when {
                healedMedia -> "已自动补传云端缺失的图片附件"
                movedRemotely -> "已迁移云端笔记路径"
                else -> "内容无变化，已同步"
            }
            setNoteState(note.id, SyncStatusKind.SYNCED, msg)
            return NoteSyncResult(
                success = true,
                skippedUnchanged = !movedRemotely && !healedMedia,
                movedRemotely = movedRemotely,
                skippedOversizeAttachments = prepared.skippedOversizeCount,
                message = msg
            )
        }

        // S2: Local changed AND (Cloud unchanged OR first upload OR force rebuild)
        if ((localChanged && !remoteChanged) || remoteFound == null || forceReuploadIfMissing) {
            val uploadRes = uploadPayloadToCloud(
                config = config,
                notebookId = notebook.id,
                noteId = note.id,
                remoteNbDir = remoteNbDir,
                targetNoteDir = targetNoteDir,
                mediaBaseDir = mediaBaseDir,
                targetRemotePath = targetRemotePath,
                desiredFolderName = desiredFolderName,
                payload = prepared,
                verifyMediaOnCloud = isManual || forceReuploadIfMissing
            )
            return uploadRes.copy(movedRemotely = movedRemotely)
        }

        // Cloud changed (remoteFound != null && remoteChanged) -> Download remote text
        val remoteBytesRes = transport.getBytes(config, targetRemotePath)
        val remoteBytes = remoteBytesRes.getOrElse { err ->
            val msg = err.localizedMessage ?: "拉取云端正文失败"
            setNoteState(note.id, SyncStatusKind.FAILED, msg)
            return NoteSyncResult(false, message = msg)
        }
        val remotePortableMd = MarkdownDiff3Engine.normalizeLineEndings(remoteBytes.toString(Charsets.UTF_8))
        val remotePortableHash = computeSha256Hex(remotePortableMd)
        val remoteContentActuallyUnchanged = when {
            basePortable != null -> MarkdownDiff3Engine.normalizeLineEndings(basePortable) == remotePortableMd
            !note.lastSyncedHash.isNullOrBlank() -> note.lastSyncedHash == remotePortableHash
            else -> false
        }
        if (remoteContentActuallyUnchanged) {
            if (!localChanged) {
                var healedMedia = false
                if (isManual && prepared.referencedMediaRelPaths.isNotEmpty()) {
                    healedMedia = repairMissingRemoteMediaIfAny(
                        config = config,
                        notebookId = notebook.id,
                        noteId = note.id,
                        mediaBaseDir = mediaBaseDir,
                        payload = prepared
                    )
                }

                if (movedRemotely ||
                    healedMedia ||
                    note.remoteFolderName != desiredFolderName ||
                    note.lastSyncedRemotePath != targetRemotePath ||
                    note.cloudMissingOnLastSync ||
                    remoteFound.etag != note.lastSyncedEtag ||
                    remoteFound.lastModified != note.lastSyncedLastModified ||
                    (remoteFound.contentLength != null && remoteFound.contentLength != note.lastSyncedContentLength)
                ) {
                    stateHolder.updateNoteSyncMetadata(
                        noteId = note.id,
                        configId = config.id,
                        contentHash = prepared.contentSha256,
                        etag = remoteFound.etag ?: note.lastSyncedEtag,
                        remotePath = targetRemotePath,
                        syncedAt = System.currentTimeMillis(),
                        cloudMissing = false,
                        remoteFolderName = desiredFolderName,
                        lastModified = remoteFound.lastModified ?: note.lastSyncedLastModified,
                        contentLength = remoteFound.contentLength ?: note.lastSyncedContentLength,
                        hasConflict = false
                    )
                }

                val msg = when {
                    healedMedia -> "已自动补传云端缺失的图片附件"
                    movedRemotely -> "已迁移云端笔记路径"
                    else -> "内容无变化，已同步"
                }
                setNoteState(note.id, SyncStatusKind.SYNCED, msg)
                return NoteSyncResult(
                    success = true,
                    skippedUnchanged = !movedRemotely && !healedMedia,
                    movedRemotely = movedRemotely,
                    skippedOversizeAttachments = prepared.skippedOversizeCount,
                    message = msg
                )
            } else {
                val uploadRes = uploadPayloadToCloud(
                    config = config,
                    notebookId = notebook.id,
                    noteId = note.id,
                    remoteNbDir = remoteNbDir,
                    targetNoteDir = targetNoteDir,
                    mediaBaseDir = mediaBaseDir,
                    targetRemotePath = targetRemotePath,
                    desiredFolderName = desiredFolderName,
                    payload = prepared,
                    verifyMediaOnCloud = isManual || forceReuploadIfMissing
                )
                return uploadRes.copy(movedRemotely = movedRemotely)
            }
        }

        // S3: Local unchanged AND Cloud changed -> Pull remote directly (snapshot local first)
        if (!localChanged) {
            localStore.pushHistorySnapshot(notebook.id, note.id, "before_pull", prepared.fullMarkdown)
            val (hydratedTitle, hydratedBody) = hydratePortableMarkdownToLocal(config, mediaBaseDir, remotePortableMd)
            val manifestEntry = manifest?.notes?.find { it.noteId == note.id }
            val resolvedTagIds = manifestEntry?.let { resolveTagIdsFromManifest(it.tags) } ?: note.tagIds
            val resolvedPinned = manifestEntry?.isPinned ?: note.isPinned

            localStore.writeBase(notebook.id, note.id, remotePortableMd)
            val now = System.currentTimeMillis()
            val remotePortableHash = computeSha256Hex(remotePortableMd)
            stateHolder.updateNoteFullFromSync(
                noteId = note.id,
                notebookId = notebook.id,
                title = hydratedTitle,
                bodyMarkdown = hydratedBody,
                tagIds = resolvedTagIds,
                isPinned = resolvedPinned
            ) { written ->
                written.copy(
                    remoteFolderName = desiredFolderName,
                    lastSyncedConfigId = config.id,
                    lastSyncedHash = remotePortableHash,
                    lastSyncedEtag = remoteFound.etag,
                    lastSyncedLastModified = remoteFound.lastModified,
                    lastSyncedContentLength = remoteFound.contentLength ?: remoteBytes.size.toLong(),
                    lastSyncedRemotePath = targetRemotePath,
                    lastSyncedAt = now,
                    cloudMissingOnLastSync = false,
                    hasSyncConflict = false
                )
            }
            val msg = "已拉取云端最新修改"
            setNoteState(note.id, SyncStatusKind.SYNCED, msg)
            return NoteSyncResult(success = true, pulledFromCloud = true, message = msg)
        }

        // Both local and remote changed -> 3-way merge against BASE
        val effectiveBase = basePortable ?: ""
        val mergeResult = MarkdownDiff3Engine.merge3(
            base = effectiveBase,
            local = prepared.fullMarkdown,
            remote = remotePortableMd
        )

        // S4: Non-overlapping edits -> silent auto-merge, snapshot local, hydrate, save, PUT
        if (!mergeResult.hasConflicts) {
            val mergedPortable = mergeResult.mergedCleanText ?: remotePortableMd
            localStore.pushHistorySnapshot(notebook.id, note.id, "before_auto_merge", prepared.fullMarkdown)

            val (mergedTitle, mergedBody) = hydratePortableMarkdownToLocal(config, mediaBaseDir, mergedPortable)
            val mergedPrepared = prepareNotePayload(mergedTitle, mergedBody, maxAttachmentSizeMb, localStore)
            val manifestEntry = manifest?.notes?.find { it.noteId == note.id }
            val resolvedTagIds = manifestEntry?.let { resolveTagIdsFromManifest(it.tags) } ?: note.tagIds
            val resolvedPinned = manifestEntry?.isPinned ?: note.isPinned

            val uploadRes = uploadPayloadToCloud(
                config = config,
                notebookId = notebook.id,
                noteId = note.id,
                remoteNbDir = remoteNbDir,
                targetNoteDir = targetNoteDir,
                mediaBaseDir = mediaBaseDir,
                targetRemotePath = targetRemotePath,
                desiredFolderName = desiredFolderName,
                payload = mergedPrepared,
                verifyMediaOnCloud = isManual,
                customTagIds = resolvedTagIds,
                customPinned = resolvedPinned,
                customLocalTitle = mergedTitle,
                customLocalBody = mergedBody
            )
            return if (uploadRes.success) {
                val msg = "双端无重叠修改，已自动合并并同步"
                setNoteState(note.id, SyncStatusKind.SYNCED, msg)
                uploadRes.copy(autoMerged = true, message = msg)
            } else {
                uploadRes
            }
        }

        // S5: True overlapping conflict -> cache remote in conflict/, keep BASE & local untouched
        localStore.writeConflictRemote(notebook.id, note.id, remotePortableMd)
        prefetchRemoteMediaBestEffort(config, mediaBaseDir, remotePortableMd)
        stateHolder.updateNoteConflictState(note.id, hasConflict = true)
        val msg = "检测到同段冲突，点击「存在冲突」合并解决"
        setNoteState(note.id, SyncStatusKind.CONFLICT, msg)
        return NoteSyncResult(
            success = false,
            conflictDetected = true,
            message = msg
        )
    }

    private suspend fun uploadPayloadToCloud(
        config: WebDavConfig,
        notebookId: String,
        noteId: String,
        remoteNbDir: String,
        targetNoteDir: String,
        targetRemotePath: String,
        desiredFolderName: String,
        payload: PreparedWebDavNotePayload,
        verifyMediaOnCloud: Boolean,
        mediaBaseDir: String = targetNoteDir,
        customTagIds: List<String>? = null,
        customPinned: Boolean? = null,
        customLocalTitle: String? = null,
        customLocalBody: String? = null
    ): NoteSyncResult {
        val nbDirRes = transport.ensureDirectory(config, remoteNbDir)
        if (!nbDirRes.success) {
            setNoteState(noteId, SyncStatusKind.FAILED, nbDirRes.message)
            return NoteSyncResult(false, message = nbDirRes.message)
        }
        if (targetNoteDir != remoteNbDir) {
            val noteDirRes = transport.ensureDirectory(config, targetNoteDir)
            if (!noteDirRes.success) {
                setNoteState(noteId, SyncStatusKind.FAILED, noteDirRes.message)
                return NoteSyncResult(false, message = noteDirRes.message)
            }
        }

        if (payload.attachmentsToUpload.isNotEmpty()) {
            val mediaRemoteDir = "$mediaBaseDir/media"
            val mediaDirRes = transport.ensureDirectory(config, mediaRemoteDir)
            if (!mediaDirRes.success) {
                setNoteState(noteId, SyncStatusKind.FAILED, mediaDirRes.message)
                return NoteSyncResult(false, message = mediaDirRes.message)
            }

            val existingCloudMediaNames: Set<String>? = if (verifyMediaOnCloud) {
                when (val mList = transport.listDirectoryDetailed(config, mediaRemoteDir)) {
                    is RemoteListResult.Found -> mList.entries.filter { !it.isDirectory }.map { it.displayName }.toSet()
                    RemoteListResult.NotFound -> emptySet()
                    is RemoteListResult.Error -> null
                }
            } else {
                null
            }

            val syncedMedia = localStore.readSyncedMediaSet(notebookId, noteId)
            val newlySynced = mutableListOf<String>()

            for (att in payload.attachmentsToUpload) {
                val fileName = att.relativeMediaPath.substringAfterLast('/')
                val inLocalCache = att.relativeMediaPath in syncedMedia
                val existsInCloudListing = existingCloudMediaNames?.contains(fileName)

                if (inLocalCache && (existsInCloudListing == null || existsInCloudListing == true)) {
                    continue
                }

                val attRemotePath = "$mediaBaseDir/${att.relativeMediaPath}"
                if (existsInCloudListing == null) {
                    when (transport.stat(config, attRemotePath)) {
                        is RemoteStatResult.Found -> {
                            newlySynced.add(att.relativeMediaPath)
                            continue
                        }
                        is RemoteStatResult.Error -> Unit
                        RemoteStatResult.NotFound -> Unit
                    }
                } else if (existsInCloudListing == true) {
                    newlySynced.add(att.relativeMediaPath)
                    continue
                }

                val bytes = try { att.sourceFile.readBytes() } catch (_: Exception) { continue }
                val putAtt = transport.putBytes(config, attRemotePath, bytes, att.contentType)
                if (!putAtt.success) {
                    setNoteState(noteId, SyncStatusKind.FAILED, "附件上传失败：${putAtt.message}")
                    return NoteSyncResult(false, message = "附件上传失败：${putAtt.message}")
                }
                newlySynced.add(att.relativeMediaPath)
            }
            if (newlySynced.isNotEmpty()) {
                localStore.markMediaSynced(notebookId, noteId, newlySynced)
            }
        }

        val mdBytes = payload.fullMarkdown.toByteArray(Charsets.UTF_8)
        val putRes = transport.putBytes(
            config = config,
            relativePath = targetRemotePath,
            bytes = mdBytes,
            contentType = "text/markdown; charset=utf-8"
        )
        if (!putRes.success) {
            setNoteState(noteId, SyncStatusKind.FAILED, putRes.message)
            return NoteSyncResult(false, message = putRes.message)
        }

        // Post-PUT ETag alignment: if server didn't return ETag header on PUT, run lightweight stat()
        var finalEtag = putRes.etag
        var finalLastMod = putRes.lastModified
        var finalLen: Long? = mdBytes.size.toLong()
        if (finalEtag.isNullOrBlank()) {
            val aligned = transport.stat(config, targetRemotePath)
            if (aligned is RemoteStatResult.Found) {
                finalEtag = aligned.etag
                finalLastMod = aligned.lastModified ?: finalLastMod
                finalLen = aligned.contentLength ?: finalLen
            }
        }

        localStore.writeBase(notebookId, noteId, payload.fullMarkdown)
        localStore.clearConflictRemote(notebookId, noteId)
        val now = System.currentTimeMillis()

        if (customLocalTitle != null && customLocalBody != null) {
            val liveNote = stateHolder.uiState.value.notes.find { it.id == noteId }
            stateHolder.updateNoteFullFromSync(
                noteId = noteId,
                notebookId = notebookId,
                title = customLocalTitle,
                bodyMarkdown = customLocalBody,
                tagIds = customTagIds ?: liveNote?.tagIds.orEmpty(),
                isPinned = customPinned ?: liveNote?.isPinned ?: false
            ) { written ->
                written.copy(
                    remoteFolderName = desiredFolderName,
                    lastSyncedConfigId = config.id,
                    lastSyncedHash = payload.contentSha256,
                    lastSyncedEtag = finalEtag,
                    lastSyncedLastModified = finalLastMod,
                    lastSyncedContentLength = finalLen,
                    lastSyncedRemotePath = targetRemotePath,
                    lastSyncedAt = now,
                    cloudMissingOnLastSync = false,
                    hasSyncConflict = false
                )
            }
        } else {
            stateHolder.updateNoteSyncMetadata(
                noteId = noteId,
                configId = config.id,
                contentHash = payload.contentSha256,
                etag = finalEtag,
                remotePath = targetRemotePath,
                syncedAt = now,
                cloudMissing = false,
                remoteFolderName = desiredFolderName,
                lastModified = finalLastMod,
                contentLength = finalLen,
                hasConflict = false
            )
        }

        val skipNote = if (payload.skippedOversizeCount > 0) "（跳过 ${payload.skippedOversizeCount} 个超大附件）" else ""
        val doneMsg = "已同步至 ${config.name}$skipNote"
        setNoteState(noteId, SyncStatusKind.SYNCED, doneMsg)
        return NoteSyncResult(
            success = true,
            skippedUnchanged = false,
            skippedOversizeAttachments = payload.skippedOversizeCount,
            message = doneMsg
        )
    }

    /**
     * Self-healing #2: If cloud `.md` is intact but an image inside `media/` was deleted externally,
     * PROPFIND `media/` during manual sync detects the missing file and re-uploads from local disk.
     */
    private suspend fun repairMissingRemoteMediaIfAny(
        config: WebDavConfig,
        notebookId: String,
        noteId: String,
        mediaBaseDir: String,
        payload: PreparedWebDavNotePayload
    ): Boolean {
        val mediaRemoteDir = "$mediaBaseDir/media"
        val existingFiles: Set<String> = when (val listRes = transport.listDirectoryDetailed(config, mediaRemoteDir)) {
            is RemoteListResult.Found -> listRes.entries.filter { !it.isDirectory }.map { it.displayName }.toSet()
            RemoteListResult.NotFound -> emptySet()
            is RemoteListResult.Error -> return false
        }

        val missingRefs = payload.attachmentsToUpload.filter { att ->
            att.relativeMediaPath.substringAfterLast('/') !in existingFiles
        }
        if (missingRefs.isEmpty()) return false

        transport.invalidateDirCache(config.id, mediaRemoteDir)
        val ensureRes = transport.ensureDirectory(config, mediaRemoteDir)
        if (!ensureRes.success) return false

        var uploadedAny = false
        for (att in missingRefs) {
            val bytes = try { att.sourceFile.readBytes() } catch (_: Exception) { continue }
            val putRes = transport.putBytes(config, "$mediaBaseDir/${att.relativeMediaPath}", bytes, att.contentType)
            if (putRes.success) {
                uploadedAny = true
                localStore.markMediaSynced(notebookId, noteId, listOf(att.relativeMediaPath))
            }
        }
        return uploadedAny
    }

    private suspend fun pullNewFlatCloudNoteLocked(
        config: WebDavConfig,
        notebookId: String,
        remoteNbDir: String,
        mdFileName: String,
        manifestEntry: RemoteRepoNoteEntry?
    ): Boolean {
        val remoteMdPath = "$remoteNbDir/$mdFileName"
        val stat = transport.stat(config, remoteMdPath) as? RemoteStatResult.Found ?: return false
        val mdBytes = transport.getBytes(config, remoteMdPath).getOrNull() ?: return false
        val remotePortableMd = MarkdownDiff3Engine.normalizeLineEndings(mdBytes.toString(Charsets.UTF_8))

        val (hydratedTitle, hydratedBody) = hydratePortableMarkdownToLocal(config, remoteNbDir, remotePortableMd)
        val finalNoteId = manifestEntry?.noteId ?: UUID.randomUUID().toString()
        val tagIds = manifestEntry?.let { resolveTagIdsFromManifest(it.tags) } ?: emptyList()
        val isPinned = manifestEntry?.isPinned ?: false
        val fallbackTitle = manifestEntry?.title ?: mdFileName.removeSuffix(".md").removeSuffix(".markdown")

        localStore.writeBase(notebookId, finalNoteId, remotePortableMd)
        val now = System.currentTimeMillis()
        stateHolder.updateNoteFullFromSync(
            noteId = finalNoteId,
            notebookId = notebookId,
            title = hydratedTitle.ifBlank { fallbackTitle },
            bodyMarkdown = hydratedBody,
            tagIds = tagIds,
            isPinned = isPinned
        ) { written ->
            written.copy(
                remoteFolderName = "",
                lastSyncedConfigId = config.id,
                lastSyncedHash = computeSha256Hex(remotePortableMd),
                lastSyncedEtag = stat.etag,
                lastSyncedLastModified = stat.lastModified,
                lastSyncedContentLength = stat.contentLength ?: mdBytes.size.toLong(),
                lastSyncedRemotePath = remoteMdPath,
                lastSyncedAt = now,
                cloudMissingOnLastSync = false,
                hasSyncConflict = false
            )
        }
        setNoteState(finalNoteId, SyncStatusKind.SYNCED, "已从云端拉取新笔记")
        return true
    }

    private suspend fun cleanOrphanCloudMediaLocked(
        config: WebDavConfig,
        notebookId: String,
        remoteNbDir: String,
        repoLayout: String,
        dirEntries: List<WebDavRemoteEntry>?,
        manifest: RemoteRepoManifest?,
        maxAttachmentSizeMb: Int
    ): Int {
        if (repoLayout != RemoteRepoManifest.LAYOUT_FLAT) return 0

        val state = stateHolder.uiState.value
        val notebook = state.notebooks.find { it.id == notebookId } ?: return 0
        val localNotes = state.notes.filter { it.notebookId == notebookId }

        // Guard 1: Abort if any note in this notebook has unresolved conflict or missing cloud file
        if (localNotes.any { it.hasSyncConflict || it.cloudMissingOnLastSync }) {
            return 0
        }

        // Guard 2: Abort if remote root or manifest contains any un-pulled .md file
        val localFlatFiles = localNotes.mapNotNull {
            it.lastSyncedRemotePath?.takeIf { p -> isFlatRemotePath(p) }?.substringAfterLast('/')?.lowercase()
        }.toSet()
        val localIds = localNotes.map { it.id }.toSet()
        val pendingDeleteFiles = localStore.readPendingDeletes(notebookId).mapNotNull { del ->
            del.remoteRelPath?.substringAfterLast('/')?.lowercase()
        }.toSet()

        val remoteListing = dirEntries ?: when (val res = transport.listDirectoryDetailed(config, remoteNbDir)) {
            is RemoteListResult.Found -> res.entries
            else -> return 0
        }
        val hasUnpulledRemoteMd = remoteListing.any { entry ->
            !entry.isDirectory &&
                !entry.displayName.startsWith(".") &&
                (entry.displayName.endsWith(".md", true) || entry.displayName.endsWith(".markdown", true)) &&
                entry.displayName.lowercase() !in localFlatFiles &&
                entry.displayName.lowercase() !in pendingDeleteFiles
        }
        if (hasUnpulledRemoteMd) return 0

        val hasUnpulledManifestNote = manifest?.notes?.any { entry ->
            entry.noteId !in localIds &&
                entry.remoteFolderName.isBlank() &&
                entry.mdFileName.lowercase() !in pendingDeleteFiles
        } == true
        if (hasUnpulledManifestNote) return 0

        // List shared media/ directory
        val mediaDir = "$remoteNbDir/media"
        val mediaEntries = when (val mList = transport.listDirectoryDetailed(config, mediaDir)) {
            is RemoteListResult.Found -> mList.entries.filter { !it.isDirectory }
            RemoteListResult.NotFound -> return 0
            is RemoteListResult.Error -> return 0
        }
        if (mediaEntries.isEmpty()) return 0

        val referencedFileNames = mutableSetOf<String>()
        val wikiRegex = Regex("""!\[\[([^\[\]\r\n]+)]]""")
        fun collectFromText(text: String) {
            for (m in LINK_REGEX.findAll(text)) {
                val rawInside = m.groupValues[3].trim()
                val titleMatch = TITLE_SUFFIX_REGEX.matchEntire(rawInside)
                val rawPathPart = (titleMatch?.groupValues?.get(1) ?: rawInside).trim()
                    .removePrefix("<").removeSuffix(">").trim()
                if (rawPathPart.lowercase().startsWith("media/")) {
                    val name = rawPathPart.removePrefix("media/").substringAfterLast('/').lowercase()
                    if (name.isNotBlank()) referencedFileNames.add(name)
                }
            }
            for (m in wikiRegex.findAll(text)) {
                val target = m.groupValues[1].substringBefore('|').trim()
                if (target.lowercase().startsWith("media/")) {
                    val name = target.removePrefix("media/").substringAfterLast('/').lowercase()
                    if (name.isNotBlank()) referencedFileNames.add(name)
                } else if (RelativeImageResolver.isImageExtension(target)) {
                    val name = target.substringAfterLast('/').lowercase()
                    if (name.isNotBlank()) referencedFileNames.add(name)
                }
            }
        }

        for (note in localNotes) {
            val rawBody = stateHolder.repository.readNoteMarkdown(note)
            collectFromText(rawBody)
            val prepared = prepareNotePayload(note.title, rawBody, maxAttachmentSizeMb, localStore)
            prepared.referencedMediaRelPaths.forEach { rel ->
                val name = rel.substringAfterLast('/').lowercase()
                if (name.isNotBlank()) referencedFileNames.add(name)
            }
            localStore.readConflictRemote(notebookId, note.id)?.let { collectFromText(it) }
        }

        val coverRel = computeLocalCoverMeta(notebook).first
        if (coverRel != null && coverRel.lowercase().startsWith("media/")) {
            referencedFileNames.add(coverRel.substringAfterLast('/').lowercase())
        }

        val orphans = mediaEntries.filter { it.displayName.lowercase() !in referencedFileNames }
        if (orphans.isEmpty()) return 0

        val removedRelPaths = mutableSetOf<String>()
        for (orphan in orphans) {
            val delRes = transport.delete(config, "$mediaDir/${orphan.displayName}")
            if (delRes.success) {
                removedRelPaths.add("media/${orphan.displayName}")
            }
        }

        if (removedRelPaths.isNotEmpty()) {
            localStore.removeSyncedMediaFromNotebook(notebookId, removedRelPaths)
            transport.invalidateDirCache(config.id, mediaDir)
            if (removedRelPaths.size == mediaEntries.size) {
                transport.delete(config, mediaDir)
            }
        }
        return removedRelPaths.size
    }

    private suspend fun pullNewCloudNoteLocked(
        config: WebDavConfig,
        notebookId: String,
        remoteNbDir: String,
        folderName: String,
        manifestEntry: RemoteRepoNoteEntry?
    ): Boolean {
        val noteDir = "$remoteNbDir/$folderName"
        val mdFileName = if (manifestEntry != null && manifestEntry.mdFileName.isNotBlank()) {
            manifestEntry.mdFileName
        } else {
            val listRes = transport.listDirectoryDetailed(config, noteDir)
            val entries = (listRes as? RemoteListResult.Found)?.entries ?: return false
            entries.firstOrNull {
                !it.isDirectory && (it.displayName.endsWith(".md", true) || it.displayName.endsWith(".markdown", true))
            }?.displayName ?: return false
        }

        val remoteMdPath = "$noteDir/$mdFileName"
        val stat = transport.stat(config, remoteMdPath) as? RemoteStatResult.Found ?: return false
        val mdBytes = transport.getBytes(config, remoteMdPath).getOrNull() ?: return false
        val remotePortableMd = MarkdownDiff3Engine.normalizeLineEndings(mdBytes.toString(Charsets.UTF_8))

        val (hydratedTitle, hydratedBody) = hydratePortableMarkdownToLocal(config, noteDir, remotePortableMd)
        val finalNoteId = manifestEntry?.noteId ?: UUID.randomUUID().toString()
        val tagIds = manifestEntry?.let { resolveTagIdsFromManifest(it.tags) } ?: emptyList()
        val isPinned = manifestEntry?.isPinned ?: false

        localStore.writeBase(notebookId, finalNoteId, remotePortableMd)
        val now = System.currentTimeMillis()
        stateHolder.updateNoteFullFromSync(
            noteId = finalNoteId,
            notebookId = notebookId,
            title = hydratedTitle.ifBlank { manifestEntry?.title ?: folderName },
            bodyMarkdown = hydratedBody,
            tagIds = tagIds,
            isPinned = isPinned
        ) { written ->
            written.copy(
                remoteFolderName = folderName,
                lastSyncedConfigId = config.id,
                lastSyncedHash = computeSha256Hex(remotePortableMd),
                lastSyncedEtag = stat.etag,
                lastSyncedLastModified = stat.lastModified,
                lastSyncedContentLength = stat.contentLength ?: mdBytes.size.toLong(),
                lastSyncedRemotePath = remoteMdPath,
                lastSyncedAt = now,
                cloudMissingOnLastSync = false,
                hasSyncConflict = false
            )
        }
        setNoteState(finalNoteId, SyncStatusKind.SYNCED, "已从云端拉取新笔记")
        return true
    }

    // --- Conflict Resolution (S6) & Missing Restore (S8) ---

    fun getConflictContext(noteId: String): ConflictContext? {
        val state = stateHolder.uiState.value
        val note = state.notes.find { it.id == noteId } ?: return null
        val remotePortable = localStore.readConflictRemote(note.notebookId, noteId) ?: return null
        val basePortable = localStore.readBase(note.notebookId, noteId)
        val localBody = stateHolder.repository.readNoteMarkdown(note)
        val localPortable = prepareNotePayload(
            title = note.title,
            bodyMarkdown = localBody,
            maxAttachmentSizeMb = state.webDavSettings.maxAttachmentSizeMb,
            localStore = localStore
        ).fullMarkdown

        val mergeResult = if (basePortable != null) {
            MarkdownDiff3Engine.merge3(basePortable, localPortable, remotePortable)
        } else {
            MarkdownDiff3Engine.diff2AsConflictSegments(localPortable, remotePortable)
        }
        return ConflictContext(
            noteId = note.id,
            notebookId = note.notebookId,
            title = note.title,
            baseMarkdown = basePortable ?: "",
            localMarkdown = localPortable,
            remoteMarkdown = remotePortable,
            mergeResult = mergeResult
        )
    }

    suspend fun resolveConflictSimple(noteId: String, choice: SimpleConflictChoice): NoteSyncResult = syncMutex.withLock {
        val state = stateHolder.uiState.value
        val note = state.notes.find { it.id == noteId }
            ?: return@withLock NoteSyncResult(false, message = "未找到目标笔记")
        val remotePortable = localStore.readConflictRemote(note.notebookId, noteId)
            ?: return@withLock NoteSyncResult(false, message = "未找到缓存的云端冲突版本")

        val localBody = stateHolder.repository.readNoteMarkdown(note)
        val localPortable = prepareNotePayload(note.title, localBody, state.webDavSettings.maxAttachmentSizeMb, localStore).fullMarkdown
        localStore.pushHistorySnapshot(note.notebookId, note.id, "before_conflict_resolve", localPortable)

        when (choice) {
            SimpleConflictChoice.KEEP_LOCAL -> {
                resolveConflictWithPortableTextLocked(note, localPortable)
            }
            SimpleConflictChoice.USE_REMOTE -> {
                resolveConflictWithPortableTextLocked(note, remotePortable)
            }
            SimpleConflictChoice.KEEP_BOTH_COPY -> {
                val copyDoc = stateHolder.createImportedNoteWithNewUuid(
                    title = "[冲突] ${note.title}",
                    bodyMarkdown = localBody,
                    targetNotebookId = note.notebookId
                )
                val res = resolveConflictWithPortableTextLocked(note, remotePortable)
                res.copy(message = "已保留本地副本「${copyDoc.meta.title}」，当前笔记已更新为云端版本")
            }
        }
    }

    suspend fun resolveConflictAdvanced(noteId: String, resolvedPortableMarkdown: String): NoteSyncResult = syncMutex.withLock {
        val state = stateHolder.uiState.value
        val note = state.notes.find { it.id == noteId }
            ?: return@withLock NoteSyncResult(false, message = "未找到目标笔记")
        val localBody = stateHolder.repository.readNoteMarkdown(note)
        val localPortable = prepareNotePayload(note.title, localBody, state.webDavSettings.maxAttachmentSizeMb, localStore).fullMarkdown
        localStore.pushHistorySnapshot(note.notebookId, note.id, "before_conflict_resolve", localPortable)

        resolveConflictWithPortableTextLocked(note, MarkdownDiff3Engine.normalizeLineEndings(resolvedPortableMarkdown))
    }

    private suspend fun resolveConflictWithPortableTextLocked(
        note: NoteMeta,
        resolvedPortableMarkdown: String
    ): NoteSyncResult {
        val state = stateHolder.uiState.value
        val notebook = state.notebooks.find { it.id == note.notebookId }
            ?: return NoteSyncResult(false, message = "未找到所属分册")
        val config = resolveNotebookConfig(note.notebookId, state.notebooks, state.webDavConfigs)

        if (config == null) {
            val (newTitle, newBody) = MistNoteRepository.splitImportedTitleAndBody(resolvedPortableMarkdown, note.title)
            localStore.clearConflictRemote(note.notebookId, note.id)
            stateHolder.updateNoteFullFromSync(
                noteId = note.id,
                notebookId = note.notebookId,
                title = newTitle,
                bodyMarkdown = newBody,
                tagIds = note.tagIds,
                isPinned = note.isPinned
            ) { it.copy(hasSyncConflict = false) }
            setNoteState(note.id, SyncStatusKind.NONE, null)
            return NoteSyncResult(true, message = "已完成本地合并")
        }

        if (state.webDavSettings.wifiOnly && !wifiChecker()) {
            val msg = "已开启仅 Wi-Fi 同步，请连接 Wi-Fi 后完成合并上传"
            setNoteState(note.id, SyncStatusKind.CONFLICT, msg)
            return NoteSyncResult(false, conflictDetected = true, message = msg)
        }

        val repoDirName = resolveOrAllocateRepoDirName(notebook, config)
        val remoteNbDir = "$ROOT_DIR/$repoDirName"
        val manifest = fetchRemoteManifest(config, remoteNbDir)
        val siblingNotes = state.notes.filter { it.notebookId == notebook.id }
        val dirEntries = (transport.listDirectoryDetailed(config, remoteNbDir) as? RemoteListResult.Found)?.entries.orEmpty()
        val repoLayout = resolveNotebookLayout(notebook.id, manifest, dirEntries, siblingNotes)
        val isFlat = repoLayout == RemoteRepoManifest.LAYOUT_FLAT

        val folderName: String
        val mediaBaseDir: String
        if (isFlat) {
            folderName = ""
            mediaBaseDir = remoteNbDir
        } else {
            folderName = note.remoteFolderName?.takeIf { it.isNotBlank() } ?: resolveOrAllocateNoteFolderName(
                note,
                siblingNotes,
                manifest
            )
            mediaBaseDir = "$remoteNbDir/$folderName"
        }
        val (hydratedTitle, hydratedBody) = hydratePortableMarkdownToLocal(config, mediaBaseDir, resolvedPortableMarkdown)

        val finalFolderName: String
        val finalNoteDir: String
        val finalMediaBaseDir: String
        val targetRemotePath: String
        if (isFlat) {
            finalFolderName = ""
            finalNoteDir = remoteNbDir
            finalMediaBaseDir = remoteNbDir
            val finalMdFile = resolveOrAllocateFlatMdFileName(note.copy(title = hydratedTitle), siblingNotes, manifest)
            targetRemotePath = "$remoteNbDir/$finalMdFile"
        } else {
            finalFolderName = if (hydratedTitle != note.title) {
                resolveOrAllocateNoteFolderName(
                    note.copy(title = hydratedTitle),
                    siblingNotes,
                    manifest
                )
            } else {
                folderName
            }
            finalNoteDir = "$remoteNbDir/$finalFolderName"
            finalMediaBaseDir = finalNoteDir
            val finalMdFile = "${ExportHelper.sanitizeFileName(hydratedTitle.ifBlank { "未命名笔记" })}.md"
            targetRemotePath = "$finalNoteDir/$finalMdFile"
        }

        val prepared = prepareNotePayload(hydratedTitle, hydratedBody, state.webDavSettings.maxAttachmentSizeMb, localStore)
        val uploadRes = uploadPayloadToCloud(
            config = config,
            notebookId = notebook.id,
            noteId = note.id,
            remoteNbDir = remoteNbDir,
            targetNoteDir = finalNoteDir,
            targetRemotePath = targetRemotePath,
            desiredFolderName = finalFolderName,
            payload = prepared,
            verifyMediaOnCloud = true,
            mediaBaseDir = finalMediaBaseDir,
            customTagIds = note.tagIds,
            customPinned = note.isPinned,
            customLocalTitle = hydratedTitle,
            customLocalBody = hydratedBody
        )
        if (uploadRes.success) {
            val finalState = stateHolder.uiState.value
            val nb = finalState.notebooks.find { it.id == notebook.id } ?: notebook
            val nbNotes = finalState.notes.filter { it.notebookId == notebook.id }
            writeMergedManifest(config, remoteNbDir, nb, repoDirName, nbNotes, emptySet(), repoLayout = repoLayout)
        }
        return uploadRes
    }

    suspend fun restoreMissingNoteToCloud(noteId: String): NoteSyncResult = syncMutex.withLock {
        val state = stateHolder.uiState.value
        val note = state.notes.find { it.id == noteId }
            ?: return@withLock NoteSyncResult(false, message = "未找到目标笔记")
        val notebook = state.notebooks.find { it.id == note.notebookId }
            ?: return@withLock NoteSyncResult(false, message = "未找到所属分册")
        val config = resolveNotebookConfig(note.notebookId, state.notebooks, state.webDavConfigs)
            ?: return@withLock NoteSyncResult(false, message = "所属分册未绑定 WebDAV 账号")

        if (state.webDavSettings.wifiOnly && !wifiChecker()) {
            val msg = "已开启仅 Wi-Fi 同步，当前非 Wi-Fi 网络"
            setNoteState(noteId, SyncStatusKind.FAILED, msg)
            return@withLock NoteSyncResult(false, message = msg)
        }

        localStore.clearSyncedMediaSet(notebook.id, noteId)
        val repoDirName = resolveOrAllocateRepoDirName(notebook, config)
        val remoteNbDir = "$ROOT_DIR/$repoDirName"
        transport.invalidateDirCache(config.id, remoteNbDir)

        val manifest = fetchRemoteManifest(config, remoteNbDir)
        val siblings = state.notes.filter { it.notebookId == notebook.id }
        val dirEntries = (transport.listDirectoryDetailed(config, remoteNbDir) as? RemoteListResult.Found)?.entries.orEmpty()
        val repoLayout = resolveNotebookLayout(notebook.id, manifest, dirEntries, siblings)
        val res = syncSingleNoteLocked(
            note = note,
            notebook = notebook,
            config = config,
            remoteNbDir = remoteNbDir,
            repoLayout = repoLayout,
            siblingNotes = siblings,
            manifest = manifest,
            isManual = true,
            forceReuploadIfMissing = true,
            maxAttachmentSizeMb = state.webDavSettings.maxAttachmentSizeMb
        )
        if (res.success) {
            val refreshed = stateHolder.uiState.value
            val nb = refreshed.notebooks.find { it.id == notebook.id } ?: notebook
            val nbNotes = refreshed.notes.filter { it.notebookId == notebook.id }
            writeMergedManifest(config, remoteNbDir, nb, repoDirName, nbNotes, emptySet(), repoLayout = repoLayout)
        }
        res
    }

    // --- Lifecycle Hooks (S9 / S11) ---

    suspend fun handleNotebookRenamed(notebookId: String, oldName: String, newName: String) {
        if (oldName.trim() == newName.trim()) return
        syncMutex.withLock {
            val state = stateHolder.uiState.value
            val nb = state.notebooks.find { it.id == notebookId } ?: return@withLock
            val cfg = resolveNotebookConfig(notebookId, state.notebooks, state.webDavConfigs) ?: return@withLock
            val oldRepoDirName = nb.remoteRepoDirName ?: localStore.readRepoState(notebookId).remoteRepoDirName ?: return@withLock
            val newCandidate = allocateUniqueRepoDirName(
                notebook = nb.copy(name = newName, remoteRepoDirName = null),
                config = cfg,
                allNotebooks = state.notebooks
            )
            if (oldRepoDirName == newCandidate) return@withLock

            val moveRes = transport.move(cfg, "$ROOT_DIR/$oldRepoDirName", "$ROOT_DIR/$newCandidate")
            if (moveRes.success) {
                stateHolder.updateNotebookRemoteRepoDirName(notebookId, newCandidate)
                localStore.updateRemoteRepoDirName(notebookId, newCandidate)
                val updatedNb = stateHolder.uiState.value.notebooks.find { it.id == notebookId } ?: nb
                val nbNotes = stateHolder.uiState.value.notes.filter { it.notebookId == notebookId }
                writeMergedManifest(cfg, "$ROOT_DIR/$newCandidate", updatedNb, newCandidate, nbNotes, emptySet())
            }
        }
    }

    suspend fun handleNoteMoved(previousMeta: NoteMeta, fromNotebookId: String, toNotebookId: String) {
        if (fromNotebookId == toNotebookId) return
        syncMutex.withLock {
            localStore.migrateNoteStore(fromNotebookId, toNotebookId, previousMeta.id)
            val state = stateHolder.uiState.value
            val fromCfg = resolveNotebookConfig(fromNotebookId, state.notebooks, state.webDavConfigs)
            val toCfg = resolveNotebookConfig(toNotebookId, state.notebooks, state.webDavConfigs)
            val fromNb = state.notebooks.find { it.id == fromNotebookId }
            val toNb = state.notebooks.find { it.id == toNotebookId }
            val movedNote = state.notes.find { it.id == previousMeta.id } ?: return@withLock

            val prevRemotePath = previousMeta.lastSyncedRemotePath
            val prevIsFlat = isFlatRemotePath(prevRemotePath)
            val prevFolder = if (prevIsFlat) {
                ""
            } else {
                previousMeta.remoteFolderName?.takeIf { it.isNotBlank() }
                    ?: prevRemotePath?.trim('/')?.split('/')?.getOrNull(2).orEmpty()
            }

            if (fromCfg != null && fromNb != null && (prevIsFlat || prevFolder.isNotBlank())) {
                val fromRepoDir = fromNb.remoteRepoDirName ?: resolveOrAllocateRepoDirName(fromNb, fromCfg)
                val fromNbDir = "$ROOT_DIR/$fromRepoDir"
                val fromDeleteTarget = if (prevIsFlat) prevRemotePath!! else "$fromNbDir/$prevFolder"
                val fromManifest = fetchRemoteManifest(fromCfg, fromNbDir)
                val fromEntries = (transport.listDirectoryDetailed(fromCfg, fromNbDir) as? RemoteListResult.Found)?.entries.orEmpty()
                val fromLayout = resolveNotebookLayout(fromNotebookId, fromManifest, fromEntries, state.notes.filter { it.notebookId == fromNotebookId })

                if (toCfg != null && toNb != null && fromCfg.id == toCfg.id) {
                    val toRepoDir = resolveOrAllocateRepoDirName(toNb, toCfg)
                    val toNbDir = "$ROOT_DIR/$toRepoDir"
                    transport.ensureDirectory(toCfg, toNbDir)
                    val toManifest = fetchRemoteManifest(toCfg, toNbDir)
                    val toEntries = (transport.listDirectoryDetailed(toCfg, toNbDir) as? RemoteListResult.Found)?.entries.orEmpty()
                    val toSiblings = state.notes.filter { it.notebookId == toNotebookId }
                    val toLayout = resolveNotebookLayout(toNotebookId, toManifest, toEntries, toSiblings)
                    val toIsFlat = toLayout == RemoteRepoManifest.LAYOUT_FLAT

                    if (prevIsFlat && toIsFlat) {
                        val newMdFile = resolveOrAllocateFlatMdFileName(movedNote.copy(lastSyncedRemotePath = null), toSiblings, toManifest)
                        val newRemotePath = "$toNbDir/$newMdFile"
                        val body = stateHolder.repository.readNoteMarkdown(movedNote)
                        val payload = prepareNotePayload(movedNote.title, body, state.webDavSettings.maxAttachmentSizeMb, localStore)
                        if (payload.attachmentsToUpload.isNotEmpty()) {
                            transport.ensureDirectory(toCfg, "$toNbDir/media")
                            for (att in payload.attachmentsToUpload) {
                                val destAtt = "$toNbDir/${att.relativeMediaPath}"
                                if (transport.stat(toCfg, destAtt) !is RemoteStatResult.Found) {
                                    val bytes = try { att.sourceFile.readBytes() } catch (_: Exception) {
                                        transport.getBytes(fromCfg, "$fromNbDir/${att.relativeMediaPath}").getOrNull()
                                    } ?: continue
                                    transport.putBytes(toCfg, destAtt, bytes, att.contentType)
                                }
                            }
                        }
                        val mvRes = transport.move(toCfg, prevRemotePath!!, newRemotePath)
                        if (mvRes.success) {
                            stateHolder.updateNoteSyncMetadata(
                                noteId = movedNote.id,
                                configId = toCfg.id,
                                contentHash = movedNote.lastSyncedHash,
                                etag = movedNote.lastSyncedEtag,
                                remotePath = newRemotePath,
                                syncedAt = System.currentTimeMillis(),
                                cloudMissing = false,
                                remoteFolderName = "",
                                lastModified = movedNote.lastSyncedLastModified,
                                contentLength = movedNote.lastSyncedContentLength,
                                hasConflict = false
                            )
                            writeMergedManifest(
                                toCfg, toNbDir, toNb, toRepoDir,
                                stateHolder.uiState.value.notes.filter { it.notebookId == toNotebookId },
                                emptySet(),
                                repoLayout = toLayout
                            )
                            writeMergedManifest(
                                fromCfg, fromNbDir, fromNb, fromRepoDir,
                                stateHolder.uiState.value.notes.filter { it.notebookId == fromNotebookId },
                                setOf(movedNote.id),
                                repoLayout = fromLayout
                            )
                            cleanOrphanCloudMediaLocked(
                                config = fromCfg,
                                notebookId = fromNotebookId,
                                remoteNbDir = fromNbDir,
                                repoLayout = fromLayout,
                                dirEntries = null,
                                manifest = fetchRemoteManifest(fromCfg, fromNbDir),
                                maxAttachmentSizeMb = state.webDavSettings.maxAttachmentSizeMb
                            )
                            setNoteState(movedNote.id, SyncStatusKind.SYNCED, "已云端迁移至「${toNb.name}」")
                            return@withLock
                        }
                    } else if (!prevIsFlat && !toIsFlat) {
                        // Same WebDAV account, both nested -> MOVE entire note directory cleanly (zero re-upload!)
                        val newFolder = resolveOrAllocateNoteFolderName(
                            movedNote.copy(remoteFolderName = null),
                            toSiblings,
                            toManifest
                        )
                        val newRemoteNoteDir = "$toNbDir/$newFolder"
                        val mvRes = transport.move(toCfg, fromDeleteTarget, newRemoteNoteDir)
                        if (mvRes.success) {
                            val mdName = prevRemotePath?.substringAfterLast('/')
                                ?: "${ExportHelper.sanitizeFileName(movedNote.title)}.md"
                            stateHolder.updateNoteSyncMetadata(
                                noteId = movedNote.id,
                                configId = toCfg.id,
                                contentHash = movedNote.lastSyncedHash,
                                etag = movedNote.lastSyncedEtag,
                                remotePath = "$newRemoteNoteDir/$mdName",
                                syncedAt = System.currentTimeMillis(),
                                cloudMissing = false,
                                remoteFolderName = newFolder,
                                lastModified = movedNote.lastSyncedLastModified,
                                contentLength = movedNote.lastSyncedContentLength,
                                hasConflict = false
                            )
                            writeMergedManifest(
                                toCfg, toNbDir, toNb, toRepoDir,
                                stateHolder.uiState.value.notes.filter { it.notebookId == toNotebookId },
                                emptySet(),
                                repoLayout = toLayout
                            )
                            writeMergedManifest(
                                fromCfg, fromNbDir, fromNb, fromRepoDir,
                                stateHolder.uiState.value.notes.filter { it.notebookId == fromNotebookId },
                                setOf(movedNote.id),
                                repoLayout = fromLayout
                            )
                            setNoteState(movedNote.id, SyncStatusKind.SYNCED, "已云端迁移至「${toNb.name}」")
                            return@withLock
                        }
                    }
                }

                // Moved to unsynced notebook, different account, or mixed-layout fallback -> DELETE old cloud entry
                val delRes = transport.delete(fromCfg, fromDeleteTarget)
                if (!delRes.success) {
                    localStore.addPendingDelete(
                        fromNotebookId,
                        PendingRemoteDelete(
                            noteId = previousMeta.id,
                            remoteFolderName = prevFolder,
                            remoteRelPath = if (prevIsFlat) prevRemotePath else null
                        )
                    )
                } else {
                    writeMergedManifest(
                        fromCfg, fromNbDir, fromNb, fromRepoDir,
                        stateHolder.uiState.value.notes.filter { it.notebookId == fromNotebookId },
                        setOf(previousMeta.id),
                        repoLayout = fromLayout
                    )
                    if (prevIsFlat) {
                        cleanOrphanCloudMediaLocked(
                            config = fromCfg,
                            notebookId = fromNotebookId,
                            remoteNbDir = fromNbDir,
                            repoLayout = fromLayout,
                            dirEntries = null,
                            manifest = fetchRemoteManifest(fromCfg, fromNbDir),
                            maxAttachmentSizeMb = state.webDavSettings.maxAttachmentSizeMb
                        )
                    }
                }
                stateHolder.updateNoteSyncMetadata(
                    noteId = movedNote.id,
                    configId = null,
                    contentHash = null,
                    etag = null,
                    remotePath = null,
                    syncedAt = null,
                    cloudMissing = false,
                    remoteFolderName = null,
                    lastModified = null,
                    contentLength = null,
                    hasConflict = false
                )
            }

            if (toCfg != null) {
                syncNotebookRepoLocked(toNotebookId, isManual = false, forceRebuildIfMissingDir = false)
            } else {
                setNoteState(movedNote.id, SyncStatusKind.NONE, null)
            }
        }
    }

    suspend fun handleNoteDeletedLocally(deletedMeta: NoteMeta) {
        syncMutex.withLock {
            val prevRemotePath = deletedMeta.lastSyncedRemotePath
            val isFlat = isFlatRemotePath(prevRemotePath)
            val folderName = if (isFlat) {
                ""
            } else {
                deletedMeta.remoteFolderName?.takeIf { it.isNotBlank() }
                    ?: prevRemotePath?.trim('/')?.split('/')?.getOrNull(2).orEmpty()
            }
            localStore.deleteNoteStore(deletedMeta.notebookId, deletedMeta.id)
            _syncStates.update { it - deletedMeta.id }

            val state = stateHolder.uiState.value
            val cfg = resolveNotebookConfig(deletedMeta.notebookId, state.notebooks, state.webDavConfigs)
            if (cfg == null || (!isFlat && folderName.isBlank())) return@withLock

            localStore.addPendingDelete(
                deletedMeta.notebookId,
                PendingRemoteDelete(
                    noteId = deletedMeta.id,
                    remoteFolderName = folderName,
                    remoteRelPath = if (isFlat) prevRemotePath else null
                )
            )
            val nb = state.notebooks.find { it.id == deletedMeta.notebookId } ?: return@withLock
            val repoDir = nb.remoteRepoDirName ?: localStore.readRepoState(nb.id).remoteRepoDirName ?: return@withLock
            val remoteNbDir = "$ROOT_DIR/$repoDir"
            val deleteTarget = if (isFlat) prevRemotePath!! else "$remoteNbDir/$folderName"
            val delRes = transport.delete(cfg, deleteTarget)
            if (delRes.success) {
                localStore.removePendingDelete(nb.id, deletedMeta.id)
                val nbNotes = stateHolder.uiState.value.notes.filter { it.notebookId == nb.id }
                val layout = if (isFlat) RemoteRepoManifest.LAYOUT_FLAT else RemoteRepoManifest.LAYOUT_NESTED
                writeMergedManifest(cfg, remoteNbDir, nb, repoDir, nbNotes, setOf(deletedMeta.id), repoLayout = layout)
                if (isFlat) {
                    cleanOrphanCloudMediaLocked(
                        config = cfg,
                        notebookId = nb.id,
                        remoteNbDir = remoteNbDir,
                        repoLayout = RemoteRepoManifest.LAYOUT_FLAT,
                        dirEntries = null,
                        manifest = fetchRemoteManifest(cfg, remoteNbDir),
                        maxAttachmentSizeMb = state.webDavSettings.maxAttachmentSizeMb
                    )
                }
            }
        }
    }

    /**
     * One-off manual upload for notes inside an unbound notebook.
     * Optionally binds the parent notebook to [configId].
     */
    suspend fun uploadOneOffManual(noteId: String, configId: String, bindNotebook: Boolean): NoteSyncResult {
        val initialNote = stateHolder.uiState.value.notes.find { it.id == noteId }
            ?: return NoteSyncResult(false, message = "未找到目标笔记")
        if (bindNotebook) {
            stateHolder.updateNotebookWebDavConfig(initialNote.notebookId, configId)
            return syncNoteInRepo(noteId, isManual = true)
        }

        return syncMutex.withLock {
            val state = stateHolder.uiState.value
            val note = state.notes.find { it.id == noteId } ?: return@withLock NoteSyncResult(false, message = "未找到目标笔记")
            val cfg = state.webDavConfigs.find { it.id == configId && it.enabled }
                ?: return@withLock NoteSyncResult(false, message = "目标 WebDAV 账号不可用")
            if (state.webDavSettings.wifiOnly && !wifiChecker()) {
                return@withLock NoteSyncResult(false, message = "已开启仅 Wi-Fi 同步，当前非 Wi-Fi 网络")
            }

            setNoteState(noteId, SyncStatusKind.SYNCING, "正在上传至 ${cfg.name}…")
            val nb = state.notebooks.find { it.id == note.notebookId }
            val nbDirName = ExportHelper.sanitizeFileName(nb?.name?.ifBlank { "默认分册" } ?: "默认分册")
            val remoteNbDir = "$ROOT_DIR/$nbDirName"
            val safeTitle = ExportHelper.sanitizeFileName(note.title.ifBlank { "未命名笔记" })
            val targetRemotePath = "$remoteNbDir/$safeTitle.md"

            val body = stateHolder.repository.readNoteMarkdown(note)
            val payload = prepareNotePayload(note.title, body, state.webDavSettings.maxAttachmentSizeMb, localStore)
            val nbEnsure = transport.ensureDirectory(cfg, remoteNbDir)
            if (!nbEnsure.success) {
                setNoteState(noteId, SyncStatusKind.FAILED, nbEnsure.message)
                return@withLock NoteSyncResult(false, message = nbEnsure.message)
            }

            if (payload.attachmentsToUpload.isNotEmpty()) {
                val mediaRes = transport.ensureDirectory(cfg, "$remoteNbDir/media")
                if (!mediaRes.success) {
                    setNoteState(noteId, SyncStatusKind.FAILED, mediaRes.message)
                    return@withLock NoteSyncResult(false, message = mediaRes.message)
                }
                for (att in payload.attachmentsToUpload) {
                    val bytes = try { att.sourceFile.readBytes() } catch (_: Exception) { continue }
                    val putAtt = transport.putBytes(cfg, "$remoteNbDir/${att.relativeMediaPath}", bytes, att.contentType)
                    if (!putAtt.success) {
                        setNoteState(noteId, SyncStatusKind.FAILED, putAtt.message)
                        return@withLock NoteSyncResult(false, message = putAtt.message)
                    }
                }
            }

            val putMd = transport.putBytes(cfg, targetRemotePath, payload.fullMarkdown.toByteArray(Charsets.UTF_8), "text/markdown; charset=utf-8")
            if (!putMd.success) {
                setNoteState(noteId, SyncStatusKind.FAILED, putMd.message)
                return@withLock NoteSyncResult(false, message = putMd.message)
            }
            val msg = "已临时上传至 ${cfg.name}（分册未绑定同步）"
            setNoteState(noteId, SyncStatusKind.NONE, null)
            NoteSyncResult(true, skippedOversizeAttachments = payload.skippedOversizeCount, message = msg)
        }
    }

    // --- 10-Snapshot History & External Import Merge ---

    fun listHistorySnapshots(notebookId: String, noteId: String): List<SyncHistorySnapshot> =
        localStore.listHistorySnapshots(notebookId, noteId)

    suspend fun restoreHistorySnapshot(noteId: String, snapshotId: String): Result<NoteDocument> {
        val state = stateHolder.uiState.value
        val note = state.notes.find { it.id == noteId }
            ?: return Result.failure(IllegalStateException("未找到目标笔记"))
        val snap = localStore.readHistorySnapshot(note.notebookId, noteId, snapshotId)
            ?: return Result.failure(IllegalStateException("未找到目标历史快照"))

        val currentBody = stateHolder.repository.readNoteMarkdown(note)
        val currentPortable = prepareNotePayload(note.title, currentBody, state.webDavSettings.maxAttachmentSizeMb, localStore).fullMarkdown
        localStore.pushHistorySnapshot(note.notebookId, noteId, "before_restore", currentPortable)

        val (restoredTitle, restoredBody) = hydrateSnapshotLocally(snap.markdown, note.title)
        val doc = stateHolder.overwriteNoteBodyFromImportOrRestore(noteId, restoredTitle, restoredBody)
            ?: return Result.failure(IllegalStateException("恢复本地文件失败"))

        if (resolveNotebookConfig(note.notebookId, state.notebooks, state.webDavConfigs) != null) {
            triggerAutoSyncImmediately(noteId)
        }
        return Result.success(doc)
    }

    fun prepareDuplicateImportMerge(
        existingNoteId: String,
        incomingTitle: String,
        incomingBodyMarkdown: String
    ): Boolean {
        val state = stateHolder.uiState.value
        val existing = state.notes.find { it.id == existingNoteId } ?: return false
        val currentBody = stateHolder.repository.readNoteMarkdown(existing)
        val currentPortable = prepareNotePayload(existing.title, currentBody, state.webDavSettings.maxAttachmentSizeMb, localStore).fullMarkdown
        localStore.pushHistorySnapshot(existing.notebookId, existing.id, "before_import_merge", currentPortable)

        val incomingPortable = prepareNotePayload(incomingTitle, incomingBodyMarkdown, state.webDavSettings.maxAttachmentSizeMb, localStore).fullMarkdown
        localStore.writeConflictRemote(existing.notebookId, existing.id, incomingPortable)
        stateHolder.updateNoteConflictState(existing.id, hasConflict = true)
        setNoteState(existing.id, SyncStatusKind.CONFLICT, "待合并外部导入版本")
        return true
    }

    fun backupSnapshotBeforeImportOverwrite(noteId: String) {
        val state = stateHolder.uiState.value
        val note = state.notes.find { it.id == noteId } ?: return
        val currentBody = stateHolder.repository.readNoteMarkdown(note)
        val currentPortable = prepareNotePayload(note.title, currentBody, state.webDavSettings.maxAttachmentSizeMb, localStore).fullMarkdown
        localStore.pushHistorySnapshot(note.notebookId, note.id, "before_import_overwrite", currentPortable)
    }

    // --- WebDAV Download / Import (Strict Import isolation: always returns raw candidate) ---

    suspend fun listRemoteDirectory(config: WebDavConfig, relativePath: String = ROOT_DIR): Result<List<WebDavRemoteEntry>> =
        transport.listDirectory(config, relativePath)

    suspend fun downloadWebDavImportCandidate(
        config: WebDavConfig,
        remoteMdPath: String
    ): Result<Pair<String, String>> {
        val mdBytes = transport.getBytes(config, remoteMdPath).getOrElse { return Result.failure(it) }
        val rawMarkdown = mdBytes.toString(Charsets.UTF_8)
        val remoteBaseDir = remoteMdPath.substringBeforeLast('/', "")
        val fallbackTitle = remoteMdPath.substringAfterLast('/')
            .removeSuffix(".md")
            .removeSuffix(".markdown")
            .ifBlank { "WebDAV 导入笔记" }

        val savedAssetMap = linkedMapOf<String, String>()
        suspend fun fetchAndCacheRemoteAsset(rawTarget: String, allowRootFallback: Boolean = false) {
            val decoded = RelativeImageResolver.unwrapAndDecodeImagePath(rawTarget)
            val lower = decoded.lowercase()
            val isRemoteOrSpecial = RelativeImageResolver.isRemoteOrSpecialUri(decoded) ||
                lower.startsWith("content://") ||
                lower.startsWith("/")
            if (isRemoteOrSpecial || decoded.isEmpty()) return

            val candidatePaths = buildList {
                RelativeImageResolver.normalizeRelativePath(remoteBaseDir, decoded)?.let { add(it) }
                if (allowRootFallback) {
                    RelativeImageResolver.normalizeRelativePath("", decoded)?.let { if (it !in this) add(it) }
                }
            }
            if (candidatePaths.isEmpty()) return
            if (candidatePaths.any { it in savedAssetMap }) return

            val fileName = decoded.substringAfterLast('/')
            val hashPrefix = fileName.substringBefore('.').lowercase()
            val cachedLocal = if (hashPrefix.length >= 16) localStore.findLocalMediaByHash(hashPrefix) else null
            if (cachedLocal != null) {
                savedAssetMap[candidatePaths.first()] = cachedLocal
                return
            }

            for (remoteAssetPath in candidatePaths) {
                val assetBytes = transport.getBytes(config, remoteAssetPath).getOrNull() ?: continue
                val localPath = stateHolder.repository.saveMediaBytes(assetBytes, fileName) ?: return
                localStore.registerLocalMediaHash(computeSha256Hex(assetBytes), localPath)
                savedAssetMap[remoteAssetPath] = localPath
                return
            }
        }

        for (m in LINK_REGEX.findAll(rawMarkdown)) {
            val (rawPathPart, _, _) = RelativeImageResolver.parseStandardImageTargetAndMeta(m.groupValues[3])
            fetchAndCacheRemoteAsset(rawPathPart, allowRootFallback = false)
        }

        val wikiImageRegex = Regex("""!\[\[([^\[\]\r\n]+)]]""")
        for (m in wikiImageRegex.findAll(rawMarkdown)) {
            val target = m.groupValues[1].substringBefore('|').trim()
            if (RelativeImageResolver.isImageExtension(target)) {
                fetchAndCacheRemoteAsset(target, allowRootFallback = true)
            }
        }

        val rewrittenMd = MistNoteRepository.rewriteImportedMarkdownAssetPaths(
            markdown = rawMarkdown,
            mdBaseDir = remoteBaseDir,
            savedAssetMap = savedAssetMap
        )
        return Result.success(MistNoteRepository.splitImportedTitleAndBody(rewrittenMd, fallbackTitle))
    }

    suspend fun importRemoteNotebookRepo(
        config: WebDavConfig,
        remoteNbDir: String
    ): Result<Notebook> {
        val manifest = fetchRemoteManifest(config, remoteNbDir)
            ?: return Result.failure(IllegalStateException("未在该目录找到有效的 .mistnote-repo.json 分册索引"))

        val savedCoverPath = manifest.coverImageRelPath?.let { rel ->
            val cleanRel = rel.trimStart('/')
            val fileName = cleanRel.substringAfterLast('/')
            val hashPrefix = (manifest.coverImageSha256 ?: fileName.substringBefore('.')).take(24).lowercase()
            val cached = if (hashPrefix.length >= 16) localStore.findLocalMediaByHash(hashPrefix) else null
            if (cached != null) {
                val bytes = try { File(cached).readBytes() } catch (_: Exception) { null }
                if (bytes != null) stateHolder.repository.saveCoverBytes(bytes, fileName) else null
            } else {
                val bytes = transport.getBytes(config, "$remoteNbDir/$cleanRel").getOrNull()
                if (bytes != null) {
                    val saved = stateHolder.repository.saveCoverBytes(bytes, fileName)
                    if (saved != null) {
                        localStore.registerLocalMediaHash(computeSha256Hex(bytes), saved)
                    }
                    saved
                } else {
                    null
                }
            }
        }

        val importedNotes = mutableListOf<MistNoteRepository.ImportedNotebookNote>()
        for (entry in manifest.notes) {
            val isEntryFlat = entry.remoteFolderName.isBlank()
            val remoteNoteDir = if (isEntryFlat) remoteNbDir else "$remoteNbDir/${entry.remoteFolderName}"
            val remoteMdPath = "$remoteNoteDir/${entry.mdFileName}"
            val mdBytes = transport.getBytes(config, remoteMdPath).getOrNull() ?: continue
            val portableMd = MarkdownDiff3Engine.normalizeLineEndings(mdBytes.toString(Charsets.UTF_8))
            val (title, body) = hydratePortableMarkdownToLocal(
                config = config,
                remoteNoteDir = remoteNoteDir,
                portableFullMd = portableMd
            )
            importedNotes.add(
                MistNoteRepository.ImportedNotebookNote(
                    title = title.ifBlank { entry.title },
                    bodyMarkdown = body,
                    tags = entry.tags,
                    isPinned = entry.isPinned
                )
            )
        }

        val bundle = MistNoteRepository.ImportedNotebookBundle(
            name = manifest.notebookName.ifBlank { remoteNbDir.substringAfterLast('/').ifBlank { "导入分册" } },
            subtitle = manifest.subtitle,
            themeColor = manifest.themeColor ?: CoverPreset.MIST_INDIGO.primaryHex,
            coverPattern = manifest.coverPattern?.let { CoverPattern.fromName(it) } ?: CoverPattern.CLASSIC_SPINE,
            coverImageUri = savedCoverPath,
            notes = importedNotes
        )
        return Result.success(stateHolder.importNotebookBundle(bundle))
    }

    // --- Internal Helpers ---

    private suspend fun resolveOrAllocateRepoDirName(notebook: Notebook, config: WebDavConfig): String {
        val existing = notebook.remoteRepoDirName?.takeIf { it.isNotBlank() }
            ?: localStore.readRepoState(notebook.id).remoteRepoDirName?.takeIf { it.isNotBlank() }
        if (existing != null) {
            if (notebook.remoteRepoDirName != existing) {
                stateHolder.updateNotebookRemoteRepoDirName(notebook.id, existing)
            }
            return existing
        }

        val chosen = allocateUniqueRepoDirName(notebook, config, stateHolder.uiState.value.notebooks)
        stateHolder.updateNotebookRemoteRepoDirName(notebook.id, chosen)
        localStore.updateRemoteRepoDirName(notebook.id, chosen)
        return chosen
    }

    private suspend fun allocateUniqueRepoDirName(
        notebook: Notebook,
        config: WebDavConfig,
        allNotebooks: List<Notebook>
    ): String {
        val base = ExportHelper.sanitizeFileName(notebook.name.ifBlank { "默认分册" })
        val shortId = notebook.id.take(4).ifBlank { "0000" }
        val localTaken = allNotebooks.any {
            it.id != notebook.id &&
                it.webDavConfigId == config.id &&
                (it.remoteRepoDirName ?: ExportHelper.sanitizeFileName(it.name)) == base
        }
        var candidate = if (localTaken) "${base}_$shortId" else base

        // Check remote manifest to prevent two devices/accounts colliding on the same folder name
        val remoteManifest = fetchRemoteManifest(config, "$ROOT_DIR/$candidate")
        if (remoteManifest != null && remoteManifest.notebookId != notebook.id) {
            candidate = "${base}_$shortId"
        }
        return candidate
    }

    suspend fun migrateNotebookToFlatLayout(notebookId: String): WebDavOpResult = syncMutex.withLock {
        val state = stateHolder.uiState.value
        val notebook = state.notebooks.find { it.id == notebookId }
            ?: return@withLock WebDavOpResult(false, 404, "未找到目标分册")
        val config = resolveNotebookConfig(notebookId, state.notebooks, state.webDavConfigs)
            ?: return@withLock WebDavOpResult(false, 400, "该分册尚未绑定 WebDAV 同步账号")
        if (state.webDavSettings.wifiOnly && !wifiChecker()) {
            return@withLock WebDavOpResult(false, 0, "已开启仅 Wi-Fi 同步，请连接 Wi-Fi 后升级")
        }

        val repoDirName = resolveOrAllocateRepoDirName(notebook, config)
        val remoteNbDir = "$ROOT_DIR/$repoDirName"
        val dirEntries = when (val listRes = transport.listDirectoryDetailed(config, remoteNbDir)) {
            is RemoteListResult.Found -> listRes.entries
            RemoteListResult.NotFound -> return@withLock WebDavOpResult(false, 404, "云端分册目录不存在，请先同步")
            is RemoteListResult.Error -> return@withLock WebDavOpResult(false, listRes.code, listRes.message)
        }

        val manifest = fetchRemoteManifest(config, remoteNbDir)
        val legacySubDirs = dirEntries.filter {
            it.isDirectory &&
                !it.displayName.startsWith(".") &&
                !it.displayName.equals("media", ignoreCase = true)
        }
        val localNotes = stateHolder.uiState.value.notes.filter { it.notebookId == notebookId }
        val hasNestedLocalNote = localNotes.any {
            !it.remoteFolderName.isNullOrBlank() ||
                (!it.lastSyncedRemotePath.isNullOrBlank() && !isFlatRemotePath(it.lastSyncedRemotePath))
        }

        if (legacySubDirs.isEmpty() && !hasNestedLocalNote) {
            localStore.updateRepoLayout(notebookId, RemoteRepoManifest.LAYOUT_FLAT)
            val refreshedNotes = stateHolder.uiState.value.notes.filter { it.notebookId == notebookId }
            writeMergedManifest(config, remoteNbDir, notebook, repoDirName, refreshedNotes, emptySet(), repoLayout = RemoteRepoManifest.LAYOUT_FLAT)
            val cleaned = cleanOrphanCloudMediaLocked(
                config, notebookId, remoteNbDir, RemoteRepoManifest.LAYOUT_FLAT, null,
                fetchRemoteManifest(config, remoteNbDir), state.webDavSettings.maxAttachmentSizeMb
            )
            return@withLock WebDavOpResult(true, 200, "当前分册已是平铺目录${if (cleaned > 0) "（清理冗余图 $cleaned 张）" else ""}")
        }

        val usedFlatNamesLower = dirEntries
            .filter { !it.isDirectory && (it.displayName.endsWith(".md", true) || it.displayName.endsWith(".markdown", true)) }
            .map { it.displayName.lowercase() }
            .toMutableSet()

        var migratedNotesCount = 0
        var anyFailure: String? = null
        val targetMediaDir = "$remoteNbDir/media"
        var sharedMediaEnsured = false

        for (sub in legacySubDirs) {
            val subDir = "$remoteNbDir/${sub.displayName}"
            val subEntries = when (val sRes = transport.listDirectoryDetailed(config, subDir)) {
                is RemoteListResult.Found -> sRes.entries
                RemoteListResult.NotFound -> continue
                is RemoteListResult.Error -> {
                    anyFailure = sRes.message
                    continue
                }
            }

            var subOk = true

            // 1. Consolidate sub/media/* -> root/media/*
            val subMediaEntry = subEntries.firstOrNull { it.isDirectory && it.displayName.equals("media", ignoreCase = true) }
            if (subMediaEntry != null) {
                val subMediaDir = "$subDir/${subMediaEntry.displayName}"
                val mediaFiles = when (val mRes = transport.listDirectoryDetailed(config, subMediaDir)) {
                    is RemoteListResult.Found -> mRes.entries.filter { !it.isDirectory }
                    RemoteListResult.NotFound -> emptyList()
                    is RemoteListResult.Error -> {
                        subOk = false
                        anyFailure = mRes.message
                        emptyList()
                    }
                }
                if (mediaFiles.isNotEmpty() && !sharedMediaEnsured) {
                    val ensured = transport.ensureDirectory(config, targetMediaDir)
                    if (!ensured.success) {
                        subOk = false
                        anyFailure = ensured.message
                    } else {
                        sharedMediaEnsured = true
                    }
                }
                var allMediaMoved = subOk
                if (subOk) {
                    for (mf in mediaFiles) {
                        val srcAtt = "$subMediaDir/${mf.displayName}"
                        val dstAtt = "$targetMediaDir/${mf.displayName}"
                        when (transport.stat(config, dstAtt)) {
                            is RemoteStatResult.Found -> {
                                // Already exists (deduplicated by content hash) -> remove duplicate
                                if (!transport.delete(config, srcAtt).success) {
                                    allMediaMoved = false
                                }
                            }
                            RemoteStatResult.NotFound -> {
                                val mvAtt = transport.move(config, srcAtt, dstAtt)
                                if (!mvAtt.success) {
                                    val bytes = transport.getBytes(config, srcAtt).getOrNull()
                                    if (bytes != null && transport.putBytes(config, dstAtt, bytes, guessMimeType(extractExt(mf.displayName))).success) {
                                        transport.delete(config, srcAtt)
                                    } else {
                                        allMediaMoved = false
                                        anyFailure = mvAtt.message
                                    }
                                }
                            }
                            is RemoteStatResult.Error -> {
                                allMediaMoved = false
                            }
                        }
                    }
                }
                if (allMediaMoved) {
                    transport.delete(config, subMediaDir)
                } else {
                    subOk = false
                }
            }

            // 2. Move .md files -> root/<unique>.md
            val mdFiles = subEntries.filter {
                !it.isDirectory && (it.displayName.endsWith(".md", true) || it.displayName.endsWith(".markdown", true))
            }
            for (mf in mdFiles) {
                val srcMd = "$subDir/${mf.displayName}"
                val matchedLocal = stateHolder.uiState.value.notes.find { n ->
                    n.notebookId == notebookId && (n.lastSyncedRemotePath == srcMd || n.remoteFolderName == sub.displayName)
                } ?: manifest?.notes?.find { it.remoteFolderName == sub.displayName }?.let { entry ->
                    stateHolder.uiState.value.notes.find { it.id == entry.noteId }
                }

                val targetMdName = if (mf.displayName.lowercase() !in usedFlatNamesLower) {
                    mf.displayName
                } else {
                    val stem = mf.displayName.removeSuffix(".md").removeSuffix(".markdown")
                    val ext = if (mf.displayName.endsWith(".markdown", true)) ".markdown" else ".md"
                    val shortId = (matchedLocal?.id ?: UUID.randomUUID().toString()).take(4)
                    var candidate = "${stem}_$shortId$ext"
                    var idx = 2
                    while (candidate.lowercase() in usedFlatNamesLower) {
                        candidate = "${stem}_${shortId}_$idx$ext"
                        idx++
                    }
                    candidate
                }
                val dstMd = "$remoteNbDir/$targetMdName"
                val mvMd = transport.move(config, srcMd, dstMd)
                if (mvMd.success) {
                    usedFlatNamesLower.add(targetMdName.lowercase())
                    migratedNotesCount++
                    if (matchedLocal != null) {
                        stateHolder.updateNoteSyncMetadata(
                            noteId = matchedLocal.id,
                            configId = config.id,
                            contentHash = matchedLocal.lastSyncedHash,
                            etag = matchedLocal.lastSyncedEtag,
                            remotePath = dstMd,
                            syncedAt = matchedLocal.lastSyncedAt ?: System.currentTimeMillis(),
                            cloudMissing = false,
                            remoteFolderName = "",
                            lastModified = matchedLocal.lastSyncedLastModified,
                            contentLength = matchedLocal.lastSyncedContentLength,
                            hasConflict = matchedLocal.hasSyncConflict
                        )
                    }
                } else {
                    subOk = false
                    anyFailure = mvMd.message
                }
            }

            // 3. Delete empty legacy subfolder ONLY if everything succeeded and nothing remains inside
            if (subOk) {
                val leftover = (transport.listDirectoryDetailed(config, subDir) as? RemoteListResult.Found)?.entries
                    ?.filterNot { it.displayName.startsWith(".") }
                if (leftover.isNullOrEmpty()) {
                    transport.delete(config, subDir)
                }
            }
        }

        if (anyFailure != null) {
            return@withLock WebDavOpResult(false, 500, "部分文件迁移失败（可重试继续完成）：$anyFailure")
        }

        localStore.updateRepoLayout(notebookId, RemoteRepoManifest.LAYOUT_FLAT)
        localStore.clearNotebookCaches(notebookId)
        transport.invalidateDirCache(config.id, remoteNbDir)

        val finalState = stateHolder.uiState.value
        val finalNb = finalState.notebooks.find { it.id == notebookId } ?: notebook
        val finalNotes = finalState.notes.filter { it.notebookId == notebookId }
        writeMergedManifest(
            config = config,
            remoteNbDir = remoteNbDir,
            notebook = finalNb,
            repoDirName = repoDirName,
            localNotes = finalNotes,
            deletedNoteIds = emptySet(),
            repoLayout = RemoteRepoManifest.LAYOUT_FLAT
        )
        val cleaned = cleanOrphanCloudMediaLocked(
            config = config,
            notebookId = notebookId,
            remoteNbDir = remoteNbDir,
            repoLayout = RemoteRepoManifest.LAYOUT_FLAT,
            dirEntries = null,
            manifest = fetchRemoteManifest(config, remoteNbDir),
            maxAttachmentSizeMb = finalState.webDavSettings.maxAttachmentSizeMb
        )
        val cleanHint = if (cleaned > 0) "，清理冗余图 $cleaned 张" else ""
        WebDavOpResult(true, 200, "已升级为平铺目录（迁移 $migratedNotesCount 篇笔记$cleanHint）")
    }

    private fun resolveNotebookLayout(
        notebookId: String,
        manifest: RemoteRepoManifest?,
        dirEntries: List<WebDavRemoteEntry>,
        localNotes: List<NoteMeta>
    ): String {
        val repoState = localStore.readRepoState(notebookId)
        val hasLegacySubdirs = hasLegacyRemoteSubdirs(dirEntries)
        val resolved = when {
            manifest != null && manifest.repoLayout == RemoteRepoManifest.LAYOUT_FLAT -> RemoteRepoManifest.LAYOUT_FLAT
            manifest != null && (manifest.notes.any { it.remoteFolderName.isNotBlank() } || hasLegacySubdirs) -> RemoteRepoManifest.LAYOUT_NESTED
            repoState.repoLayout == RemoteRepoManifest.LAYOUT_FLAT -> RemoteRepoManifest.LAYOUT_FLAT
            repoState.repoLayout == RemoteRepoManifest.LAYOUT_NESTED -> RemoteRepoManifest.LAYOUT_NESTED
            localNotes.any { !it.remoteFolderName.isNullOrBlank() || (!it.lastSyncedRemotePath.isNullOrBlank() && !isFlatRemotePath(it.lastSyncedRemotePath)) } -> RemoteRepoManifest.LAYOUT_NESTED
            localNotes.any { isFlatRemotePath(it.lastSyncedRemotePath) } -> RemoteRepoManifest.LAYOUT_FLAT
            hasLegacySubdirs -> RemoteRepoManifest.LAYOUT_NESTED
            else -> RemoteRepoManifest.LAYOUT_FLAT
        }
        if (repoState.repoLayout != resolved) {
            localStore.updateRepoLayout(notebookId, resolved)
        }
        return resolved
    }

    private fun resolveOrAllocateFlatMdFileName(
        note: NoteMeta,
        siblingNotes: List<NoteMeta>,
        manifest: RemoteRepoManifest?
    ): String {
        val safeTitle = ExportHelper.sanitizeFileName(note.title.ifBlank { "未命名笔记" })
        val existingFile = note.lastSyncedRemotePath?.takeIf { isFlatRemotePath(it) }?.substringAfterLast('/')
        if (existingFile != null) {
            val stem = existingFile.removeSuffix(".md").removeSuffix(".markdown")
            if (stem == safeTitle || stem.startsWith("${safeTitle}_")) {
                return existingFile
            }
        }

        val takenNames = mutableSetOf<String>()
        for (sib in siblingNotes) {
            if (sib.id == note.id) continue
            val sibName = sib.lastSyncedRemotePath?.takeIf { isFlatRemotePath(it) }?.substringAfterLast('/')
                ?: "${ExportHelper.sanitizeFileName(sib.title.ifBlank { "未命名笔记" })}.md"
            takenNames.add(sibName.lowercase())
        }
        manifest?.notes?.forEach { entry ->
            if (entry.noteId != note.id && entry.remoteFolderName.isBlank() && entry.mdFileName.isNotBlank()) {
                takenNames.add(entry.mdFileName.lowercase())
            }
        }

        val baseCandidate = "$safeTitle.md"
        if (baseCandidate.lowercase() !in takenNames) return baseCandidate

        val shortId = note.id.take(4).ifBlank { "0000" }
        val idCandidate = "${safeTitle}_$shortId.md"
        if (idCandidate.lowercase() !in takenNames) return idCandidate

        var idx = 2
        while ("${safeTitle}_${shortId}_$idx.md".lowercase() in takenNames) {
            idx++
        }
        return "${safeTitle}_${shortId}_$idx.md"
    }

    private fun resolveOrAllocateNoteFolderName(
        note: NoteMeta,
        siblingNotes: List<NoteMeta>,
        manifest: RemoteRepoManifest?
    ): String {
        val safeTitle = ExportHelper.sanitizeFileName(note.title.ifBlank { "未命名笔记" })
        val existingFolder = note.remoteFolderName?.takeIf { it.isNotBlank() }
        if (existingFolder != null && (existingFolder == safeTitle || existingFolder.startsWith("${safeTitle}_"))) {
            return existingFolder
        }

        val shortId = note.id.take(4).ifBlank { "0000" }
        val takenBySibling = siblingNotes.any {
            it.id != note.id && (it.remoteFolderName ?: ExportHelper.sanitizeFileName(it.title)) == safeTitle
        }
        val takenByManifest = manifest?.notes?.any {
            it.noteId != note.id && it.remoteFolderName == safeTitle
        } == true

        return if (takenBySibling || takenByManifest) "${safeTitle}_$shortId" else safeTitle
    }

    private fun isRemoteChanged(note: NoteMeta, stat: RemoteStatResult.Found): Boolean {
        if (!note.lastSyncedEtag.isNullOrBlank() && !stat.etag.isNullOrBlank()) {
            return note.lastSyncedEtag != stat.etag
        }
        if (note.lastSyncedEtag.isNullOrBlank() && !stat.etag.isNullOrBlank()) {
            return true
        }
        if (!note.lastSyncedLastModified.isNullOrBlank() && !stat.lastModified.isNullOrBlank()) {
            if (note.lastSyncedLastModified != stat.lastModified) return true
            if (note.lastSyncedContentLength != null && stat.contentLength != null && note.lastSyncedContentLength != stat.contentLength) {
                return true
            }
            return false
        }
        // Neither comparable ETag nor Last-Modified is available: conservatively download and compare real content
        return true
    }

    private fun computeLocalCoverMeta(notebook: Notebook): Pair<String?, String?> {
        val coverFile = notebook.coverImageUri?.let { File(it) }?.takeIf { it.exists() && it.isFile }
            ?: return null to null
        val bytes = try { coverFile.readBytes() } catch (_: Exception) { return null to null }
        val sha256 = computeSha256Hex(bytes)
        val ext = extractExt(coverFile.name).ifBlank { ".jpg" }
        val relPath = "$COVER_DIR_NAME/${sha256.take(24)}$ext"
        return relPath to sha256
    }

    private suspend fun syncNotebookCoverAndMetaLocked(
        config: WebDavConfig,
        remoteNbDir: String,
        notebook: Notebook,
        remoteManifest: RemoteRepoManifest?
    ) {
        val (_, localCoverSha) = computeLocalCoverMeta(notebook)
        val remoteMetaNewer = remoteManifest != null &&
            remoteManifest.notebookMetaUpdatedAt > notebook.updatedAt &&
            remoteManifest.notebookMetaUpdatedAt > 0L
        val localMissingCoverRemoteHas = remoteManifest != null &&
            localCoverSha == null &&
            !remoteManifest.coverImageRelPath.isNullOrBlank() &&
            remoteManifest.notebookMetaUpdatedAt > 0L

        if (remoteMetaNewer || localMissingCoverRemoteHas) {
            val manifest = remoteManifest ?: return
            var nextCoverUri: String? = null
            if (!manifest.coverImageRelPath.isNullOrBlank()) {
                val cleanRel = manifest.coverImageRelPath.trimStart('/')
                val fileName = cleanRel.substringAfterLast('/')
                val hashPrefix = (manifest.coverImageSha256 ?: fileName.substringBefore('.')).take(24).lowercase()
                val cached = if (hashPrefix.length >= 16) localStore.findLocalMediaByHash(hashPrefix) else null
                nextCoverUri = if (cached != null && localCoverSha == manifest.coverImageSha256) {
                    notebook.coverImageUri
                } else if (cached != null) {
                    val bytes = try { File(cached).readBytes() } catch (_: Exception) { null }
                    if (bytes != null) stateHolder.repository.saveCoverBytes(bytes, fileName) else null
                } else {
                    val bytes = transport.getBytes(config, "$remoteNbDir/$cleanRel").getOrNull()
                    if (bytes != null) {
                        val saved = stateHolder.repository.saveCoverBytes(bytes, fileName)
                        if (saved != null) {
                            localStore.registerLocalMediaHash(computeSha256Hex(bytes), saved)
                        }
                        saved
                    } else {
                        notebook.coverImageUri
                    }
                }
            }
            stateHolder.updateNotebookAppearanceFromSync(
                notebookId = notebook.id,
                subtitle = manifest.subtitle,
                themeColor = manifest.themeColor ?: notebook.themeColor,
                coverPattern = manifest.coverPattern?.let { CoverPattern.fromName(it) } ?: notebook.coverPattern,
                coverImageUri = nextCoverUri,
                updatedAt = manifest.notebookMetaUpdatedAt
            )
            return
        }

        // Upload local cover image if present and missing or changed on remote
        val coverFile = notebook.coverImageUri?.let { File(it) }?.takeIf { it.exists() && it.isFile } ?: return
        val bytes = try { coverFile.readBytes() } catch (_: Exception) { return }
        val sha256 = computeSha256Hex(bytes)
        localStore.registerLocalMediaHash(sha256, coverFile.absolutePath)
        val ext = extractExt(coverFile.name).ifBlank { ".jpg" }
        val relPath = "$COVER_DIR_NAME/${sha256.take(24)}$ext"
        val remoteCoverPath = "$remoteNbDir/$relPath"
        val needsUpload = remoteManifest?.coverImageSha256 != sha256 ||
            transport.stat(config, remoteCoverPath) !is RemoteStatResult.Found
        if (needsUpload) {
            val dirRes = transport.ensureDirectory(config, "$remoteNbDir/$COVER_DIR_NAME")
            if (dirRes.success) {
                transport.putBytes(config, remoteCoverPath, bytes, guessMimeType(ext))
            }
        }
    }

    private fun isManifestOutOfDate(
        remoteManifest: RemoteRepoManifest?,
        notebook: Notebook,
        repoDirName: String,
        localNotes: List<NoteMeta>,
        localCoverSha256: String? = computeLocalCoverMeta(notebook).second,
        repoLayout: String = RemoteRepoManifest.LAYOUT_NESTED
    ): Boolean {
        if (remoteManifest == null) return true
        if (remoteManifest.notebookId != notebook.id ||
            remoteManifest.notebookName != notebook.name ||
            remoteManifest.remoteRepoDirName != repoDirName ||
            remoteManifest.repoLayout != repoLayout ||
            remoteManifest.subtitle != notebook.subtitle ||
            remoteManifest.themeColor != notebook.themeColor ||
            remoteManifest.coverPattern != notebook.coverPattern.name ||
            remoteManifest.coverImageSha256 != localCoverSha256
        ) {
            return true
        }
        val tagMap = stateHolder.uiState.value.globalTags.associateBy { it.id }
        val remoteById = remoteManifest.notes.associateBy { it.noteId }
        for (n in localNotes) {
            if (n.lastSyncedRemotePath.isNullOrBlank() && n.remoteFolderName.isNullOrBlank()) continue
            val folderName = n.remoteFolderName.orEmpty()
            val expectedMdFile = n.lastSyncedRemotePath?.substringAfterLast('/')
                ?: "${ExportHelper.sanitizeFileName(n.title.ifBlank { "未命名笔记" })}.md"
            val r = remoteById[n.id] ?: return true
            val tagSnaps = n.tagIds.mapNotNull { tid ->
                tagMap[tid]?.let { RemoteTagSnapshot(it.name, it.colorArgb) }
            }
            if (r.remoteFolderName != folderName ||
                r.mdFileName != expectedMdFile ||
                r.title != n.title ||
                r.isPinned != n.isPinned ||
                r.tags != tagSnaps ||
                r.contentHash != n.lastSyncedHash
            ) {
                return true
            }
        }
        return false
    }

    private suspend fun fetchRemoteManifest(config: WebDavConfig, remoteNbDir: String): RemoteRepoManifest? {
        val bytes = transport.getBytes(config, "$remoteNbDir/$MANIFEST_FILE_NAME").getOrNull() ?: return null
        return RemoteRepoManifest.fromJson(bytes.toString(Charsets.UTF_8))
    }

    private suspend fun writeMergedManifest(
        config: WebDavConfig,
        remoteNbDir: String,
        notebook: Notebook,
        repoDirName: String,
        localNotes: List<NoteMeta>,
        deletedNoteIds: Set<String>,
        coverRelPath: String? = computeLocalCoverMeta(notebook).first,
        coverSha256: String? = computeLocalCoverMeta(notebook).second,
        repoLayout: String = localStore.readRepoState(notebook.id).repoLayout ?: RemoteRepoManifest.LAYOUT_NESTED
    ) {
        val remoteManifest = fetchRemoteManifest(config, remoteNbDir)
        val tagMap = stateHolder.uiState.value.globalTags.associateBy { it.id }

        val entriesById = linkedMapOf<String, RemoteRepoNoteEntry>()
        remoteManifest?.notes?.forEach { entry ->
            if (entry.noteId !in deletedNoteIds) {
                entriesById[entry.noteId] = entry
            }
        }

        for (n in localNotes) {
            if (n.id in deletedNoteIds) continue
            if (n.lastSyncedRemotePath.isNullOrBlank() && n.remoteFolderName.isNullOrBlank()) continue
            val folderName = if (repoLayout == RemoteRepoManifest.LAYOUT_FLAT) "" else n.remoteFolderName.orEmpty()
            val mdFileName = n.lastSyncedRemotePath?.substringAfterLast('/')
                ?: "${ExportHelper.sanitizeFileName(n.title.ifBlank { "未命名笔记" })}.md"
            val tagSnaps = n.tagIds.mapNotNull { tid ->
                tagMap[tid]?.let { RemoteTagSnapshot(it.name, it.colorArgb) }
            }
            entriesById[n.id] = RemoteRepoNoteEntry(
                noteId = n.id,
                remoteFolderName = folderName,
                mdFileName = mdFileName,
                title = n.title,
                tags = tagSnaps,
                isPinned = n.isPinned,
                contentHash = n.lastSyncedHash,
                updatedAt = n.updatedAt
            )
        }

        val newManifest = RemoteRepoManifest(
            schemaVersion = 1,
            notebookId = notebook.id,
            notebookName = notebook.name,
            remoteRepoDirName = repoDirName,
            updatedAt = System.currentTimeMillis(),
            subtitle = notebook.subtitle,
            themeColor = notebook.themeColor,
            coverPattern = notebook.coverPattern.name,
            coverImageRelPath = coverRelPath,
            coverImageSha256 = coverSha256,
            notebookMetaUpdatedAt = notebook.updatedAt,
            repoLayout = repoLayout,
            notes = entriesById.values.toList()
        )
        transport.putBytes(
            config = config,
            relativePath = "$remoteNbDir/$MANIFEST_FILE_NAME",
            bytes = newManifest.toJson().toByteArray(Charsets.UTF_8),
            contentType = "application/json; charset=utf-8"
        )
    }

    private suspend fun hydratePortableMarkdownToLocal(
        config: WebDavConfig,
        remoteNoteDir: String,
        portableFullMd: String
    ): Pair<String, String> {
        val (title, body) = MistNoteRepository.splitImportedTitleAndBody(portableFullMd, "未命名笔记")
        val resolvedMap = linkedMapOf<String, String>()

        for (match in LINK_REGEX.findAll(body)) {
            val rawInside = match.groupValues[3].trim()
            val titleMatch = TITLE_SUFFIX_REGEX.matchEntire(rawInside)
            val rawPathPart = (titleMatch?.groupValues?.get(1) ?: rawInside).trim()
                .removePrefix("<").removeSuffix(">").trim()
            if (!rawPathPart.lowercase().startsWith("media/") || rawPathPart in resolvedMap) continue

            val fileName = rawPathPart.substringAfterLast('/')
            val hashPrefix = fileName.substringBefore('.').lowercase()
            val existingLocal = localStore.findLocalMediaByHash(hashPrefix)
            if (existingLocal != null) {
                resolvedMap[rawPathPart] = existingLocal
            } else {
                val assetBytes = transport.getBytes(config, "$remoteNoteDir/$rawPathPart").getOrNull()
                if (assetBytes != null) {
                    val saved = stateHolder.repository.saveMediaBytes(assetBytes, fileName)
                    if (saved != null) {
                        localStore.registerLocalMediaHash(computeSha256Hex(assetBytes), saved)
                        resolvedMap[rawPathPart] = saved
                    }
                }
            }
        }

        val rewrittenBody = LINK_REGEX.replace(body) { match ->
            val bang = match.groupValues[1]
            val alt = match.groupValues[2]
            val rawInside = match.groupValues[3].trim()
            val titleMatch = TITLE_SUFFIX_REGEX.matchEntire(rawInside)
            val rawPathPart = (titleMatch?.groupValues?.get(1) ?: rawInside).trim()
                .removePrefix("<").removeSuffix(">").trim()
            val titleSuffix = titleMatch?.groupValues?.get(2)?.let { " $it" } ?: ""
            val localPath = resolvedMap[rawPathPart]
            if (!localPath.isNullOrEmpty()) {
                "$bang[$alt]($localPath$titleSuffix)"
            } else {
                match.value
            }
        }
        return title to rewrittenBody
    }

    private fun hydrateSnapshotLocally(portableFullMd: String, fallbackTitle: String): Pair<String, String> {
        val (title, body) = MistNoteRepository.splitImportedTitleAndBody(portableFullMd, fallbackTitle)
        val rewrittenBody = LINK_REGEX.replace(body) { match ->
            val bang = match.groupValues[1]
            val alt = match.groupValues[2]
            val rawInside = match.groupValues[3].trim()
            val titleMatch = TITLE_SUFFIX_REGEX.matchEntire(rawInside)
            val rawPathPart = (titleMatch?.groupValues?.get(1) ?: rawInside).trim()
                .removePrefix("<").removeSuffix(">").trim()
            val titleSuffix = titleMatch?.groupValues?.get(2)?.let { " $it" } ?: ""
            if (!rawPathPart.lowercase().startsWith("media/")) return@replace match.value

            val hashPrefix = rawPathPart.substringAfterLast('/').substringBefore('.').lowercase()
            val existingLocal = localStore.findLocalMediaByHash(hashPrefix)
            if (existingLocal != null) {
                "$bang[$alt]($existingLocal$titleSuffix)"
            } else {
                match.value
            }
        }
        return title to rewrittenBody
    }

    private suspend fun prefetchRemoteMediaBestEffort(
        config: WebDavConfig,
        remoteNoteDir: String,
        portableFullMd: String
    ) {
        for (m in LINK_REGEX.findAll(portableFullMd)) {
            val rawInside = m.groupValues[3].trim()
            val titleMatch = TITLE_SUFFIX_REGEX.matchEntire(rawInside)
            val rawPathPart = (titleMatch?.groupValues?.get(1) ?: rawInside).trim()
                .removePrefix("<").removeSuffix(">").trim()
            if (!rawPathPart.lowercase().startsWith("media/")) continue
            val fileName = rawPathPart.substringAfterLast('/')
            val hashPrefix = fileName.substringBefore('.').lowercase()
            if (localStore.findLocalMediaByHash(hashPrefix) != null) continue
            val bytes = transport.getBytes(config, "$remoteNoteDir/$rawPathPart").getOrNull() ?: continue
            val saved = stateHolder.repository.saveMediaBytes(bytes, fileName) ?: continue
            localStore.registerLocalMediaHash(computeSha256Hex(bytes), saved)
        }
    }

    private fun resolveTagIdsFromManifest(tagSnapshots: List<RemoteTagSnapshot>): List<String> {
        if (tagSnapshots.isEmpty()) return emptyList()
        return tagSnapshots.mapNotNull { snap ->
            stateHolder.createOrGetGlobalTag(snap.name, snap.colorArgb)?.id
        }
    }
}
