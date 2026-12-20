package com.mistdream.mistnote.markdown

import com.mistdream.mistnote.data.RelativeImageResolver

object MarkdownCodec {

    private val headingRegex = Regex("^(#{1,6})\\s+(.*)$")
    private val taskRegex = Regex("^(\\s*)[-*+]\\s+\\[([ xX])]\\s*(.*)$")
    private val bulletRegex = Regex("^(\\s*)[-*+]\\s+(.*)$")
    private val orderedRegex = Regex("^(\\s*)(\\d+)\\.\\s+(.*)$")
    private val alertHeaderRegex = Regex("^>\\s*\\[!([A-Za-z]+)]\\s*(.*)$")
    private val imageRegex = Regex("^!\\[([^]]*)]\\(([^)]+)\\)$")
    private val wikiImageRegex = Regex("^!\\[\\[([^\\[\\]\\r\\n]+)]]$")
    private val footnoteDefRegex = Regex("^\\[\\^([^]]+)]:\\s*(.*)$")

    fun parse(markdown: String): List<EditorBlock> {
        if (markdown.isBlank()) {
            return listOf(EditorBlock.Paragraph())
        }
        val lines = markdown.replace("\r\n", "\n").lines()
        val blocks = mutableListOf<EditorBlock>()
        var i = 0

        while (i < lines.size) {
            val rawLine = lines[i]
            val trimmed = rawLine.trim()

            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // [TOC]
            if (trimmed.equals("[TOC]", ignoreCase = true)) {
                blocks.add(EditorBlock.Toc())
                i++
                continue
            }

            // Horizontal Divider
            if ((trimmed == "---" || trimmed == "***" || trimmed == "___")) {
                blocks.add(EditorBlock.Divider())
                i++
                continue
            }

            // Code Fence ```
            if (trimmed.startsWith("```")) {
                val lang = trimmed.removePrefix("```").trim()
                i++
                val codeLines = mutableListOf<String>()
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    codeLines.add(lines[i])
                    i++
                }
                if (i < lines.size) i++
                blocks.add(EditorBlock.CodeFence(language = lang.ifBlank { "plain" }, code = codeLines.joinToString("\n")))
                continue
            }

            // Math Display $$ ... $$
            if (trimmed.startsWith("$$")) {
                if (trimmed.endsWith("$$") && trimmed.length > 4) {
                    val latex = trimmed.removePrefix("$$").removeSuffix("$$").trim()
                    blocks.add(EditorBlock.MathDisplay(latex = latex))
                    i++
                } else {
                    val firstPart = trimmed.removePrefix("$$").trim()
                    val mathLines = mutableListOf<String>()
                    if (firstPart.isNotEmpty()) mathLines.add(firstPart)
                    i++
                    while (i < lines.size && !lines[i].trim().endsWith("$$")) {
                        mathLines.add(lines[i].trim())
                        i++
                    }
                    if (i < lines.size) {
                        val closingPart = lines[i].trim().removeSuffix("$$").trim()
                        if (closingPart.isNotEmpty()) mathLines.add(closingPart)
                        i++
                    }
                    blocks.add(EditorBlock.MathDisplay(latex = mathLines.joinToString(" ").trim()))
                }
                continue
            }

            // Table
            if (trimmed.startsWith("|") && i + 1 < lines.size && isTableSeparatorLine(lines[i + 1].trim())) {
                val headers = splitTableCells(trimmed)
                val aligns = parseTableAlignments(lines[i + 1].trim(), headers.size)
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < lines.size && lines[i].trim().startsWith("|")) {
                    val rowCells = splitTableCells(lines[i].trim())
                    val normalized = List(headers.size) { idx -> rowCells.getOrNull(idx).orEmpty() }
                    rows.add(normalized)
                    i++
                }
                if (rows.isEmpty()) {
                    rows.add(List(headers.size) { "" })
                }
                blocks.add(EditorBlock.Table(headers = headers, alignments = aligns, rows = rows))
                continue
            }

            // Heading
            headingRegex.matchEntire(trimmed)?.let { m ->
                blocks.add(EditorBlock.Heading(level = m.groupValues[1].length, text = m.groupValues[2]))
                i++
                continue
            }

