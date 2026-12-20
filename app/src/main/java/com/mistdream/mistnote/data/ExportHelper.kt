package com.mistdream.mistnote.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.FileProvider
import com.mistdream.mistnote.data.webdav.LocalSyncRepoStore
import com.mistdream.mistnote.data.webdav.RemoteRepoManifest
import com.mistdream.mistnote.data.webdav.RemoteRepoNoteEntry
import com.mistdream.mistnote.data.webdav.RemoteTagSnapshot
import com.mistdream.mistnote.data.webdav.WebDavSyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.resume
import kotlin.math.roundToInt

data class LocalResourceRef(
    val sourceFile: File,
    val relativeZipPath: String
)

data class PreparedBundleExport(
    val safeTitle: String,
    val markdownContent: String,
    val resources: List<LocalResourceRef>
)

object ExportHelper {

    fun sanitizeFileName(rawTitle: String): String {
        val cleaned = rawTitle.trim().replace(Regex("""[\\/:*?"<>|\r\n]+"""), "_")
        return cleaned.ifBlank { "未命名笔记" }
    }

    fun prepareBundleExport(
        title: String,
        markdownBody: String,
        includeTitleHeading: Boolean = true
    ): PreparedBundleExport {
        val cleanTitle = title.ifBlank { "未命名笔记" }
        val safeTitle = sanitizeFileName(cleanTitle)
        val linkRegex = Regex("""(!?)\[([^]]*)]\(([^)\r\n]+)\)""")
        val pathMap = linkedMapOf<String, String>()
        val usedRelPaths = hashSetOf<String>()
        val resources = mutableListOf<LocalResourceRef>()

        val rewrittenBody = linkRegex.replace(markdownBody) { match ->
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
                lower.startsWith("#")

            if (isRemoteOrSpecial || unwrappedPath.isEmpty()) {
                return@replace match.value
            }

            val normalizedPath = if (lower.startsWith("file://")) {
                unwrappedPath.removePrefix("file://")
            } else {
                unwrappedPath
            }
            val candidateFile = File(normalizedPath)
            if (!candidateFile.exists() || !candidateFile.isFile) {
                return@replace match.value
            }

            val absKey = candidateFile.absolutePath
            val relZipPath = pathMap.getOrPut(absKey) {
                val baseName = candidateFile.name.ifBlank { "resource_${resources.size + 1}" }
                val dotIdx = baseName.lastIndexOf('.')
                val stem = if (dotIdx > 0) baseName.substring(0, dotIdx) else baseName
                val ext = if (dotIdx > 0) baseName.substring(dotIdx) else ""
                var uniqueName = baseName
                var seq = 1
                while ("media/$uniqueName" in usedRelPaths) {
                    uniqueName = "${stem}_${seq}$ext"
                    seq++
                }
                val rel = "media/$uniqueName"
                usedRelPaths.add(rel)
                resources.add(LocalResourceRef(candidateFile, rel))
                rel
            }

            "$bang[$altOrLabel]($relZipPath$titleSuffix)"
        }

        val fullContent = if (includeTitleHeading) "# $cleanTitle\n\n$rewrittenBody" else rewrittenBody
        return PreparedBundleExport(
            safeTitle = safeTitle,
            markdownContent = fullContent,
            resources = resources
        )
    }

