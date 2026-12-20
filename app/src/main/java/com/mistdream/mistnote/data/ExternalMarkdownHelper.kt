package com.mistdream.mistnote.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.UUID

data class ExternalMarkdownSession(
    val sessionId: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val displayName: String,
    val content: String,
    val isWritable: Boolean,
    val readOnlyReason: String? = null
)

sealed interface ExternalLoadResult {
    data class Success(val session: ExternalMarkdownSession) : ExternalLoadResult
    data class Error(val message: String) : ExternalLoadResult
}

sealed interface ExternalSaveResult {
    data object Success : ExternalSaveResult
    data class ReadOnlyFallback(val message: String) : ExternalSaveResult
    data class Error(val message: String) : ExternalSaveResult
}

object ExternalMarkdownHelper {

    private const val MAX_FILE_BYTES = 10 * 1024 * 1024 // 10 MB safety limit
    private const val BINARY_PROBE_BYTES = 8192

    fun isExternalMarkdownIntent(intent: Intent?): Boolean {
        if (intent == null) return false
        val action = intent.action ?: return false
        if (action != Intent.ACTION_VIEW && action != Intent.ACTION_EDIT) return false
        return intent.data != null || (intent.clipData?.itemCount ?: 0) > 0
    }

    fun extractDisplayName(queriedName: String?, uriLastSegment: String?): String {
        val fromQuery = queriedName?.trim()?.takeIf { it.isNotEmpty() }
        if (fromQuery != null) return fromQuery
        val fromSeg = uriLastSegment?.substringAfterLast('/')?.substringAfterLast(':')?.trim()?.takeIf { it.isNotEmpty() }
        return fromSeg ?: "外部文档.md"
    }

    fun stripMarkdownExtension(fileName: String): String {
        val trimmed = fileName.trim()
        val lower = trimmed.lowercase()
        return when {
            lower.endsWith(".markdown") -> trimmed.dropLast(".markdown".length)
            lower.endsWith(".md") -> trimmed.dropLast(".md".length)
            lower.endsWith(".txt") -> trimmed.dropLast(".txt".length)
            else -> trimmed
        }.ifBlank { "导入笔记" }
    }

    fun normalizeLoadedText(rawBytes: ByteArray): Result<String> {
        if (rawBytes.size > MAX_FILE_BYTES) {
            return Result.failure(IllegalArgumentException("文件体积超过 10 MB，暂不支持直接打开"))
        }
        val probeLen = minOf(rawBytes.size, BINARY_PROBE_BYTES)
        for (i in 0 until probeLen) {
            if (rawBytes[i] == 0.toByte()) {
                return Result.failure(IllegalArgumentException("检测到非文本二进制内容，无法作为 Markdown 打开"))
            }
        }
        val decoded = rawBytes.toString(Charsets.UTF_8)
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
        return Result.success(decoded)
    }

    fun detectWritableFromFlags(
        intentFlags: Int,
        uriScheme: String?,
        fileCanWrite: Boolean?,
        documentFlags: Int? = null
    ): Boolean {
        return when (uriScheme?.lowercase()) {
            "file" -> fileCanWrite == true
            "content" -> {
                val hasWriteGrant = (intentFlags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION) != 0
                if (!hasWriteGrant) return false
                if (documentFlags != null) {
                    (documentFlags and DocumentsContract.Document.FLAG_SUPPORTS_WRITE) != 0
                } else {
                    true
                }
            }
            else -> false
        }
    }

    fun prepareImportTitleAndBody(rawMarkdown: String, fileName: String): Pair<String, String> =
        MistNoteRepository.splitImportedTitleAndBody(rawMarkdown, stripMarkdownExtension(fileName))

