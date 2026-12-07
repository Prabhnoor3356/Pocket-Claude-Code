package com.pocketforge.app.domain.parser

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight

data class SyntaxPalette(
    val defaultText: Color,
    val keyword: Color,
    val stringLiteral: Color,
    val comment: Color,
    val number: Color,
    val annotationOrKey: Color,
    val typeName: Color
) {
    companion object {
        val Dark = SyntaxPalette(
            defaultText = Color(0xFFE6EDF3),
            keyword = Color(0xFFFF7B72),
            stringLiteral = Color(0xFFA5D6FF),
            comment = Color(0xFF8B949E),
            number = Color(0xFF79C0FF),
            annotationOrKey = Color(0xFFD2A8FF),
            typeName = Color(0xFFFFA657)
        )

        val Light = SyntaxPalette(
            defaultText = Color(0xFF1F2328),
            keyword = Color(0xFFCF222E),
            stringLiteral = Color(0xFF0A3069),
            comment = Color(0xFF6E7781),
            number = Color(0xFF0550AE),
            annotationOrKey = Color(0xFF8250DF),
            typeName = Color(0xFF953800)
        )
    }
}

object CodeSyntaxHighlighter {

    private val commonKeywords = setOf(
        "package", "import", "class", "interface", "object", "enum", "sealed", "data",
        "fun", "val", "var", "const", "private", "public", "internal", "protected",
        "override", "open", "abstract", "suspend", "inline", "return", "if", "else",
        "when", "for", "while", "do", "try", "catch", "finally", "throw", "true",
        "false", "null", "is", "in", "as", "by", "this", "super", "companion",
        "def", "from", "async", "await", "yield", "lambda", "pass", "raise", "with",
        "function", "let", "export", "default", "extends", "implements", "new",
        "type", "struct", "impl", "fn", "pub", "use", "match", "mut", "ref"
    )

    private val tokenPattern = Regex(
        pattern = """(//[^\n]*|/\*[\s\S]*?\*/|#[^\n]*)|("(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*')|(@[A-Za-z_][A-Za-z0-9_]*)|\b(\d+(?:\.\d+)?[fFlLuU]?)\b|\b([A-Z][A-Za-z0-9_]*)\b|\b([a-z_][A-Za-z0-9_]*)\b"""
    )

    fun highlight(
        code: String,
        language: String,
        palette: SyntaxPalette
    ): AnnotatedString {
        if (code.isEmpty()) return AnnotatedString("")
        // Cap per-block highlighting work on massive files so mobile UI stays 60fps
        if (code.length > 48_000) {
            return AnnotatedString(code)
        }

        val normalizedLang = language.lowercase()
        val isHashCommentLang = normalizedLang in setOf("py", "python", "yaml", "yml", "sh", "bash", "toml", "rb")

        return buildAnnotatedString {
            append(code)
            addStyle(SpanStyle(color = palette.defaultText), 0, code.length)

            for (match in tokenPattern.findAll(code)) {
                val range = match.range
                val comment = match.groups[1]?.value
                val stringLit = match.groups[2]?.value
                val annotation = match.groups[3]?.value
                val number = match.groups[4]?.value
                val typeWord = match.groups[5]?.value
                val identWord = match.groups[6]?.value

                when {
                    comment != null -> {
                        if (!comment.startsWith("#") || isHashCommentLang || normalizedLang == "text") {
                            addStyle(SpanStyle(color = palette.comment), range.first, range.last + 1)
                        }
                    }
                    stringLit != null -> {
                        val isJsonKey = normalizedLang == "json" &&
                            code.drop(range.last + 1).trimStart().startsWith(":")
                        val style = if (isJsonKey) {
                            SpanStyle(color = palette.annotationOrKey, fontWeight = FontWeight.Medium)
                        } else {
                            SpanStyle(color = palette.stringLiteral)
                        }
                        addStyle(style, range.first, range.last + 1)
                    }
                    annotation != null -> {
                        addStyle(SpanStyle(color = palette.annotationOrKey), range.first, range.last + 1)
                    }
                    number != null -> {
                        addStyle(SpanStyle(color = palette.number), range.first, range.last + 1)
                    }
                    typeWord != null -> {
                        addStyle(SpanStyle(color = palette.typeName), range.first, range.last + 1)
                    }
                    identWord != null && identWord in commonKeywords -> {
                        addStyle(
                            SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium),
                            range.first,
                            range.last + 1
                        )
                    }
                }
            }
        }
    }
}
