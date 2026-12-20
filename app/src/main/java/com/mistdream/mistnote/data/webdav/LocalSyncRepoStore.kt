package com.mistdream.mistnote.data.webdav

import java.io.File
import java.security.MessageDigest

/**
 * Disk-backed local VCS metadata & snapshot store under `<workspaceRoot>/.sync_repos/`:
 * - `media_hash_index.json` : global SHA-256 -> local absolute path deduplication index
 * - `<notebookId>/repo_state.json` : `remoteRepoDirName` & per-note `media_synced` hash sets
 * - `<notebookId>/pending_deletes.json` : tombstones for locally deleted notes pending remote DELETE
 * - `<notebookId>/base/<noteId>.base.md` : last converged portable BASE markdown
 * - `<notebookId>/conflict/<noteId>.remote.md` : cached remote portable markdown while conflict is pending
 * - `<notebookId>/history/<noteId>/` : up to 10 FIFO pre-sync snapshots (SHA-256 deduplicated)
 */
class LocalSyncRepoStore(private val workspaceRootDir: File) {

    private val syncReposDir = File(workspaceRootDir, ".sync_repos")
    private val mediaIndexFile = File(syncReposDir, "media_hash_index.json")

    companion object {
        const val MAX_HISTORY_SNAPSHOTS = 10

        fun computeSha256Hex(text: String): String =
            computeSha256Hex(text.toByteArray(Charsets.UTF_8))

        fun computeSha256Hex(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            val sb = StringBuilder(digest.size * 2)
            for (b in digest) {
                sb.append("%02x".format(b.toInt() and 0xFF))
            }
            return sb.toString()
        }

        fun reasonToLabel(reason: String): String = when (reason) {
            "before_pull" -> "拉取云端前备份"
            "before_auto_merge" -> "自动合并前备份"
            "before_conflict_resolve" -> "解决冲突前备份"
            "before_restore" -> "恢复快照前备份"
            "before_import_overwrite" -> "导入覆盖前备份"
            "before_import_merge" -> "导入合并前备份"
            else -> "同步前备份"
        }
    }

    private fun notebookDir(notebookId: String): File = File(syncReposDir, notebookId)
    private fun repoStateFile(notebookId: String): File = File(notebookDir(notebookId), "repo_state.json")
    private fun pendingDeletesFile(notebookId: String): File = File(notebookDir(notebookId), "pending_deletes.json")
    private fun baseFile(notebookId: String, noteId: String): File = File(notebookDir(notebookId), "base/$noteId.base.md")
    private fun conflictFile(notebookId: String, noteId: String): File = File(notebookDir(notebookId), "conflict/$noteId.remote.md")
    private fun historyDir(notebookId: String, noteId: String): File = File(notebookDir(notebookId), "history/$noteId")

    private fun writeTextAtomically(file: File, content: String) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (file.exists()) file.delete()
        if (!tmp.renameTo(file)) {
            file.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }

    // --- Global Local Media Hash Index ---

    @Synchronized
    fun findLocalMediaByHash(hashOrPrefix: String): String? {
        if (hashOrPrefix.isBlank() || !mediaIndexFile.exists()) return null
        val map = VcsJson.parseObject(mediaIndexFile.readText(Charsets.UTF_8)) ?: return null
        val direct = map[hashOrPrefix] as? String
        if (direct != null && File(direct).let { it.exists() && it.isFile }) {
            return direct
        }
        val keyPrefix = hashOrPrefix.lowercase()
        for ((k, v) in map) {
            if (k.lowercase().startsWith(keyPrefix) || keyPrefix.startsWith(k.lowercase())) {
                val path = v as? String ?: continue
                if (File(path).let { it.exists() && it.isFile }) {
                    return path
                }
            }
        }
        return null
    }

    @Synchronized
    fun registerLocalMediaHash(sha256Hex: String, absPath: String) {
        if (sha256Hex.isBlank() || absPath.isBlank()) return
        val existing = if (mediaIndexFile.exists()) {
            VcsJson.parseObject(mediaIndexFile.readText(Charsets.UTF_8))?.toMutableMap() ?: linkedMapOf()
        } else {
            linkedMapOf()
        }
        val shortKey = sha256Hex.take(24).lowercase()
        val fullKey = sha256Hex.lowercase()
        var changed = false
        if (existing[shortKey] != absPath) {
            existing[shortKey] = absPath
            changed = true
        }
        if (existing[fullKey] != absPath) {
            existing[fullKey] = absPath
            changed = true
        }
        if (changed) {
            writeTextAtomically(mediaIndexFile, VcsJson.stringify(existing))
        }
    }