    fun writeZipBundleToStream(outputStream: OutputStream, bundle: PreparedBundleExport) {
        ZipOutputStream(BufferedOutputStream(outputStream)).use { zos ->
            zos.putNextEntry(ZipEntry("${bundle.safeTitle}.md"))
            zos.write(bundle.markdownContent.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            bundle.resources.forEach { res ->
                zos.putNextEntry(ZipEntry(res.relativeZipPath))
                res.sourceFile.inputStream().use { input ->
                    input.copyTo(zos)
                }
                zos.closeEntry()
            }
        }
    }

    suspend fun writeMarkdownZipToUri(
        context: Context,
        uri: Uri,
        title: String,
        markdownBody: String,
        includeTitleHeading: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val bundle = prepareBundleExport(title, markdownBody, includeTitleHeading)
            val stream = context.contentResolver.openOutputStream(uri) ?: return@withContext false
            stream.use { out ->
                writeZipBundleToStream(out, bundle)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun writeMarkdownToUri(
        context: Context,
        uri: Uri,
        title: String,
        markdownBody: String,
        includeTitleHeading: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val content = if (includeTitleHeading) "# ${title.ifBlank { "未命名笔记" }}\n\n$markdownBody" else markdownBody
            context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                it.write(content)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun writeHtmlToUri(
        context: Context,
        uri: Uri,
        title: String,
        markdownBody: String,
        includeTitleHeading: Boolean = true,
        imageResolutionContext: ImageResolutionContext? = null
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val html = buildStyledHtml(
                title = title,
                markdownBody = markdownBody,
                includeTitleHeading = includeTitleHeading,
                context = context,
                imageResolutionContext = imageResolutionContext
            )
            context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                it.write(html)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun shareNote(
        context: Context,
        title: String,
        markdownBody: String,
        includeTitleHeading: Boolean = true
    ) {
        val bundle = prepareBundleExport(title, markdownBody, includeTitleHeading)
        val shareDir = File(context.cacheDir, "share_exports").apply { mkdirs() }
        val (exportFile, mimeType, chooserTitle) = if (bundle.resources.isNotEmpty()) {
            val zipFile = File(shareDir, "${bundle.safeTitle}.zip")
            zipFile.outputStream().use { out -> writeZipBundleToStream(out, bundle) }
            Triple(zipFile, "application/zip", "分享笔记压缩包")
        } else {
            val mdFile = File(shareDir, "${bundle.safeTitle}.md")
            mdFile.writeText(bundle.markdownContent, Charsets.UTF_8)
            Triple(mdFile, "text/markdown", "分享 Markdown 笔记")
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            exportFile
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_SUBJECT, bundle.safeTitle)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, chooserTitle))
    }

    suspend fun shareNoteAsync(
        context: Context,
        title: String,
        markdownBody: String,
        includeTitleHeading: Boolean = true
    ): Result<Unit> = runCatching {
        val (exportFile, mimeType, chooserTitle, safeTitle) = withContext(Dispatchers.IO) {
            val bundle = prepareBundleExport(title, markdownBody, includeTitleHeading)
            val shareDir = File(context.cacheDir, "share_exports").apply { mkdirs() }
            if (bundle.resources.isNotEmpty()) {
                val zipFile = File(shareDir, "${bundle.safeTitle}.zip")
                zipFile.outputStream().use { out -> writeZipBundleToStream(out, bundle) }
                listOf(zipFile, "application/zip", "分享笔记压缩包", bundle.safeTitle)
            } else {
                val mdFile = File(shareDir, "${bundle.safeTitle}.md")
                mdFile.writeText(bundle.markdownContent, Charsets.UTF_8)
                listOf(mdFile, "text/markdown", "分享 Markdown 笔记", bundle.safeTitle)
            }
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            exportFile as File
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType as String
            putExtra(Intent.EXTRA_SUBJECT, safeTitle as String)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        withContext(Dispatchers.Main) {
            context.startActivity(Intent.createChooser(shareIntent, chooserTitle as String))
        }
    }

    suspend fun shareHtmlNote(
        context: Context,
        title: String,
        markdownBody: String,
        imageResolutionContext: ImageResolutionContext? = null,
        includeTitleHeading: Boolean = true
    ): Result<Unit> = runCatching {
        val safeTitle = sanitizeFileName(title)
        val htmlFile = withContext(Dispatchers.IO) {
            val html = buildStyledHtml(
                title = title,
                markdownBody = markdownBody,
                includeTitleHeading = includeTitleHeading,
                context = context,
                imageResolutionContext = imageResolutionContext
            )
            val shareDir = File(context.cacheDir, "share_exports").apply { mkdirs() }
            File(shareDir, "$safeTitle.html").apply {
                writeText(html, Charsets.UTF_8)
            }
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            htmlFile
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/html"
            putExtra(Intent.EXTRA_SUBJECT, safeTitle)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        withContext(Dispatchers.Main) {
            context.startActivity(Intent.createChooser(shareIntent, "分享 HTML 网页笔记"))
        }
    }

    fun shareMarkdownFile(context: Context, diskFile: File, title: String) {
        if (!diskFile.exists()) return
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            diskFile
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/markdown"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "分享 Markdown 笔记"))
    }

    fun writeNotebookZipBundleToStream(
        outputStream: OutputStream,
        notebook: Notebook,
        notesWithBodies: List<Pair<NoteMeta, String>>,
        globalTags: List<NoteTag>
    ) {
        val tagMap = globalTags.associateBy { it.id }
        val usedMdNamesLower = hashSetOf<String>()
        val manifestNotes = mutableListOf<RemoteRepoNoteEntry>()

        ZipOutputStream(BufferedOutputStream(outputStream)).use { zos ->
            val coverFile = notebook.coverImageUri?.let { File(it) }?.takeIf { it.exists() && it.isFile }
            var coverRelPath: String? = null
            var coverSha256: String? = null
            if (coverFile != null) {
                val coverBytes = coverFile.readBytes()
                val hash = LocalSyncRepoStore.computeSha256Hex(coverBytes)
                val dotIdx = coverFile.name.lastIndexOf('.')
                val ext = if (dotIdx >= 0) coverFile.name.substring(dotIdx).lowercase().take(10) else ".jpg"
                val rel = ".mistnote-cover/${hash.take(24)}$ext"
                coverRelPath = rel
                coverSha256 = hash
                zos.putNextEntry(ZipEntry(rel))
                zos.write(coverBytes)
                zos.closeEntry()
            }

            val writtenMediaPaths = hashSetOf<String>()
            for ((note, body) in notesWithBodies) {
                val safeTitle = sanitizeFileName(note.title.ifBlank { "未命名笔记" })
                val shortId = note.id.take(4).ifBlank { "0000" }
                var mdFileName = "$safeTitle.md"
                if (mdFileName.lowercase() in usedMdNamesLower) {
                    mdFileName = "${safeTitle}_$shortId.md"
                }
                var seq = 2
                while (mdFileName.lowercase() in usedMdNamesLower) {
                    mdFileName = "${safeTitle}_${shortId}_$seq.md"
                    seq++
                }
                usedMdNamesLower.add(mdFileName.lowercase())

                val prepared = WebDavSyncManager.prepareNotePayload(
                    title = note.title,
                    bodyMarkdown = body,
                    maxAttachmentSizeMb = 0
                )
                zos.putNextEntry(ZipEntry(mdFileName))
                zos.write(prepared.fullMarkdown.toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                for (att in prepared.attachmentsToUpload) {
                    val entryPath = att.relativeMediaPath
                    if (entryPath in writtenMediaPaths) continue
                    writtenMediaPaths.add(entryPath)
                    zos.putNextEntry(ZipEntry(entryPath))
                    att.sourceFile.inputStream().use { input -> input.copyTo(zos) }
                    zos.closeEntry()
                }

                val tagSnaps = note.tagIds.mapNotNull { tid ->
                    tagMap[tid]?.let { RemoteTagSnapshot(it.name, it.colorArgb) }
                }
                manifestNotes.add(
                    RemoteRepoNoteEntry(
                        noteId = note.id,
                        remoteFolderName = "",
                        mdFileName = mdFileName,
                        title = note.title,
                        tags = tagSnaps,
                        isPinned = note.isPinned,
                        contentHash = prepared.contentSha256,
                        updatedAt = note.updatedAt
                    )
                )
            }

            val manifest = RemoteRepoManifest(
                schemaVersion = 1,
                notebookId = notebook.id,
                notebookName = notebook.name,
                remoteRepoDirName = sanitizeFileName(notebook.name.ifBlank { "默认分册" }),
                updatedAt = System.currentTimeMillis(),
                subtitle = notebook.subtitle,
                themeColor = notebook.themeColor,
                coverPattern = notebook.coverPattern.name,
                coverImageRelPath = coverRelPath,
                coverImageSha256 = coverSha256,
                notebookMetaUpdatedAt = notebook.updatedAt,
                notes = manifestNotes
            )
            zos.putNextEntry(ZipEntry(WebDavSyncManager.MANIFEST_FILE_NAME))
            zos.write(manifest.toJson().toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
    }

    fun shareNotebookZip(
        context: Context,
        notebook: Notebook,
        notesWithBodies: List<Pair<NoteMeta, String>>,
        globalTags: List<NoteTag>
    ) {
        val safeName = sanitizeFileName(notebook.name.ifBlank { "默认分册" })
        val shareDir = File(context.cacheDir, "share_exports").apply { mkdirs() }
        val zipFile = File(shareDir, "$safeName.zip")
        zipFile.outputStream().use { out ->
            writeNotebookZipBundleToStream(out, notebook, notesWithBodies, globalTags)
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            zipFile
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_SUBJECT, safeName)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "导出分册压缩包"))
    }

    fun printNoteAsPdf(
        context: Context,
        title: String,
        markdownBody: String,
        includeTitleHeading: Boolean = true,
        imageResolutionContext: ImageResolutionContext? = null
    ) {
        val html = buildStyledHtml(
            title = title,
            markdownBody = markdownBody,
            includeTitleHeading = includeTitleHeading,
            context = context,
            imageResolutionContext = imageResolutionContext
        )
        val webView = WebView(context)
        webView.settings.javaScriptEnabled = false
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
                val jobName = "MistNote_${title.ifBlank { "Note" }}"
                val adapter = view.createPrintDocumentAdapter(jobName)
                printManager.print(
                    jobName,
                    adapter,
                    PrintAttributes.Builder()
                        .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                        .build()
                )
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }

    suspend fun printNoteAsPdfAsync(
        context: Context,
        title: String,
        markdownBody: String,
        imageResolutionContext: ImageResolutionContext? = null,
        includeTitleHeading: Boolean = true
    ): Result<Unit> = runCatching {
        val html = withContext(Dispatchers.IO) {
            buildStyledHtml(
                title = title,
                markdownBody = markdownBody,
                includeTitleHeading = includeTitleHeading,
                context = context,
                imageResolutionContext = imageResolutionContext
            )
        }
        withContext(Dispatchers.Main) {
            val webView = WebView(context)
            webView.settings.javaScriptEnabled = false
            webView.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
                    val jobName = "MistNote_${title.ifBlank { "Note" }}"
                    val adapter = view.createPrintDocumentAdapter(jobName)
                    printManager.print(
                        jobName,
                        adapter,
                        PrintAttributes.Builder()
                            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                            .build()
                    )
                }
            }
            webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
        }
    }

    /**
     * Pure JVM-testable smart page-break calculator for multi-page PDF export.
     * Avoids slicing headings, paragraphs, table rows, code blocks, or images in half
     * whenever a block straddles the ideal page boundary and fits on a single page.
     */
    internal fun computePdfPageBreaks(
        totalHeight: Int,
        pageHeight: Int,
        blockBounds: List<Pair<Int, Int>>
    ): List<Int> {
        if (totalHeight <= 0 || pageHeight <= 0) {
            return listOf(0, totalHeight.coerceAtLeast(1))
        }
        val breaks = mutableListOf(0)
        var pageStart = 0
        while (pageStart + pageHeight < totalHeight) {
            val idealEnd = pageStart + pageHeight
            val minAcceptY = pageStart + (pageHeight * 0.25f).roundToInt()
            val straddlingTop = blockBounds
                .filter { (top, bottom) ->
                    top < idealEnd &&
                        bottom > idealEnd &&
                        (bottom - top) <= pageHeight &&
                        top > minAcceptY
                }
                .minOfOrNull { it.first }
            val nextEnd = if (straddlingTop != null && straddlingTop > pageStart) straddlingTop else idealEnd
            breaks.add(nextEnd)
            pageStart = nextEnd
        }
        breaks.add(totalHeight)
        return breaks
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    private suspend fun awaitVisualState(webView: WebView, timeoutMs: Long = 1_500L) {
        withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Unit> { cont ->
                var done = false
                webView.postVisualStateCallback(System.nanoTime(), object : WebView.VisualStateCallback() {
                    override fun onComplete(requestId: Long) {
                        if (!done && cont.isActive) {
                            done = true
                            cont.resume(Unit)
                        }
                    }
                })
            }
        }
    }

    suspend fun renderNoteToPdfFile(
        context: Context,
        outputFile: File,
        title: String,
        markdownBody: String,
        imageResolutionContext: ImageResolutionContext? = null,
        includeTitleHeading: Boolean = true
    ): Result<File> = runCatching {
        val html = withContext(Dispatchers.IO) {
            buildStyledHtml(
                title = title,
                markdownBody = markdownBody,
                includeTitleHeading = includeTitleHeading,
                context = context,
                imageResolutionContext = imageResolutionContext,
                forPdf = true
            )
        }

        val pageWidthPt = 595
        val pageHeightPt = 842
        val marginXPt = 36f
        val marginTopPt = 40f
        val marginBottomPt = 40f
        val contentWidthPt = pageWidthPt - marginXPt * 2f // 523f
        val contentHeightPt = pageHeightPt - marginTopPt - marginBottomPt // 762f
        val webWidthPx = 1046
        val webPageHeightPx = (webWidthPx * (contentHeightPt / contentWidthPt)).roundToInt() // 1524
        val ptPerPx = contentWidthPt / webWidthPx.toFloat() // 0.5f

        val pdfDocument = PdfDocument()
        try {
            withContext(Dispatchers.Main) {
                val activity = context.findActivity()
                val decorRoot = activity?.window?.decorView as? ViewGroup
                val webView = WebView(activity ?: context).apply {
                    settings.javaScriptEnabled = true
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    alpha = 0f
                    translationX = 100_000f
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                }

                try {
                    if (decorRoot != null) {
                        decorRoot.addView(webView, ViewGroup.LayoutParams(webWidthPx, webPageHeightPx))
                    } else {
                        webView.measure(
                            View.MeasureSpec.makeMeasureSpec(webWidthPx, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(webPageHeightPx, View.MeasureSpec.EXACTLY)
                        )
                        webView.layout(0, 0, webWidthPx, webPageHeightPx)
                    }

                    withTimeoutOrNull(10_000L) {
                        suspendCancellableCoroutine<Unit> { cont ->
                            var finished = false
                            webView.webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView, url: String?) {
                                    if (!finished && cont.isActive) {
                                        finished = true
                                        cont.resume(Unit)
                                    }
                                }
                            }
                            webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
                        }
                    }

                    awaitVisualState(webView)
                    delay(80L)

                    val metricsJson = withTimeoutOrNull(3_000L) {
                        suspendCancellableCoroutine<String?> { cont ->
                            val js = """
                                (function() {
                                  var docEl = document.documentElement;
                                  var body = document.body;
                                  var w = Math.max(docEl.clientWidth || 0, body.clientWidth || 0, 1);
                                  var h = Math.max(body.scrollHeight || 0, docEl.scrollHeight || 0, 1);
                                  var blocks = [];
                                  var els = document.querySelectorAll('h1,h2,h3,h4,h5,h6,p,li,tr,pre,blockquote,figure,.math-block,hr');
                                  for (var i = 0; i < els.length; i++) {
                                    var r = els[i].getBoundingClientRect();
                                    var top = Math.floor(r.top + window.scrollY);
                                    var bot = Math.ceil(r.bottom + window.scrollY);
                                    if (bot > top) blocks.push([top, bot]);
                                  }
                                  return JSON.stringify({w: w, h: h, b: blocks});
                                })();
                            """.trimIndent()
                            webView.evaluateJavascript(js) { raw ->
                                if (cont.isActive) cont.resume(raw)
                            }
                        }
                    }

                    var cssWidth = 680f
                    var totalCssHeight = 800
                    val blockBounds = mutableListOf<Pair<Int, Int>>()
                    if (!metricsJson.isNullOrBlank() && metricsJson != "null") {
                        try {
                            val unquoted = org.json.JSONTokener(metricsJson).nextValue() as? String ?: metricsJson
                            val obj = JSONObject(unquoted)
                            cssWidth = obj.optDouble("w", 680.0).toFloat().coerceAtLeast(1f)
                            totalCssHeight = obj.optInt("h", 800).coerceAtLeast(1)
                            val arr = obj.optJSONArray("b")
                            if (arr != null) {
                                for (i in 0 until arr.length()) {
                                    val pair = arr.optJSONArray(i) ?: continue
                                    if (pair.length() >= 2) {
                                        blockBounds.add(pair.optInt(0) to pair.optInt(1))
                                    }
                                }
                            }
                        } catch (_: Exception) {
                        }
                    }

                    val pxPerCssPx = webWidthPx.toFloat() / cssWidth
                    val maxPageCssH = (webPageHeightPx / pxPerCssPx).toInt().coerceAtLeast(120)
                    val breaksCss = computePdfPageBreaks(totalCssHeight, maxPageCssH, blockBounds)
                    val totalPages = (breaksCss.size - 1).coerceAtLeast(1)

                    val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.parseColor("#8C95A6")
                        textSize = 9.5f
                        textAlign = Paint.Align.CENTER
                    }
                    val bgPaint = Paint().apply { color = Color.WHITE }

                    for (i in 0 until totalPages) {
                        val startYPx = (breaksCss[i] * pxPerCssPx).roundToInt()
                        val endYPx = (breaksCss[i + 1] * pxPerCssPx).roundToInt().coerceAtLeast(startYPx + 1)
                        val sliceHeightPt = ((endYPx - startYPx) * ptPerPx).coerceAtMost(contentHeightPt)

                        webView.scrollTo(0, startYPx)
                        awaitVisualState(webView)
                        val actualScrollY = webView.scrollY
                        val deltaPx = (startYPx - actualScrollY).coerceAtLeast(0)

                        val pageInfo = PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, i + 1).create()
                        val page = pdfDocument.startPage(pageInfo)
                        val canvas = page.canvas
                        canvas.drawRect(0f, 0f, pageWidthPt.toFloat(), pageHeightPt.toFloat(), bgPaint)

                        canvas.save()
                        canvas.clipRect(marginXPt, marginTopPt, pageWidthPt - marginXPt, marginTopPt + sliceHeightPt)
                        canvas.translate(marginXPt, marginTopPt - deltaPx * ptPerPx)
                        canvas.scale(ptPerPx, ptPerPx)
                        webView.draw(canvas)
                        canvas.restore()

                        canvas.drawText(
                            "${i + 1} / $totalPages",
                            pageWidthPt / 2f,
                            pageHeightPt - 18f,
                            footerPaint
                        )
                        pdfDocument.finishPage(page)
                    }
                } finally {
                    (webView.parent as? ViewGroup)?.removeView(webView)
                    webView.destroy()
                }
            }

            withContext(Dispatchers.IO) {
                outputFile.parentFile?.mkdirs()
                outputFile.outputStream().use { out ->
                    pdfDocument.writeTo(out)
                }
            }
            outputFile
        } finally {
            pdfDocument.close()
        }
    }

    suspend fun writePdfToUri(
        context: Context,
        uri: Uri,
        title: String,
        markdownBody: String,
        imageResolutionContext: ImageResolutionContext? = null,
        includeTitleHeading: Boolean = true
    ): Boolean {
        val shareDir = File(context.cacheDir, "share_exports").apply { mkdirs() }
        val tempFile = File(shareDir, "export_${System.currentTimeMillis()}.pdf")
        return try {
            val rendered = renderNoteToPdfFile(
                context = context,
                outputFile = tempFile,
                title = title,
                markdownBody = markdownBody,
                imageResolutionContext = imageResolutionContext,
                includeTitleHeading = includeTitleHeading
            )
            if (rendered.isFailure) return false
            withContext(Dispatchers.IO) {
                val out = context.contentResolver.openOutputStream(uri) ?: return@withContext false
                out.use { stream ->
                    tempFile.inputStream().use { input -> input.copyTo(stream) }
                }
                true
            }
        } catch (_: Exception) {
            false
        } finally {
            try { tempFile.delete() } catch (_: Exception) {}
        }
    }

    suspend fun sharePdfNote(
        context: Context,
        title: String,
        markdownBody: String,
        imageResolutionContext: ImageResolutionContext? = null,
        includeTitleHeading: Boolean = true
    ): Result<Unit> = runCatching {
        val safeTitle = sanitizeFileName(title)
        val shareDir = File(context.cacheDir, "share_exports").apply { mkdirs() }
        val pdfFile = File(shareDir, "$safeTitle.pdf")
        renderNoteToPdfFile(
            context = context,
            outputFile = pdfFile,
            title = title,
            markdownBody = markdownBody,
            imageResolutionContext = imageResolutionContext,
            includeTitleHeading = includeTitleHeading
        ).getOrThrow()

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_SUBJECT, safeTitle)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        withContext(Dispatchers.Main) {
            context.startActivity(Intent.createChooser(shareIntent, "分享 PDF 文档"))
        }
    }

