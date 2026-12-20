package com.mistdream.mistnote.data

import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Reactive Single-Source-of-Truth state holder backed by StateFlow.
 * Every mutation immediately emits a new immutable WorkspaceUiState on the current frame
 * (zero restart needed!) and atomically persists changes on Dispatchers.IO.
 */
class WorkspaceStateHolder(
    val repository: MistNoteRepository
) {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _uiState = MutableStateFlow(repository.loadWorkspace())
    val uiState: StateFlow<WorkspaceUiState> = _uiState.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private fun commitAndPersist(reducer: (WorkspaceUiState) -> WorkspaceUiState): WorkspaceUiState {
        var nextState = _uiState.value
        _uiState.update { current ->
            nextState = reducer(current)
            nextState
        }
        _isSaving.value = true
        val snapshotToWrite = nextState
        ioScope.launch {
            try {
                repository.saveWorkspace(snapshotToWrite)
            } finally {
                _isSaving.value = false
            }
        }
        return nextState
    }

    fun upsertNotebook(notebook: Notebook) {
        val stamped = notebook.copy(updatedAt = System.currentTimeMillis())
        commitAndPersist { cur ->
            val exists = cur.notebooks.any { it.id == stamped.id }
            val updatedList = if (exists) {
                cur.notebooks.map {
                    if (it.id == stamped.id) {
                        stamped.copy(
                            sortOrder = it.sortOrder,
                            webDavConfigId = it.webDavConfigId,
                            remoteRepoDirName = it.remoteRepoDirName
                        )
                    } else {
                        it
                    }
                }
            } else {
                val sortedExisting = cur.notebooks.sortedBy { it.sortOrder }
                val insertIdx = if (stamped.isPinned) {
                    0
                } else {
                    sortedExisting.indexOfLast { it.isPinned }.let { if (it >= 0) it + 1 else 0 }
                }
                val mutable = sortedExisting.toMutableList()
                mutable.add(insertIdx, stamped)
                mutable.mapIndexed { idx, nb -> nb.copy(sortOrder = idx) }
            }
            cur.copy(notebooks = updatedList)
        }
    }

    fun reorderNotebooks(orderedIds: List<String>) {
        commitAndPersist { cur ->
            val byId = cur.notebooks.associateBy { it.id }
            val ordered = orderedIds.mapNotNull { byId[it] }
            val remaining = cur.notebooks.filterNot { it.id in orderedIds }
            val renumbered = (ordered + remaining).mapIndexed { idx, nb -> nb.copy(sortOrder = idx) }
            cur.copy(notebooks = renumbered)
        }
    }

    fun deleteNotebook(targetNotebookId: String) {
        val current = _uiState.value
        if (current.notebooks.size <= 1) return
        val fallbackNb = current.notebooks.first { it.id != targetNotebookId }

        val relocatedNotes = current.notes.map { n ->
            if (n.notebookId == targetNotebookId) {
                repository.moveNoteFile(n, fallbackNb.id)
            } else {
                n
            }
        }
        commitAndPersist { cur ->
            cur.copy(
                notebooks = cur.notebooks.filterNot { it.id == targetNotebookId },
                notes = relocatedNotes
            )
        }
    }

    fun createNewNote(targetNotebookId: String): NoteDocument {
        val noteId = UUID.randomUUID().toString()
        val createdMeta = repository.writeNoteMarkdown(
            notebookId = targetNotebookId,
            noteId = noteId,
            title = "未命名笔记",
            bodyMarkdown = "",
            tagIds = emptyList()
        )
        commitAndPersist { cur ->
            cur.copy(
                notes = listOf(createdMeta) + cur.notes,
                notebooks = cur.notebooks.map {
                    if (it.id == targetNotebookId) it.copy(updatedAt = System.currentTimeMillis()) else it
                }
            )
        }
        return NoteDocument(meta = createdMeta.copy(title = ""), markdownBody = "")
    }

    fun saveNoteSnapshot(noteId: String, snapshot: NoteSnapshot): NoteMeta {
        val cur = _uiState.value
        val existing = cur.notes.find { it.id == noteId }
        if (existing != null && existing.notebookId != snapshot.notebookId) {
            repository.moveNoteFile(existing, snapshot.notebookId)
        }
        val savedMeta = repository.writeNoteMarkdown(
            notebookId = snapshot.notebookId,
            noteId = noteId,
            title = snapshot.title,
            bodyMarkdown = snapshot.markdownBody,
            tagIds = snapshot.tagIds,
            existingMeta = existing
        )
        commitAndPersist { state ->
            val hasNote = state.notes.any { it.id == savedMeta.id }
            val updatedNotes = if (hasNote) {
                state.notes.map { if (it.id == savedMeta.id) savedMeta else it }
            } else {
                listOf(savedMeta) + state.notes
            }
            val updatedNbs = state.notebooks.map {
                if (it.id == snapshot.notebookId) it.copy(updatedAt = System.currentTimeMillis()) else it
            }
            val addedTagIds = existing?.let { snapshot.tagIds.filterNot { id -> id in it.tagIds } } ?: snapshot.tagIds
            state.copy(
                notes = updatedNotes,
                notebooks = updatedNbs,
                recentTagIds = mergeRecentTagIds(state.recentTagIds, addedTagIds)
            )
        }
        return savedMeta
    }

    fun updateNoteTagsImmediately(noteId: String, orderedTagIds: List<String>) {
        commitAndPersist { cur ->
            val prevIds = cur.notes.find { it.id == noteId }?.tagIds.orEmpty()
            val newlyAdded = orderedTagIds.filterNot { it in prevIds }
            cur.copy(
                notes = cur.notes.map { n ->
                    if (n.id == noteId) n.copy(tagIds = orderedTagIds, updatedAt = System.currentTimeMillis()) else n
                },
                recentTagIds = mergeRecentTagIds(cur.recentTagIds, newlyAdded)
            )
        }
    }

    fun recordTagUsed(tagId: String) {
        commitAndPersist { cur ->
            cur.copy(recentTagIds = mergeRecentTagIds(cur.recentTagIds, listOf(tagId)))
        }
    }

    fun togglePinNote(noteId: String) {
        commitAndPersist { cur ->
            cur.copy(
                notes = cur.notes.map { n ->
                    if (n.id == noteId) n.copy(isPinned = !n.isPinned) else n
                }
            )
        }
    }

    fun moveNote(noteId: String, targetNotebookId: String) {
        val existing = _uiState.value.notes.find { it.id == noteId } ?: return
        if (existing.notebookId == targetNotebookId) return
        val moved = repository.moveNoteFile(existing, targetNotebookId)
        commitAndPersist { cur ->
            cur.copy(
                notes = cur.notes.map { if (it.id == noteId) moved else it },
                notebooks = cur.notebooks.map {
                    if (it.id == targetNotebookId) it.copy(updatedAt = System.currentTimeMillis()) else it
                }
            )
        }
    }

    fun deleteNote(noteId: String) {
        val existing = _uiState.value.notes.find { it.id == noteId }
        if (existing != null) repository.deleteNoteFile(existing)
        commitAndPersist { cur ->
            cur.copy(notes = cur.notes.filterNot { it.id == noteId })
        }
    }

    suspend fun importMarkdown(uri: Uri, targetNotebookId: String): NoteDocument? {
        val imported = repository.importMarkdownUri(uri, targetNotebookId) ?: return null
        val (newMeta, body) = imported
        commitAndPersist { cur ->
            cur.copy(notes = listOf(newMeta) + cur.notes)
        }
        return NoteDocument(newMeta, body)
    }

    // --- Global Tag Library Management ---

    fun createOrGetGlobalTag(rawName: String, colorArgb: Long = 0xFF3B64B0): NoteTag? {
        val clean = rawName.trim()
        if (clean.isEmpty()) return null
        val existing = _uiState.value.globalTags.find { it.name.equals(clean, ignoreCase = true) }
        if (existing != null) {
            recordTagUsed(existing.id)
            return existing
        }

        val newTag = NoteTag(name = clean, colorArgb = colorArgb)
        commitAndPersist { cur ->
            cur.copy(
                globalTags = cur.globalTags + newTag,
                recentTagIds = mergeRecentTagIds(cur.recentTagIds, listOf(newTag.id))
            )
        }
        return newTag
    }

    fun updateGlobalTag(tagId: String, newName: String, newColorArgb: Long) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        commitAndPersist { cur ->
            cur.copy(
                globalTags = cur.globalTags.map { t ->
                    if (t.id == tagId) t.copy(name = clean, colorArgb = newColorArgb) else t
                }
            )
        }
    }

    fun deleteGlobalTag(tagId: String) {
        commitAndPersist { cur ->
            cur.copy(
                globalTags = cur.globalTags.filterNot { it.id == tagId },
                recentTagIds = cur.recentTagIds.filterNot { it == tagId },
                // Synchronously clean up association across ALL notes!
                notes = cur.notes.map { n ->
                    if (tagId in n.tagIds) n.copy(tagIds = n.tagIds.filterNot { it == tagId }) else n
                }
            )
        }
    }

    private fun mergeRecentTagIds(existing: List<String>, used: List<String>): List<String> {
        if (used.isEmpty()) return existing
        val head = used.distinct()
        return (head + existing.filterNot { it in head }).take(24)
    }

    // --- Theme & Global Background Management ---

    fun updateTheme(mode: AppThemeMode, dynamicColor: Boolean) {
        commitAndPersist { cur ->
            cur.copy(themeMode = mode, dynamicColor = dynamicColor)
        }
    }

    fun updateCustomThemeColor(colorArgb: Long?) {
        commitAndPersist { cur ->
            cur.copy(customThemeColorArgb = colorArgb)
        }
    }

    fun updateGlobalBackground(localImagePath: String?) {
        commitAndPersist { cur ->
            cur.copy(globalBackgroundUri = localImagePath)
        }
    }

    fun updateBackgroundMaskAlpha(alpha: Float) {
        commitAndPersist { cur ->
            cur.copy(backgroundMaskAlpha = alpha.coerceIn(0.30f, 0.96f))
        }
    }

    fun updateAutoContinueListOnEnter(enabled: Boolean) {
        commitAndPersist { cur ->
            cur.copy(autoContinueListOnEnter = enabled)
        }
    }

    fun recordNoteOpened(noteId: String) {
        val now = System.currentTimeMillis()
        commitAndPersist { cur ->
            cur.copy(
                notes = cur.notes.map { n ->
                    if (n.id == noteId) n.copy(lastOpenedAt = now) else n
                }
            )
        }
    }

    fun updateNoteSortOrder(order: NoteSortOrder) {
        commitAndPersist { cur ->
            cur.copy(noteSortOrder = order)
        }
    }

    fun updateSuppressStartupUpdatePrompt(suppress: Boolean) {
        commitAndPersist { cur ->
            cur.copy(suppressStartupUpdatePrompt = suppress)
        }
    }

    fun addAuthorizedImageTreeUri(uriString: String) {
        val clean = uriString.trim()
        if (clean.isEmpty()) return
        commitAndPersist { cur ->
            if (clean in cur.authorizedImageTreeUris) {
                cur
            } else {
                cur.copy(authorizedImageTreeUris = cur.authorizedImageTreeUris + clean)
            }
        }
    }

    fun removeAuthorizedImageTreeUri(uriString: String) {
        val clean = uriString.trim()
        commitAndPersist { cur ->
            cur.copy(authorizedImageTreeUris = cur.authorizedImageTreeUris.filterNot { it == clean })
        }
    }

    // --- WebDAV Account & Hierarchical Sync Configuration ---

    fun upsertWebDavConfig(config: WebDavConfig) {
        commitAndPersist { cur ->
            val exists = cur.webDavConfigs.any { it.id == config.id }
            val updated = if (exists) {
                cur.webDavConfigs.map { if (it.id == config.id) config else it }
            } else {
                cur.webDavConfigs + config
            }
            cur.copy(webDavConfigs = updated)
        }
    }

    fun deleteWebDavConfig(configId: String) {
        commitAndPersist { cur ->
            val affectedNbIds = cur.notebooks.filter { it.webDavConfigId == configId }.map { it.id }.toSet()
            cur.copy(
                webDavConfigs = cur.webDavConfigs.filterNot { it.id == configId },
                notebooks = cur.notebooks.map { nb ->
                    if (nb.webDavConfigId == configId) {
                        nb.copy(webDavConfigId = null, remoteRepoDirName = null)
                    } else {
                        nb
                    }
                },
                notes = cur.notes.map { n ->
                    if (n.lastSyncedConfigId == configId || n.notebookId in affectedNbIds) {
                        n.copy(
                            remoteFolderName = null,
                            lastSyncedConfigId = null,
                            lastSyncedHash = null,
                            lastSyncedEtag = null,
                            lastSyncedLastModified = null,
                            lastSyncedContentLength = null,
                            lastSyncedRemotePath = null,
                            lastSyncedAt = null,
                            cloudMissingOnLastSync = false,
                            hasSyncConflict = false
                        )
                    } else {
                        n
                    }
                }
            )
        }
    }

    fun updateWebDavSettings(settings: WebDavGlobalSettings) {
        commitAndPersist { cur ->
            cur.copy(
                webDavSettings = settings.copy(
                    maxAttachmentSizeMb = settings.maxAttachmentSizeMb.coerceIn(0, 500)
                )
            )
        }
    }

    fun updateNotebookWebDavConfig(notebookId: String, configId: String?) {
        commitAndPersist { cur ->
            cur.copy(
                notebooks = cur.notebooks.map { nb ->
                    if (nb.id == notebookId) {
                        if (nb.webDavConfigId != configId) {
                            nb.copy(webDavConfigId = configId, remoteRepoDirName = null)
                        } else {
                            nb
                        }
                    } else {
                        nb
                    }
                }
            )
        }
    }

    fun updateNotebookRemoteRepoDirName(notebookId: String, dirName: String?) {
        commitAndPersist { cur ->
            cur.copy(
                notebooks = cur.notebooks.map { nb ->
                    if (nb.id == notebookId) nb.copy(remoteRepoDirName = dirName) else nb
                }
            )
        }
    }

    fun updateNotebookAppearanceFromSync(
        notebookId: String,
        subtitle: String,
        themeColor: Long,
        coverPattern: CoverPattern,
        coverImageUri: String?,
        updatedAt: Long
    ) {
        commitAndPersist { cur ->
            cur.copy(
                notebooks = cur.notebooks.map { nb ->
                    if (nb.id == notebookId) {
                        nb.copy(
                            subtitle = subtitle,
                            themeColor = themeColor,
                            coverPattern = coverPattern,
                            coverImageUri = coverImageUri ?: nb.coverImageUri,
                            updatedAt = updatedAt
                        )
                    } else {
                        nb
                    }
                }
            )
        }
    }

    fun importNotebookBundle(bundle: MistNoteRepository.ImportedNotebookBundle): Notebook {
        val now = System.currentTimeMillis()
        val newNbId = UUID.randomUUID().toString()
        val newNotebook = Notebook(
            id = newNbId,
            name = bundle.name,
            subtitle = bundle.subtitle,
            themeColor = bundle.themeColor,
            coverPattern = bundle.coverPattern,
            coverImageUri = bundle.coverImageUri,
            isPinned = false,
            sortOrder = _uiState.value.notebooks.size,
            webDavConfigId = null,
            createdAt = now,
            updatedAt = now
        )
        upsertNotebook(newNotebook)

        for (noteItem in bundle.notes) {
            val resolvedTagIds = noteItem.tags.mapNotNull { t ->
                createOrGetGlobalTag(t.name, t.colorArgb)?.id
            }
            createNoteWithId(
                noteId = UUID.randomUUID().toString(),
                notebookId = newNbId,
                title = noteItem.title,
                bodyMarkdown = noteItem.bodyMarkdown,
                tagIds = resolvedTagIds,
                isPinned = noteItem.isPinned
            )
        }
        return _uiState.value.notebooks.find { it.id == newNbId } ?: newNotebook
    }

    fun updateNoteSyncMetadata(
        noteId: String,
        configId: String?,
        contentHash: String?,
        etag: String?,
        remotePath: String?,
        syncedAt: Long?,
        cloudMissing: Boolean = false,
        remoteFolderName: String? = null,
        lastModified: String? = null,
        contentLength: Long? = null,
        hasConflict: Boolean = false
    ) {
        commitAndPersist { cur ->
            cur.copy(
                notes = cur.notes.map { n ->
                    if (n.id == noteId) {
                        n.copy(
                            remoteFolderName = remoteFolderName ?: n.remoteFolderName,
                            lastSyncedConfigId = configId,
                            lastSyncedHash = contentHash,
                            lastSyncedEtag = etag,
                            lastSyncedLastModified = lastModified,
                            lastSyncedContentLength = contentLength,
                            lastSyncedRemotePath = remotePath,
                            lastSyncedAt = syncedAt,
                            cloudMissingOnLastSync = cloudMissing,
                            hasSyncConflict = hasConflict
                        )
                    } else {
                        n
                    }
                }
            )
        }
    }

    fun markNoteCloudMissing(noteId: String, missing: Boolean) {
        commitAndPersist { cur ->
            cur.copy(
                notes = cur.notes.map { n ->
                    if (n.id == noteId) n.copy(cloudMissingOnLastSync = missing) else n
                }
            )
        }
    }

    fun updateNoteConflictState(noteId: String, hasConflict: Boolean) {
        commitAndPersist { cur ->
            cur.copy(
                notes = cur.notes.map { n ->
                    if (n.id == noteId) n.copy(hasSyncConflict = hasConflict) else n
                }
            )
        }
    }

    fun updateNoteFullFromSync(
        noteId: String,
        notebookId: String,
        title: String,
        bodyMarkdown: String,
        tagIds: List<String>,
        isPinned: Boolean,
        syncMetaUpdater: (NoteMeta) -> NoteMeta = { it }
    ): NoteMeta {
        val existing = _uiState.value.notes.find { it.id == noteId }
        val baseWritten = repository.writeNoteMarkdown(
            notebookId = notebookId,
            noteId = noteId,
            title = title,
            bodyMarkdown = bodyMarkdown,
            tagIds = tagIds,
            existingMeta = existing
        ).copy(isPinned = isPinned)
        val finalMeta = syncMetaUpdater(baseWritten)
        commitAndPersist { cur ->
            val exists = cur.notes.any { it.id == noteId }
            val updatedNotes = if (exists) {
                cur.notes.map { if (it.id == noteId) finalMeta else it }
            } else {
                listOf(finalMeta) + cur.notes
            }
            cur.copy(
                notes = updatedNotes,
                notebooks = cur.notebooks.map {
                    if (it.id == notebookId) it.copy(updatedAt = System.currentTimeMillis()) else it
                }
            )
        }
        return finalMeta
    }

    fun createNoteWithId(
        noteId: String,
        notebookId: String,
        title: String,
        bodyMarkdown: String,
        tagIds: List<String> = emptyList(),
        isPinned: Boolean = false
    ): NoteDocument {
        val created = repository.writeNoteMarkdown(
            notebookId = notebookId,
            noteId = noteId,
            title = title,
            bodyMarkdown = bodyMarkdown,
            tagIds = tagIds,
            existingMeta = null
        ).copy(isPinned = isPinned)
        commitAndPersist { cur ->
            cur.copy(
                notes = listOf(created) + cur.notes.filterNot { it.id == noteId },
                notebooks = cur.notebooks.map {
                    if (it.id == notebookId) it.copy(updatedAt = System.currentTimeMillis()) else it
                }
            )
        }
        return NoteDocument(created, bodyMarkdown)
    }

    fun createImportedNoteWithNewUuid(
        title: String,
        bodyMarkdown: String,
        targetNotebookId: String
    ): NoteDocument {
        val newId = UUID.randomUUID().toString()
        return createNoteWithId(
            noteId = newId,
            notebookId = targetNotebookId,
            title = title,
            bodyMarkdown = bodyMarkdown
        )
    }

    fun overwriteNoteBodyFromImportOrRestore(
        noteId: String,
        newTitle: String,
        newBodyMarkdown: String
    ): NoteDocument? {
        val existing = _uiState.value.notes.find { it.id == noteId } ?: return null
        val updated = repository.writeNoteMarkdown(
            notebookId = existing.notebookId,
            noteId = noteId,
            title = newTitle,
            bodyMarkdown = newBodyMarkdown,
            tagIds = existing.tagIds,
            existingMeta = existing
        )
        commitAndPersist { cur ->
            cur.copy(
                notes = cur.notes.map { if (it.id == noteId) updated else it },
                notebooks = cur.notebooks.map {
                    if (it.id == existing.notebookId) it.copy(updatedAt = System.currentTimeMillis()) else it
                }
            )
        }
        return NoteDocument(updated, newBodyMarkdown)
    }

    fun importDownloadedNote(
        rawMarkdown: String,
        fallbackTitle: String,
        targetNotebookId: String
    ): NoteDocument {
        val (newMeta, body) = repository.importNoteFromRawMarkdown(rawMarkdown, fallbackTitle, targetNotebookId)
        commitAndPersist { cur ->
            cur.copy(
                notes = listOf(newMeta) + cur.notes,
                notebooks = cur.notebooks.map {
                    if (it.id == targetNotebookId) it.copy(updatedAt = System.currentTimeMillis()) else it
                }
            )
        }
        return NoteDocument(newMeta, body)
    }
}