    // --- Per-Notebook Repo State (`remoteRepoDirName` & `media_synced`) ---

    @Synchronized
    fun readRepoState(notebookId: String): NotebookRepoState {
        val file = repoStateFile(notebookId)
        if (!file.exists()) return NotebookRepoState()
        val root = VcsJson.parseObject(file.readText(Charsets.UTF_8)) ?: return NotebookRepoState()
        val dirName = with(VcsJson) { root.str("remoteRepoDirName") }?.takeIf { it.isNotBlank() }
        val layout = with(VcsJson) { root.str("repoLayout") }?.takeIf { it.isNotBlank() }
        val mediaObj = with(VcsJson) { root.obj("syncedMediaByNote") }.orEmpty()
        val mediaMap = linkedMapOf<String, Set<String>>()
        for ((noteId, rawList) in mediaObj) {
            val items = (rawList as? List<*>)?.mapNotNull { it as? String }?.toSet().orEmpty()
            if (items.isNotEmpty()) mediaMap[noteId] = items
        }
        return NotebookRepoState(remoteRepoDirName = dirName, repoLayout = layout, syncedMediaByNote = mediaMap)
    }

    @Synchronized
    fun writeRepoState(notebookId: String, state: NotebookRepoState) {
        val map = linkedMapOf<String, Any?>(
            "remoteRepoDirName" to state.remoteRepoDirName,
            "repoLayout" to state.repoLayout,
            "syncedMediaByNote" to state.syncedMediaByNote.mapValues { (_, set) -> set.toList().sorted() }
        )
        writeTextAtomically(repoStateFile(notebookId), VcsJson.stringify(map))
    }

    @Synchronized
    fun updateRemoteRepoDirName(notebookId: String, dirName: String?) {
        val cur = readRepoState(notebookId)
        writeRepoState(notebookId, cur.copy(remoteRepoDirName = dirName))
    }

    @Synchronized
    fun updateRepoLayout(notebookId: String, layout: String?) {
        val cur = readRepoState(notebookId)
        writeRepoState(notebookId, cur.copy(repoLayout = layout))
    }

    @Synchronized
    fun readSyncedMediaSet(notebookId: String, noteId: String): Set<String> =
        readRepoState(notebookId).syncedMediaByNote[noteId].orEmpty()

    @Synchronized
    fun markMediaSynced(notebookId: String, noteId: String, relMediaPaths: Collection<String>) {
        if (relMediaPaths.isEmpty()) return
        val cur = readRepoState(notebookId)
        val merged = cur.syncedMediaByNote[noteId].orEmpty() + relMediaPaths
        writeRepoState(
            notebookId,
            cur.copy(syncedMediaByNote = cur.syncedMediaByNote + (noteId to merged))
        )
    }

    @Synchronized
    fun clearSyncedMediaSet(notebookId: String, noteId: String) {
        val cur = readRepoState(notebookId)
        if (noteId !in cur.syncedMediaByNote) return
        writeRepoState(
            notebookId,
            cur.copy(syncedMediaByNote = cur.syncedMediaByNote - noteId)
        )
    }

    @Synchronized
    fun removeSyncedMediaFromNotebook(notebookId: String, removedRelPaths: Set<String>) {
        if (removedRelPaths.isEmpty()) return
        val cur = readRepoState(notebookId)
        if (cur.syncedMediaByNote.isEmpty()) return
        val normalizedRemoved = removedRelPaths.map { it.lowercase() }.toSet()
        var changed = false
        val updated = linkedMapOf<String, Set<String>>()
        for ((noteId, paths) in cur.syncedMediaByNote) {
            val filtered = paths.filterNot { it.lowercase() in normalizedRemoved }.toSet()
            if (filtered.size != paths.size) changed = true
            if (filtered.isNotEmpty()) updated[noteId] = filtered
        }
        if (changed) {
            writeRepoState(notebookId, cur.copy(syncedMediaByNote = updated))
        }
    }

    @Synchronized
    fun clearNotebookCaches(notebookId: String) {
        val cur = readRepoState(notebookId)
        writeRepoState(notebookId, cur.copy(syncedMediaByNote = emptyMap()))
    }

    // --- Pending Remote Deletes (Tombstones) ---

