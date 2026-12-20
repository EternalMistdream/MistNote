package com.mistdream.mistnote.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import com.mistdream.mistnote.data.webdav.RemoteRepoManifest
import com.mistdream.mistnote.data.webdav.RemoteTagSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.net.URLDecoder
import java.util.UUID
import java.util.zip.ZipInputStream

class MistNoteRepository(
    private val context: Context?,
    private val rootDir: File,
    private val enablePersistence: Boolean = true
) {
    constructor(context: Context) : this(
        context = context,
        rootDir = File(context.filesDir, "mistnote_workspace").apply { mkdirs() },
        enablePersistence = true
    )

    constructor(rootDir: File, enablePersistence: Boolean = false) : this(
        context = null,
        rootDir = rootDir.apply { mkdirs() },
        enablePersistence = enablePersistence
    )

    val workspaceRootDir: File
        get() = rootDir

    private val notebooksDir = File(rootDir, "notebooks").apply { mkdirs() }
    private val coversDir = File(rootDir, "covers").apply { mkdirs() }
    private val backgroundsDir = File(rootDir, "backgrounds").apply { mkdirs() }
    private val mediaDir = File(rootDir, "media").apply { mkdirs() }
    private val metaFile = File(rootDir, "workspace_index.json")

    @Synchronized
    fun loadWorkspace(): WorkspaceUiState {
        if (!enablePersistence) {
            return WorkspaceUiState()
        }
        if (!metaFile.exists()) {
            val initial = createInitialSeed()
            saveWorkspaceInternal(initial)
            return initial
        }
        return try {
            val root = JSONObject(metaFile.readText(Charsets.UTF_8))
            val themeMode = AppThemeMode.fromName(root.optString("themeMode", AppThemeMode.SYSTEM.name))
            val dynamicColor = root.optBoolean("dynamicColor", true)
            val customThemeColorArgb = if (root.has("customThemeColorArgb") && !root.isNull("customThemeColorArgb")) {
                root.getLong("customThemeColorArgb")
            } else {
                null
            }
            val globalBg = root.optString("globalBackgroundUri", "").takeIf { it.isNotBlank() && File(it).exists() }
            val maskAlpha = root.optDouble("backgroundMaskAlpha", 0.80).toFloat().coerceIn(0.30f, 0.96f)
            val autoContinueList = root.optBoolean("autoContinueListOnEnter", true)
            val noteSortOrder = NoteSortOrder.fromName(root.optString("noteSortOrder", NoteSortOrder.UPDATED_DESC.name))
            val suppressStartupUpdatePrompt = root.optBoolean("suppressStartupUpdatePrompt", false)
            val authTreeArr = root.optJSONArray("authorizedImageTreeUris")
            val authorizedImageTreeUris = buildList {
                if (authTreeArr != null) {
                    for (i in 0 until authTreeArr.length()) {
                        val raw = authTreeArr.optString(i, "").trim()
                        if (raw.isNotEmpty() && raw !in this) add(raw)
                    }
                }
            }

            val webDavSettingsObj = root.optJSONObject("webDavSettings")
            val webDavSettings = if (webDavSettingsObj != null) {
                WebDavGlobalSettings(
                    wifiOnly = webDavSettingsObj.optBoolean("wifiOnly", false),
                    maxAttachmentSizeMb = webDavSettingsObj.optInt("maxAttachmentSizeMb", 20).coerceIn(0, 500),
                    advancedBlockMergeEnabled = webDavSettingsObj.optBoolean("advancedBlockMergeEnabled", false)
                )
            } else {
                WebDavGlobalSettings()
            }

            val webDavArr = root.optJSONArray("webDavConfigs")
            val webDavConfigs = buildList {
                if (webDavArr != null) {
                    for (i in 0 until webDavArr.length()) {
                        val cObj = webDavArr.getJSONObject(i)
                        val rawPwd = cObj.optString("passwordEnc", "")
                            .ifBlank { cObj.optString("password", "") }
                        add(
                            WebDavConfig(
                                id = cObj.getString("id"),
                                name = cObj.optString("name", "WebDAV"),
                                serverUrl = cObj.optString("serverUrl", ""),
                                username = cObj.optString("username", ""),
                                password = SecretCipher.decrypt(rawPwd),
                                enabled = cObj.optBoolean("enabled", true),
                                createdAt = cObj.optLong("createdAt", System.currentTimeMillis())
                            )
                        )
                    }
                }
            }
            val validWebDavIds = webDavConfigs.map { it.id }.toSet()

            val tagsArr = root.optJSONArray("globalTags")
            val globalTags = if (tagsArr != null) {
                buildList {
                    for (i in 0 until tagsArr.length()) {
                        val tObj = tagsArr.getJSONObject(i)
                        add(
                            NoteTag(
                                id = tObj.getString("id"),
                                name = tObj.getString("name"),
                                colorArgb = tObj.optLong("colorArgb", 0xFF3B64B0),
                                createdAt = tObj.optLong("createdAt", System.currentTimeMillis())
                            )
                        )
                    }
                }
            } else {
                defaultStarterTags()
            }

            val notebooksArr = root.optJSONArray("notebooks") ?: JSONArray()
            var hasExplicitSortOrder = false
            val rawNotebooks = buildList {
                for (i in 0 until notebooksArr.length()) {
                    val obj = notebooksArr.getJSONObject(i)
                    // Backward-compatible migration from v1 fields (`coverPreset`, `customColorArgb`, `customCoverImagePath`)
                    val legacyPreset = CoverPreset.fromName(obj.optString("coverPreset", CoverPreset.MIST_INDIGO.name))
                    val legacyCustomColor = if (obj.has("customColorArgb") && !obj.isNull("customColorArgb")) obj.getLong("customColorArgb") else null
                    val resolvedThemeColor = if (obj.has("themeColor")) {
                        obj.getLong("themeColor")
                    } else {
                        legacyCustomColor ?: legacyPreset.primaryHex
                    }
                    val resolvedCoverUri = obj.optString("coverImageUri", "")
                        .ifBlank { obj.optString("customCoverImagePath", "") }
                        .takeIf { it.isNotBlank() && File(it).exists() }
                    val explicitOrder = if (obj.has("sortOrder")) {
                        hasExplicitSortOrder = true
                        obj.getInt("sortOrder")
                    } else {
                        i
                    }

                    val nbWebDavId = obj.optString("webDavConfigId", "")
                        .takeIf { it.isNotBlank() && it in validWebDavIds }
                    val nbRemoteRepoDir = obj.optString("remoteRepoDirName", "")
                        .takeIf { it.isNotBlank() }

                    add(
                        Notebook(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            subtitle = obj.optString("subtitle", ""),
                            themeColor = resolvedThemeColor,
                            coverPattern = CoverPattern.fromName(obj.optString("coverPattern", CoverPattern.CLASSIC_SPINE.name)),
                            coverImageUri = resolvedCoverUri,
                            isPinned = obj.optBoolean("isPinned", false),
                            sortOrder = explicitOrder,
                            webDavConfigId = nbWebDavId,
                            remoteRepoDirName = nbRemoteRepoDir,
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                }
            }
            val notebooks = if (hasExplicitSortOrder) {
                rawNotebooks.sortedBy { it.sortOrder }.mapIndexed { idx, nb -> nb.copy(sortOrder = idx) }
            } else {
                rawNotebooks
                    .sortedWith(compareByDescending<Notebook> { it.isPinned }.thenByDescending { it.updatedAt })
                    .mapIndexed { idx, nb -> nb.copy(sortOrder = idx) }
            }

            val notesArr = root.optJSONArray("notes") ?: JSONArray()
            val validTagIds = globalTags.map { it.id }.toSet()
            val notes = buildList {
                for (i in 0 until notesArr.length()) {
                    val obj = notesArr.getJSONObject(i)
                    val tIdsArr = obj.optJSONArray("tagIds")
                    val parsedTagIds = buildList {
                        if (tIdsArr != null) {
                            for (k in 0 until tIdsArr.length()) {
                                val tid = tIdsArr.optString(k, "")
                                if (tid in validTagIds && tid !in this) add(tid)
                            }
                        }
                    }
                    val updatedTs = obj.optLong("updatedAt", System.currentTimeMillis())
                    val lastOpenedTs = obj.optLong("lastOpenedAt", updatedTs)
                    // Legacy note-level `webDavConfigId` in old JSON is safely ignored.
                    val remoteFolderName = obj.optString("remoteFolderName", "").takeIf { it.isNotBlank() }
                    val syncedCfgId = obj.optString("lastSyncedConfigId", "").takeIf { it.isNotBlank() }
                    val syncedHash = obj.optString("lastSyncedHash", "").takeIf { it.isNotBlank() }
                    val syncedEtag = obj.optString("lastSyncedEtag", "").takeIf { it.isNotBlank() }
                    val syncedLastModified = obj.optString("lastSyncedLastModified", "").takeIf { it.isNotBlank() }
                    val syncedContentLength = if (obj.has("lastSyncedContentLength") && !obj.isNull("lastSyncedContentLength")) {
                        obj.optLong("lastSyncedContentLength")
                    } else {
                        null
                    }
                    val syncedRemote = obj.optString("lastSyncedRemotePath", "").takeIf { it.isNotBlank() }
                    val syncedAt = if (obj.has("lastSyncedAt") && !obj.isNull("lastSyncedAt")) obj.optLong("lastSyncedAt") else null
                    val cloudMissing = obj.optBoolean("cloudMissingOnLastSync", false)
                    val hasConflict = obj.optBoolean("hasSyncConflict", false)
                    add(
                        NoteMeta(
                            id = obj.getString("id"),
                            notebookId = obj.getString("notebookId"),
                            tagIds = parsedTagIds,
                            title = obj.optString("title", "未命名笔记"),
                            preview = obj.optString("preview", ""),
                            wordCount = obj.optInt("wordCount", 0),
                            hasMath = obj.optBoolean("hasMath", false),
                            isPinned = obj.optBoolean("isPinned", false),
                            relativeMdPath = obj.optString("relativeMdPath", ""),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = updatedTs,
                            lastOpenedAt = lastOpenedTs,
                            remoteFolderName = remoteFolderName,
                            lastSyncedConfigId = syncedCfgId,
                            lastSyncedHash = syncedHash,
                            lastSyncedEtag = syncedEtag,
                            lastSyncedLastModified = syncedLastModified,
                            lastSyncedContentLength = syncedContentLength,
                            lastSyncedRemotePath = syncedRemote,
                            lastSyncedAt = syncedAt,
                            cloudMissingOnLastSync = cloudMissing,
                            hasSyncConflict = hasConflict
                        )
                    )
                }
            }

            val recentArr = root.optJSONArray("recentTagIds")
            val recentTagIds = if (recentArr != null) {
                buildList {
                    for (i in 0 until recentArr.length()) {
                        val tid = recentArr.optString(i, "")
                        if (tid in validTagIds && tid !in this) add(tid)
                    }
                }
            } else {
                buildList {
                    notes.sortedByDescending { it.updatedAt }.forEach { n ->
                        n.tagIds.forEach { tid -> if (tid in validTagIds && tid !in this) add(tid) }
                    }
                    globalTags.forEach { t -> if (t.id !in this) add(t.id) }
                }
            }

            if (notebooks.isEmpty()) {
                val initial = createInitialSeed()
                saveWorkspaceInternal(initial)
                initial
            } else {
                WorkspaceUiState(
                    notebooks = notebooks,
                    notes = notes,
                    globalTags = globalTags,
                    recentTagIds = recentTagIds,
                    themeMode = themeMode,
                    dynamicColor = dynamicColor,
                    customThemeColorArgb = customThemeColorArgb,
                    globalBackgroundUri = globalBg,
                    backgroundMaskAlpha = maskAlpha,
                    autoContinueListOnEnter = autoContinueList,
                    noteSortOrder = noteSortOrder,
                    webDavConfigs = webDavConfigs,
                    webDavSettings = webDavSettings,
                    suppressStartupUpdatePrompt = suppressStartupUpdatePrompt,
                    authorizedImageTreeUris = authorizedImageTreeUris
                )
            }
        } catch (_: Exception) {
            val fallback = createInitialSeed()
            saveWorkspaceInternal(fallback)
            fallback
        }
    }

    @Synchronized
    fun saveWorkspace(state: WorkspaceUiState) {
        if (!enablePersistence) return
        saveWorkspaceInternal(state)
    }

    private fun saveWorkspaceInternal(state: WorkspaceUiState) {
        val root = JSONObject()
        root.put("themeMode", state.themeMode.name)
        root.put("dynamicColor", state.dynamicColor)
        if (state.customThemeColorArgb != null) {
            root.put("customThemeColorArgb", state.customThemeColorArgb)
        }
        if (!state.globalBackgroundUri.isNullOrBlank()) {
            root.put("globalBackgroundUri", state.globalBackgroundUri)
        }
        root.put("backgroundMaskAlpha", state.backgroundMaskAlpha.toDouble())
        root.put("autoContinueListOnEnter", state.autoContinueListOnEnter)
        root.put("noteSortOrder", state.noteSortOrder.name)
        root.put("suppressStartupUpdatePrompt", state.suppressStartupUpdatePrompt)
        val authTreeArr = JSONArray()
        state.authorizedImageTreeUris.forEach { authTreeArr.put(it) }
        root.put("authorizedImageTreeUris", authTreeArr)

        val wdSettingsObj = JSONObject().apply {
            put("wifiOnly", state.webDavSettings.wifiOnly)
            put("maxAttachmentSizeMb", state.webDavSettings.maxAttachmentSizeMb)
            put("advancedBlockMergeEnabled", state.webDavSettings.advancedBlockMergeEnabled)
        }
        root.put("webDavSettings", wdSettingsObj)

        val wdArr = JSONArray()
        state.webDavConfigs.forEach { cfg ->
            val obj = JSONObject()
            obj.put("id", cfg.id)
            obj.put("name", cfg.name)
            obj.put("serverUrl", cfg.serverUrl)
            obj.put("username", cfg.username)
            obj.put("passwordEnc", SecretCipher.encrypt(cfg.password))
            obj.put("enabled", cfg.enabled)
            obj.put("createdAt", cfg.createdAt)
            wdArr.put(obj)
        }
        root.put("webDavConfigs", wdArr)

        val tagsArr = JSONArray()
        state.globalTags.forEach { tag ->
            val obj = JSONObject()
            obj.put("id", tag.id)
            obj.put("name", tag.name)
            obj.put("colorArgb", tag.colorArgb)
            obj.put("createdAt", tag.createdAt)
            tagsArr.put(obj)
        }
        root.put("globalTags", tagsArr)

        val recentArr = JSONArray()
        state.recentTagIds.forEach { recentArr.put(it) }
        root.put("recentTagIds", recentArr)

        val nbArr = JSONArray()
        state.notebooks.forEach { nb ->
            val obj = JSONObject()
            obj.put("id", nb.id)
            obj.put("name", nb.name)
            obj.put("subtitle", nb.subtitle)
            obj.put("themeColor", nb.themeColor)
            obj.put("coverPattern", nb.coverPattern.name)
            if (!nb.coverImageUri.isNullOrBlank()) {
                obj.put("coverImageUri", nb.coverImageUri)
            }
            obj.put("isPinned", nb.isPinned)
            obj.put("sortOrder", nb.sortOrder)
            if (!nb.webDavConfigId.isNullOrBlank()) {
                obj.put("webDavConfigId", nb.webDavConfigId)
            }
            if (!nb.remoteRepoDirName.isNullOrBlank()) {
                obj.put("remoteRepoDirName", nb.remoteRepoDirName)
            }
            obj.put("createdAt", nb.createdAt)
            obj.put("updatedAt", nb.updatedAt)
            nbArr.put(obj)
        }
        root.put("notebooks", nbArr)

        val notesArr = JSONArray()
        state.notes.forEach { n ->
            val obj = JSONObject()
            obj.put("id", n.id)
            obj.put("notebookId", n.notebookId)
            val tidArr = JSONArray()
            n.tagIds.forEach { tidArr.put(it) }
            obj.put("tagIds", tidArr)
            obj.put("title", n.title)
            obj.put("preview", n.preview)
            obj.put("wordCount", n.wordCount)
            obj.put("hasMath", n.hasMath)
            obj.put("isPinned", n.isPinned)
            obj.put("relativeMdPath", n.relativeMdPath)
            obj.put("createdAt", n.createdAt)
            obj.put("updatedAt", n.updatedAt)
            obj.put("lastOpenedAt", n.lastOpenedAt)
            if (!n.remoteFolderName.isNullOrBlank()) obj.put("remoteFolderName", n.remoteFolderName)
            if (!n.lastSyncedConfigId.isNullOrBlank()) obj.put("lastSyncedConfigId", n.lastSyncedConfigId)
            if (!n.lastSyncedHash.isNullOrBlank()) obj.put("lastSyncedHash", n.lastSyncedHash)
            if (!n.lastSyncedEtag.isNullOrBlank()) obj.put("lastSyncedEtag", n.lastSyncedEtag)
            if (!n.lastSyncedLastModified.isNullOrBlank()) obj.put("lastSyncedLastModified", n.lastSyncedLastModified)
            if (n.lastSyncedContentLength != null) obj.put("lastSyncedContentLength", n.lastSyncedContentLength)
            if (!n.lastSyncedRemotePath.isNullOrBlank()) obj.put("lastSyncedRemotePath", n.lastSyncedRemotePath)
            if (n.lastSyncedAt != null) obj.put("lastSyncedAt", n.lastSyncedAt)
            if (n.cloudMissingOnLastSync) obj.put("cloudMissingOnLastSync", true)
            if (n.hasSyncConflict) obj.put("hasSyncConflict", true)
            notesArr.put(obj)
        }
        root.put("notes", notesArr)

        val tmpFile = File(rootDir, "workspace_index.json.tmp")
        tmpFile.writeText(root.toString(2), Charsets.UTF_8)
        if (metaFile.exists()) metaFile.delete()
        tmpFile.renameTo(metaFile)
    }

    fun readNoteMarkdown(meta: NoteMeta): String {
        val mdFile = resolveMdFile(meta.notebookId, meta.id, meta.relativeMdPath)
        if (!mdFile.exists()) return ""
        val raw = mdFile.readText(Charsets.UTF_8)
        val expectedHeader = "# ${meta.title}\n\n"
        return if (meta.title.isNotBlank() && raw.startsWith(expectedHeader)) {
            raw.removePrefix(expectedHeader)
        } else {
            raw
        }
    }

    fun readNoteFullDiskMarkdown(meta: NoteMeta): String {
        val body = readNoteMarkdown(meta)
        val cleanTitle = meta.title.trim().ifBlank { "未命名笔记" }
        return "# $cleanTitle\n\n$body"
    }

    fun writeNoteMarkdown(
        notebookId: String,
        noteId: String,
        title: String,
        bodyMarkdown: String,
        tagIds: List<String> = emptyList(),
        existingMeta: NoteMeta? = null
    ): NoteMeta {
        val relPath = "notebooks/$notebookId/$noteId.md"
        val mdFile = File(rootDir, relPath)
        mdFile.parentFile?.mkdirs()

        val cleanTitle = title.trim().ifBlank { "未命名笔记" }
        val fullDiskMarkdown = "# $cleanTitle\n\n$bodyMarkdown"
        mdFile.writeText(fullDiskMarkdown, Charsets.UTF_8)

        val now = System.currentTimeMillis()
        return NoteMeta(
            id = noteId,
            notebookId = notebookId,
            tagIds = tagIds,
            title = cleanTitle,
            preview = computePreview(bodyMarkdown),
            wordCount = computeWordCount(cleanTitle, bodyMarkdown),
            hasMath = bodyMarkdown.contains('$'),
            isPinned = existingMeta?.isPinned ?: false,
            relativeMdPath = relPath,
            createdAt = existingMeta?.createdAt ?: now,
            updatedAt = now,
            lastOpenedAt = existingMeta?.lastOpenedAt ?: now,
            remoteFolderName = existingMeta?.remoteFolderName,
            lastSyncedConfigId = existingMeta?.lastSyncedConfigId,
            lastSyncedHash = existingMeta?.lastSyncedHash,
            lastSyncedEtag = existingMeta?.lastSyncedEtag,
            lastSyncedLastModified = existingMeta?.lastSyncedLastModified,
            lastSyncedContentLength = existingMeta?.lastSyncedContentLength,
            lastSyncedRemotePath = existingMeta?.lastSyncedRemotePath,
            lastSyncedAt = existingMeta?.lastSyncedAt,
            cloudMissingOnLastSync = existingMeta?.cloudMissingOnLastSync ?: false,
            hasSyncConflict = existingMeta?.hasSyncConflict ?: false
        )
    }

    fun getRawDiskFile(meta: NoteMeta): File =
        resolveMdFile(meta.notebookId, meta.id, meta.relativeMdPath)

    fun moveNoteFile(meta: NoteMeta, targetNotebookId: String): NoteMeta {
        val oldFile = resolveMdFile(meta.notebookId, meta.id, meta.relativeMdPath)
        val newRel = "notebooks/$targetNotebookId/${meta.id}.md"
        val newFile = File(rootDir, newRel)
        newFile.parentFile?.mkdirs()
        if (oldFile.exists() && oldFile.absolutePath != newFile.absolutePath) {
            oldFile.copyTo(newFile, overwrite = true)
            oldFile.delete()
        }
        return meta.copy(
            notebookId = targetNotebookId,
            relativeMdPath = newRel,
            updatedAt = System.currentTimeMillis()
        )
    }

    fun deleteNoteFile(meta: NoteMeta) {
        val file = resolveMdFile(meta.notebookId, meta.id, meta.relativeMdPath)
        if (file.exists()) file.delete()
    }

    suspend fun saveCroppedBitmap(bitmap: Bitmap, category: CropTargetCategory): String? =
        withContext(Dispatchers.IO) {
            try {
                val targetFolder = when (category) {
                    CropTargetCategory.NOTEBOOK_COVER -> coversDir
                    CropTargetCategory.GLOBAL_BACKGROUND -> backgroundsDir
                    CropTargetCategory.NOTE_INLINE_IMAGE -> mediaDir
                }.apply { mkdirs() }
                val prefix = when (category) {
                    CropTargetCategory.NOTEBOOK_COVER -> "cover"
                    CropTargetCategory.GLOBAL_BACKGROUND -> "bg"
                    CropTargetCategory.NOTE_INLINE_IMAGE -> "img"
                }
                val dest = File(targetFolder, "${prefix}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
                dest.outputStream().use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
                dest.absolutePath
            } catch (_: Exception) {
                null
            }
        }

    fun createCameraTempFile(): File {
        val cacheBase = context?.cacheDir ?: rootDir
        val cacheCam = File(cacheBase, "camera_raw").apply { mkdirs() }
        return File(cacheCam, "cam_raw_${System.currentTimeMillis()}.jpg")
    }

    fun cleanupCameraTempFile(file: File?) {
        if (file == null) return
        try {
            if (file.exists()) file.delete()
        } catch (_: Exception) {
        }
    }

    fun cleanupStaleCameraCache(maxAgeMs: Long = 10 * 60 * 1000L) {
        try {
            val cacheBase = context?.cacheDir ?: rootDir
            val cacheCam = File(cacheBase, "camera_raw")
            if (!cacheCam.exists() || !cacheCam.isDirectory) return
            val cutoff = System.currentTimeMillis() - maxAgeMs
            cacheCam.listFiles()?.forEach { f ->
                if (f.isFile && (maxAgeMs <= 0L || f.lastModified() < cutoff)) {
                    f.delete()
                }
            }
        } catch (_: Exception) {
        }
    }

    fun saveMediaBytes(bytes: ByteArray, preferredName: String): String? {
        return try {
            mediaDir.mkdirs()
            val dotIdx = preferredName.lastIndexOf('.')
            val ext = if (dotIdx >= 0) preferredName.substring(dotIdx).take(10) else ".bin"
            val dest = File(mediaDir, "wd_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}$ext")
            dest.writeBytes(bytes)
            dest.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun saveCoverBytes(bytes: ByteArray, preferredName: String): String? {
        return try {
            coversDir.mkdirs()
            val dotIdx = preferredName.lastIndexOf('.')
            val ext = if (dotIdx >= 0) preferredName.substring(dotIdx).take(10) else ".jpg"
            val dest = File(coversDir, "cover_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}$ext")
            dest.writeBytes(bytes)
            dest.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun importNoteFromRawMarkdown(
        rawMarkdown: String,
        fallbackTitle: String,
        targetNotebookId: String
    ): Pair<NoteMeta, String> {
        val (parsedTitle, parsedBody) = splitImportedTitleAndBody(rawMarkdown, fallbackTitle)
        val noteId = UUID.randomUUID().toString()
        val meta = writeNoteMarkdown(
            notebookId = targetNotebookId,
            noteId = noteId,
            title = parsedTitle,
            bodyMarkdown = parsedBody
        )
        return meta to parsedBody
    }

    data class ImportedNotebookNote(
        val title: String,
        val bodyMarkdown: String,
        val tags: List<RemoteTagSnapshot>,
        val isPinned: Boolean
    )

    data class ImportedNotebookBundle(
        val name: String,
        val subtitle: String,
        val themeColor: Long,
        val coverPattern: CoverPattern,
        val coverImageUri: String?,
        val notes: List<ImportedNotebookNote>
    )

    sealed interface ParsedImportResult {
        data class SingleNote(val title: String, val bodyMarkdown: String) : ParsedImportResult
        data class NotebookBundle(val bundle: ImportedNotebookBundle) : ParsedImportResult
    }

    suspend fun parseImportFromUri(uri: Uri): ParsedImportResult? =
        withContext(Dispatchers.IO) {
            val ctx = context ?: return@withContext null
            try {
                val rawBytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@withContext null
                val displayName = queryDisplayName(uri)
                val looksLikeZip = (displayName?.endsWith(".zip", ignoreCase = true) == true) ||
                    (rawBytes.size >= 4 &&
                        rawBytes[0] == 0x50.toByte() &&
                        rawBytes[1] == 0x4B.toByte() &&
                        (rawBytes[2] == 0x03.toByte() || rawBytes[2] == 0x05.toByte()))

                if (looksLikeZip) {
                    val fallbackTitle = displayName?.removeSuffix(".zip")?.ifBlank { "导入笔记" } ?: "导入笔记"
                    return@withContext parseZipStreamAsNotebookOrNote(
                        inputStream = ByteArrayInputStream(rawBytes),
                        fallbackTitle = fallbackTitle
                    )
                }

                val rawText = rawBytes.toString(Charsets.UTF_8)
                val fileName = displayName?.removeSuffix(".md")?.removeSuffix(".markdown")?.removeSuffix(".txt")
                val (title, body) = splitImportedTitleAndBody(rawText, fileName)
                ParsedImportResult.SingleNote(title, body)
            } catch (_: Exception) {
                null
            }
        }

    fun parseZipStreamAsNotebookOrNote(
        inputStream: InputStream,
        fallbackTitle: String
    ): ParsedImportResult? {
        return try {
            val entryBytesByPath = linkedMapOf<String, ByteArray>()
            ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val normalized = normalizeZipEntryPath(entry.name)
                        if (normalized != null && !normalized.lowercase().startsWith("__macosx/")) {
                            entryBytesByPath[normalized] = zis.readBytes()
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            if (entryBytesByPath.isEmpty()) return null

            val manifestKey = entryBytesByPath.keys.firstOrNull { key ->
                key == ".mistnote-repo.json" ||
                    (key.endsWith("/.mistnote-repo.json") && key.count { it == '/' } == 1)
            }
            val manifest = manifestKey?.let { key ->
                RemoteRepoManifest.fromJson(entryBytesByPath[key]!!.toString(Charsets.UTF_8))
            }

            if (manifest != null) {
                val rootPrefix = if (manifestKey == ".mistnote-repo.json") {
                    ""
                } else {
                    manifestKey.substringBeforeLast('/') + "/"
                }

                val savedCoverPath = manifest.coverImageRelPath?.let { rel ->
                    val coverBytes = entryBytesByPath[rootPrefix + rel.trimStart('/')]
                    if (coverBytes != null) {
                        saveCoverBytes(coverBytes, rel.substringAfterLast('/'))
                    } else {
                        null
                    }
                }

                // Lazily save shared root media assets ONCE when any note uses the flat layout (remoteFolderName == "")
                val hasFlatNote = manifest.notes.any { it.remoteFolderName.trim('/').isEmpty() }
                val sharedSavedAssetMap: Map<String, String> = if (hasFlatNote) {
                    buildMap {
                        for ((entryPath, assetBytes) in entryBytesByPath) {
                            if (!entryPath.startsWith(rootPrefix)) continue
                            val relInsideRoot = entryPath.removePrefix(rootPrefix)
                            val lower = relInsideRoot.lowercase()
                            if (relInsideRoot == ".mistnote-repo.json" ||
                                lower.startsWith(".mistnote-cover/") ||
                                lower.endsWith(".md") ||
                                lower.endsWith(".markdown")
                            ) {
                                continue
                            }
                            val savedLocal = saveMediaBytes(assetBytes, entryPath.substringAfterLast('/'))
                            if (savedLocal != null) {
                                put(relInsideRoot, savedLocal)
                            }
                        }
                    }
                } else {
                    emptyMap()
                }

                val importedNotes = mutableListOf<ImportedNotebookNote>()
                for (noteEntry in manifest.notes) {
                    val noteFolderRel = noteEntry.remoteFolderName.trim('/')
                    val rewrittenMd = if (noteFolderRel.isEmpty()) {
                        // New flat root layout: <mdFileName> + shared media/
                        val mdBytes = entryBytesByPath["$rootPrefix${noteEntry.mdFileName}"] ?: continue
                        rewriteImportedMarkdownAssetPaths(
                            markdown = mdBytes.toString(Charsets.UTF_8),
                            mdBaseDir = "",
                            savedAssetMap = sharedSavedAssetMap
                        )
                    } else {
                        // Legacy nested folder layout: <noteFolderRel>/<mdFileName> + <noteFolderRel>/media/
                        val noteFolderPrefix = "$rootPrefix$noteFolderRel/"
                        val mdBytes = entryBytesByPath[noteFolderPrefix + noteEntry.mdFileName]
                            ?: entryBytesByPath.entries.firstOrNull { (k, _) ->
                                k.startsWith(noteFolderPrefix) &&
                                    (k.endsWith(".md", true) || k.endsWith(".markdown", true))
                            }?.value
                            ?: continue

                        val savedAssetMap = linkedMapOf<String, String>()
                        for ((entryPath, assetBytes) in entryBytesByPath) {
                            if (!entryPath.startsWith(noteFolderPrefix)) continue
                            val lower = entryPath.lowercase()
                            if (lower.endsWith(".md") || lower.endsWith(".markdown")) continue
                            val relInsideRoot = entryPath.removePrefix(rootPrefix)
                            val savedLocal = saveMediaBytes(assetBytes, entryPath.substringAfterLast('/'))
                            if (savedLocal != null) {
                                savedAssetMap[relInsideRoot] = savedLocal
                            }
                        }

                        rewriteImportedMarkdownAssetPaths(
                            markdown = mdBytes.toString(Charsets.UTF_8),
                            mdBaseDir = noteFolderRel,
                            savedAssetMap = savedAssetMap
                        )
                    }
                    val (parsedTitle, parsedBody) = splitImportedTitleAndBody(rewrittenMd, noteEntry.title)
                    importedNotes.add(
                        ImportedNotebookNote(
                            title = parsedTitle,
                            bodyMarkdown = parsedBody,
                            tags = noteEntry.tags,
                            isPinned = noteEntry.isPinned
                        )
                    )
                }

                return ParsedImportResult.NotebookBundle(
                    ImportedNotebookBundle(
                        name = manifest.notebookName.ifBlank { fallbackTitle },
                        subtitle = manifest.subtitle,
                        themeColor = manifest.themeColor ?: CoverPreset.MIST_INDIGO.primaryHex,
                        coverPattern = manifest.coverPattern?.let { CoverPattern.fromName(it) } ?: CoverPattern.CLASSIC_SPINE,
                        coverImageUri = savedCoverPath,
                        notes = importedNotes
                    )
                )
            }

            // Fallback: single-note ZIP import
            var chosenMdPath: String? = null
            var chosenMdText: String? = null
            val savedAssetMap = linkedMapOf<String, String>()
            for ((normalized, bytes) in entryBytesByPath) {
                val lower = normalized.lowercase()
                if (lower.endsWith(".md") || lower.endsWith(".markdown")) {
                    val text = bytes.toString(Charsets.UTF_8)
                    val currentDepth = chosenMdPath?.count { it == '/' } ?: Int.MAX_VALUE
                    val newDepth = normalized.count { it == '/' }
                    if (chosenMdPath == null || newDepth < currentDepth) {
                        chosenMdPath = normalized
                        chosenMdText = text
                    }
                } else {
                    val savedLocal = saveMediaBytes(bytes, normalized.substringAfterLast('/'))
                    if (savedLocal != null) {
                        savedAssetMap[normalized] = savedLocal
                    }
                }
            }
            val mdText = chosenMdText ?: return null
            val mdEntryPath = chosenMdPath ?: ""
            val mdBaseDir = mdEntryPath.substringBeforeLast('/', "")
            val mdFileName = mdEntryPath.substringAfterLast('/')
                .removeSuffix(".md")
                .removeSuffix(".markdown")
                .ifBlank { fallbackTitle }
            val rewrittenText = rewriteImportedMarkdownAssetPaths(
                markdown = mdText,
                mdBaseDir = mdBaseDir,
                savedAssetMap = savedAssetMap
            )
            val (title, body) = splitImportedTitleAndBody(rewrittenText, mdFileName)
            ParsedImportResult.SingleNote(title, body)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun parseImportCandidateFromUri(uri: Uri): Pair<String, String>? {
        val parsed = parseImportFromUri(uri) ?: return null
        return when (parsed) {
            is ParsedImportResult.SingleNote -> parsed.title to parsed.bodyMarkdown
            is ParsedImportResult.NotebookBundle -> null
        }
    }

    suspend fun importMarkdownUri(uri: Uri, targetNotebookId: String): Pair<NoteMeta, String>? {
        val (parsedTitle, parsedBody) = parseImportCandidateFromUri(uri) ?: return null
        val noteId = UUID.randomUUID().toString()
        val meta = writeNoteMarkdown(
            notebookId = targetNotebookId,
            noteId = noteId,
            title = parsedTitle,
            bodyMarkdown = parsedBody
        )
        return meta to parsedBody
    }

    fun parseZipBundleCandidateFromStream(
        inputStream: InputStream,
        fallbackTitle: String
    ): Pair<String, String>? {
        return try {
            var chosenMdPath: String? = null
            var chosenMdText: String? = null
            val savedAssetMap = linkedMapOf<String, String>()

            ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val normalized = normalizeZipEntryPath(entry.name)
                        if (normalized != null) {
                            val lower = normalized.lowercase()
                            if (lower.endsWith(".md") || lower.endsWith(".markdown")) {
                                val text = zis.readBytes().toString(Charsets.UTF_8)
                                val currentDepth = chosenMdPath?.count { it == '/' } ?: Int.MAX_VALUE
                                val newDepth = normalized.count { it == '/' }
                                if (chosenMdPath == null || newDepth < currentDepth) {
                                    chosenMdPath = normalized
                                    chosenMdText = text
                                }
                            } else if (!lower.startsWith("__macosx/")) {
                                val dotIdx = normalized.lastIndexOf('.')
                                val ext = if (dotIdx > normalized.lastIndexOf('/')) {
                                    normalized.substring(dotIdx).take(10)
                                } else {
                                    ""
                                }
                                mediaDir.mkdirs()
                                val dest = File(
                                    mediaDir,
                                    "imp_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}$ext"
                                )
                                dest.outputStream().use { out -> zis.copyTo(out) }
                                savedAssetMap[normalized] = dest.absolutePath
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val mdText = chosenMdText ?: return null
            val mdEntryPath = chosenMdPath ?: ""
            val mdBaseDir = mdEntryPath.substringBeforeLast('/', "")
            val mdFileName = mdEntryPath.substringAfterLast('/')
                .removeSuffix(".md")
                .removeSuffix(".markdown")
                .ifBlank { fallbackTitle }

            val rewrittenText = rewriteImportedMarkdownAssetPaths(
                markdown = mdText,
                mdBaseDir = mdBaseDir,
                savedAssetMap = savedAssetMap
            )
            splitImportedTitleAndBody(rewrittenText, mdFileName)
        } catch (_: Exception) {
            null
        }
    }

    fun importZipBundleFromStream(
        inputStream: InputStream,
        fallbackTitle: String,
        targetNotebookId: String
    ): Pair<NoteMeta, String>? {
        val (parsedTitle, parsedBody) = parseZipBundleCandidateFromStream(inputStream, fallbackTitle) ?: return null
        val noteId = UUID.randomUUID().toString()
        val meta = writeNoteMarkdown(
            notebookId = targetNotebookId,
            noteId = noteId,
            title = parsedTitle,
            bodyMarkdown = parsedBody
        )
        return meta to parsedBody
    }

    private fun splitImportedTitleAndBody(rawText: String, fallbackName: String?): Pair<String, String> =
        Companion.splitImportedTitleAndBody(rawText, fallbackName)

    private fun normalizeZipEntryPath(rawName: String): String? =
        Companion.normalizeZipEntryPath(rawName)

    private fun rewriteImportedMarkdownAssetPaths(
        markdown: String,
        mdBaseDir: String,
        savedAssetMap: Map<String, String>
    ): String = Companion.rewriteImportedMarkdownAssetPaths(markdown, mdBaseDir, savedAssetMap)

    private fun queryDisplayName(uri: Uri): String? {
        val ctx = context ?: return null
        return try {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveMdFile(notebookId: String, noteId: String, relativePath: String): File {
        return if (relativePath.isNotBlank()) {
            File(rootDir, relativePath)
        } else {
            File(notebooksDir, "$notebookId/$noteId.md")
        }
    }

    private fun defaultStarterTags(): List<NoteTag> {
        val now = System.currentTimeMillis()
        return listOf(
            NoteTag(id = "tag_important", name = "重点必考", colorArgb = 0xFFC62828, createdAt = now - 4000),
            NoteTag(id = "tag_math", name = "公式推导", colorArgb = 0xFF1565C0, createdAt = now - 3000),
            NoteTag(id = "tag_course", name = "课堂笔记", colorArgb = 0xFF2E7D32, createdAt = now - 2000),
            NoteTag(id = "tag_idea", name = "灵感总结", colorArgb = 0xFF6A1B9A, createdAt = now - 1000)
        )
    }

    private fun createInitialSeed(): WorkspaceUiState {
        val now = System.currentTimeMillis()
        val starterTags = defaultStarterTags()
        val nbDefault = Notebook(
            id = "nb_default",
            name = "默认分册",
            subtitle = "日常速记与使用指南",
            themeColor = CoverPreset.MIST_INDIGO.primaryHex,
            coverPattern = CoverPattern.CLASSIC_SPINE,
            isPinned = true,
            sortOrder = 0,
            createdAt = now - 40_000,
            updatedAt = now
        )
        val nbMath = Notebook(
            id = "nb_math",
            name = "高等数学与公式",
            subtitle = "微积分 · 线性代数 · 概率",
            themeColor = CoverPreset.OCEAN_CYAN.primaryHex,
            coverPattern = CoverPattern.MATH_GRID,
            isPinned = true,
            sortOrder = 1,
            createdAt = now - 30_000,
            updatedAt = now - 5_000
        )
        val nbCs = Notebook(
            id = "nb_cs",
            name = "计算机与算法",
            subtitle = "数据结构与代码片段",
            themeColor = CoverPreset.OBSIDIAN_INK.primaryHex,
            coverPattern = CoverPattern.DOT_MATRIX,
            sortOrder = 2,
            createdAt = now - 20_000,
            updatedAt = now - 10_000
        )
        val nbJournal = Notebook(
            id = "nb_journal",
            name = "灵感随笔手账",
            subtitle = "读书摘录与生活清单",
            themeColor = CoverPreset.SAKURA_ROSE.primaryHex,
            coverPattern = CoverPattern.GEOMETRIC_ARCS,
            sortOrder = 3,
            createdAt = now - 10_000,
            updatedAt = now - 15_000
        )

        val n1 = writeNoteMarkdown(
            nbDefault.id, "note_welcome", "欢迎使用 MistNote — 移动端 Typora 指南",
            SampleData.welcomeMarkdown, tagIds = listOf("tag_idea", "tag_course")
        ).copy(isPinned = true)
        val n2 = writeNoteMarkdown(
            nbMath.id, "note_calculus", "微积分与线性代数常用公式速查",
            SampleData.calculusMarkdown, tagIds = listOf("tag_important", "tag_math")
        ).copy(isPinned = true)
        val n3 = writeNoteMarkdown(
            nbCs.id, "note_quicksort", "快速排序与分治递归分析",
            SampleData.csAlgorithmMarkdown, tagIds = listOf("tag_course")
        )
        val n4 = writeNoteMarkdown(
            nbJournal.id, "note_journal", "阅读摘录与近期计划",
            SampleData.journalMarkdown, tagIds = listOf("tag_idea")
        )

        return WorkspaceUiState(
            notebooks = listOf(nbDefault, nbMath, nbCs, nbJournal),
            notes = listOf(n1, n2, n3, n4),
            globalTags = starterTags,
            recentTagIds = starterTags.map { it.id },
            themeMode = AppThemeMode.SYSTEM,
            dynamicColor = true,
            globalBackgroundUri = null,
            backgroundMaskAlpha = 0.80f
        )
    }

    companion object {
        internal fun splitImportedTitleAndBody(rawText: String, fallbackName: String?): Pair<String, String> {
            val normalizedText = rawText.removePrefix("\uFEFF")
            val lines = normalizedText.lines()
            val firstLine = lines.firstOrNull()?.trim().orEmpty()
            return if (firstLine.startsWith("# ")) {
                firstLine.removePrefix("# ").trim() to lines.drop(1).joinToString("\n").trimStart('\n')
            } else {
                (fallbackName?.ifBlank { "导入笔记" } ?: "导入笔记") to normalizedText
            }
        }

        internal fun normalizeZipEntryPath(rawName: String): String? {
            val unified = rawName.replace('\\', '/').trimStart('/')
            if (unified.isEmpty()) return null
            val segments = unified.split('/').filter { it.isNotEmpty() && it != "." }
            if (segments.isEmpty() || segments.any { it == ".." }) return null
            return segments.joinToString("/")
        }

        internal fun rewriteImportedMarkdownAssetPaths(
            markdown: String,
            mdBaseDir: String,
            savedAssetMap: Map<String, String>
        ): String {
            if (savedAssetMap.isEmpty()) return markdown
            val byLowerPath = savedAssetMap.entries.associate { it.key.lowercase() to it.value }
            val byFileNameUnique = savedAssetMap.entries
                .groupBy { it.key.substringAfterLast('/').lowercase() }
                .mapValues { (_, list) -> if (list.size == 1) list.first().value else null }

            fun lookupLocal(rawTarget: String): String? {
                val decoded = RelativeImageResolver.unwrapAndDecodeImagePath(rawTarget)
                val normalizedCombined = RelativeImageResolver.normalizeRelativePath(mdBaseDir, decoded)
                val normalizedRoot = RelativeImageResolver.normalizeRelativePath("", decoded)
                val cleanedRel = decoded.removePrefix("./").trimStart('/')
                return normalizedCombined?.let { savedAssetMap[it] ?: byLowerPath[it.lowercase()] }
                    ?: normalizedRoot?.let { savedAssetMap[it] ?: byLowerPath[it.lowercase()] }
                    ?: savedAssetMap[cleanedRel]
                    ?: byLowerPath[cleanedRel.lowercase()]
                    ?: byFileNameUnique[cleanedRel.substringAfterLast('/').lowercase()]
            }

            // Pass 1: Obsidian WikiLink images ![[target]] / ![[target|aliasOrWidth]]
            val wikiRegex = Regex("""!\[\[([^\[\]\r\n]+)]]""")
            val afterWiki = wikiRegex.replace(markdown) { match ->
                val inside = match.groupValues[1]
                val pipeIdx = inside.indexOf('|')
                val target = (if (pipeIdx >= 0) inside.substring(0, pipeIdx) else inside).trim()
                val aliasOrWidth = if (pipeIdx >= 0) inside.substring(pipeIdx + 1).trim().takeIf { it.isNotEmpty() } else null
                if (!RelativeImageResolver.isImageExtension(target)) return@replace match.value
                val resolvedLocalPath = lookupLocal(target) ?: return@replace match.value
                val alt = RelativeImageResolver.deriveWikiImageAlt(target, aliasOrWidth)
                "![$alt]($resolvedLocalPath)"
            }

            // Pass 2: Standard Markdown images and links
            val linkRegex = Regex("""(!?)\[([^]]*)]\(([^)\r\n]+)\)""")
            return linkRegex.replace(afterWiki) { match ->
                val bang = match.groupValues[1]
                val altOrLabel = match.groupValues[2]
                val (unwrappedPath, rawTitle, _) = RelativeImageResolver.parseStandardImageTargetAndMeta(match.groupValues[3])
                val titleSuffix = rawTitle?.takeIf { it.isNotBlank() }?.let { " $it" } ?: ""

                val lower = unwrappedPath.lowercase()
                val isRemoteOrSpecial = RelativeImageResolver.isRemoteOrSpecialUri(unwrappedPath) ||
                    lower.startsWith("content://")
                if (isRemoteOrSpecial || unwrappedPath.isEmpty()) return@replace match.value

                val resolvedLocalPath = lookupLocal(unwrappedPath)
                if (resolvedLocalPath != null) {
                    "$bang[$altOrLabel]($resolvedLocalPath$titleSuffix)"
                } else {
                    match.value
                }
            }
        }

        fun computeWordCount(title: String, body: String): Int {
            val combined = "$title\n$body"
            var count = 0
            var inLatinWord = false
            for (ch in combined) {
                when {
                    Character.UnicodeScript.of(ch.code) == Character.UnicodeScript.HAN -> {
                        count++
                        inLatinWord = false
                    }
                    ch.isLetterOrDigit() -> {
                        if (!inLatinWord) {
                            count++
                            inLatinWord = true
                        }
                    }
                    else -> {
                        inLatinWord = false
                    }
                }
            }
            return count
        }

        fun computePreview(markdown: String): String {
            return markdown
                .lineSequence()
                .map { it.trim() }
                .filter {
                    it.isNotEmpty() &&
                        it != "[TOC]" &&
                        it != "---" &&
                        it != "***" &&
                        !it.startsWith("```") &&
                        !it.startsWith("|---") &&
                        !it.startsWith("| :")
                }
                .take(3)
                .joinToString(" ") { line ->
                    line
                        .replace(Regex("^#{1,6}\\s+"), "")
                        .replace(Regex("^>\\s*(\\[![A-Z]+])?\\s*"), "")
                        .replace(Regex("^(-\\s*\\[[ xX]]\\s*|[-*+]\\s+|\\d+\\.\\s+)"), "")
                        .replace("**", "")
                        .replace("~~", "")
                        .replace("==", "")
                        .replace("`", "")
                }
                .take(110)
        }
    }
}
