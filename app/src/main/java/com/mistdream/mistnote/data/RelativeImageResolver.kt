package com.mistdream.mistnote.data

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap

data class ImageResolutionContext(
    val mdFileDir: File? = null,
    val matchedTreeUri: Uri? = null,
    val mdRelDirInTree: String = "",
    val allAuthorizedTreeUris: List<Uri> = emptyList(),
    val hasAllFilesAccess: Boolean = false,
    val storageRootDir: File? = null
)

sealed interface ResolvedImageSource {
    data class LocalFile(val file: File) : ResolvedImageSource
    data class ContentUri(val uri: Uri) : ResolvedImageSource
    data object NeedsStoragePermission : ResolvedImageSource
    data object NotFound : ResolvedImageSource
}

private data class LocalDirIndex(
    val byRelPathLower: Map<String, File>,
    val byFileNameLower: Map<String, List<Pair<String, File>>>
)

object LocalFileIndexCache {
    private const val MAX_INDEXED_FILES = 8_000
    private val SKIP_DIR_NAMES = setOf(".git", ".trash", ".obsidian")
    private val PRIORITY_TOP_DIRS = listOf(
        "Obsidian", "Documents", "Download", "Notes", "MistNote", "Pictures", "DCIM"
    )
    private val cache = ConcurrentHashMap<String, LocalDirIndex>()

    fun invalidate(rootDir: File) {
        cache.remove(rootDir.absolutePath)
    }

    fun invalidateAll() {
        cache.clear()
    }

    private fun getOrBuild(rootDir: File): LocalDirIndex? {
        val key = rootDir.absolutePath
        cache[key]?.let { return it }
        if (!rootDir.exists() || !rootDir.isDirectory) return null

        val byRel = linkedMapOf<String, File>()
        val byName = linkedMapOf<String, MutableList<Pair<String, File>>>()
        var count = 0

        fun walk(dir: File, prefix: String, isStorageRoot: Boolean) {
            if (count >= MAX_INDEXED_FILES) return
            val children = try {
                dir.listFiles()
            } catch (_: Exception) {
                null
            } ?: return

            val ordered = if (isStorageRoot) {
                children.sortedBy { child ->
                    val idx = PRIORITY_TOP_DIRS.indexOfFirst { it.equals(child.name, ignoreCase = true) }
                    if (idx >= 0) idx else PRIORITY_TOP_DIRS.size
                }
            } else {
                children.toList()
            }

            for (child in ordered) {
                if (count >= MAX_INDEXED_FILES) return
                val name = child.name
                if (child.isDirectory) {
                    if (name.lowercase() in SKIP_DIR_NAMES) continue
                    if (isStorageRoot) {
                        if (name.equals("Android", ignoreCase = true) || name.startsWith(".")) continue
                    }
                    val nextPrefix = if (prefix.isEmpty()) name else "$prefix/$name"
                    walk(child, nextPrefix, isStorageRoot = false)
                } else {
                    if (!RelativeImageResolver.isImageExtension(name)) continue
                    val rel = if (prefix.isEmpty()) name else "$prefix/$name"
                    byRel[rel.lowercase()] = child
                    byName.getOrPut(name.lowercase()) { mutableListOf() }.add(rel to child)
                    count++
                }
            }
        }

        val isRoot = rootDir.name == "0" && rootDir.parentFile?.name == "emulated"
        walk(rootDir, "", isStorageRoot = isRoot)
        val index = LocalDirIndex(byRelPathLower = byRel, byFileNameLower = byName)
        cache[key] = index
        return index
    }

    internal fun findByObsidianTarget(rootDir: File, decodedTarget: String): File? {
        val index = getOrBuild(rootDir) ?: return null
        val targetLower = decodedTarget.replace('\\', '/').trim('/').lowercase()
        if (targetLower.isEmpty()) return null
        index.byRelPathLower[targetLower]?.let { if (it.exists()) return it }

        val fileNameLower = targetLower.substringAfterLast('/')
        val candidates = index.byFileNameLower[fileNameLower].orEmpty().filter { it.second.exists() }
        if (candidates.isEmpty()) return null
        if (candidates.size == 1) return candidates.first().second

        val suffixMatches = candidates.filter { (rel, _) ->
            val r = rel.lowercase()
            r == targetLower || r.endsWith("/$targetLower")
        }
        val pool = suffixMatches.ifEmpty { candidates }
        return pool.minByOrNull { it.first.length }?.second
    }