    @Synchronized
    fun readPendingDeletes(notebookId: String): List<PendingRemoteDelete> {
        val file = pendingDeletesFile(notebookId)
        if (!file.exists()) return emptyList()
        val arr = VcsJson.parseArray(file.readText(Charsets.UTF_8)) ?: return emptyList()
        return arr.mapNotNull { item ->
            @Suppress("UNCHECKED_CAST")
            val obj = item as? Map<String, Any?> ?: return@mapNotNull null
            val noteId = with(VcsJson) { obj.str("noteId") } ?: return@mapNotNull null
            val folder = with(VcsJson) { obj.str("remoteFolderName") } ?: ""
            val deletedAt = with(VcsJson) { obj.longVal("deletedAt") } ?: 0L
            val remoteRelPath = with(VcsJson) { obj.str("remoteRelPath") }?.takeIf { it.isNotBlank() }
            PendingRemoteDelete(
                noteId = noteId,
                remoteFolderName = folder,
                deletedAt = deletedAt,
                remoteRelPath = remoteRelPath
            )
        }
    }

    @Synchronized
    fun addPendingDelete(notebookId: String, entry: PendingRemoteDelete) {
        val cur = readPendingDeletes(notebookId).filterNot {
            it.noteId == entry.noteId &&
                it.remoteFolderName == entry.remoteFolderName &&
                it.remoteRelPath == entry.remoteRelPath
        }
        writePendingDeletes(notebookId, cur + entry)
    }

    @Synchronized
    fun removePendingDelete(notebookId: String, noteId: String) {
        val cur = readPendingDeletes(notebookId)
        val filtered = cur.filterNot { it.noteId == noteId }
        if (filtered.size != cur.size) {
            writePendingDeletes(notebookId, filtered)
        }
    }

    private fun writePendingDeletes(notebookId: String, entries: List<PendingRemoteDelete>) {
        val arr = entries.map { e ->
            linkedMapOf<String, Any?>(
                "noteId" to e.noteId,
                "remoteFolderName" to e.remoteFolderName,
                "deletedAt" to e.deletedAt,
                "remoteRelPath" to e.remoteRelPath
            )
        }
        writeTextAtomically(pendingDeletesFile(notebookId), VcsJson.stringify(arr))
    }

    // --- BASE Ancestor ---

    @Synchronized
    fun readBase(notebookId: String, noteId: String): String? {
        val f = baseFile(notebookId, noteId)
        return if (f.exists()) f.readText(Charsets.UTF_8) else null
    }

    @Synchronized
    fun writeBase(notebookId: String, noteId: String, portableMarkdown: String) {
        writeTextAtomically(baseFile(notebookId, noteId), MarkdownDiff3Engine.normalizeLineEndings(portableMarkdown))
    }

    @Synchronized
    fun deleteBase(notebookId: String, noteId: String) {
        val f = baseFile(notebookId, noteId)
        if (f.exists()) f.delete()
    }

    // --- Conflict Remote Cache ---

    @Synchronized
    fun readConflictRemote(notebookId: String, noteId: String): String? {
        val f = conflictFile(notebookId, noteId)
        return if (f.exists()) f.readText(Charsets.UTF_8) else null
    }

    @Synchronized
    fun writeConflictRemote(notebookId: String, noteId: String, portableMarkdown: String) {
        writeTextAtomically(conflictFile(notebookId, noteId), MarkdownDiff3Engine.normalizeLineEndings(portableMarkdown))
    }

    @Synchronized
    fun clearConflictRemote(notebookId: String, noteId: String) {
        val f = conflictFile(notebookId, noteId)
        if (f.exists()) f.delete()
    }

    // --- 10-Snapshot History (FIFO + SHA-256 Deduplicated) ---

