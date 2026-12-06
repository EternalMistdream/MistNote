package com.mistdream.mistnote.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val tagName: String,
    val title: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: ReleaseInfo, val currentVersion: String) : UpdateCheckResult
    data class UpToDate(val currentVersion: String, val latestTag: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object UpdateChecker {
    const val RELEASES_API_URL = "https://api.github.com/repos/EternalMistdream/MistNote/releases/latest"
    const val RELEASES_PAGE_URL = "https://github.com/EternalMistdream/MistNote/releases"

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun checkLatestRelease(currentVersion: String): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url(RELEASES_API_URL)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "MistNote-Android/$currentVersion")
                    .get()
                    .build()

                client.newCall(req).execute().use { resp ->
                    if (resp.code == 404) {
                        return@withContext UpdateCheckResult.UpToDate(currentVersion, "v$currentVersion")
                    }
                    if (!resp.isSuccessful) {
                        return@withContext UpdateCheckResult.Error("GitHub 请求失败 (HTTP ${resp.code})")
                    }
                    val bodyStr = resp.body?.string().orEmpty()
                    if (bodyStr.isBlank()) {
                        return@withContext UpdateCheckResult.Error("返回数据为空")
                    }
                    val json = JSONObject(bodyStr)
                    val tagName = json.optString("tag_name", "").trim()
                    val name = json.optString("name", tagName).trim().ifBlank { tagName }
                    val notes = json.optString("body", "").trim()
                    val htmlUrl = json.optString("html_url", RELEASES_PAGE_URL).trim().ifBlank { RELEASES_PAGE_URL }

                    var apkUrl: String? = null
                    val assets = json.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.optJSONObject(i) ?: continue
                            val assetName = asset.optString("name", "")
                            if (assetName.endsWith(".apk", ignoreCase = true)) {
                                apkUrl = asset.optString("browser_download_url", "").takeIf { it.isNotBlank() }
                                if (apkUrl != null) break
                            }
                        }
                    }

                    val release = ReleaseInfo(
                        tagName = tagName.ifBlank { "v$currentVersion" },
                        title = name.ifBlank { tagName },
                        releaseNotes = notes,
                        htmlUrl = htmlUrl,
                        apkDownloadUrl = apkUrl
                    )
                    if (compareSemanticVersions(currentVersion, release.tagName) < 0) {
                        UpdateCheckResult.UpdateAvailable(release, currentVersion)
                    } else {
                        UpdateCheckResult.UpToDate(currentVersion, release.tagName)
                    }
                }
            } catch (e: Exception) {
                UpdateCheckResult.Error("检查更新失败：${e.localizedMessage ?: e.javaClass.simpleName}")
            }
        }

    /**
     * Compares two semantic version strings per SemVer 2.0.0 (e.g. "1.1.1-beta.1" < "v1.1.1").
     * Returns negative if [v1] < [v2], 0 if equal, positive if [v1] > [v2].
     */
    fun compareSemanticVersions(v1: String, v2: String): Int {
        data class ParsedSemVer(val core: List<Int>, val pre: List<String>)

        fun parse(raw: String): ParsedSemVer {
            val noPrefix = raw.trim().removePrefix("v").removePrefix("V").substringBefore('+')
            val coreStr = noPrefix.substringBefore('-')
            val preStr = if ('-' in noPrefix) noPrefix.substringAfter('-') else ""
            val coreParts = coreStr.split('.').map { seg -> seg.filter { it.isDigit() }.toIntOrNull() ?: 0 }
            val preParts = if (preStr.isBlank()) emptyList() else preStr.split('.').filter { it.isNotEmpty() }
            return ParsedSemVer(coreParts, preParts)
        }

        val p1 = parse(v1)
        val p2 = parse(v2)
        val maxCore = maxOf(p1.core.size, p2.core.size)
        for (i in 0 until maxCore) {
            val a = p1.core.getOrElse(i) { 0 }
            val b = p2.core.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }

        // Core versions match: a version with a pre-release tag is strictly < a normal release
        if (p1.pre.isEmpty() && p2.pre.isEmpty()) return 0
        if (p1.pre.isEmpty()) return 1
        if (p2.pre.isEmpty()) return -1

        val minPre = minOf(p1.pre.size, p2.pre.size)
        for (i in 0 until minPre) {
            val a = p1.pre[i]
            val b = p2.pre[i]
            if (a == b) continue
            val aNum = a.toIntOrNull()
            val bNum = b.toIntOrNull()
            return when {
                aNum != null && bNum != null -> aNum.compareTo(bNum)
                aNum != null -> -1 // Numeric identifiers have lower precedence than non-numeric
                bNum != null -> 1
                else -> a.compareTo(b)
            }
        }
        return p1.pre.size.compareTo(p2.pre.size)
    }
}
