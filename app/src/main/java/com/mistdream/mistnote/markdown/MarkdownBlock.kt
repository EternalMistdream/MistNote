package com.mistdream.mistnote.markdown

import java.util.concurrent.atomic.AtomicLong

private val blockIdCounter = AtomicLong(1L)
fun nextBlockId(): String = "blk_${blockIdCounter.getAndIncrement()}"

enum class ListKind {
    BULLET,
    ORDERED,
    TASK
}

enum class AlertKind(val tag: String, val title: String) {
    NOTE("NOTE", "备注 Note"),
    TIP("TIP", "技巧 Tip"),
    IMPORTANT("IMPORTANT", "重要 Important"),
    WARNING("WARNING", "警告 Warning"),
    CAUTION("CAUTION", "注意 Caution");

    companion object {
        fun fromTag(raw: String): AlertKind? =
            entries.find { it.tag.equals(raw.trim(), ignoreCase = true) }
    }
}

enum class TableAlign {
    LEFT,
    CENTER,
    RIGHT
}

sealed interface EditorBlock {
    val id: String

    data class Heading(
        override val id: String = nextBlockId(),
        val level: Int = 2,
        val text: String = ""
    ) : EditorBlock

    data class Paragraph(
        override val id: String = nextBlockId(),
        val text: String = ""
    ) : EditorBlock

    data class ListItem(
        override val id: String = nextBlockId(),
        val kind: ListKind = ListKind.BULLET,
        val orderNumber: Int = 1,
        val checked: Boolean = false,
        val indent: Int = 0,
        val text: String = ""
    ) : EditorBlock

    data class Quote(
        override val id: String = nextBlockId(),
        val text: String = ""
    ) : EditorBlock

    data class Alert(
        override val id: String = nextBlockId(),
        val kind: AlertKind = AlertKind.TIP,
        val text: String = ""
    ) : EditorBlock

    data class CodeFence(
        override val id: String = nextBlockId(),
        val language: String = "kotlin",
        val code: String = ""
    ) : EditorBlock

    data class MathDisplay(
        override val id: String = nextBlockId(),
        val latex: String = ""
    ) : EditorBlock

    data class Table(
        override val id: String = nextBlockId(),
        val headers: List<String> = listOf("列 1", "列 2", "列 3"),
        val alignments: List<TableAlign> = listOf(TableAlign.LEFT, TableAlign.LEFT, TableAlign.LEFT),
        val rows: List<List<String>> = listOf(
            listOf("", "", ""),
            listOf("", "", "")
        )
    ) : EditorBlock

    enum class ImageSyntaxKind {
        STANDARD,
        OBSIDIAN_WIKILINK
    }

    data class Image(
        override val id: String = nextBlockId(),
        val alt: String = "图片",
        val uriOrPath: String,
        val title: String? = null,
        val angleBracketPath: Boolean = false,
        val syntaxKind: ImageSyntaxKind = ImageSyntaxKind.STANDARD,
        val wikiAliasOrWidth: String? = null
    ) : EditorBlock

    data class Toc(
        override val id: String = nextBlockId()
    ) : EditorBlock

    data class Divider(
        override val id: String = nextBlockId()
    ) : EditorBlock

    data class FootnoteDef(
        override val id: String = nextBlockId(),
        val label: String = "1",
        val text: String = ""
    ) : EditorBlock
}

fun EditorBlock.editableTextOrNull(): String? = when (this) {
    is EditorBlock.Heading -> text
    is EditorBlock.Paragraph -> text
    is EditorBlock.ListItem -> text
    is EditorBlock.Quote -> text
    is EditorBlock.Alert -> text
    is EditorBlock.FootnoteDef -> text
    else -> null
}

fun EditorBlock.withUpdatedText(newText: String): EditorBlock = when (this) {
    is EditorBlock.Heading -> copy(text = newText)
    is EditorBlock.Paragraph -> copy(text = newText)
    is EditorBlock.ListItem -> copy(text = newText)
    is EditorBlock.Quote -> copy(text = newText)
    is EditorBlock.Alert -> copy(text = newText)
    is EditorBlock.FootnoteDef -> copy(text = newText)
    else -> this
}

/**
 * Returns a copy of this block carrying [newId] so bulk block reloads can preserve
 * stable LazyColumn keys and scroll anchors across unchanged block positions.
 */
fun EditorBlock.withId(newId: String): EditorBlock = when (this) {
    is EditorBlock.Heading -> copy(id = newId)
    is EditorBlock.Paragraph -> copy(id = newId)
    is EditorBlock.ListItem -> copy(id = newId)
    is EditorBlock.Quote -> copy(id = newId)
    is EditorBlock.Alert -> copy(id = newId)
    is EditorBlock.CodeFence -> copy(id = newId)
    is EditorBlock.MathDisplay -> copy(id = newId)
    is EditorBlock.Table -> copy(id = newId)
    is EditorBlock.Image -> copy(id = newId)
    is EditorBlock.Toc -> copy(id = newId)
    is EditorBlock.Divider -> copy(id = newId)
    is EditorBlock.FootnoteDef -> copy(id = newId)
}