    @Synchronized
    fun pushHistorySnapshot(
        notebookId: String,
        noteId: String,
        reason: String,
        markdown: String
    ): Boolean {
        val normalized = MarkdownDiff3Engine.normalizeLineEndings(markdown)
        val newHash = computeSha256Hex(normalized)
        val dir = historyDir(notebookId, noteId).apply { mkdirs() }
        val existingFiles = listSortedHistoryFiles(dir)
        val latest = existingFiles.firstOrNull()
        if (latest != null) {
            val latestHash = computeSha256Hex(MarkdownDiff3Engine.normalizeLineEndings(latest.readText(Charsets.UTF_8)))
            if (latestHash == newHash) {
                return false
            }
        }

        val now = System.currentTimeMillis()
        val safeReason = reason.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        var seq = 0
        var target = File(dir, "${now}_${seq}_${safeReason}.md")
        while (target.exists()) {
            seq++
            target = File(dir, "${now}_${seq}_${safeReason}.md")
        }
        writeTextAtomically(target, normalized)

        // Enforce FIFO limit of MAX_HISTORY_SNAPSHOTS (10)
        val updatedFiles = listSortedHistoryFiles(dir)
        if (updatedFiles.size > MAX_HISTORY_SNAPSHOTS) {
            updatedFiles.drop(MAX_HISTORY_SNAPSHOTS).forEach { old -> old.delete() }
        }
        return true
    }

    @Synchronized
    fun listHistorySnapshots(notebookId: String, noteId: String): List<SyncHistorySnapshot> {
        val dir = historyDir(notebookId, noteId)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return listSortedHistoryFiles(dir).mapNotNull { file ->
            parseHistoryFile(file)
        }
    }

    @Synchronized
    fun readHistorySnapshot(notebookId: String, noteId: String, snapshotId: String): SyncHistorySnapshot? {
        val dir = historyDir(notebookId, noteId)
        val target = File(dir, snapshotId)
        if (!target.exists() || !target.isFile) return null
        return parseHistoryFile(target)
    }

    private fun listSortedHistoryFiles(dir: File): List<File> {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".md") } ?: return emptyList()
        return files.sortedWith(
            compareByDescending<File> { parseTimestampPrefix(it.name) }
                .thenByDescending { parseSeqPrefix(it.name) }
                .thenByDescending { it.name }
        )
    }

    private fun parseTimestampPrefix(name: String): Long =
        name.substringBefore('_').toLongOrNull() ?: 0L

    private fun parseSeqPrefix(name: String): Int {
        val parts = name.removeSuffix(".md").split('_', limit = 3)
        return parts.getOrNull(1)?.toIntOrNull() ?: 0
    }

    private fun parseHistoryFile(file: File): SyncHistorySnapshot? {
        val content = try {
            file.readText(Charsets.UTF_8)
        } catch (_: Exception) {
            return null
        }
        val stem = file.name.removeSuffix(".md")
        val parts = stem.split('_', limit = 3)
        val ts = parts.getOrNull(0)?.toLongOrNull() ?: file.lastModified()
        val reason = parts.getOrNull(2) ?: "sync"
        val preview = content.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() && !it.startsWith("# ") }
            ?: content.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        return SyncHistorySnapshot(
            id = file.name,
            timestamp = ts,
            reason = reason,
            reasonLabel = reasonToLabel(reason),
            preview = preview.take(100),
            markdown = content
        )
    }

    // --- Cross-Notebook Migration & Deletion ---

    @Synchronized
    fun migrateNoteStore(fromNotebookId: String, toNotebookId: String, noteId: String) {
        if (fromNotebookId == toNotebookId) return

        val oldBase = baseFile(fromNotebookId, noteId)
        if (oldBase.exists()) {
            val newBase = baseFile(toNotebookId, noteId)
            newBase.parentFile?.mkdirs()
            oldBase.copyTo(newBase, overwrite = true)
            oldBase.delete()
        }

        val oldConflict = conflictFile(fromNotebookId, noteId)
        if (oldConflict.exists()) {
            val newConflict = conflictFile(toNotebookId, noteId)
            newConflict.parentFile?.mkdirs()
            oldConflict.copyTo(newConflict, overwrite = true)
            oldConflict.delete()
        }

        val oldHistory = historyDir(fromNotebookId, noteId)
        if (oldHistory.exists() && oldHistory.isDirectory) {
            val newHistory = historyDir(toNotebookId, noteId).apply { mkdirs() }
            oldHistory.listFiles()?.forEach { f ->
                if (f.isFile) {
                    f.copyTo(File(newHistory, f.name), overwrite = true)
                }
            }
            oldHistory.deleteRecursively()
        }

        clearSyncedMediaSet(fromNotebookId, noteId)
    }

    @Synchronized
    fun deleteNoteStore(notebookId: String, noteId: String) {
        deleteBase(notebookId, noteId)
        clearConflictRemote(notebookId, noteId)
        val hDir = historyDir(notebookId, noteId)
        if (hDir.exists()) hDir.deleteRecursively()
        clearSyncedMediaSet(notebookId, noteId)
    }
}
