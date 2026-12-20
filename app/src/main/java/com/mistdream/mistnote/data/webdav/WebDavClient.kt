package com.mistdream.mistnote.data.webdav

import com.mistdream.mistnote.data.WebDavConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

data class WebDavOpResult(
    val success: Boolean,
    val code: Int,
    val message: String
)

data class WebDavPutResult(
    val success: Boolean,
    val code: Int,
    val etag: String?,
    val message: String,
    val lastModified: String? = null
)

data class WebDavRemoteEntry(
    val relativePath: String,
    val displayName: String,
    val isDirectory: Boolean,
    val contentLength: Long = 0L,
    val etag: String? = null,
    val lastModified: String? = null
)

interface WebDavTransport {
    suspend fun testAndEnsureRoot(config: WebDavConfig, rootDirName: String = "MistNote"): WebDavOpResult
    suspend fun ensureDirectory(config: WebDavConfig, relativePath: String): WebDavOpResult
    suspend fun stat(config: WebDavConfig, relativePath: String): RemoteStatResult
    suspend fun exists(config: WebDavConfig, relativePath: String): Boolean =
        stat(config, relativePath) is RemoteStatResult.Found
    suspend fun putBytes(
        config: WebDavConfig,
        relativePath: String,
        bytes: ByteArray,
        contentType: String = "application/octet-stream"
    ): WebDavPutResult
    suspend fun move(config: WebDavConfig, fromRelativePath: String, toRelativePath: String): WebDavOpResult
    suspend fun delete(config: WebDavConfig, relativePath: String): WebDavOpResult
    suspend fun listDirectoryDetailed(config: WebDavConfig, relativePath: String): RemoteListResult
    suspend fun listDirectory(config: WebDavConfig, relativePath: String): Result<List<WebDavRemoteEntry>> =
        when (val res = listDirectoryDetailed(config, relativePath)) {
            is RemoteListResult.Found -> Result.success(res.entries)
            RemoteListResult.NotFound -> Result.success(emptyList())
            is RemoteListResult.Error -> Result.failure(IllegalStateException(res.message))
        }
    suspend fun getBytes(config: WebDavConfig, relativePath: String): Result<ByteArray>
    fun invalidateDirCache(configId: String, relativePrefix: String? = null) {}
}