    fun buildStyledHtml(
        title: String,
        markdownBody: String,
        includeTitleHeading: Boolean = true,
        context: Context? = null,
        imageResolutionContext: ImageResolutionContext? = null,
        forPdf: Boolean = false
    ): String {
        val escapedTitle = escapeHtml(title.ifBlank { "未命名笔记" })
        val titleHeadingHtml = if (includeTitleHeading) "<h1>$escapedTitle</h1>\n" else ""
        val bodyHtml = convertMarkdownToCleanHtml(markdownBody, context, imageResolutionContext)
        val mermaidScript = if (!forPdf && bodyHtml.contains("class=\"mermaid\"")) {
            "\n<script src=\"https://cdn.jsdelivr.net/npm/mermaid@10/dist/mermaid.min.js\"></script>\n<script>mermaid.initialize({startOnLoad:true});</script>"
        } else {
            ""
        }
        val viewportMeta = if (forPdf) {
            """<meta name="viewport" content="width=680, initial-scale=1.0">"""
        } else {
            """<meta name="viewport" content="width=device-width, initial-scale=1.0">"""
        }
        val bodyRule = if (forPdf) {
            """  body {
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Microsoft YaHei", sans-serif;
    margin: 0;
    padding: 0;
    line-height: 1.72;
    color: #1F2329;
    background: #FFFFFF;
  }"""
        } else {
            """  body {
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Microsoft YaHei", sans-serif;
    max-width: 780px;
    margin: 36px auto;
    padding: 0 24px;
    line-height: 1.75;
    color: #1F2329;
    background: #FFFFFF;
  }"""
        }
        return """
<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8">
$viewportMeta
<title>$escapedTitle</title>
<style>
$bodyRule
  h1 { font-size: 2.0em; border-bottom: 1px solid #EAEEF4; padding-bottom: 0.3em; margin-top: 0.5em; }
  h2 { font-size: 1.55em; border-bottom: 1px solid #F0F3F8; padding-bottom: 0.22em; margin-top: 1.4em; }
  h3 { font-size: 1.28em; margin-top: 1.2em; }
  code {
    font-family: "JetBrains Mono", Consolas, monospace;
    background: #F2F5FA;
    padding: 2px 6px;
    border-radius: 5px;
    font-size: 0.9em;
  }
  pre {
    background: #1E222A;
    color: #E6EDF3;
    padding: 16px;
    border-radius: 12px;
    overflow-x: auto;
  }
  pre code { background: transparent; color: inherit; padding: 0; }
  blockquote {
    margin: 16px 0;
    padding: 10px 16px;
    border-left: 4px solid #3B64B0;
    background: #F5F8FF;
    border-radius: 0 10px 10px 0;
  }
  mark { background: #FFE999; padding: 1px 4px; border-radius: 4px; }
  table { border-collapse: collapse; width: 100%; margin: 16px 0; }
  th, td { border: 1px solid #DCE2EC; padding: 9px 12px; }
  th { background: #F4F7FC; font-weight: 600; }
  .math-block {
    margin: 18px 0;
    padding: 14px 18px;
    background: #F7F9FC;
    border-radius: 12px;
    text-align: center;
    font-family: "Cambria Math", "Times New Roman", serif;
    font-size: 1.18em;
  }
  .math-inline {
    font-family: "Cambria Math", "Times New Roman", serif;
    font-style: italic;
    padding: 0 2px;
  }
  img { max-width: 100%; border-radius: 10px; margin: 12px 0; }
  hr { border: none; border-top: 1px solid #E3E8F0; margin: 24px 0; }
</style>
</head>
<body>
$titleHeadingHtml$bodyHtml$mermaidScript
</body>
</html>
        """.trimIndent()
    }