    internal fun findInStorageRoot(storageRoot: File, decodedTarget: String): File? {
        return findByObsidianTarget(storageRoot, decodedTarget)
    }
}

private data class DocumentTreeIndex(
    val byRelPathLower: Map<String, Uri>,
    val byFileNameLower: Map<String, List<Pair<String, Uri>>>,
    val createdAtMs: Long = System.currentTimeMillis()
)

object DocumentTreeIndexCache {
    private const val MAX_INDEXED_FILES = 6_000
    private val SKIP_DIRS = setOf(".git", ".obsidian", ".trash")
    private val cache = ConcurrentHashMap<String, DocumentTreeIndex>()

    fun invalidate(treeUri: Uri) {
        cache.remove(treeUri.toString())
    }

    fun invalidateAll() {
        cache.clear()
    }

    private fun getOrBuild(context: Context, treeUri: Uri): DocumentTreeIndex? {
        val key = treeUri.toString()
        cache[key]?.let { return it }

        val rootDoc = try {
            DocumentFile.fromTreeUri(context, treeUri)
        } catch (_: Exception) {
            null
        } ?: return null
        if (!rootDoc.exists() || !rootDoc.canRead()) return null

        val byRelPath = linkedMapOf<String, Uri>()
        val byFileName = linkedMapOf<String, MutableList<Pair<String, Uri>>>()
        var count = 0

        fun walk(dir: DocumentFile, prefix: String) {
            if (count >= MAX_INDEXED_FILES) return
            val children = try {
                dir.listFiles()
            } catch (_: Exception) {
                emptyArray()
            }
            for (child in children) {
                if (count >= MAX_INDEXED_FILES) return
                val name = child.name ?: continue
                if (name == ".DS_Store") continue
                if (child.isDirectory) {
                    if (name.lowercase() in SKIP_DIRS) continue
                    val nextPrefix = if (prefix.isEmpty()) name else "$prefix/$name"
                    walk(child, nextPrefix)
                } else {
                    val relPath = if (prefix.isEmpty()) name else "$prefix/$name"
                    val relLower = relPath.lowercase()
                    val fileLower = name.lowercase()
                    val childUri = child.uri
                    byRelPath[relLower] = childUri
                    byFileName.getOrPut(fileLower) { mutableListOf() }.add(relPath to childUri)
                    count++
                }
            }
        }

        walk(rootDoc, "")
        val index = DocumentTreeIndex(byRelPathLower = byRelPath, byFileNameLower = byFileName)
        cache[key] = index
        return index
    }

    internal fun findByRelativePath(context: Context, treeUri: Uri, normalizedRelPath: String): Uri? {
        val index = getOrBuild(context, treeUri) ?: return null
        return index.byRelPathLower[normalizedRelPath.lowercase()]
    }

    internal fun findByObsidianTarget(context: Context, treeUri: Uri, decodedTarget: String): Uri? {
        val index = getOrBuild(context, treeUri) ?: return null
        val targetLower = decodedTarget.replace('\\', '/').trim('/').lowercase()
        if (targetLower.isEmpty()) return null
        index.byRelPathLower[targetLower]?.let { return it }

        val fileNameLower = targetLower.substringAfterLast('/')
        val candidates = index.byFileNameLower[fileNameLower].orEmpty()
        if (candidates.isEmpty()) return null
        if (candidates.size == 1) return candidates.first().second

        val suffixMatches = candidates.filter { (rel, _) ->
            val r = rel.lowercase()
            r == targetLower || r.endsWith("/$targetLower")
        }
        val pool = suffixMatches.ifEmpty { candidates }
        return pool.minByOrNull { it.first.length }?.second
    }
}

object RelativeImageResolver {

