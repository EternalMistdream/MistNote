package com.mistdream.mistnote.markdown

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

object CodeSyntaxHighlighter {

    private val keywords = setOf(
        "fun", "val", "var", "class", "object", "interface", "return", "if", "else", "when", "for", "while",
        "package", "import", "private", "public", "internal", "override", "suspend", "data", "sealed", "enum",
        "true", "false", "null", "int", "float", "double", "void", "char", "bool", "const", "static", "struct",
        "def", "lambda", "async", "await", "function", "let", "export", "from", "select", "where", "insert"
    )

    private val keywordRegex = Regex("\\b(${keywords.joinToString("|")})\\b")
    private val stringRegex = Regex("\"([^\"\\\\]|\\\\.)*\"|'([^'\\\\]|\\\\.)*'")
    private val numberRegex = Regex("\\b\\d+(\\.\\d+)?\\b")
    private val commentRegex = Regex("//.*$|#.*$", RegexOption.MULTILINE)

    fun highlight(code: String, isDark: Boolean): AnnotatedString {
        val kwColor = if (isDark) Color(0xFFC792EA) else Color(0xFF7C3AED)
        val strColor = if (isDark) Color(0xFFC3E88D) else Color(0xFF15803D)
        val numColor = if (isDark) Color(0xFFF78C6C) else Color(0xFFC2410C)
        val cmtColor = if (isDark) Color(0xFF697098) else Color(0xFF64748B)

        return buildAnnotatedString {
            append(code)
            numberRegex.findAll(code).forEach { m ->
                addStyle(SpanStyle(color = numColor), m.range.first, m.range.last + 1)
            }
            keywordRegex.findAll(code).forEach { m ->
                addStyle(SpanStyle(color = kwColor, fontWeight = FontWeight.SemiBold), m.range.first, m.range.last + 1)
            }
            stringRegex.findAll(code).forEach { m ->
                addStyle(SpanStyle(color = strColor), m.range.first, m.range.last + 1)
            }
            commentRegex.findAll(code).forEach { m ->
                addStyle(SpanStyle(color = cmtColor), m.range.first, m.range.last + 1)
            }
        }
    }

    fun visualTransformation(isDark: Boolean): VisualTransformation = VisualTransformation { text ->
        TransformedText(highlight(text.text, isDark), OffsetMapping.Identity)
    }
}