    private fun convertMarkdownToCleanHtml(
        md: String,
        context: Context? = null,
        imageResolutionContext: ImageResolutionContext? = null
    ): String {
        val lines = md.lines()
        val sb = StringBuilder()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()
            when {
                trimmed.isEmpty() -> i++
                trimmed == "---" || trimmed == "***" -> {
                    sb.append("<hr/>\n")
                    i++
                }
                trimmed == "[TOC]" -> {
                    sb.append("<div style='padding:12px 16px;background:#F4F7FC;border-radius:10px;margin:12px 0;'><strong>目录</strong><ul>")
                    lines.forEach { l ->
                        val m = Regex("^(#{1,6})\\s+(.+)$").find(l.trim())
                        if (m != null) {
                            sb.append("<li>${escapeHtml(m.groupValues[2])}</li>")
                        }
                    }
                    sb.append("</ul></div>\n")
                    i++
                }
                trimmed.startsWith("```") -> {
                    val lang = trimmed.removePrefix("```").trim()
                    i++
                    val codeLines = mutableListOf<String>()
                    while (i < lines.size && !lines[i].trim().startsWith("```")) {
                        codeLines.add(lines[i])
                        i++
                    }
                    if (i < lines.size) i++
                    if (lang.equals("mermaid", ignoreCase = true)) {
                        sb.append("<div class=\"mermaid\">${escapeHtml(codeLines.joinToString("\n"))}</div>\n")
                    } else {
                        sb.append("<pre><code>${escapeHtml(codeLines.joinToString("\n"))}</code></pre>\n")
                    }
                }
                trimmed.startsWith("$$") -> {
                    val latex = if (trimmed.endsWith("$$") && trimmed.length > 4) {
                        trimmed.removePrefix("$$").removeSuffix("$$").trim()
                    } else {
                        i++
                        val mathLines = mutableListOf<String>()
                        while (i < lines.size && !lines[i].trim().startsWith("$$")) {
                            mathLines.add(lines[i])
                            i++
                        }
                        mathLines.joinToString(" ")
                    }
                    i++
                    sb.append("<div class='math-block'>${latexToReadableHtml(latex)}</div>\n")
                }
                trimmed.startsWith("#") -> {
                    val m = Regex("^(#{1,6})\\s+(.+)$").find(trimmed)
                    if (m != null) {
                        val lv = m.groupValues[1].length
                        sb.append("<h$lv>${formatInlineHtml(m.groupValues[2])}</h$lv>\n")
                    } else {
                        sb.append("<p>${formatInlineHtml(trimmed)}</p>\n")
                    }
                    i++
                }
                trimmed.startsWith("|") && i + 1 < lines.size && lines[i + 1].trim().startsWith("|") -> {
                    val headers = trimmed.trim('|').split('|').map { it.trim() }
                    i += 2 // skip separator
                    sb.append("<table><thead><tr>")
                    headers.forEach { sb.append("<th>${formatInlineHtml(it)}</th>") }
                    sb.append("</tr></thead><tbody>")
                    while (i < lines.size && lines[i].trim().startsWith("|")) {
                        val cells = lines[i].trim().trim('|').split('|').map { it.trim() }
                        sb.append("<tr>")
                        cells.forEach { sb.append("<td>${formatInlineHtml(it)}</td>") }
                        sb.append("</tr>")
                        i++
                    }
                    sb.append("</tbody></table>\n")
                }
                trimmed.startsWith(">") -> {
                    val quoteLines = mutableListOf<String>()
                    while (i < lines.size && lines[i].trim().startsWith(">")) {
                        quoteLines.add(lines[i].trim().removePrefix(">").trim())
                        i++
                    }
                    sb.append("<blockquote>${quoteLines.joinToString("<br/>") { formatInlineHtml(it) }}</blockquote>\n")
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    sb.append("<ul>")
                    while (i < lines.size && (lines[i].trim().startsWith("- ") || lines[i].trim().startsWith("* "))) {
                        val content = lines[i].trim().drop(2)
                        val rendered = when {
                            content.startsWith("[x] ", ignoreCase = true) -> "&#9745; " + formatInlineHtml(content.drop(4))
                            content.startsWith("[ ] ") -> "&#9744; " + formatInlineHtml(content.drop(4))
                            else -> formatInlineHtml(content)
                        }
                        sb.append("<li>$rendered</li>")
                        i++
                    }
                    sb.append("</ul>\n")
                }
                Regex("^\\d+\\.\\s+.+").matches(trimmed) -> {
                    sb.append("<ol>")
                    while (i < lines.size && Regex("^\\d+\\.\\s+.+").matches(lines[i].trim())) {
                        val content = lines[i].trim().replaceFirst(Regex("^\\d+\\.\\s+"), "")
                        sb.append("<li>${formatInlineHtml(content)}</li>")
                        i++
                    }
                    sb.append("</ol>\n")
                }
                trimmed.startsWith("![[") && trimmed.endsWith("]]") -> {
                    val inside = trimmed.removePrefix("![[").removeSuffix("]]")
                    val pipeIdx = inside.indexOf('|')
                    val target = (if (pipeIdx >= 0) inside.substring(0, pipeIdx) else inside).trim()
                    val aliasOrWidth = if (pipeIdx >= 0) inside.substring(pipeIdx + 1).trim().takeIf { it.isNotEmpty() } else null
                    if (RelativeImageResolver.isImageExtension(target)) {
                        val alt = RelativeImageResolver.deriveWikiImageAlt(target, aliasOrWidth)
                        val src = encodeLocalImageIfPossible(target, context, imageResolutionContext)
                        val widthStyle = aliasOrWidth?.toIntOrNull()?.takeIf { it in 32..2400 }?.let { " style='max-width:${it}px;'" } ?: ""
                        sb.append("<figure><img src='$src' alt='${escapeHtml(alt)}'$widthStyle/><figcaption style='color:#667085;font-size:0.9em;'>${escapeHtml(alt)}</figcaption></figure>\n")
                    } else {
                        sb.append("<p>${formatInlineHtml(trimmed)}</p>\n")
                    }
                    i++
                }
                trimmed.startsWith("![") && trimmed.contains("](") && trimmed.endsWith(")") -> {
                    val alt = trimmed.substringAfter("![").substringBefore("](")
                    val rawInside = trimmed.substringAfter("](").substringBeforeLast(")")
                    val (path, _, _) = RelativeImageResolver.parseStandardImageTargetAndMeta(rawInside)
                    val src = encodeLocalImageIfPossible(path, context, imageResolutionContext)
                    sb.append("<figure><img src='$src' alt='${escapeHtml(alt)}'/><figcaption style='color:#667085;font-size:0.9em;'>${escapeHtml(alt)}</figcaption></figure>\n")
                    i++
                }
                else -> {
                    sb.append("<p>${formatInlineHtml(trimmed)}</p>\n")
                    i++
                }
            }
        }
        return sb.toString()
    }

    internal fun guessImageMimeType(pathOrName: String): String {
        val clean = pathOrName.substringBefore('#').substringBefore('?').lowercase()
        return when {
            clean.endsWith(".png") -> "image/png"
            clean.endsWith(".webp") -> "image/webp"
            clean.endsWith(".gif") -> "image/gif"
            clean.endsWith(".svg") -> "image/svg+xml"
            clean.endsWith(".bmp") -> "image/bmp"
            else -> "image/jpeg"
        }
    }

    private fun encodeLocalImageIfPossible(
        path: String,
        context: Context? = null,
        imageResolutionContext: ImageResolutionContext? = null
    ): String {
        val maxBytes = 6L * 1024L * 1024L
        if (context != null && imageResolutionContext != null) {
            val resolved = RelativeImageResolver.resolve(context, path, imageResolutionContext)
            val pair = RelativeImageResolver.readImageBytes(context, resolved, maxBytes = maxBytes)
            if (pair != null) {
                return try {
                    val b64 = Base64.encodeToString(pair.first, Base64.NO_WRAP)
                    val mime = guessImageMimeType(pair.second.ifBlank { path })
                    "data:$mime;base64,$b64"
                } catch (_: Exception) {
                    escapeHtml(path)
                }
            }
        }
        val decoded = RelativeImageResolver.unwrapAndDecodeImagePath(path)
        val localPath = if (decoded.lowercase().startsWith("file://")) decoded.removePrefix("file://") else decoded
        val file = File(localPath)
        if (!file.exists() || !file.isFile || file.length() > maxBytes) return escapeHtml(path)
        return try {
            val b64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
            val mime = guessImageMimeType(file.name)
            "data:$mime;base64,$b64"
        } catch (_: Exception) {
            escapeHtml(path)
        }
    }

    private fun formatInlineHtml(text: String): String {
        var s = escapeHtml(text)
        s = s.replace(Regex("\\$(.+?)\\$")) { "<span class='math-inline'>${latexToReadableHtml(it.groupValues[1])}</span>" }
        s = s.replace(Regex("`([^`]+)`"), "<code>$1</code>")
        s = s.replace(Regex("\\*\\*([^*]+)\\*\\*"), "<strong>$1</strong>")
        s = s.replace(Regex("\\*([^*]+)\\*"), "<em>$1</em>")
        s = s.replace(Regex("~~([^~]+)~~"), "<del>$1</del>")
        s = s.replace(Regex("==([^=]+)=="), "<mark>$1</mark>")
        s = s.replace(Regex("\\[([^]]+)]\\(([^)]+)\\)"), "<a href='$2'>$1</a>")
        return s
    }

    private fun latexToReadableHtml(latex: String): String {
        return escapeHtml(latex)
            .replace("\\implies", "&#10233;")
            .replace("\\impliedby", "&#10232;")
            .replace("\\iff", "&#10234;")
            .replace("\\Longrightarrow", "&#10233;")
            .replace("\\Longleftrightarrow", "&#10234;")
            .replace("\\longrightarrow", "&xrarr;")
            .replace("\\longleftarrow", "&xlarr;")
            .replace("\\rightleftharpoons", "&#8652;")
            .replace("\\therefore", "&there4;")
            .replace("\\because", "&#8757;")
            .replace("\\int", "&int;")
            .replace("\\sum", "&sum;")
            .replace("\\prod", "&prod;")
            .replace("\\infty", "&infin;")
            .replace("\\pi", "&pi;")
            .replace("\\theta", "&theta;")
            .replace("\\alpha", "&alpha;")
            .replace("\\beta", "&beta;")
            .replace("\\gamma", "&gamma;")
            .replace("\\Delta", "&Delta;")
            .replace("\\le", "&le;")
            .replace("\\leq", "&le;")
            .replace("\\ge", "&ge;")
            .replace("\\geq", "&ge;")
            .replace("\\neq", "&ne;")
            .replace("\\approx", "&asymp;")
            .replace("\\equiv", "&equiv;")
            .replace("\\in", "&isin;")
            .replace("\\notin", "&notin;")
            .replace("\\subseteq", "&sube;")
            .replace("\\forall", "&forall;")
            .replace("\\exists", "&exist;")
            .replace("\\Rightarrow", "&rArr;")
            .replace("\\Leftrightarrow", "&hArr;")
            .replace("\\to", "&rarr;")
            .replace("\\rightarrow", "&rarr;")
            .replace("\\times", "&times;")
            .replace("\\div", "&divide;")
            .replace("\\pm", "&plusmn;")
            .replace("\\cdots", "&#8943;")
            .replace("\\ldots", "&hellip;")
            .replace("\\vdots", "&#8942;")
            .replace("\\vdot", "&#8942;")
            .replace("\\ddots", "&#8945;")
            .replace("\\cdot", "&middot;")
            .replace(Regex("\\\\xrightarrow\\{([^{}]+)\\}"), "&mdash;[$1]&rarr;")
            .replace(Regex("\\\\frac\\{([^{}]+)\\}\\{([^{}]+)\\}"), "($1)/($2)")
            .replace(Regex("\\\\sqrt\\{([^{}]+)\\}"), "&radic;($1)")
            .replace(Regex("\\^\\{([^{}]+)\\}"), "<sup>$1</sup>")
            .replace(Regex("_\\{([^{}]+)\\}"), "<sub>$1</sub>")
    }

    private fun escapeHtml(raw: String): String =
        raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
