package com.mistdream.mistnote.markdown

import java.util.regex.PatternSyntaxException

data class NoteSearchOptions(
    val caseSensitive: Boolean = false,
    val useRegex: Boolean = false
)

data class NoteSearchMatch(
    val blockIndex: Int,
    val blockId: String,
    val start: Int,
    val endExclusive: Int
)

data class NoteSearchResult(
    val matches: List<NoteSearchMatch>,
    val regexError: String? = null
)

object NoteSearchEngine {

    private fun buildRegex(query: String, options: NoteSearchOptions): Result<Regex> {
        if (query.isEmpty()) return Result.failure(IllegalArgumentException("empty"))
        val pattern = if (options.useRegex) query else Regex.escape(query)
        val regexOptions = if (options.caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
        return try {
            Result.success(Regex(pattern, regexOptions))
        } catch (e: PatternSyntaxException) {
            Result.failure(e)
        }
    }

    fun searchBlocks(
        blocks: List<EditorBlock>,
        query: String,
        options: NoteSearchOptions
    ): NoteSearchResult {
        if (query.isEmpty()) return NoteSearchResult(emptyList())
        val regexRes = buildRegex(query, options)
        val regex = regexRes.getOrElse { err ->
            return NoteSearchResult(emptyList(), regexError = "正则表达式无效：${err.localizedMessage ?: "语法错误"}")
        }
        val results = mutableListOf<NoteSearchMatch>()
        blocks.forEachIndexed { idx, block ->
            val searchable = searchableTextOf(block)
            if (searchable.isNotEmpty()) {
                regex.findAll(searchable).forEach { m ->
                    val start = m.range.first
                    val endEx = m.range.last + 1
                    if (endEx > start) {
                        results.add(NoteSearchMatch(idx, block.id, start, endEx))
                    }
                }
            }
        }
        return NoteSearchResult(results)
    }

    fun searchPlainText(
        text: String,
        query: String,
        options: NoteSearchOptions
    ): NoteSearchResult {
        if (query.isEmpty()) return NoteSearchResult(emptyList())
        val regexRes = buildRegex(query, options)
        val regex = regexRes.getOrElse { err ->
            return NoteSearchResult(emptyList(), regexError = "正则表达式无效：${err.localizedMessage ?: "语法错误"}")
        }
        val results = mutableListOf<NoteSearchMatch>()
        regex.findAll(text).forEach { m ->
            val start = m.range.first
            val endEx = m.range.last + 1
            if (endEx > start) {
                results.add(NoteSearchMatch(0, "source", start, endEx))
            }
        }
        return NoteSearchResult(results)
    }

    fun replaceAllInText(
        text: String,
        query: String,
        replacement: String,
        options: NoteSearchOptions
    ): Pair<String, Int>? {
        if (query.isEmpty()) return null
        val regex = buildRegex(query, options).getOrNull() ?: return null
        var count = 0
        val replaced = regex.replace(text) { match ->
            count++
            if (options.useRegex) {
                try {
                    Regex.escapeReplacement(replacement).let {
                        // Allow $1, $2 backrefs when regex mode is on; fallback cleanly if malformed
                        match.value.replace(regex, replacement)
                    }
                } catch (_: Exception) {
                    replacement
                }
            } else {
                replacement
            }
        }
        return replaced to count
    }

    fun replaceRangeInText(
        text: String,
        start: Int,
        endExclusive: Int,
        replacement: String
    ): String {
        val safeStart = start.coerceIn(0, text.length)
        val safeEnd = endExclusive.coerceIn(safeStart, text.length)
        return text.substring(0, safeStart) + replacement + text.substring(safeEnd)
    }

    private fun searchableTextOf(block: EditorBlock): String = when (block) {
        is EditorBlock.Heading -> block.text
        is EditorBlock.Paragraph -> block.text
        is EditorBlock.ListItem -> block.text
        is EditorBlock.Quote -> block.text
        is EditorBlock.Alert -> block.text
        is EditorBlock.CodeFence -> block.code
        is EditorBlock.MathDisplay -> block.latex
        is EditorBlock.FootnoteDef -> block.text
        is EditorBlock.Table -> (block.headers + block.rows.flatten()).joinToString(" ")
        is EditorBlock.Image -> block.alt
        is EditorBlock.Toc, is EditorBlock.Divider -> ""
    }
}
