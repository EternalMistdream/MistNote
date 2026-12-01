package com.mistdream.mistnote.data.webdav

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.mistdream.mistnote.data.EffectiveSyncResolution
import com.mistdream.mistnote.data.ExportHelper
import com.mistdream.mistnote.data.MistNoteRepository
import com.mistdream.mistnote.data.NoteDocument
import com.mistdream.mistnote.data.NoteMeta
import com.mistdream.mistnote.data.NoteSyncUiState
import com.mistdream.mistnote.data.Notebook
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
import java.security.MessageDigest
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
    val skippedOversizeCount: Int
)

data class NoteSyncResult(
    val success: Boolean,
    val skippedUnchanged: Boolean = false,
    val movedRemotely: Boolean = false,
    val cloudMissingDetected: Boolean = false,
    val skippedOversizeAttachments: Int = 0,
    val message: String
)

class WebDavSyncManager(
    private val context: Context?,
    private val stateHolder: WorkspaceStateHolder,
    private val transport: WebDavTransport = OkHttpWebDavTransport(),
    private val wifiChecker: () -> Boolean = { isWifiConnected(context) }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private val pendingDebounceJobs = ConcurrentHashMap<String, Job>()
    private val uploadedAttachmentsCache = ConcurrentHashMap.newKeySet<String>()

    private val _syncStates = MutableStateFlow<Map<String, NoteSyncUiState>>(emptyMap())
    val syncStates: StateFlow<Map<String, NoteSyncUiState>> = _syncStates.asStateFlow()

    companion object {
        const val ROOT_DIR = "MistNote"
        const val DEFAULT_DEBOUNCE_MS = 18_000L

        /**
         * Core Hierarchical Inheritance Rule:
         * 1. If the parent Notebook has an active (enabled) WebDAV config -> forcibly overrides child notes.
         *    Child note's own `webDavConfigId` MUST remain preserved in DB.
         * 2. Otherwise (Notebook has no sync or its config was removed/disabled) -> falls back to the Note's own `webDavConfigId`.
         */
        fun resolveEffectiveSync(
            note: NoteMeta,
            notebooks: List<Notebook>,
            configs: List<WebDavConfig>
        ): EffectiveSyncResolution {
            val nb = notebooks.find { it.id == note.notebookId }
            val nbCfgId = nb?.webDavConfigId
            val nbCfg = nbCfgId?.let { id -> configs.find { it.id == id && it.enabled } }
            if (nbCfg != null) {
                return EffectiveSyncResolution(
                    effectiveConfig = nbCfg,
                    inheritedFromNotebook = true,
                    notebookConfigId = nbCfgId,
                    noteOwnConfigId = note.webDavConfigId
                )
            }
            val noteCfg = note.webDavConfigId?.let { id -> configs.find { it.id == id && it.enabled } }
            return EffectiveSyncResolution(
                effectiveConfig = noteCfg,
                inheritedFromNotebook = false,
                notebookConfigId = nbCfgId,
                noteOwnConfigId = note.webDavConfigId
            )
        }

        fun computeSha256Hex(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            val sb = StringBuilder(digest.size * 2)
            for (b in digest) {
                sb.append("%02x".format(b.toInt() and 0xFF))
            }
            return sb.toString()
        }

        /**
         * Remote directory layout:
         * `MistNote/<NotebookName>/<NoteTitle>/<NoteTitle>.md`
         * `MistNote/<NotebookName>/<NoteTitle>/media/<sha256>.<ext>`
         */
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

        fun prepareNotePayload(
            title: String,
            bodyMarkdown: String,
            maxAttachmentSizeMb: Int
        ): PreparedWebDavNotePayload {
            val cleanTitle = title.trim().ifBlank { "未命名笔记" }
            val maxBytes = if (maxAttachmentSizeMb > 0) maxAttachmentSizeMb.toLong() * 1024L * 1024L else Long.MAX_VALUE
            val linkRegex = Regex("""(!?)\[([^]]*)]\(([^)\r\n]+)\)""")
            val attachmentsByHash = linkedMapOf<String, WebDavAttachmentRef>()
            var skippedOversize = 0

            val rewrittenBody = linkRegex.replace(bodyMarkdown) { match ->
                val bang = match.groupValues[1]
                val altOrLabel = match.groupValues[2]
                val rawInside = match.groupValues[3].trim()

                val titleMatch = Regex("""^(.+?)\s+(["'].*["'])$""").matchEntire(rawInside)
                val rawPathPart = (titleMatch?.groupValues?.get(1) ?: rawInside).trim()
                val titleSuffix = titleMatch?.groupValues?.get(2)?.let { " $it" } ?: ""
                val unwrappedPath = if (rawPathPart.startsWith("<") && rawPathPart.endsWith(">") && rawPathPart.length >= 2) {
                    rawPathPart.substring(1, rawPathPart.length - 1).trim()
                } else {
                    rawPathPart
                }

                val lower = unwrappedPath.lowercase()
                val isRemoteOrSpecial = lower.startsWith("http://") ||
                    lower.startsWith("https://") ||
                    lower.startsWith("mailto:") ||
                    lower.startsWith("tel:") ||
                    lower.startsWith("data:") ||
                    lower.startsWith("content://") ||
                    lower.startsWith("#") ||
                    lower.startsWith("media/")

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
                val dotIdx = candidateFile.name.lastIndexOf('.')
                val ext = if (dotIdx >= 0) candidateFile.name.substring(dotIdx).lowercase().take(10) else ""
                val relMedia = "media/${hash.take(24)}$ext"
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

            val fullMd = "# $cleanTitle\n\n$rewrittenBody"
            val hash = computeSha256Hex(fullMd.toByteArray(Charsets.UTF_8))
            return PreparedWebDavNotePayload(
                fullMarkdown = fullMd,
                contentSha256 = hash,
                attachmentsToUpload = attachmentsByHash.values.toList(),
                skippedOversizeCount = skippedOversize
            )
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
            return NoteSyncUiState(SyncStatusKind.FAILED, "云端上不存在（点击可重新上传同步）", note.lastSyncedAt ?: System.currentTimeMillis())
        }
        val live = _syncStates.value[note.id]
        if (live != null && live.status != SyncStatusKind.NONE) return live
        val resolved = resolveEffectiveSync(note, notebooks, configs)
        if (resolved.effectiveConfig == null) return NoteSyncUiState(SyncStatusKind.NONE)
        return if (note.lastSyncedConfigId == resolved.effectiveConfig.id && note.lastSyncedAt != null) {
            NoteSyncUiState(SyncStatusKind.SYNCED, "已同步至 ${resolved.effectiveConfig.name}", note.lastSyncedAt)
        } else {
            NoteSyncUiState(SyncStatusKind.UNSYNCED, "待同步至 ${resolved.effectiveConfig.name}")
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
     * Schedules a debounced automatic upload (18s default) if the note currently has an effective WebDAV config.
     */
    fun scheduleDebouncedAutoSync(noteId: String, delayMs: Long = DEFAULT_DEBOUNCE_MS) {
        val state = stateHolder.uiState.value
        val note = state.notes.find { it.id == noteId } ?: return
        val resolved = resolveEffectiveSync(note, state.notebooks, state.webDavConfigs)
        if (resolved.effectiveConfig == null) return

        pendingDebounceJobs.remove(noteId)?.cancel()
        setNoteState(noteId, SyncStatusKind.UNSYNCED, "等待自动同步…")
        pendingDebounceJobs[noteId] = scope.launch {
            delay(delayMs)
            pendingDebounceJobs.remove(noteId)
            syncNoteNow(noteId = noteId, isManual = false)
        }
    }

    /**
     * Schedules a debounced automatic upload (18s default) for live edits without mutating local discard baseline.
     */
    fun scheduleDebouncedDraftSync(
        noteId: String,
        draftTitle: String,
        draftBodyMarkdown: String,
        delayMs: Long = DEFAULT_DEBOUNCE_MS
    ) {
        val state = stateHolder.uiState.value
        val note = state.notes.find { it.id == noteId } ?: return
        val resolved = resolveEffectiveSync(note, state.notebooks, state.webDavConfigs)
        if (resolved.effectiveConfig == null) return

        pendingDebounceJobs.remove(noteId)?.cancel()
        setNoteState(noteId, SyncStatusKind.UNSYNCED, "等待自动同步…")
        pendingDebounceJobs[noteId] = scope.launch {
            delay(delayMs)
            pendingDebounceJobs.remove(noteId)
            syncNoteNow(
                noteId = noteId,
                isManual = false,
                overrideTitle = draftTitle,
                overrideBodyMarkdown = draftBodyMarkdown
            )
        }
    }

    /**
     * Immediately triggers auto-sync for a note (e.g., on exiting the editor or moving notebook).
     */
    fun triggerAutoSyncImmediately(noteId: String) {
        val state = stateHolder.uiState.value
        val note = state.notes.find { it.id == noteId } ?: return
        val resolved = resolveEffectiveSync(note, state.notebooks, state.webDavConfigs)
        if (resolved.effectiveConfig == null) return

        pendingDebounceJobs.remove(noteId)?.cancel()
        scope.launch {
            syncNoteNow(noteId = noteId, isManual = false)
        }
    }

    /**
     * Flushes all queued debounced sync jobs immediately (called when Activity enters background).
     */
    fun flushPendingAutoSyncs() {
        val queuedIds = pendingDebounceJobs.keys.toList()
        queuedIds.forEach { noteId ->
            pendingDebounceJobs.remove(noteId)?.cancel()
            scope.launch {
                syncNoteNow(noteId = noteId, isManual = false)
            }
        }
    }

    /**
     * Checks previously synced notes against the cloud in the background to detect disappeared cloud files
     * (or clear the `云端上不存在` tag if a missing file has been restored on cloud).
     */
    fun checkCloudSnapshotsAsync() {
        scope.launch {
            val state = stateHolder.uiState.value
            if (state.webDavConfigs.none { it.enabled }) return@launch
            if (state.webDavSettings.wifiOnly && !wifiChecker()) return@launch
            for (n in state.notes) {
                val resolved = resolveEffectiveSync(n, state.notebooks, state.webDavConfigs)
                val cfg = resolved.effectiveConfig ?: continue
                if (n.lastSyncedConfigId == cfg.id && !n.lastSyncedRemotePath.isNullOrBlank() && !n.lastSyncedHash.isNullOrBlank()) {
                    syncNoteNow(noteId = n.id, isManual = false)
                }
            }
        }
    }

    suspend fun syncNoteNow(
        noteId: String,
        overrideConfigId: String? = null,
        setAsNoteDefault: Boolean = false,
        isManual: Boolean = true,
        overrideTitle: String? = null,
        overrideBodyMarkdown: String? = null
    ): NoteSyncResult {
        if (setAsNoteDefault && !overrideConfigId.isNullOrBlank()) {
            stateHolder.updateNoteWebDavConfig(noteId, overrideConfigId)
        }

        return syncMutex.withLock {
            val state = stateHolder.uiState.value
            val note = state.notes.find { it.id == noteId }
                ?: return@withLock NoteSyncResult(false, message = "未找到目标笔记")

            val resolved = resolveEffectiveSync(note, state.notebooks, state.webDavConfigs)
            val targetConfig = if (!overrideConfigId.isNullOrBlank()) {
                state.webDavConfigs.find { it.id == overrideConfigId && it.enabled }
            } else {
                resolved.effectiveConfig
            }

            if (targetConfig == null) {
                return@withLock NoteSyncResult(false, message = "未配置或未启用 WebDAV 目标账号")
            }

            if (state.webDavSettings.wifiOnly && !wifiChecker()) {
                val msg = "已开启仅 Wi-Fi 同步，当前非 Wi-Fi 网络"
                setNoteState(noteId, SyncStatusKind.FAILED, msg)
                return@withLock NoteSyncResult(false, message = msg)
            }

            setNoteState(noteId, SyncStatusKind.SYNCING, "正在同步至 ${targetConfig.name}…")

            val notebook = state.notebooks.find { it.id == note.notebookId }
            val nbName = notebook?.name ?: "默认分册"
            val effectiveTitle = overrideTitle ?: note.title
            val remoteNbDir = buildRemoteNotebookDir(nbName)
            val remoteNoteDir = buildRemoteNoteDir(nbName, effectiveTitle)
            val targetRemotePath = buildRemoteNotePath(nbName, effectiveTitle)

            val bodyMarkdown = overrideBodyMarkdown ?: stateHolder.repository.readNoteMarkdown(note)
            val prepared = prepareNotePayload(
                title = effectiveTitle,
                bodyMarkdown = bodyMarkdown,
                maxAttachmentSizeMb = state.webDavSettings.maxAttachmentSizeMb
            )

            val sameAccount = note.lastSyncedConfigId == targetConfig.id
            val prevRemotePath = note.lastSyncedRemotePath
            val hasPreviousSnapshot = sameAccount && !prevRemotePath.isNullOrBlank() && !note.lastSyncedHash.isNullOrBlank()
            val localHashUnchanged = hasPreviousSnapshot && note.lastSyncedHash == prepared.contentSha256

            // Snapshot integrity check:
            // If file existed in the last sync snapshot, disappeared from cloud, AND local content is unchanged:
            // mark red "云端上不存在" tag and float to #1 instead of silently overwriting/deleting!
            // (If user explicitly triggers manual re-sync while already tagged, proceed to re-upload and clear tag.)
            var prevExistsOnCloud: Boolean? = null
            if (hasPreviousSnapshot) {
                prevExistsOnCloud = transport.exists(targetConfig, prevRemotePath!!)
                val forceReuploadByUser = isManual && note.cloudMissingOnLastSync
                if (!prevExistsOnCloud && localHashUnchanged && prevRemotePath == targetRemotePath && !forceReuploadByUser) {
                    stateHolder.markNoteCloudMissing(noteId, true)
                    val msg = "云端上不存在：上次同步文件在云端已消失，已置顶标记"
                    setNoteState(noteId, SyncStatusKind.FAILED, msg)
                    return@withLock NoteSyncResult(
                        success = false,
                        cloudMissingDetected = true,
                        message = msg
                    )
                }
            }

            // 1. Ensure parent notebook folder exists
            val nbDirRes = transport.ensureDirectory(targetConfig, remoteNbDir)
            if (!nbDirRes.success) {
                setNoteState(noteId, SyncStatusKind.FAILED, nbDirRes.message)
                return@withLock NoteSyncResult(false, message = nbDirRes.message)
            }

            // 2. Rename / Notebook-move server-side MOVE optimization
            var movedRemotely = false
            if (sameAccount && !prevRemotePath.isNullOrBlank() && prevRemotePath != targetRemotePath && prevExistsOnCloud != false) {
                val prevSegments = prevRemotePath.trim('/').split('/')
                val prevNoteDir = prevRemotePath.substringBeforeLast('/')
                val prevFileName = prevRemotePath.substringAfterLast('/')
                val targetFileName = targetRemotePath.substringAfterLast('/')

                if (prevSegments.size >= 4) {
                    // New per-note folder structure: MOVE the entire note folder (markdown + media/) in one call!
                    val dirMoveRes = if (prevNoteDir != remoteNoteDir) {
                        transport.move(targetConfig, prevNoteDir, remoteNoteDir)
                    } else {
                        WebDavOpResult(true, 200, "Same dir")
                    }
                    if (dirMoveRes.success) {
                        movedRemotely = if (prevFileName != targetFileName) {
                            transport.move(targetConfig, "$remoteNoteDir/$prevFileName", targetRemotePath).success
                        } else {
                            true
                        }
                    }
                } else {
                    // Legacy flat layout (MistNote/<nb>/<title>.md) -> migrate into per-note folder
                    val noteDirReady = transport.ensureDirectory(targetConfig, remoteNoteDir)
                    if (noteDirReady.success) {
                        movedRemotely = transport.move(targetConfig, prevRemotePath, targetRemotePath).success
                    }
                }
            }

            // Ensure per-note folder (`MistNote/<Notebook>/<NoteTitle>/`) exists
            val noteDirRes = transport.ensureDirectory(targetConfig, remoteNoteDir)
            if (!noteDirRes.success) {
                setNoteState(noteId, SyncStatusKind.FAILED, noteDirRes.message)
                return@withLock NoteSyncResult(false, message = noteDirRes.message)
            }

            // 3. Content Hash incremental skip check (only when file is confirmed present on cloud!)
            val fileConfirmedOnCloud = (prevExistsOnCloud == true && prevRemotePath == targetRemotePath) || movedRemotely
            val contentUnchangedOnCloud = localHashUnchanged && fileConfirmedOnCloud

            if (contentUnchangedOnCloud && prepared.attachmentsToUpload.isEmpty()) {
                val now = System.currentTimeMillis()
                stateHolder.updateNoteSyncMetadata(
                    noteId = noteId,
                    configId = targetConfig.id,
                    contentHash = prepared.contentSha256,
                    etag = note.lastSyncedEtag,
                    remotePath = targetRemotePath,
                    syncedAt = now,
                    cloudMissing = false
                )
                val msg = if (movedRemotely) "已通过云端 MOVE 迁移笔记目录（零重传）" else "内容无变化，已同步"
                setNoteState(noteId, SyncStatusKind.SYNCED, msg)
                return@withLock NoteSyncResult(
                    success = true,
                    skippedUnchanged = !movedRemotely,
                    movedRemotely = movedRemotely,
                    skippedOversizeAttachments = prepared.skippedOversizeCount,
                    message = msg
                )
            }

            // 4. Upload deduplicated attachments into `<NoteDir>/media/<hash>.<ext>`
            if (prepared.attachmentsToUpload.isNotEmpty()) {
                val mediaRemoteDir = "$remoteNoteDir/media"
                val mediaDirRes = transport.ensureDirectory(targetConfig, mediaRemoteDir)
                if (!mediaDirRes.success) {
                    setNoteState(noteId, SyncStatusKind.FAILED, mediaDirRes.message)
                    return@withLock NoteSyncResult(false, message = mediaDirRes.message)
                }

                for (att in prepared.attachmentsToUpload) {
                    val attRemotePath = "$remoteNoteDir/${att.relativeMediaPath}"
                    val cacheKey = "${targetConfig.id}|$attRemotePath"
                    if (cacheKey in uploadedAttachmentsCache && !note.cloudMissingOnLastSync) continue
                    val alreadyExists = transport.exists(targetConfig, attRemotePath)
                    if (alreadyExists) {
                        uploadedAttachmentsCache.add(cacheKey)
                        continue
                    }
                    val bytes = try {
                        att.sourceFile.readBytes()
                    } catch (_: Exception) {
                        continue
                    }
                    val putAtt = transport.putBytes(targetConfig, attRemotePath, bytes, att.contentType)
                    if (!putAtt.success) {
                        setNoteState(noteId, SyncStatusKind.FAILED, "附件上传失败：${putAtt.message}")
                        return@withLock NoteSyncResult(false, message = "附件上传失败：${putAtt.message}")
                    }
                    uploadedAttachmentsCache.add(cacheKey)
                }
            }

            if (contentUnchangedOnCloud) {
                val now = System.currentTimeMillis()
                stateHolder.updateNoteSyncMetadata(
                    noteId = noteId,
                    configId = targetConfig.id,
                    contentHash = prepared.contentSha256,
                    etag = note.lastSyncedEtag,
                    remotePath = targetRemotePath,
                    syncedAt = now,
                    cloudMissing = false
                )
                val msg = if (movedRemotely) "已迁移云端目录并校验附件" else "内容无变化，已同步"
                setNoteState(noteId, SyncStatusKind.SYNCED, msg)
                return@withLock NoteSyncResult(
                    success = true,
                    skippedUnchanged = !movedRemotely,
                    movedRemotely = movedRemotely,
                    skippedOversizeAttachments = prepared.skippedOversizeCount,
                    message = msg
                )
            }

            // 5. Upload Markdown document into `MistNote/<Notebook>/<NoteTitle>/<NoteTitle>.md`
            val putRes = transport.putBytes(
                config = targetConfig,
                relativePath = targetRemotePath,
                bytes = prepared.fullMarkdown.toByteArray(Charsets.UTF_8),
                contentType = "text/markdown; charset=utf-8"
            )
            if (!putRes.success) {
                setNoteState(noteId, SyncStatusKind.FAILED, putRes.message)
                return@withLock NoteSyncResult(false, message = putRes.message)
            }

            val now = System.currentTimeMillis()
            stateHolder.updateNoteSyncMetadata(
                noteId = noteId,
                configId = targetConfig.id,
                contentHash = prepared.contentSha256,
                etag = putRes.etag,
                remotePath = targetRemotePath,
                syncedAt = now,
                cloudMissing = false
            )
            val skipNote = if (prepared.skippedOversizeCount > 0) "（跳过 ${prepared.skippedOversizeCount} 个超大附件）" else ""
            val doneMsg = "已同步至 ${targetConfig.name}$skipNote"
            setNoteState(noteId, SyncStatusKind.SYNCED, doneMsg)
            NoteSyncResult(
                success = true,
                skippedUnchanged = false,
                movedRemotely = movedRemotely,
                skippedOversizeAttachments = prepared.skippedOversizeCount,
                message = doneMsg
            )
        }
    }

    suspend fun syncNotebook(notebookId: String): Pair<Int, Int> {
        val state = stateHolder.uiState.value
        val nbNotes = state.notes.filter { it.notebookId == notebookId }
        var okCount = 0
        var failCount = 0
        for (n in nbNotes) {
            val resolved = resolveEffectiveSync(n, state.notebooks, state.webDavConfigs)
            if (resolved.effectiveConfig == null) continue
            val res = syncNoteNow(n.id, isManual = true)
            if (res.success) okCount++ else failCount++
        }
        return okCount to failCount
    }

    suspend fun syncAllConfiguredNotes(): Pair<Int, Int> {
        val state = stateHolder.uiState.value
        var okCount = 0
        var failCount = 0
        for (n in state.notes) {
            val resolved = resolveEffectiveSync(n, state.notebooks, state.webDavConfigs)
            if (resolved.effectiveConfig == null) continue
            val res = syncNoteNow(n.id, isManual = true)
            if (res.success) okCount++ else failCount++
        }
        return okCount to failCount
    }

    // --- WebDAV Download / Import ---

    suspend fun listRemoteDirectory(config: WebDavConfig, relativePath: String = ROOT_DIR): Result<List<WebDavRemoteEntry>> =
        transport.listDirectory(config, relativePath)

    suspend fun downloadAndImportNote(
        config: WebDavConfig,
        remoteMdPath: String,
        targetNotebookId: String
    ): Result<NoteDocument> {
        val bytesRes = transport.getBytes(config, remoteMdPath)
        val mdBytes = bytesRes.getOrElse { return Result.failure(it) }
        val rawMarkdown = mdBytes.toString(Charsets.UTF_8)
        val remoteBaseDir = remoteMdPath.substringBeforeLast('/', "")
        val fallbackTitle = remoteMdPath.substringAfterLast('/')
            .removeSuffix(".md")
            .removeSuffix(".markdown")
            .ifBlank { "WebDAV 导入笔记" }

        // Download referenced relative attachments (e.g. media/xxx.jpg) alongside the note
        val linkRegex = Regex("""(!?)\[([^]]*)]\(([^)\r\n]+)\)""")
        val savedAssetMap = linkedMapOf<String, String>()
        val matches = linkRegex.findAll(rawMarkdown).toList()
        for (m in matches) {
            val rawInside = m.groupValues[3].trim()
            val titleMatch = Regex("""^(.+?)\s+(["'].*["'])$""").matchEntire(rawInside)
            val rawPathPart = (titleMatch?.groupValues?.get(1) ?: rawInside).trim()
                .removePrefix("<").removeSuffix(">").trim()
            val lower = rawPathPart.lowercase()
            val isRemoteOrSpecial = lower.startsWith("http://") ||
                lower.startsWith("https://") ||
                lower.startsWith("mailto:") ||
                lower.startsWith("tel:") ||
                lower.startsWith("data:") ||
                lower.startsWith("content://") ||
                lower.startsWith("#") ||
                lower.startsWith("/")
            if (isRemoteOrSpecial || rawPathPart.isEmpty()) continue

            val decoded = try {
                URLDecoder.decode(rawPathPart, "UTF-8")
            } catch (_: Exception) {
                rawPathPart
            }.replace('\\', '/').removePrefix("./").trimStart('/')

            val remoteAssetPath = if (remoteBaseDir.isNotEmpty()) "$remoteBaseDir/$decoded" else decoded
            if (remoteAssetPath in savedAssetMap) continue

            val assetBytes = transport.getBytes(config, remoteAssetPath).getOrNull() ?: continue
            val localPath = stateHolder.repository.saveMediaBytes(
                bytes = assetBytes,
                preferredName = decoded.substringAfterLast('/')
            )
            if (localPath != null) {
                savedAssetMap[remoteAssetPath] = localPath
            }
        }

        val rewrittenMd = MistNoteRepository.rewriteImportedMarkdownAssetPaths(
            markdown = rawMarkdown,
            mdBaseDir = remoteBaseDir,
            savedAssetMap = savedAssetMap
        )
        val doc = stateHolder.importDownloadedNote(
            rawMarkdown = rewrittenMd,
            fallbackTitle = fallbackTitle,
            targetNotebookId = targetNotebookId
        )
        return Result.success(doc)
    }
}
