package com.mistdream.mistnote.data.webdav

import com.mistdream.mistnote.data.NoteMeta

/**
 * Pure-Kotlin JSON parser & serializer so `.mistnote-repo.json`, `repo_state.json`,
 * `pending_deletes.json`, and `media_hash_index.json` run identically on Android and pure JVM unit tests.
 */
object VcsJson {

    fun parseObject(raw: String): Map<String, Any?>? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return try {
            val parser = Parser(trimmed)
            val value = parser.readValue()
            @Suppress("UNCHECKED_CAST")
            value as? Map<String, Any?>
        } catch (_: Exception) {
            null
        }
    }

    fun parseArray(raw: String): List<Any?>? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return try {
            val parser = Parser(trimmed)
            val value = parser.readValue()
            @Suppress("UNCHECKED_CAST")
            value as? List<Any?>
        } catch (_: Exception) {
            null
        }
    }

    fun stringify(value: Any?, indent: Int = 2): String {
        val sb = StringBuilder()
        writeValue(sb, value, indent, depth = 0)
        return sb.toString()
    }

    fun Map<String, Any?>.str(key: String): String? = this[key] as? String
    fun Map<String, Any?>.longVal(key: String): Long? = (this[key] as? Number)?.toLong()
    fun Map<String, Any?>.intVal(key: String): Int? = (this[key] as? Number)?.toInt()
    fun Map<String, Any?>.boolVal(key: String): Boolean? = this[key] as? Boolean

    @Suppress("UNCHECKED_CAST")
    fun Map<String, Any?>.objList(key: String): List<Map<String, Any?>> =
        (this[key] as? List<*>)?.mapNotNull { it as? Map<String, Any?> } ?: emptyList()

    @Suppress("UNCHECKED_CAST")
    fun Map<String, Any?>.obj(key: String): Map<String, Any?>? = this[key] as? Map<String, Any?>

    private fun writeValue(sb: StringBuilder, value: Any?, indent: Int, depth: Int) {
        when (value) {
            null -> sb.append("null")
            is Boolean -> sb.append(if (value) "true" else "false")
            is Number -> sb.append(value.toString())
            is String -> writeEscapedString(sb, value)
            is Map<*, *> -> {
                if (value.isEmpty()) {
                    sb.append("{}")
                    return
                }
                sb.append('{')
                var first = true
                for ((k, v) in value) {
                    if (!first) sb.append(',')
                    first = false
                    if (indent > 0) {
                        sb.append('\n')
                        appendIndent(sb, indent * (depth + 1))
                    }
                    writeEscapedString(sb, k.toString())
                    sb.append(if (indent > 0) ": " else ":")
                    writeValue(sb, v, indent, depth + 1)
                }
                if (indent > 0) {
                    sb.append('\n')
                    appendIndent(sb, indent * depth)
                }
                sb.append('}')
            }
            is Iterable<*> -> {
                val items = value.toList()
                if (items.isEmpty()) {
                    sb.append("[]")
                    return
                }
                sb.append('[')
                for (i in items.indices) {
                    if (i > 0) sb.append(',')
                    if (indent > 0) {
                        sb.append('\n')
                        appendIndent(sb, indent * (depth + 1))
                    }
                    writeValue(sb, items[i], indent, depth + 1)
                }
                if (indent > 0) {
                    sb.append('\n')
                    appendIndent(sb, indent * depth)
                }
                sb.append(']')
            }
            else -> writeEscapedString(sb, value.toString())
        }
    }

    private fun appendIndent(sb: StringBuilder, spaces: Int) {
        repeat(spaces) { sb.append(' ') }
    }

    private fun writeEscapedString(sb: StringBuilder, s: String) {
        sb.append('"')
        for (ch in s) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append("\\u%04x".format(ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
    }

    private class Parser(private val src: String) {
        private var pos = 0

        fun readValue(): Any? {
            skipWs()
            if (pos >= src.length) error("Unexpected EOF")
            return when (src[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't', 'f' -> readBoolean()
                'n' -> readNull()
                '-', in '0'..'9' -> readNumber()
                else -> error("Unexpected char '${src[pos]}' at $pos")
            }
        }

        private fun readObject(): Map<String, Any?> {
            pos++ // '{'
            skipWs()
            val map = linkedMapOf<String, Any?>()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (pos < src.length) {
                skipWs()
                val key = readString()
                skipWs()
                if (pos >= src.length || src[pos] != ':') error("Expected ':' at $pos")
                pos++
                val valObj = readValue()
                map[key] = valObj
                skipWs()
                if (pos >= src.length) error("Unterminated object")
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> error("Expected ',' or '}' at $pos")
                }
            }
            error("Unterminated object")
        }

        private fun readArray(): List<Any?> {
            pos++ // '['
            skipWs()
            val list = mutableListOf<Any?>()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                list.add(readValue())
                skipWs()
                if (pos >= src.length) error("Unterminated array")
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> error("Expected ',' or ']' at $pos")
                }
            }
            error("Unterminated array")
        }

        private fun readString(): String {
            if (pos >= src.length || src[pos] != '"') error("Expected '\"' at $pos")
            pos++
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) error("Unterminated escape")
                        when (val esc = src[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) error("Bad unicode escape")
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            error("Unterminated string")
        }

        private fun readBoolean(): Boolean {
            return if (src.startsWith("true", pos)) {
                pos += 4
                true
            } else if (src.startsWith("false", pos)) {
                pos += 5
                false
            } else {
                error("Invalid boolean at $pos")
            }
        }

        private fun readNull(): Any? {
            if (src.startsWith("null", pos)) {
                pos += 4
                return null
            }
            error("Invalid null at $pos")
        }

        private fun readNumber(): Number {
            val start = pos
            if (src[pos] == '-') pos++
            while (pos < src.length && src[pos].isDigit()) pos++
            var isFloat = false
            if (pos < src.length && src[pos] == '.') {
                isFloat = true
                pos++
                while (pos < src.length && src[pos].isDigit()) pos++
            }
            if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                while (pos < src.length && src[pos].isDigit()) pos++
            }
            val token = src.substring(start, pos)
            return if (isFloat) {
                token.toDouble()
            } else {
                token.toLongOrNull() ?: token.toDouble()
            }
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }
    }
}