class OkHttpWebDavTransport(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
) : WebDavTransport {

    private val verifiedDirs = ConcurrentHashMap.newKeySet<String>()

    override fun invalidateDirCache(configId: String, relativePrefix: String?) {
        if (relativePrefix.isNullOrBlank()) {
            verifiedDirs.removeIf { it.startsWith("$configId|") }
        } else {
            val cleaned = relativePrefix.replace('\\', '/').trim('/')
            verifiedDirs.removeIf { key ->
                if (!key.startsWith("$configId|")) return@removeIf false
                val dir = key.substringAfter('|')
                dir == cleaned || dir.startsWith("$cleaned/")
            }
        }
    }

    companion object {
        private val XML_MEDIA_TYPE = "application/xml; charset=utf-8".toMediaType()
        private const val PROPFIND_BODY = """<?xml version="1.0" encoding="utf-8"?>
<d:propfind xmlns:d="DAV:">
  <d:prop>
    <d:resourcetype/>
    <d:getcontentlength/>
    <d:getetag/>
    <d:getlastmodified/>
    <d:displayname/>
  </d:prop>
</d:propfind>"""

        fun normalizeBaseUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return ""
            val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed
            } else {
                "https://$trimmed"
            }
            return withScheme.trimEnd('/')
        }

        fun encodeRelativePath(relativePath: String): String {
            val cleaned = relativePath.replace('\\', '/').trim('/')
            if (cleaned.isEmpty()) return ""
            return cleaned.split('/')
                .filter { it.isNotEmpty() }
                .joinToString("/") { segment ->
                    URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
                }
        }

        fun buildUrl(baseUrl: String, relativePath: String, asDirectory: Boolean = false): String {
            val base = normalizeBaseUrl(baseUrl)
            val encoded = encodeRelativePath(relativePath)
            val combined = if (encoded.isEmpty()) base else "$base/$encoded"
            return if (asDirectory && !combined.endsWith("/")) "$combined/" else combined
        }

        internal fun parsePropfindXml(
            xmlBytes: ByteArray,
            baseUrl: String,
            requestedRelativePath: String
        ): List<WebDavRemoteEntry> {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                try {
                    setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                } catch (_: Exception) {
                }
            }
            val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
            val baseUriPath = try {
                URI(normalizeBaseUrl(baseUrl)).rawPath.orEmpty().trimEnd('/')
            } catch (_: Exception) {
                ""
            }
            val decodedBasePath = urlDecodeSafe(baseUriPath).trimEnd('/')
            val normalizedReq = requestedRelativePath.replace('\\', '/').trim('/')

            val responses = doc.getElementsByTagNameNS("*", "response")
            val entries = mutableListOf<WebDavRemoteEntry>()
            for (i in 0 until responses.length) {
                val respEl = responses.item(i) as? Element ?: continue
                val hrefRaw = firstChildTextByLocalName(respEl, "href")?.trim().orEmpty()
                if (hrefRaw.isEmpty()) continue

                val hrefPath = try {
                    if (hrefRaw.startsWith("http://", true) || hrefRaw.startsWith("https://", true)) {
                        URI(hrefRaw).rawPath.orEmpty()
                    } else {
                        hrefRaw
                    }
                } catch (_: Exception) {
                    hrefRaw
                }
                val decodedHrefPath = urlDecodeSafe(hrefPath).trimEnd('/')
                val rel = when {
                    decodedBasePath.isNotEmpty() && decodedHrefPath.startsWith(decodedBasePath, ignoreCase = false) ->
                        decodedHrefPath.removePrefix(decodedBasePath).trim('/')
                    else -> decodedHrefPath.trim('/')
                }

                // Skip the directory itself in Depth: 1 responses
                if (rel == normalizedReq) continue

                val isCollection = hasElementByLocalName(respEl, "collection") || hrefRaw.endsWith("/")
                val length = firstChildTextByLocalName(respEl, "getcontentlength")?.trim()?.toLongOrNull() ?: 0L
                val etag = firstChildTextByLocalName(respEl, "getetag")?.trim()?.trim('"')?.takeIf { it.isNotEmpty() }
                val lastMod = firstChildTextByLocalName(respEl, "getlastmodified")?.trim()?.takeIf { it.isNotEmpty() }
                val rawDisplay = firstChildTextByLocalName(respEl, "displayname")?.trim().orEmpty()
                val fallbackName = rel.substringAfterLast('/').ifBlank { rel }
                val displayName = rawDisplay.ifBlank { fallbackName }

                if (rel.isNotEmpty()) {
                    entries.add(
                        WebDavRemoteEntry(
                            relativePath = rel,
                            displayName = displayName,
                            isDirectory = isCollection,
                            contentLength = length,
                            etag = etag,
                            lastModified = lastMod
                        )
                    )
                }
            }
            return entries.sortedWith(compareByDescending<WebDavRemoteEntry> { it.isDirectory }.thenBy { it.displayName.lowercase() })
        }

        private fun firstChildTextByLocalName(parent: Element, localName: String): String? {
            val list = parent.getElementsByTagNameNS("*", localName)
            if (list.length > 0) return list.item(0)?.textContent
            val fallback = parent.getElementsByTagName(localName)
            if (fallback.length > 0) return fallback.item(0)?.textContent
            return null
        }

        private fun hasElementByLocalName(parent: Element, localName: String): Boolean {
            return parent.getElementsByTagNameNS("*", localName).length > 0 ||
                parent.getElementsByTagName(localName).length > 0
        }

        private fun urlDecodeSafe(raw: String): String {
            return try {
                URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8")
            } catch (_: Exception) {
                raw
            }
        }
    }

    private fun authHeader(config: WebDavConfig): String =
        Credentials.basic(config.username.trim(), config.password, Charsets.UTF_8)

    override suspend fun testAndEnsureRoot(config: WebDavConfig, rootDirName: String): WebDavOpResult =
        withContext(Dispatchers.IO) {
            val base = normalizeBaseUrl(config.serverUrl)
            if (base.isBlank()) {
                return@withContext WebDavOpResult(false, 0, "服务器地址不能为空")
            }
            try {
                val probeReq = Request.Builder()
                    .url("$base/")
                    .header("Authorization", authHeader(config))
                    .header("Depth", "0")
                    .method("PROPFIND", PROPFIND_BODY.toRequestBody(XML_MEDIA_TYPE))
                    .build()

                val probeCode = client.newCall(probeReq).execute().use { resp -> resp.code }
                when {
                    probeCode == 401 || probeCode == 403 ->
                        return@withContext WebDavOpResult(false, probeCode, "认证失败 ($probeCode)：请检查用户名或应用密码")
                    probeCode !in 200..299 && probeCode != 207 ->
                        return@withContext WebDavOpResult(false, probeCode, "连接服务器失败 (HTTP $probeCode)")
                }

                val dirRes = ensureDirectory(config, rootDirName)
                if (dirRes.success) {
                    WebDavOpResult(true, dirRes.code, "连接成功，已就绪根目录 /$rootDirName")
                } else {
                    dirRes
                }
            } catch (e: Exception) {
                WebDavOpResult(false, -1, "网络异常：${e.localizedMessage ?: e.javaClass.simpleName}")
            }
        }

    override suspend fun ensureDirectory(config: WebDavConfig, relativePath: String): WebDavOpResult =
        withContext(Dispatchers.IO) {
            val cleanSegments = relativePath.replace('\\', '/').trim('/').split('/').filter { it.isNotEmpty() }
            if (cleanSegments.isEmpty()) return@withContext WebDavOpResult(true, 200, "OK")
            var current = ""
            for (seg in cleanSegments) {
                current = if (current.isEmpty()) seg else "$current/$seg"
                val cacheKey = "${config.id}|$current"
                if (cacheKey in verifiedDirs) continue

                val url = buildUrl(config.serverUrl, current, asDirectory = true)
                try {
                    // Check existence first via PROPFIND Depth: 0 to avoid noisy 405 errors on strict servers
                    val checkReq = Request.Builder()
                        .url(url)
                        .header("Authorization", authHeader(config))
                        .header("Depth", "0")
                        .method("PROPFIND", PROPFIND_BODY.toRequestBody(XML_MEDIA_TYPE))
                        .build()
                    val checkCode = client.newCall(checkReq).execute().use { it.code }
                    if (checkCode in 200..299 || checkCode == 207) {
                        verifiedDirs.add(cacheKey)
                        continue
                    }
                    if (checkCode == 401 || checkCode == 403) {
                        return@withContext WebDavOpResult(false, checkCode, "认证失败 ($checkCode)")
                    }

                    val mkcolReq = Request.Builder()
                        .url(url)
                        .header("Authorization", authHeader(config))
                        .method("MKCOL", ByteArray(0).toRequestBody(null))
                        .build()
                    val mkCode = client.newCall(mkcolReq).execute().use { it.code }
                    if (mkCode !in 200..299 && mkCode != 405 && mkCode != 301) {
                        return@withContext WebDavOpResult(false, mkCode, "创建目录 /$current 失败 (HTTP $mkCode)")
                    }
                    verifiedDirs.add(cacheKey)
                } catch (e: Exception) {
                    return@withContext WebDavOpResult(false, -1, "创建目录异常：${e.localizedMessage ?: e.javaClass.simpleName}")
                }
            }
            WebDavOpResult(true, 201, "目录已就绪")
        }

    override suspend fun stat(config: WebDavConfig, relativePath: String): RemoteStatResult =
        withContext(Dispatchers.IO) {
            val url = buildUrl(config.serverUrl, relativePath, asDirectory = false)
            try {
                var headSucceeded = false
                var headEtag: String? = null
                var headLastMod: String? = null
                var headLen: Long? = null

                val headReq = Request.Builder()
                    .url(url)
                    .header("Authorization", authHeader(config))
                    .head()
                    .build()
                client.newCall(headReq).execute().use { resp ->
                    val code = resp.code
                    when {
                        code in 200..299 -> {
                            headEtag = resp.header("ETag")?.trim()?.trim('"')?.takeIf { it.isNotEmpty() }
                            headLastMod = resp.header("Last-Modified")?.trim()?.takeIf { it.isNotEmpty() }
                            headLen = resp.header("Content-Length")?.trim()?.toLongOrNull()
                            if (headEtag != null) {
                                return@withContext RemoteStatResult.Found(headEtag, headLastMod, headLen)
                            }
                            headSucceeded = true
                        }
                        code == 404 -> return@withContext RemoteStatResult.NotFound
                        code == 401 || code == 403 -> return@withContext RemoteStatResult.Error(code, "认证失败 ($code)")
                        code != 405 -> return@withContext RemoteStatResult.Error(code, "探测云端失败 (HTTP $code)")
                    }
                }

                // Fallback when server rejects HEAD with 405 or returns 2xx without ETag
                val propReq = Request.Builder()
                    .url(url)
                    .header("Authorization", authHeader(config))
                    .header("Depth", "0")
                    .method("PROPFIND", PROPFIND_BODY.toRequestBody(XML_MEDIA_TYPE))
                    .build()
                try {
                    client.newCall(propReq).execute().use { pResp ->
                        val pCode = pResp.code
                        when {
                            pCode in 200..299 || pCode == 207 -> {
                                val bytes = pResp.body?.bytes() ?: ByteArray(0)
                                val parsed = parsePropfindSelfProps(bytes)
                                RemoteStatResult.Found(
                                    etag = parsed.first ?: pResp.header("ETag")?.trim()?.trim('"')?.takeIf { it.isNotEmpty() } ?: headEtag,
                                    lastModified = parsed.second ?: pResp.header("Last-Modified")?.trim()?.takeIf { it.isNotEmpty() } ?: headLastMod,
                                    contentLength = parsed.third ?: pResp.header("Content-Length")?.trim()?.toLongOrNull() ?: headLen
                                )
                            }
                            headSucceeded -> RemoteStatResult.Found(headEtag, headLastMod, headLen)
                            pCode == 404 -> RemoteStatResult.NotFound
                            pCode == 401 || pCode == 403 -> RemoteStatResult.Error(pCode, "认证失败 ($pCode)")
                            else -> RemoteStatResult.Error(pCode, "探测云端失败 (HTTP $pCode)")
                        }
                    }
                } catch (e: Exception) {
                    if (headSucceeded) {
                        RemoteStatResult.Found(headEtag, headLastMod, headLen)
                    } else {
                        throw e
                    }
                }
            } catch (e: Exception) {
                RemoteStatResult.Error(-1, "网络异常：${e.localizedMessage ?: e.javaClass.simpleName}")
            }
        }

    private fun parsePropfindSelfProps(xmlBytes: ByteArray): Triple<String?, String?, Long?> {
        if (xmlBytes.isEmpty()) return Triple(null, null, null)
        return try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                try {
                    setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                } catch (_: Exception) {
                }
            }
            val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
            val responses = doc.getElementsByTagNameNS("*", "response")
            if (responses.length == 0) return Triple(null, null, null)
            val respEl = responses.item(0) as? Element ?: return Triple(null, null, null)
            val etag = firstChildTextByLocalName(respEl, "getetag")?.trim()?.trim('"')?.takeIf { it.isNotEmpty() }
            val lastMod = firstChildTextByLocalName(respEl, "getlastmodified")?.trim()?.takeIf { it.isNotEmpty() }
            val len = firstChildTextByLocalName(respEl, "getcontentlength")?.trim()?.toLongOrNull()
            Triple(etag, lastMod, len)
        } catch (_: Exception) {
            Triple(null, null, null)
        }
    }

    override suspend fun putBytes(
        config: WebDavConfig,
        relativePath: String,
        bytes: ByteArray,
        contentType: String
    ): WebDavPutResult = withContext(Dispatchers.IO) {
        val url = buildUrl(config.serverUrl, relativePath, asDirectory = false)
        try {
            val req = Request.Builder()
                .url(url)
                .header("Authorization", authHeader(config))
                .put(bytes.toRequestBody(contentType.toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val etag = resp.header("ETag")?.trim()?.trim('"')?.takeIf { it.isNotEmpty() }
                val lastMod = resp.header("Last-Modified")?.trim()?.takeIf { it.isNotEmpty() }
                if (resp.isSuccessful) {
                    WebDavPutResult(true, resp.code, etag, "上传成功", lastMod)
                } else {
                    val hint = if (resp.code == 401 || resp.code == 403) "认证失败 (${resp.code})" else "上传失败 (HTTP ${resp.code})"
                    WebDavPutResult(false, resp.code, etag, hint, lastMod)
                }
            }
        } catch (e: Exception) {
            WebDavPutResult(false, -1, null, "上传异常：${e.localizedMessage ?: e.javaClass.simpleName}")
        }
    }

    override suspend fun move(config: WebDavConfig, fromRelativePath: String, toRelativePath: String): WebDavOpResult =
        withContext(Dispatchers.IO) {
            val fromUrl = buildUrl(config.serverUrl, fromRelativePath, asDirectory = false)
            val toUrl = buildUrl(config.serverUrl, toRelativePath, asDirectory = false)
            try {
                val req = Request.Builder()
                    .url(fromUrl)
                    .header("Authorization", authHeader(config))
                    .header("Destination", toUrl)
                    .header("Overwrite", "T")
                    .method("MOVE", ByteArray(0).toRequestBody(null))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.code in 200..299) {
                        invalidateDirCache(config.id, fromRelativePath)
                        WebDavOpResult(true, resp.code, "云端移动成功")
                    } else {
                        WebDavOpResult(false, resp.code, "云端移动失败 (HTTP ${resp.code})")
                    }
                }
            } catch (e: Exception) {
                WebDavOpResult(false, -1, "云端移动异常：${e.localizedMessage ?: e.javaClass.simpleName}")
            }
        }

    override suspend fun delete(config: WebDavConfig, relativePath: String): WebDavOpResult =
        withContext(Dispatchers.IO) {
            val url = buildUrl(config.serverUrl, relativePath, asDirectory = false)
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", authHeader(config))
                    .delete()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.code in 200..299 || resp.code == 404) {
                        invalidateDirCache(config.id, relativePath)
                        WebDavOpResult(true, resp.code, "云端删除成功")
                    } else {
                        val hint = if (resp.code == 401 || resp.code == 403) "认证失败 (${resp.code})" else "云端删除失败 (HTTP ${resp.code})"
                        WebDavOpResult(false, resp.code, hint)
                    }
                }
            } catch (e: Exception) {
                WebDavOpResult(false, -1, "云端删除异常：${e.localizedMessage ?: e.javaClass.simpleName}")
            }
        }

    override suspend fun listDirectoryDetailed(config: WebDavConfig, relativePath: String): RemoteListResult =
        withContext(Dispatchers.IO) {
            val url = buildUrl(config.serverUrl, relativePath, asDirectory = true)
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", authHeader(config))
                    .header("Depth", "1")
                    .method("PROPFIND", PROPFIND_BODY.toRequestBody(XML_MEDIA_TYPE))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.code == 401 || resp.code == 403) {
                        return@withContext RemoteListResult.Error(resp.code, "认证失败 (${resp.code})")
                    }
                    if (resp.code == 404) {
                        return@withContext RemoteListResult.NotFound
                    }
                    if (resp.code !in 200..299 && resp.code != 207) {
                        return@withContext RemoteListResult.Error(resp.code, "列目录失败 (HTTP ${resp.code})")
                    }
                    val bytes = resp.body?.bytes() ?: ByteArray(0)
                    if (bytes.isEmpty()) return@withContext RemoteListResult.Found(emptyList())
                    RemoteListResult.Found(parsePropfindXml(bytes, config.serverUrl, relativePath))
                }
            } catch (e: Exception) {
                RemoteListResult.Error(-1, "列目录异常：${e.localizedMessage ?: e.javaClass.simpleName}")
            }
        }

    override suspend fun getBytes(config: WebDavConfig, relativePath: String): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            val url = buildUrl(config.serverUrl, relativePath, asDirectory = false)
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", authHeader(config))
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("下载失败 (HTTP ${resp.code})"))
                    }
                    Result.success(resp.body?.bytes() ?: ByteArray(0))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