    suspend fun loadFromIntent(context: Context, intent: Intent): ExternalLoadResult =
        withContext(Dispatchers.IO) {
            val uri = intent.data ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                ?: return@withContext ExternalLoadResult.Error("未收到有效的文档 URI")

            // Best-effort persistable URI permission (silently ignored for non-persistable providers)
            try {
                val takeFlags = intent.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                if (takeFlags != 0 && uri.scheme.equals("content", ignoreCase = true)) {
                    context.contentResolver.takePersistableUriPermission(uri, takeFlags)
                }
            } catch (_: Exception) {
            }

            val (queriedName, documentFlags) = queryNameAndFlags(context, uri)
            val displayName = extractDisplayName(queriedName, uri.lastPathSegment)

            val rawBytes = try {
                val input = context.contentResolver.openInputStream(uri)
                    ?: return@withContext ExternalLoadResult.Error("无法打开文件「$displayName」")
                input.use { stream -> stream.readBytes() }
            } catch (_: SecurityException) {
                return@withContext ExternalLoadResult.Error("没有读取「$displayName」的权限，请重新从文件管理器打开")
            } catch (_: FileNotFoundException) {
                return@withContext ExternalLoadResult.Error("找不到文件「$displayName」，可能已被移动或删除")
            } catch (e: IOException) {
                return@withContext ExternalLoadResult.Error("读取失败：${e.localizedMessage ?: "I/O 错误"}")
            } catch (e: Exception) {
                return@withContext ExternalLoadResult.Error("打开失败：${e.localizedMessage ?: e.javaClass.simpleName}")
            }

            val normalized = normalizeLoadedText(rawBytes).getOrElse { err ->
                return@withContext ExternalLoadResult.Error(err.message ?: "无法解析文件内容")
            }

            val fileCanWrite = if (uri.scheme.equals("file", ignoreCase = true)) {
                uri.path?.let { File(it).canWrite() } ?: false
            } else {
                null
            }
            val writable = detectWritableFromFlags(
                intentFlags = intent.flags,
                uriScheme = uri.scheme,
                fileCanWrite = fileCanWrite,
                documentFlags = documentFlags
            )
            val reason = if (!writable) {
                "该来源文件未授予写入权限，编辑后可「另存为 .md」或「导入到书架」"
            } else {
                null
            }

            ExternalLoadResult.Success(
                ExternalMarkdownSession(
                    uri = uri,
                    displayName = displayName,
                    content = normalized,
                    isWritable = writable,
                    readOnlyReason = reason
                )
            )
        }

    fun queryDisplayName(context: Context, uri: Uri): String? =
        queryNameAndFlags(context, uri).first

    private fun queryNameAndFlags(context: Context, uri: Uri): Pair<String?, Int?> {
        if (!uri.scheme.equals("content", ignoreCase = true)) {
            return uri.path?.let { File(it).name } to null
        }
        return try {
            val cols = arrayOf(OpenableColumns.DISPLAY_NAME, DocumentsContract.Document.COLUMN_FLAGS)
            context.contentResolver.query(uri, cols, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null to null
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val flagsIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)
                val name = if (nameIdx >= 0 && !cursor.isNull(nameIdx)) cursor.getString(nameIdx) else null
                val flags = if (flagsIdx >= 0 && !cursor.isNull(flagsIdx)) cursor.getInt(flagsIdx) else null
                name to flags
            } ?: (null to null)
        } catch (_: Exception) {
            try {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) to null else null to null
                } ?: (null to null)
            } catch (_: Exception) {
                null to null
            }
        }
    }

    suspend fun saveInPlace(context: Context, uri: Uri, markdown: String): ExternalSaveResult =
        withContext(Dispatchers.IO) {
            val bytes = markdown.toByteArray(Charsets.UTF_8)
            try {
                val out = try {
                    context.contentResolver.openOutputStream(uri, "wt")
                } catch (_: IllegalArgumentException) {
                    null
                } catch (_: FileNotFoundException) {
                    null
                } ?: context.contentResolver.openOutputStream(uri, "w")
                    ?: return@withContext ExternalSaveResult.ReadOnlyFallback(
                        "该来源文件不支持原位保存，可「另存为 .md」或「导入到书架」"
                    )
                out.use { stream ->
                    stream.write(bytes)
                    stream.flush()
                }
                ExternalSaveResult.Success
            } catch (_: SecurityException) {
                ExternalSaveResult.ReadOnlyFallback("该来源文件不支持原位保存，可「另存为 .md」或「导入到书架」")
            } catch (_: UnsupportedOperationException) {
                ExternalSaveResult.ReadOnlyFallback("该来源文件不支持原位保存，可「另存为 .md」或「导入到书架」")
            } catch (e: Exception) {
                ExternalSaveResult.Error("保存失败：${e.localizedMessage ?: e.javaClass.simpleName}")
            }
        }

    suspend fun saveAsNewDocument(context: Context, targetUri: Uri, markdown: String): Boolean =
        withContext(Dispatchers.IO) {
            val bytes = markdown.toByteArray(Charsets.UTF_8)
            try {
                val out = try {
                    context.contentResolver.openOutputStream(targetUri, "wt")
                } catch (_: IllegalArgumentException) {
                    null
                } catch (_: FileNotFoundException) {
                    null
                } ?: context.contentResolver.openOutputStream(targetUri, "w")
                    ?: return@withContext false
                out.use { stream ->
                    stream.write(bytes)
                    stream.flush()
                }
                true
            } catch (_: Exception) {
                false
            }
        }
}