sealed interface RemoteStatResult {
    data class Found(
        val etag: String?,
        val lastModified: String?,
        val contentLength: Long?
    ) : RemoteStatResult

    data object NotFound : RemoteStatResult
    data class Error(val code: Int, val message: String) : RemoteStatResult
}

sealed interface RemoteListResult {
    data class Found(val entries: List<WebDavRemoteEntry>) : RemoteListResult
    data object NotFound : RemoteListResult
    data class Error(val code: Int, val message: String) : RemoteListResult
}

data class RemoteTagSnapshot(
    val name: String,
    val colorArgb: Long
)

data class RemoteRepoNoteEntry(
    val noteId: String,
    val remoteFolderName: String,
    val mdFileName: String,
    val title: String,
    val tags: List<RemoteTagSnapshot> = emptyList(),
    val isPinned: Boolean = false,
    val contentHash: String? = null,
    val updatedAt: Long = 0L
)

/**
 * Lightweight hybrid manifest stored at `MistNote/<repoDir>/.mistnote-repo.json`.
 * Privacy rule: NEVER stores WebDAV server URL, username, or password.
 */
data class RemoteRepoManifest(
    val schemaVersion: Int = 1,
    val notebookId: String,
    val notebookName: String,
    val remoteRepoDirName: String,
    val updatedAt: Long = System.currentTimeMillis(),
    val subtitle: String = "",
    val themeColor: Long? = null,
    val coverPattern: String? = null,
    val coverImageRelPath: String? = null,
    val coverImageSha256: String? = null,
    val notebookMetaUpdatedAt: Long = 0L,
    val repoLayout: String = LAYOUT_NESTED,
    val notes: List<RemoteRepoNoteEntry> = emptyList()
) {
    fun toJson(): String {
        val map = linkedMapOf<String, Any?>(
            "schemaVersion" to schemaVersion,
            "notebookId" to notebookId,
            "notebookName" to notebookName,
            "remoteRepoDirName" to remoteRepoDirName,
            "updatedAt" to updatedAt,
            "subtitle" to subtitle,
            "themeColor" to themeColor,
            "coverPattern" to coverPattern,
            "coverImageRelPath" to coverImageRelPath,
            "coverImageSha256" to coverImageSha256,
            "notebookMetaUpdatedAt" to notebookMetaUpdatedAt,
            "repoLayout" to repoLayout,
            "notes" to notes.map { n ->
                linkedMapOf<String, Any?>(
                    "noteId" to n.noteId,
                    "remoteFolderName" to n.remoteFolderName,
                    "mdFileName" to n.mdFileName,
                    "title" to n.title,
                    "tags" to n.tags.map { t ->
                        linkedMapOf<String, Any?>(
                            "name" to t.name,
                            "colorArgb" to t.colorArgb
                        )
                    },
                    "isPinned" to n.isPinned,
                    "contentHash" to n.contentHash,
                    "updatedAt" to n.updatedAt
                )
            }
        )
        return VcsJson.stringify(map)
    }

    companion object {
        const val LAYOUT_NESTED = "nested"
        const val LAYOUT_FLAT = "flat"

        fun fromJson(raw: String): RemoteRepoManifest? {
            val root = VcsJson.parseObject(raw) ?: return null
            val nbId = with(VcsJson) { root.str("notebookId") }?.takeIf { it.isNotBlank() } ?: return null
            val nbName = with(VcsJson) { root.str("notebookName") } ?: ""
            val dirName = with(VcsJson) { root.str("remoteRepoDirName") } ?: ""
            val schemaVer = with(VcsJson) { root.intVal("schemaVersion") } ?: 1
            val updated = with(VcsJson) { root.longVal("updatedAt") } ?: 0L
            val subtitle = with(VcsJson) { root.str("subtitle") } ?: ""
            val themeColor = with(VcsJson) { root.longVal("themeColor") }
            val coverPattern = with(VcsJson) { root.str("coverPattern") }?.takeIf { it.isNotBlank() }
            val coverImageRelPath = with(VcsJson) { root.str("coverImageRelPath") }?.takeIf { it.isNotBlank() }
            val coverImageSha256 = with(VcsJson) { root.str("coverImageSha256") }?.takeIf { it.isNotBlank() }
            val nbMetaUpdatedAt = with(VcsJson) { root.longVal("notebookMetaUpdatedAt") } ?: 0L
            val noteObjs = with(VcsJson) { root.objList("notes") }
            val entries = noteObjs.mapNotNull { nObj ->
                val noteId = with(VcsJson) { nObj.str("noteId") }?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val folderName = with(VcsJson) { nObj.str("remoteFolderName") }?.trim().orEmpty()
                val mdFileName = with(VcsJson) { nObj.str("mdFileName") }?.takeIf { it.isNotBlank() }
                    ?: if (folderName.isNotBlank()) "$folderName.md" else return@mapNotNull null
                val title = with(VcsJson) { nObj.str("title") }?.takeIf { it.isNotBlank() }
                    ?: folderName.ifBlank { mdFileName.removeSuffix(".md").removeSuffix(".markdown") }
                val tagObjs = with(VcsJson) { nObj.objList("tags") }
                val tags = tagObjs.mapNotNull { tObj ->
                    val tName = with(VcsJson) { tObj.str("name") }?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val color = with(VcsJson) { tObj.longVal("colorArgb") } ?: 0xFF3B64B0L
                    RemoteTagSnapshot(tName, color)
                }
                val isPinned = with(VcsJson) { nObj.boolVal("isPinned") } ?: false
                val contentHash = with(VcsJson) { nObj.str("contentHash") }?.takeIf { it.isNotBlank() }
                val nUpdated = with(VcsJson) { nObj.longVal("updatedAt") } ?: 0L
                RemoteRepoNoteEntry(
                    noteId = noteId,
                    remoteFolderName = folderName,
                    mdFileName = mdFileName,
                    title = title,
                    tags = tags,
                    isPinned = isPinned,
                    contentHash = contentHash,
                    updatedAt = nUpdated
                )
            }
            val rawLayout = with(VcsJson) { root.str("repoLayout") }?.trim()?.lowercase()
            val resolvedLayout = when (rawLayout) {
                LAYOUT_FLAT -> LAYOUT_FLAT
                LAYOUT_NESTED -> LAYOUT_NESTED
                else -> if (entries.isNotEmpty() && entries.all { it.remoteFolderName.isEmpty() }) {
                    LAYOUT_FLAT
                } else {
                    LAYOUT_NESTED
                }
            }
            return RemoteRepoManifest(
                schemaVersion = schemaVer,
                notebookId = nbId,
                notebookName = nbName,
                remoteRepoDirName = dirName,
                updatedAt = updated,
                subtitle = subtitle,
                themeColor = themeColor,
                coverPattern = coverPattern,
                coverImageRelPath = coverImageRelPath,
                coverImageSha256 = coverImageSha256,
                notebookMetaUpdatedAt = nbMetaUpdatedAt,
                repoLayout = resolvedLayout,
                notes = entries
            )
        }
    }
}