            // Alert Callout > [!TIP]
            alertHeaderRegex.matchEntire(trimmed)?.let { m ->
                val kind = AlertKind.fromTag(m.groupValues[1]) ?: AlertKind.NOTE
                val bodyLines = mutableListOf<String>()
                if (m.groupValues[2].isNotBlank()) bodyLines.add(m.groupValues[2])
                i++
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    bodyLines.add(lines[i].trim().removePrefix(">").trimStart())
                    i++
                }
                blocks.add(EditorBlock.Alert(kind = kind, text = bodyLines.joinToString("\n")))
                continue
            }

            // Blockquote >
            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">") && alertHeaderRegex.matchEntire(lines[i].trim()) == null) {
                    quoteLines.add(lines[i].trim().removePrefix(">").trimStart())
                    i++
                }
                blocks.add(EditorBlock.Quote(text = quoteLines.joinToString("\n")))
                continue
            }

            // Task list - [x]
            taskRegex.matchEntire(rawLine)?.let { m ->
                val indent = m.groupValues[1].length / 2
                val checked = m.groupValues[2].equals("x", ignoreCase = true)
                blocks.add(EditorBlock.ListItem(kind = ListKind.TASK, checked = checked, indent = indent, text = m.groupValues[3]))
                i++
                continue
            }

            // Bullet list -
            bulletRegex.matchEntire(rawLine)?.let { m ->
                val indent = m.groupValues[1].length / 2
                blocks.add(EditorBlock.ListItem(kind = ListKind.BULLET, indent = indent, text = m.groupValues[2]))
                i++
                continue
            }

            // Ordered list 1.
            orderedRegex.matchEntire(rawLine)?.let { m ->
                val indent = m.groupValues[1].length / 2
                val num = m.groupValues[2].toIntOrNull() ?: 1
                blocks.add(EditorBlock.ListItem(kind = ListKind.ORDERED, orderNumber = num, indent = indent, text = m.groupValues[3]))
                i++
                continue
            }

            // Obsidian WikiLink Image ![[target]] or ![[target|aliasOrWidth]]
            wikiImageRegex.matchEntire(trimmed)?.let { m ->
                val inside = m.groupValues[1]
                val pipeIdx = inside.indexOf('|')
                val target = (if (pipeIdx >= 0) inside.substring(0, pipeIdx) else inside).trim()
                val aliasOrWidth = if (pipeIdx >= 0) inside.substring(pipeIdx + 1).trim().takeIf { it.isNotEmpty() } else null
                if (RelativeImageResolver.isImageExtension(target)) {
                    blocks.add(
                        EditorBlock.Image(
                            alt = RelativeImageResolver.deriveWikiImageAlt(target, aliasOrWidth),
                            uriOrPath = target,
                            syntaxKind = EditorBlock.ImageSyntaxKind.OBSIDIAN_WIKILINK,
                            wikiAliasOrWidth = aliasOrWidth
                        )
                    )
                    i++
                    continue
                }
            }

            // Image ![alt](uri), ![alt](<path with spaces>), ![alt](uri "title")
            imageRegex.matchEntire(trimmed)?.let { m ->
                val (parsedPath, parsedTitle, isAngle) = RelativeImageResolver.parseStandardImageTargetAndMeta(m.groupValues[2])
                blocks.add(
                    EditorBlock.Image(
                        alt = m.groupValues[1],
                        uriOrPath = parsedPath,
                        title = parsedTitle,
                        angleBracketPath = isAngle,
                        syntaxKind = EditorBlock.ImageSyntaxKind.STANDARD
                    )
                )
                i++
                continue
            }

            // Footnote definition [^1]: text
            footnoteDefRegex.matchEntire(trimmed)?.let { m ->
                blocks.add(EditorBlock.FootnoteDef(label = m.groupValues[1], text = m.groupValues[2]))
                i++
                continue
            }

            // Default Paragraph
            blocks.add(EditorBlock.Paragraph(text = rawLine))
            i++
        }

        return if (blocks.isEmpty()) listOf(EditorBlock.Paragraph()) else blocks
    }

    fun serialize(blocks: List<EditorBlock>): String {
        val sb = StringBuilder()
        for ((idx, block) in blocks.withIndex()) {
            val serialized = when (block) {
                is EditorBlock.Heading -> "${"#".repeat(block.level.coerceIn(1, 6))} ${block.text}"
                is EditorBlock.Paragraph -> block.text
                is EditorBlock.ListItem -> {
                    val pad = "  ".repeat(block.indent.coerceAtLeast(0))
                    when (block.kind) {
                        ListKind.BULLET -> "$pad- ${block.text}"
                        ListKind.ORDERED -> "$pad${block.orderNumber}. ${block.text}"
                        ListKind.TASK -> "$pad- [${if (block.checked) "x" else " "}] ${block.text}"
                    }
                }
                is EditorBlock.Quote -> block.text.lines().joinToString("\n") { "> $it" }
                is EditorBlock.Alert -> {
                    val bodyLines = block.text.lines().joinToString("\n") { "> $it" }
                    "> [!${block.kind.tag}]\n$bodyLines"
                }
                is EditorBlock.CodeFence -> "```${block.language}\n${block.code}\n```"
                is EditorBlock.MathDisplay -> "$$\n${block.latex}\n$$"
                is EditorBlock.Table -> {
                    val headerRow = "| " + block.headers.joinToString(" | ") { it.replace("|", "\\|") } + " |"
                    val sepRow = "| " + block.alignments.joinToString(" | ") {
                        when (it) {
                            TableAlign.LEFT -> ":---"
                            TableAlign.CENTER -> ":---:"
                            TableAlign.RIGHT -> "---:"
                        }
                    } + " |"
                    val bodyRows = block.rows.joinToString("\n") { r ->
                        "| " + List(block.headers.size) { c -> r.getOrNull(c).orEmpty().replace("|", "\\|") }.joinToString(" | ") + " |"
                    }
                    "$headerRow\n$sepRow\n$bodyRows"
                }
                is EditorBlock.Image -> {
                    when (block.syntaxKind) {
                        EditorBlock.ImageSyntaxKind.OBSIDIAN_WIKILINK -> {
                            if (!block.wikiAliasOrWidth.isNullOrBlank()) {
                                "![[${block.uriOrPath}|${block.wikiAliasOrWidth}]]"
                            } else {
                                "![[${block.uriOrPath}]]"
                            }
                        }
                        EditorBlock.ImageSyntaxKind.STANDARD -> {
                            val pathPart = if (block.angleBracketPath) "<${block.uriOrPath}>" else block.uriOrPath
                            val titlePart = block.title?.takeIf { it.isNotBlank() }?.let { " $it" } ?: ""
                            "![${block.alt}]($pathPart$titlePart)"
                        }
                    }
                }
                is EditorBlock.Toc -> "[TOC]"
                is EditorBlock.Divider -> "---"
                is EditorBlock.FootnoteDef -> "[^${block.label}]: ${block.text}"
            }

            sb.append(serialized)
            if (idx < blocks.lastIndex) {
                val next = blocks[idx + 1]
                val compactPair = block is EditorBlock.ListItem && next is EditorBlock.ListItem
                sb.append(if (compactPair) "\n" else "\n\n")
            }
        }
        return sb.toString()
    }

    private fun isTableSeparatorLine(line: String): Boolean {
        if (!line.startsWith("|")) return false
        val cells = splitTableCells(line)
        return cells.isNotEmpty() && cells.all { c -> c.matches(Regex("^:?-{2,}:?$")) }
    }

    private fun splitTableCells(line: String): List<String> =
        line.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }

    private fun parseTableAlignments(sepLine: String, count: Int): List<TableAlign> {
        val raw = splitTableCells(sepLine)
        return List(count) { idx ->
            val cell = raw.getOrNull(idx)?.trim().orEmpty()
            when {
                cell.startsWith(":") && cell.endsWith(":") -> TableAlign.CENTER
                cell.endsWith(":") -> TableAlign.RIGHT
                else -> TableAlign.LEFT
            }
        }
    }
}