    private val IMAGE_EXTENSIONS = setOf(
        ".png", ".jpg", ".jpeg", ".webp", ".gif", ".bmp", ".svg", ".avif", ".heic"
    )
    private val STANDARD_IMAGE_REGEX = Regex("""!\[([^]]*)]\(([^)\r\n]+)\)""")
    private val WIKI_IMAGE_REGEX = Regex("""!\[\[([^\[\]\r\n]+)]]""")
    private val TITLE_SUFFIX_REGEX = Regex("""^(.+?)\s+(["'].*["'])$""")
    private val DIMENSION_ALIAS_REGEX = Regex("""^\d+(x\d+)?$""", RegexOption.IGNORE_CASE)
    private val COMMON_ATTACHMENT_DIRS = listOf(
        "attachments", "assets", "images", "media", "img", "附件", "图片"
    )
    private val FILE_PROVIDER_ROOT_PREFIXES = listOf(
        "/external_files/",
        "/external_storage_root/",
        "/external_path/",
        "/external/",
        "/files_root/"
    )

    fun hasAllFilesAccess(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun createAllFilesAccessIntent(context: Context): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appIntent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            return if (appIntent.resolveActivity(context.packageManager) != null) {
                appIntent
            } else {
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
            }
        }
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
    }

    /**
     * Pure JVM-testable inference of the real local filesystem path from common `file://`,
     * SAF `com.android.externalstorage.documents`, and OEM `FileProvider` `content://` URIs.
     */
    fun inferExternalFilePathFromUriString(
        uriString: String,
        externalStorageRoot: String = "/storage/emulated/0"
    ): String? {
        val cleanRoot = externalStorageRoot.trimEnd('/')
        val withoutFrag = uriString.substringBefore('#').substringBefore('?').trim()
        if (withoutFrag.isEmpty()) return null

        if (withoutFrag.startsWith("file://", ignoreCase = true)) {
            val rawPath = withoutFrag.removePrefix("file://")
                .replaceFirst(Regex("^file://", RegexOption.IGNORE_CASE), "")
            val decoded = try {
                URLDecoder.decode(rawPath.replace("+", "%2B"), "UTF-8")
            } catch (_: Exception) {
                rawPath
            }
            return decoded.takeIf { it.startsWith("/") }
        }

        val extVol = extractExternalStorageVolumeAndPath(withoutFrag)
        if (extVol != null) {
            val (vol, relPath) = extVol
            if (relPath.isEmpty()) return null
            return if (vol.equals("primary", ignoreCase = true)) {
                "$cleanRoot/$relPath"
            } else {
                "/storage/$vol/$relPath"
            }
        }

        if (!withoutFrag.startsWith("content://", ignoreCase = true)) return null
        val afterScheme = withoutFrag.substringAfter("://")
        val slashIdx = afterScheme.indexOf('/')
        if (slashIdx < 0) return null
        val rawPath = afterScheme.substring(slashIdx)
        val decodedPath = try {
            URLDecoder.decode(rawPath.replace("+", "%2B"), "UTF-8")
        } catch (_: Exception) {
            rawPath
        }.replace('\\', '/')

        val emulatedIdx = decodedPath.indexOf("/storage/emulated/")
        if (emulatedIdx >= 0) {
            return decodedPath.substring(emulatedIdx)
        }
        val sdcardIdx = decodedPath.indexOf("/sdcard/")
        if (sdcardIdx >= 0) {
            val rel = decodedPath.substring(sdcardIdx + "/sdcard/".length).trimStart('/')
            return if (rel.isNotEmpty()) "$cleanRoot/$rel" else null
        }
        if (decodedPath.startsWith("/root/storage/", ignoreCase = true)) {
            return decodedPath.removePrefix("/root")
        }
        for (prefix in FILE_PROVIDER_ROOT_PREFIXES) {
            if (decodedPath.startsWith(prefix, ignoreCase = true)) {
                val rel = decodedPath.substring(prefix.length).trimStart('/')
                if (rel.isNotEmpty()) return "$cleanRoot/$rel"
            }
        }
        return null
    }

    fun inferLocalFileFromUri(context: Context, uri: Uri): File? {
        val extRoot = try {
            Environment.getExternalStorageDirectory().absolutePath
        } catch (_: Exception) {
            "/storage/emulated/0"
        }

        inferExternalFilePathFromUriString(uri.toString(), extRoot)?.let { path ->
            val candidate = File(path)
            if (candidate.exists() && candidate.isFile) return candidate
        }

        if (!uri.scheme.equals("content", ignoreCase = true)) return null

        // OEM FileProvider heuristic: strip 1 or 2 leading alias segments and check against external storage root
        val decodedPath = uri.path?.replace('\\', '/')?.trim('/') ?: ""
        if (decodedPath.isNotEmpty()) {
            val segs = decodedPath.split('/').filter { it.isNotEmpty() }
            for (dropCount in listOf(1, 2)) {
                if (segs.size > dropCount) {
                    val candidate = File(extRoot, segs.drop(dropCount).joinToString("/"))
                    if (candidate.exists() && candidate.isFile) return candidate
                }
            }
        }

        // MediaStore DATA fallback
        try {
            context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(MediaStore.MediaColumns.DATA)
                    val p = if (idx >= 0 && !c.isNull(idx)) c.getString(idx) else null
                    if (!p.isNullOrBlank()) {
                        val f = File(p)
                        if (f.exists() && f.isFile) return f
                    }
                }
            }
        } catch (_: Exception) {
        }

        // MediaStore RELATIVE_PATH + DISPLAY_NAME fallback
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val cols = arrayOf(MediaStore.MediaColumns.RELATIVE_PATH, OpenableColumns.DISPLAY_NAME)
                context.contentResolver.query(uri, cols, null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val relIdx = c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                        val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val rel = if (relIdx >= 0 && !c.isNull(relIdx)) c.getString(relIdx) else null
                        val name = if (nameIdx >= 0 && !c.isNull(nameIdx)) c.getString(nameIdx) else null
                        if (!rel.isNullOrBlank() && !name.isNullOrBlank()) {
                            val f = File(File(extRoot, rel), name)
                            if (f.exists() && f.isFile) return f
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    /**
     * Resolves a decoded relative or Obsidian WikiLink image target against native [File] storage.
     * Works transparently inside `.nomedia` folders when All Files Access is granted.
     */
    fun resolveInLocalFileSystem(
        decodedPath: String,
        mdFileDir: File?,
        storageRootDir: File?
    ): File? {
        val cleanRel = decodedPath.replace('\\', '/').removePrefix("./").trimStart('/')
        if (cleanRel.isEmpty()) return null

        if (mdFileDir != null && mdFileDir.exists() && mdFileDir.isDirectory) {
            // 1. Direct relative path from the .md file's directory
            val direct = try {
                File(mdFileDir, decodedPath).canonicalFile
            } catch (_: Exception) {
                File(mdFileDir, decodedPath)
            }
            if (direct.exists() && direct.isFile) return direct

            // 2. Detect Obsidian Vault root by walking up for `.obsidian/`
            var cursor: File? = mdFileDir
            var vaultRoot: File? = null
            var depth = 0
            val stopAt = storageRootDir?.canonicalPath
            while (cursor != null && depth <= 8) {
                val obsDir = File(cursor, ".obsidian")
                if (obsDir.exists() && obsDir.isDirectory) {
                    vaultRoot = cursor
                    break
                }
                if (stopAt != null && cursor.canonicalPath == stopAt) break
                cursor = cursor.parentFile
                depth++
            }
            if (vaultRoot != null) {
                val fromVault = File(vaultRoot, cleanRel)
                if (fromVault.exists() && fromVault.isFile) return fromVault
                LocalFileIndexCache.findByObsidianTarget(vaultRoot, cleanRel)?.let { return it }
            }

            // 3. Common attachment subdirectories in mdFileDir and its parent
            val bases = listOfNotNull(mdFileDir, mdFileDir.parentFile)
            val fileName = cleanRel.substringAfterLast('/')
            for (base in bases) {
                for (sub in COMMON_ATTACHMENT_DIRS) {
                    val candidate1 = File(File(base, sub), cleanRel)
                    if (candidate1.exists() && candidate1.isFile) return candidate1
                    val candidate2 = File(File(base, sub), fileName)
                    if (candidate2.exists() && candidate2.isFile) return candidate2
                }
            }

            // 4. Recursive search inside mdFileDir
            LocalFileIndexCache.findByObsidianTarget(mdFileDir, cleanRel)?.let { return it }
        }

        // 5. Fallback search across external storage root (for opaque OEM FileProvider URIs)
        if (storageRootDir != null && storageRootDir.exists() && storageRootDir.isDirectory) {
            LocalFileIndexCache.findInStorageRoot(storageRootDir, cleanRel)?.let { return it }
        }

        return null
    }

    fun isImageExtension(rawPath: String): Boolean {
        val cleaned = unwrapAndDecodeImagePath(rawPath).substringBefore('#').substringBefore('?').trim()
        val dotIdx = cleaned.lastIndexOf('.')
        if (dotIdx < 0) return false
        val ext = cleaned.substring(dotIdx).lowercase()
        return ext in IMAGE_EXTENSIONS
    }

    fun isRemoteOrSpecialUri(raw: String): Boolean {
        val lower = raw.trim().lowercase()
        return lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("mailto:") ||
            lower.startsWith("tel:") ||
            lower.startsWith("data:") ||
            lower.startsWith("#")
    }

    fun unwrapAndDecodeImagePath(rawPath: String): String {
        val trimmed = rawPath.trim()
        val unwrapped = if (trimmed.startsWith("<") && trimmed.endsWith(">") && trimmed.length >= 2) {
            trimmed.substring(1, trimmed.length - 1).trim()
        } else {
            trimmed
        }
        val decoded = if ('%' in unwrapped) {
            try {
                // Preserve literal '+' characters when decoding percent-encoded paths
                URLDecoder.decode(unwrapped.replace("+", "%2B"), "UTF-8")
            } catch (_: Exception) {
                unwrapped
            }
        } else {
            unwrapped
        }
        return decoded.replace('\\', '/')
    }

    fun parseStandardImageTargetAndMeta(rawInside: String): Triple<String, String?, Boolean> {
        val trimmed = rawInside.trim()
        val titleMatch = TITLE_SUFFIX_REGEX.matchEntire(trimmed)
        val rawPathPart = (titleMatch?.groupValues?.get(1) ?: trimmed).trim()
        val rawTitle = titleMatch?.groupValues?.get(2)?.trim()
        val isAngle = rawPathPart.startsWith("<") && rawPathPart.endsWith(">") && rawPathPart.length >= 2
        val path = if (isAngle) rawPathPart.substring(1, rawPathPart.length - 1).trim() else rawPathPart
        return Triple(path, rawTitle, isAngle)
    }

    fun deriveWikiImageAlt(target: String, aliasOrWidth: String?): String {
        val cleanAlias = aliasOrWidth?.trim()?.takeIf { it.isNotEmpty() }
        return if (cleanAlias != null && !DIMENSION_ALIAS_REGEX.matches(cleanAlias)) {
            cleanAlias
        } else {
            target.replace('\\', '/').substringAfterLast('/')
        }
    }

    /**
     * Folds `.` and `..` segments relative to [baseDir]. Returns `null` if `..` escapes the root.
     */
    fun normalizeRelativePath(baseDir: String, relativePath: String): String? {
        val baseClean = baseDir.replace('\\', '/').trim('/')
        val relClean = relativePath.replace('\\', '/').trimStart('/')
        if (relClean.isEmpty()) return null

        val stack = ArrayDeque<String>()
        if (baseClean.isNotEmpty()) {
            for (seg in baseClean.split('/')) {
                if (seg.isEmpty() || seg == ".") continue
                if (seg == "..") {
                    if (stack.isEmpty()) return null
                    stack.removeLast()
                } else {
                    stack.addLast(seg)
                }
            }
        }
        for (seg in relClean.split('/')) {
            if (seg.isEmpty() || seg == ".") continue
            if (seg == "..") {
                if (stack.isEmpty()) return null
                stack.removeLast()
            } else {
                stack.addLast(seg)
            }
        }
        return if (stack.isEmpty()) null else stack.joinToString("/")
    }

    /**
     * Parses `com.android.externalstorage.documents` document/tree URIs into `(volume, relativePath)`.
     * Implemented in pure Kotlin so it runs identically on Android and JVM unit tests.
     */
    fun extractExternalStorageVolumeAndPath(uriString: String): Pair<String, String>? {
        val authorityMarker = "content://com.android.externalstorage.documents/"
        if (!uriString.startsWith(authorityMarker, ignoreCase = true)) return null
        val rest = uriString.substring(authorityMarker.length)
        val docIdEncoded = when {
            rest.contains("/document/") -> rest.substringAfter("/document/")
            rest.startsWith("document/") -> rest.removePrefix("document/")
            rest.startsWith("tree/") -> rest.removePrefix("tree/")
            else -> return null
        }.substringBefore('?').substringBefore('#')

        val decoded = try {
            URLDecoder.decode(docIdEncoded.replace("+", "%2B"), "UTF-8")
        } catch (_: Exception) {
            docIdEncoded
        }
        val colonIdx = decoded.indexOf(':')
        if (colonIdx <= 0) return null
        val volume = decoded.substring(0, colonIdx).trim()
        val path = decoded.substring(colonIdx + 1).replace('\\', '/').trim('/')
        return volume to path
    }

    /**
     * If [docVolumeAndPath] resides inside [treeVolumeAndPath], returns the directory containing the
     * document relative to the tree root (`""` when the document sits directly in the tree root),
     * or `null` if the document is outside the tree.
     */
    fun computeRelativeDirWithinTree(
        docVolumeAndPath: Pair<String, String>,
        treeVolumeAndPath: Pair<String, String>
    ): String? {
        if (!docVolumeAndPath.first.equals(treeVolumeAndPath.first, ignoreCase = true)) return null
        val docPath = docVolumeAndPath.second.replace('\\', '/').trim('/')
        val treePath = treeVolumeAndPath.second.replace('\\', '/').trim('/')
        val relFile = when {
            treePath.isEmpty() -> docPath
            docPath == treePath -> ""
            docPath.startsWith("$treePath/") -> docPath.removePrefix("$treePath/")
            else -> return null
        }
        return if ('/' in relFile) relFile.substringBeforeLast('/') else ""
    }

    fun formatTreeUriDisplayName(uriString: String): String {
        val ext = extractExternalStorageVolumeAndPath(uriString)
        if (ext != null) {
            val volLabel = if (ext.first.equals("primary", ignoreCase = true)) "内部存储" else ext.first
            return if (ext.second.isEmpty()) volLabel else "$volLabel/${ext.second}"
        }
        return try {
            URLDecoder.decode(uriString.substringAfterLast('/').replace("+", "%2B"), "UTF-8")
        } catch (_: Exception) {
            uriString
        }
    }

    fun extractAllImageTargets(markdown: String): List<String> {
        val targets = mutableListOf<String>()
        for (m in STANDARD_IMAGE_REGEX.findAll(markdown)) {
            val (path, _, _) = parseStandardImageTargetAndMeta(m.groupValues[2])
            if (path.isNotBlank()) targets.add(path)
        }
        for (m in WIKI_IMAGE_REGEX.findAll(markdown)) {
            val inside = m.groupValues[1]
            val target = inside.substringBefore('|').trim()
            if (target.isNotBlank() && isImageExtension(target)) {
                targets.add(target)
            }
        }
        return targets
    }

    fun hasRelativeImageTargets(markdown: String): Boolean {
        return extractAllImageTargets(markdown).any { raw ->
            val decoded = unwrapAndDecodeImagePath(raw)
            val lower = decoded.lowercase()
            !isRemoteOrSpecialUri(decoded) &&
                !lower.startsWith("content://") &&
                !lower.startsWith("file://") &&
                !decoded.startsWith("/")
        }
    }

    fun buildContextForExternalUri(
        context: Context,
        mdUri: Uri,
        authorizedTreeUriStrings: List<String>
    ): ImageResolutionContext {
        val hasAccess = hasAllFilesAccess(context)
        val storageRoot = if (hasAccess) {
            try {
                Environment.getExternalStorageDirectory()
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        val inferredFile = if (hasAccess || mdUri.scheme.equals("file", ignoreCase = true)) {
            inferLocalFileFromUri(context, mdUri)
        } else {
            null
        }
        val mdFileDir = inferredFile?.parentFile ?: if (mdUri.scheme.equals("file", ignoreCase = true)) {
            mdUri.path?.let { File(it).parentFile }
        } else {
            null
        }
        val parsedTrees = authorizedTreeUriStrings.mapNotNull { raw ->
            try {
                raw to Uri.parse(raw)
            } catch (_: Exception) {
                null
            }
        }
        val docVolPath = extractExternalStorageVolumeAndPath(mdUri.toString())
        var bestMatchUri: Uri? = null
        var bestRelDir = ""
        var bestTreeDepth = -1

        if (docVolPath != null) {
            for ((raw, parsed) in parsedTrees) {
                val treeVolPath = extractExternalStorageVolumeAndPath(raw) ?: continue
                val relDir = computeRelativeDirWithinTree(docVolPath, treeVolPath) ?: continue
                val depth = treeVolPath.second.length
                if (depth > bestTreeDepth) {
                    bestTreeDepth = depth
                    bestMatchUri = parsed
                    bestRelDir = relDir
                }
            }
        }
        return ImageResolutionContext(
            mdFileDir = mdFileDir,
            matchedTreeUri = bestMatchUri,
            mdRelDirInTree = bestRelDir,
            allAuthorizedTreeUris = parsedTrees.map { it.second },
            hasAllFilesAccess = hasAccess,
            storageRootDir = storageRoot
        )
    }

    fun resolve(
        context: Context,
        rawPath: String,
        resCtx: ImageResolutionContext
    ): ResolvedImageSource {
        val trimmed = rawPath.trim()
        if (trimmed.isEmpty() || isRemoteOrSpecialUri(trimmed)) {
            return ResolvedImageSource.NotFound
        }

        val decoded = unwrapAndDecodeImagePath(trimmed)
        val lower = decoded.lowercase()

        // 1. Direct content:// URI
        if (lower.startsWith("content://")) {
            return try {
                ResolvedImageSource.ContentUri(Uri.parse(trimmed))
            } catch (_: Exception) {
                ResolvedImageSource.NotFound
            }
        }

        // 2. Absolute file path or file:// URI
        if (lower.startsWith("file://") || decoded.startsWith("/")) {
            val absPath = if (lower.startsWith("file://")) decoded.removePrefix("file://") else decoded
            val f = File(absPath)
            return if (f.exists() && f.isFile) ResolvedImageSource.LocalFile(f) else ResolvedImageSource.NotFound
        }

        // 3. Fast native File resolution (All Files Access or local file:// directory)
        if (resCtx.hasAllFilesAccess || resCtx.mdFileDir != null) {
            resolveInLocalFileSystem(decoded, resCtx.mdFileDir, resCtx.storageRootDir)?.let {
                return ResolvedImageSource.LocalFile(it)
            }
        }

        // 4. Optional legacy SAF tree fallback
        val matchedTree = resCtx.matchedTreeUri
        if (matchedTree != null) {
            val relInTree = normalizeRelativePath(resCtx.mdRelDirInTree, decoded)
            if (relInTree != null) {
                DocumentTreeIndexCache.findByRelativePath(context, matchedTree, relInTree)?.let {
                    return ResolvedImageSource.ContentUri(it)
                }
            }
        }

        val orderedTrees = buildList {
            if (matchedTree != null) add(matchedTree)
            resCtx.allAuthorizedTreeUris.forEach { if (it != matchedTree) add(it) }
        }
        val relFromRoot = normalizeRelativePath("", decoded)
        if (relFromRoot != null) {
            for (tree in orderedTrees) {
                DocumentTreeIndexCache.findByRelativePath(context, tree, relFromRoot)?.let {
                    return ResolvedImageSource.ContentUri(it)
                }
            }
        }

        val cleanTarget = decoded.removePrefix("./").trimStart('/')
        for (tree in orderedTrees) {
            DocumentTreeIndexCache.findByObsidianTarget(context, tree, cleanTarget)?.let {
                return ResolvedImageSource.ContentUri(it)
            }
        }

        // 5. Distinguish NeedsStoragePermission vs NotFound
        return if (!resCtx.hasAllFilesAccess && matchedTree == null) {
            ResolvedImageSource.NeedsStoragePermission
        } else {
            ResolvedImageSource.NotFound
        }
    }

    fun decodeSampledBitmap(
        context: Context,
        source: ResolvedImageSource,
        maxDimPx: Int = 2048
    ): Bitmap? {
        return when (source) {
            is ResolvedImageSource.LocalFile -> decodeSampledFile(source.file, maxDimPx)
            is ResolvedImageSource.ContentUri -> decodeSampledContentUri(context, source.uri, maxDimPx)
            else -> null
        }
    }

    private fun decodeSampledFile(file: File, maxDimPx: Int): Bitmap? {
        return try {
            if (!file.exists() || !file.isFile) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            while (bounds.outWidth / sample > maxDimPx || bounds.outHeight / sample > maxDimPx) {
                sample *= 2
            }
            BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeSampledContentUri(context: Context, uri: Uri, maxDimPx: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return null
            var sample = 1
            while (bounds.outWidth / sample > maxDimPx || bounds.outHeight / sample > maxDimPx) {
                sample *= 2
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        } catch (_: Exception) {
            null
        }
    }

    fun readImageBytes(
        context: Context,
        source: ResolvedImageSource,
        maxBytes: Long = 12L * 1024L * 1024L
    ): Pair<ByteArray, String>? {
        return try {
            when (source) {
                is ResolvedImageSource.LocalFile -> {
                    val f = source.file
                    if (!f.exists() || !f.isFile || f.length() > maxBytes) return null
                    f.readBytes() to f.name
                }
                is ResolvedImageSource.ContentUri -> {
                    val input = context.contentResolver.openInputStream(source.uri) ?: return null
                    val bytes = input.use { stream ->
                        val baos = ByteArrayOutputStream()
                        val buf = ByteArray(16 * 1024)
                        var total = 0L
                        while (true) {
                            val read = stream.read(buf)
                            if (read < 0) break
                            total += read
                            if (total > maxBytes) return null
                            baos.write(buf, 0, read)
                        }
                        baos.toByteArray()
                    }
                    val name = ExternalMarkdownHelper.queryDisplayName(context, source.uri)
                        ?: source.uri.lastPathSegment?.substringAfterLast('/')
                        ?: "image.png"
                    bytes to name
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun localizeMarkdownImagesForShelfImport(
        context: Context,
        markdown: String,
        resCtx: ImageResolutionContext,
        saveMedia: (ByteArray, String) -> String?
    ): String {
        val localizedByRaw = linkedMapOf<String, String>()

        fun localizeOne(rawTarget: String): String? {
            if (isRemoteOrSpecialUri(rawTarget)) return null
            localizedByRaw[rawTarget]?.let { return it }
            val resolved = resolve(context, rawTarget, resCtx)
            if (resolved is ResolvedImageSource.NeedsStoragePermission || resolved is ResolvedImageSource.NotFound) {
                return null
            }
            val (bytes, name) = readImageBytes(context, resolved) ?: return null
            val savedPath = saveMedia(bytes, name) ?: return null
            localizedByRaw[rawTarget] = savedPath
            return savedPath
        }

        val afterWiki = WIKI_IMAGE_REGEX.replace(markdown) { m ->
            val inside = m.groupValues[1]
            val pipeIdx = inside.indexOf('|')
            val target = (if (pipeIdx >= 0) inside.substring(0, pipeIdx) else inside).trim()
            val aliasOrWidth = if (pipeIdx >= 0) inside.substring(pipeIdx + 1).trim().takeIf { it.isNotEmpty() } else null
            if (!isImageExtension(target)) return@replace m.value
            val saved = localizeOne(target) ?: return@replace m.value
            val alt = deriveWikiImageAlt(target, aliasOrWidth)
            "![$alt]($saved)"
        }

        return STANDARD_IMAGE_REGEX.replace(afterWiki) { m ->
            val alt = m.groupValues[1]
            val (target, title, _) = parseStandardImageTargetAndMeta(m.groupValues[2])
            if (target.isEmpty() || isRemoteOrSpecialUri(target)) return@replace m.value
            val saved = localizeOne(target) ?: return@replace m.value
            val titleSuffix = title?.takeIf { it.isNotBlank() }?.let { " $it" } ?: ""
            "![$alt]($saved$titleSuffix)"
        }
    }
}