data class SyncHistorySnapshot(
    val id: String,
    val timestamp: Long,
    val reason: String,
    val reasonLabel: String,
    val preview: String,
    val markdown: String
)

data class PendingRemoteDelete(
    val noteId: String,
    val remoteFolderName: String,
    val deletedAt: Long = System.currentTimeMillis(),
    val remoteRelPath: String? = null
)

data class NotebookRepoState(
    val remoteRepoDirName: String? = null,
    val repoLayout: String? = null,
    val syncedMediaByNote: Map<String, Set<String>> = emptyMap()
)

data class RepoSyncSummary(
    val uploadedCount: Int = 0,
    val pulledCount: Int = 0,
    val mergedCount: Int = 0,
    val newNotesPulledCount: Int = 0,
    val deletedRemotelyCount: Int = 0,
    val cleanedMediaCount: Int = 0,
    val conflictCount: Int = 0,
    val cloudMissingCount: Int = 0,
    val failedCount: Int = 0,
    val skippedUnchangedCount: Int = 0,
    val errorMessages: List<String> = emptyList()
) {
    operator fun plus(other: RepoSyncSummary): RepoSyncSummary = RepoSyncSummary(
        uploadedCount = uploadedCount + other.uploadedCount,
        pulledCount = pulledCount + other.pulledCount,
        mergedCount = mergedCount + other.mergedCount,
        newNotesPulledCount = newNotesPulledCount + other.newNotesPulledCount,
        deletedRemotelyCount = deletedRemotelyCount + other.deletedRemotelyCount,
        cleanedMediaCount = cleanedMediaCount + other.cleanedMediaCount,
        conflictCount = conflictCount + other.conflictCount,
        cloudMissingCount = cloudMissingCount + other.cloudMissingCount,
        failedCount = failedCount + other.failedCount,
        skippedUnchangedCount = skippedUnchangedCount + other.skippedUnchangedCount,
        errorMessages = (errorMessages + other.errorMessages).distinct()
    )

    fun toUserSummary(emptyHint: String = "暂无已绑定 WebDAV 的分册"): String {
        val totalActivity = uploadedCount + pulledCount + mergedCount + newNotesPulledCount +
            deletedRemotelyCount + cleanedMediaCount + conflictCount + cloudMissingCount +
            failedCount + skippedUnchangedCount
        if (totalActivity == 0) return emptyHint

        val parts = mutableListOf<String>()
        if (pulledCount > 0) parts.add("拉取 $pulledCount")
        if (newNotesPulledCount > 0) parts.add("新笔记 $newNotesPulledCount")
        if (uploadedCount > 0) parts.add("上传 $uploadedCount")
        if (mergedCount > 0) parts.add("自动合并 $mergedCount")
        if (deletedRemotelyCount > 0) parts.add("云端清理 $deletedRemotelyCount")
        if (cleanedMediaCount > 0) parts.add("清理冗余图 $cleanedMediaCount")
        if (conflictCount > 0) parts.add("冲突 $conflictCount")
        if (cloudMissingCount > 0) parts.add("云端缺失 $cloudMissingCount")
        if (failedCount > 0) parts.add("失败 $failedCount")

        return if (parts.isEmpty()) {
            "全部笔记均已是最新状态（$skippedUnchangedCount 篇无变化）"
        } else {
            val base = "同步完成：${parts.joinToString(" · ")}"
            if (failedCount > 0 && errorMessages.isNotEmpty()) {
                "$base（${errorMessages.first()}）"
            } else {
                base
            }
        }
    }
}

enum class SimpleConflictChoice {
    KEEP_LOCAL,
    USE_REMOTE,
    KEEP_BOTH_COPY
}

data class ConflictContext(
    val noteId: String,
    val notebookId: String,
    val title: String,
    val baseMarkdown: String,
    val localMarkdown: String,
    val remoteMarkdown: String,
    val mergeResult: Merge3Result
)

data class PendingImportCandidate(
    val title: String,
    val bodyMarkdown: String,
    val targetNotebookId: String,
    val existingNote: NoteMeta,
    val sourceLabel: String
)
