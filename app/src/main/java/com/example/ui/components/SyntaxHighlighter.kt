package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

enum class SyntaxLanguage(val label: String) {
    AUTO("Auto"),
    HTTP("HTTP"),
    HTML("HTML"),
    XML("XML"),
    JSON("JSON"),
    JAVASCRIPT("JS"),
    CSS("CSS"),
    URL_ENCODED("URL"),
    PLAIN("Text")
}

data class SyntaxPalette(
    val background: Color,
    val lineNumber: Color,
    val plain: Color,
    val keyword: Color,
    val string: Color,
    val comment: Color,
    val number: Color,
    val tag: Color,
    val attribute: Color,
    val headerName: Color,
    val method: Color,
    val url: Color,
    val statusOk: Color,
    val statusWarn: Color,
    val statusErr: Color,
    val punctuation: Color,
    val booleanNull: Color
) {
    companion object {
        val DARK = SyntaxPalette(
            background = Color(0xFF0B0E14),
            lineNumber = Color(0xFF475569),
            plain = Color(0xFFE2E8F0),
            keyword = Color(0xFFFF7A2F),     // Burp orange keywords / properties
            string = Color(0xFF4ADE80),      // Emerald strings
            comment = Color(0xFF64748B),     // Muted slate comments
            number = Color(0xFFFBBF24),      // Amber numbers / hex
            tag = Color(0xFF38BDF8),         // Cyan HTML/XML tags
            attribute = Color(0xFFC084FC),   // Violet attributes / JSON keys
            headerName = Color(0xFF38BDF8),  // Cyan HTTP header names
            method = Color(0xFFFF9248),      // Bold Burp orange HTTP verbs
            url = Color(0xFF7DD3FC),         // Soft sky URLs
            statusOk = Color(0xFF34D399),
            statusWarn = Color(0xFFFBBF24),
            statusErr = Color(0xFFF87171),
            punctuation = Color(0xFF94A3B8),
            booleanNull = Color(0xFFF472B6)
        )

        val LIGHT = SyntaxPalette(
            background = Color(0xFFF8FAFC),
            lineNumber = Color(0xFF94A3B8),
            plain = Color(0xFF0F172A),
            keyword = Color(0xFFC2410C),
            string = Color(0xFF15803D),
            comment = Color(0xFF64748B),
            number = Color(0xFFB45309),
            tag = Color(0xFF0369A1),
            attribute = Color(0xFF7E22CE),
            headerName = Color(0xFF0369A1),
            method = Color(0xFFEA580C),
            url = Color(0xFF0284C7),
            statusOk = Color(0xFF047857),
            statusWarn = Color(0xFFB45309),
            statusErr = Color(0xFFB91C1C),
            punctuation = Color(0xFF475569),
            booleanNull = Color(0xFFBE185D)
        )
    }
}

/**
 * Pure-Kotlin multi-language syntax highlighter producing Compose AnnotatedStrings.
 * Handles HTML, XML, JSON, JavaScript, CSS, HTTP messages, and plain text.
 * Preserves exact input length so it is safe to use inside VisualTransformation editors.
 */
object SyntaxHighlighter {

    private const val MAX_HIGHLIGHT_CHARS = 32_000

    private val JS_KEYWORDS = setOf(
        "var", "let", "const", "function", "return", "if", "else", "for", "while",
        "do", "switch", "case", "break", "continue", "try", "catch", "finally",
        "throw", "new", "class", "extends", "import", "export", "from", "default",
        "async", "await", "typeof", "instanceof", "in", "of", "this", "super", "void",
        "delete", "yield", "static"
    )

    private val HTTP_METHODS = setOf(
        "GET", "POST", "PUT", "DELETE", "PATCH", "HEAD", "OPTIONS", "TRACE", "CONNECT"
    )

    private val URL_REGEX = Regex("""https?://[^\s"'<>)\]]+""")
    private val JSON_KEY_REGEX = Regex("""("(?:\\.|[^"\\])*")\s*:""")
    private val JSON_STRING_REGEX = Regex(""""(?:\\.|[^"\\])*"""")
    private val NUMBER_REGEX = Regex("""\b-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?(?:px|em|rem|%|vh|vw|ms|s)?\b""")
    private val HEX_COLOR_REGEX = Regex("""#[0-9a-fA-F]{3,8}\b""")
    private val BOOL_NULL_REGEX = Regex("""\b(?:true|false|null|undefined|NaN)\b""")
    private val JS_STRING_REGEX = Regex(""""(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|`(?:\\.|[^`\\])*`""")
    private val JS_COMMENT_REGEX = Regex("""/\*[\s\S]*?\*/|//[^\n]*""")
    private val HTML_COMMENT_REGEX = Regex("""<!--[\s\S]*?-->""")
    private val HTML_TAG_REGEX = Regex("""</?[a-zA-Z!][a-zA-Z0-9:\-]*|\s*/?>""")
    private val HTML_ATTR_REGEX = Regex("""\s([a-zA-Z_:][a-zA-Z0-9_:.:\-]*)\s*=""")
    private val QUOTED_ATTR_VAL_REGEX = Regex("""=\s*("(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*')""")
    private val CSS_PROP_REGEX = Regex("""([a-zA-Z\-]+)\s*:""")
    private val CSS_COMMENT_REGEX = Regex("""/\*[\s\S]*?\*/""")
    private val IDENT_REGEX = Regex("""\b[a-zA-Z_$][a-zA-Z0-9_$]*\b""")
    private val PERCENT_ESCAPE_REGEX = Regex("""%[0-9a-fA-F]{2}""")
    private val PUNCT_REGEX = Regex("""[{}()\[\];:,]""")

    fun detectLanguage(text: String, contentType: String = ""): SyntaxLanguage {
        val ct = contentType.lowercase()
        val trimmed = text.trimStart()
        return when {
            ct.contains("x-www-form-urlencoded") -> SyntaxLanguage.URL_ENCODED
            ct.contains("json") -> SyntaxLanguage.JSON
            ct.contains("html") -> SyntaxLanguage.HTML
            ct.contains("xml") || ct.contains("svg") -> SyntaxLanguage.XML
            ct.contains("javascript") || ct.contains("ecmascript") -> SyntaxLanguage.JAVASCRIPT
            ct.contains("css") -> SyntaxLanguage.CSS
            trimmed.startsWith("HTTP/") -> SyntaxLanguage.HTTP
            HTTP_METHODS.any { trimmed.startsWith("$it ") } -> SyntaxLanguage.HTTP
            trimmed.startsWith("{") || trimmed.startsWith("[") -> SyntaxLanguage.JSON
            trimmed.startsWith("<!DOCTYPE", ignoreCase = true) ||
                trimmed.startsWith("<html", ignoreCase = true) ||
                trimmed.startsWith("<head", ignoreCase = true) ||
                trimmed.startsWith("<body", ignoreCase = true) ||
                trimmed.startsWith("<div", ignoreCase = true) ||
                trimmed.startsWith("<script", ignoreCase = true) -> SyntaxLanguage.HTML
            trimmed.startsWith("<?xml") || (trimmed.startsWith("<") && trimmed.contains("</")) -> SyntaxLanguage.XML
            trimmed.contains("function ") || trimmed.contains("const ") || trimmed.contains("let ") -> SyntaxLanguage.JAVASCRIPT
            trimmed.contains("{") && trimmed.contains("}") && trimmed.contains(":") && !trimmed.contains("\"") -> SyntaxLanguage.CSS
            looksUrlEncoded(trimmed) -> SyntaxLanguage.URL_ENCODED
            else -> SyntaxLanguage.PLAIN
        }
    }

    private fun looksUrlEncoded(text: String): Boolean {
        if (text.contains('\n') || text.contains(' ') || !text.contains('=')) return false
        return Regex("""^[A-Za-z0-9_.\-%+\[\]]+=[^&\s]*(&[A-Za-z0-9_.\-%+\[\]]+=[^&\s]*)*$""").matches(text)
    }

    fun highlight(
        text: String,
        language: SyntaxLanguage = SyntaxLanguage.AUTO,
        contentType: String = "",
        lightTheme: Boolean = false
    ): AnnotatedString {
        val palette = if (lightTheme) SyntaxPalette.LIGHT else SyntaxPalette.DARK
        if (text.isEmpty()) return AnnotatedString("")
        val resolvedLang = if (language == SyntaxLanguage.AUTO) detectLanguage(text, contentType) else language
        val sliceEnd = text.length.coerceAtMost(MAX_HIGHLIGHT_CHARS)
        val head = if (sliceEnd < text.length) text.substring(0, sliceEnd) else text
        val tail = if (sliceEnd < text.length) text.substring(sliceEnd) else ""

        val highlightedHead = buildAnnotatedString {
            append(head)
            addStyle(SpanStyle(color = palette.plain), 0, head.length)
            when (resolvedLang) {
                SyntaxLanguage.JSON -> applyJson(this, head, palette)
                SyntaxLanguage.HTML, SyntaxLanguage.XML -> applyMarkup(this, head, palette)
                SyntaxLanguage.JAVASCRIPT -> applyJavaScript(this, head, palette)
                SyntaxLanguage.CSS -> applyCss(this, head, palette)
                SyntaxLanguage.HTTP -> applyHttp(this, head, palette)
                SyntaxLanguage.URL_ENCODED -> applyUrlEncoded(this, head, palette)
                SyntaxLanguage.PLAIN, SyntaxLanguage.AUTO -> applyUrls(this, head, palette)
            }
        }
        if (tail.isEmpty()) return highlightedHead
        return buildAnnotatedString {
            append(highlightedHead)
            pushStyle(SpanStyle(color = palette.plain))
            append(tail)
            pop()
        }
    }

    private fun applyUrls(builder: AnnotatedString.Builder, text: String, p: SyntaxPalette) {
        URL_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.url), m.range.first, m.range.last + 1)
        }
    }

    private fun applyUrlEncoded(builder: AnnotatedString.Builder, text: String, p: SyntaxPalette, offset: Int = 0) {
        var idx = 0
        while (idx <= text.length) {
            val amp = text.indexOf('&', idx)
            val pairEnd = if (amp >= 0) amp else text.length
            val pair = text.substring(idx, pairEnd)
            val eq = pair.indexOf('=')
            if (eq >= 0) {
                if (eq > 0) {
                    builder.addStyle(
                        SpanStyle(color = p.attribute, fontWeight = FontWeight.Medium),
                        offset + idx,
                        offset + idx + eq
                    )
                }
                builder.addStyle(SpanStyle(color = p.punctuation), offset + idx + eq, offset + idx + eq + 1)
                if (idx + eq + 1 < pairEnd) {
                    builder.addStyle(SpanStyle(color = p.string), offset + idx + eq + 1, offset + pairEnd)
                }
            } else if (pair.isNotEmpty()) {
                builder.addStyle(SpanStyle(color = p.attribute), offset + idx, offset + pairEnd)
            }
            if (amp < 0) break
            builder.addStyle(SpanStyle(color = p.keyword, fontWeight = FontWeight.Bold), offset + amp, offset + amp + 1)
            idx = amp + 1
        }
        PERCENT_ESCAPE_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.number, fontWeight = FontWeight.SemiBold), offset + m.range.first, offset + m.range.last + 1)
        }
    }

    private fun applyJson(builder: AnnotatedString.Builder, text: String, p: SyntaxPalette) {
        PUNCT_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.punctuation), m.range.first, m.range.last + 1)
        }
        NUMBER_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.number), m.range.first, m.range.last + 1)
        }
        BOOL_NULL_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.booleanNull, fontWeight = FontWeight.SemiBold), m.range.first, m.range.last + 1)
        }
        JSON_STRING_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.string), m.range.first, m.range.last + 1)
        }
        URL_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.url), m.range.first, m.range.last + 1)
        }
        JSON_KEY_REGEX.findAll(text).forEach { m ->
            val keyGroup = m.groups[1] ?: return@forEach
            builder.addStyle(SpanStyle(color = p.attribute, fontWeight = FontWeight.Medium), keyGroup.range.first, keyGroup.range.last + 1)
        }
    }

    private fun applyMarkup(builder: AnnotatedString.Builder, text: String, p: SyntaxPalette) {
        URL_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.url), m.range.first, m.range.last + 1)
        }
        // Highlight inline <script> and <style> contents first
        val scriptRegex = Regex("""<script[^>]*>([\s\S]*?)</script>""", RegexOption.IGNORE_CASE)
        scriptRegex.findAll(text).forEach { m ->
            val g = m.groups[1] ?: return@forEach
            if (g.value.isNotBlank()) applyJavaScript(builder, g.value, p, g.range.first)
        }
        val styleRegex = Regex("""<style[^>]*>([\s\S]*?)</style>""", RegexOption.IGNORE_CASE)
        styleRegex.findAll(text).forEach { m ->
            val g = m.groups[1] ?: return@forEach
            if (g.value.isNotBlank()) applyCss(builder, g.value, p, g.range.first)
        }
        HTML_TAG_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.tag, fontWeight = FontWeight.Medium), m.range.first, m.range.last + 1)
        }
        // Attributes only inside tag bounds `< ... >`
        val openTagRegex = Regex("""<[^!][^>]*>""")
        openTagRegex.findAll(text).forEach { tagMatch ->
            val tagText = tagMatch.value
            val base = tagMatch.range.first
            HTML_ATTR_REGEX.findAll(tagText).forEach { attr ->
                val g = attr.groups[1] ?: return@forEach
                builder.addStyle(SpanStyle(color = p.attribute), base + g.range.first, base + g.range.last + 1)
            }
            QUOTED_ATTR_VAL_REGEX.findAll(tagText).forEach { valMatch ->
                val g = valMatch.groups[1] ?: return@forEach
                builder.addStyle(SpanStyle(color = p.string), base + g.range.first, base + g.range.last + 1)
            }
            URL_REGEX.findAll(tagText).forEach { u ->
                builder.addStyle(SpanStyle(color = p.url), base + u.range.first, base + u.range.last + 1)
            }
        }
        // Comments win over everything inside them
        HTML_COMMENT_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.comment), m.range.first, m.range.last + 1)
        }
    }

    private fun applyJavaScript(builder: AnnotatedString.Builder, text: String, p: SyntaxPalette, offset: Int = 0) {
        PUNCT_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.punctuation), offset + m.range.first, offset + m.range.last + 1)
        }
        NUMBER_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.number), offset + m.range.first, offset + m.range.last + 1)
        }
        BOOL_NULL_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.booleanNull), offset + m.range.first, offset + m.range.last + 1)
        }
        IDENT_REGEX.findAll(text).forEach { m ->
            if (m.value in JS_KEYWORDS) {
                builder.addStyle(SpanStyle(color = p.keyword, fontWeight = FontWeight.SemiBold), offset + m.range.first, offset + m.range.last + 1)
            }
        }
        JS_STRING_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.string), offset + m.range.first, offset + m.range.last + 1)
        }
        URL_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.url), offset + m.range.first, offset + m.range.last + 1)
        }
        JS_COMMENT_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.comment), offset + m.range.first, offset + m.range.last + 1)
        }
    }

    private fun applyCss(builder: AnnotatedString.Builder, text: String, p: SyntaxPalette, offset: Int = 0) {
        PUNCT_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.punctuation), offset + m.range.first, offset + m.range.last + 1)
        }
        NUMBER_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.number), offset + m.range.first, offset + m.range.last + 1)
        }
        HEX_COLOR_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.number, fontWeight = FontWeight.SemiBold), offset + m.range.first, offset + m.range.last + 1)
        }
        CSS_PROP_REGEX.findAll(text).forEach { m ->
            val g = m.groups[1] ?: return@forEach
            builder.addStyle(SpanStyle(color = p.attribute), offset + g.range.first, offset + g.range.last + 1)
        }
        JS_STRING_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.string), offset + m.range.first, offset + m.range.last + 1)
        }
        URL_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.url), offset + m.range.first, offset + m.range.last + 1)
        }
        CSS_COMMENT_REGEX.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.comment), offset + m.range.first, offset + m.range.last + 1)
        }
    }

    private fun applyHttp(builder: AnnotatedString.Builder, text: String, p: SyntaxPalette) {
        val blankIdx = text.indexOf("\r\n\r\n").takeIf { it >= 0 }
            ?: text.indexOf("\n\n").takeIf { it >= 0 }
        val sepLen = if (blankIdx != null && text.startsWith("\r\n\r\n", blankIdx)) 4 else 2
        val headerSectionEnd = blankIdx ?: text.length
        val headerSection = text.substring(0, headerSectionEnd)
        var detectedBodyContentType = ""

        var lineStart = 0
        var lineIndex = 0
        while (lineStart < headerSection.length) {
            val nl = headerSection.indexOf('\n', lineStart)
            val lineEnd = if (nl >= 0) nl else headerSection.length
            val line = headerSection.substring(lineStart, lineEnd).trimEnd('\r')

            if (lineIndex == 0) {
                val parts = line.split(" ", limit = 3)
                if (parts.isNotEmpty() && parts[0].uppercase() in HTTP_METHODS) {
                    // Request line: METHOD path HTTP/1.1
                    builder.addStyle(SpanStyle(color = p.method, fontWeight = FontWeight.Bold), lineStart, lineStart + parts[0].length)
                    if (parts.size >= 2) {
                        val pathStart = lineStart + parts[0].length + 1
                        builder.addStyle(SpanStyle(color = p.url), pathStart, pathStart + parts[1].length)
                    }
                    if (parts.size >= 3) {
                        val verStart = lineStart + parts[0].length + 1 + parts[1].length + 1
                        builder.addStyle(SpanStyle(color = p.punctuation), verStart, lineStart + line.length)
                    }
                } else if (line.startsWith("HTTP/")) {
                    // Status line: HTTP/1.1 200 OK
                    val verEnd = parts[0].length
                    builder.addStyle(SpanStyle(color = p.punctuation), lineStart, lineStart + verEnd)
                    val code = parts.getOrNull(1)?.toIntOrNull()
                    if (code != null) {
                        val codeStart = lineStart + verEnd + 1
                        val statusColor = when {
                            code in 200..299 -> p.statusOk
                            code in 300..499 -> p.statusWarn
                            else -> p.statusErr
                        }
                        builder.addStyle(SpanStyle(color = statusColor, fontWeight = FontWeight.Bold), codeStart, lineStart + line.length)
                    }
                } else {
                    highlightHeaderLine(builder, line, lineStart, p) { detectedBodyContentType = it }
                }
            } else {
                highlightHeaderLine(builder, line, lineStart, p) { detectedBodyContentType = it }
            }
            if (nl < 0) break
            lineStart = nl + 1
            lineIndex++
        }

        if (blankIdx != null) {
            val bodyStart = blankIdx + sepLen
            if (bodyStart < text.length) {
                val body = text.substring(bodyStart)
                val bodyLang = detectLanguage(body, detectedBodyContentType)
                when (bodyLang) {
                    SyntaxLanguage.JSON -> applyJsonOffset(builder, body, p, bodyStart)
                    SyntaxLanguage.HTML, SyntaxLanguage.XML -> applyMarkupOffset(builder, body, p, bodyStart)
                    SyntaxLanguage.JAVASCRIPT -> applyJavaScript(builder, body, p, bodyStart)
                    SyntaxLanguage.CSS -> applyCss(builder, body, p, bodyStart)
                    SyntaxLanguage.URL_ENCODED -> applyUrlEncoded(builder, body, p, bodyStart)
                    else -> URL_REGEX.findAll(body).forEach { m ->
                        builder.addStyle(SpanStyle(color = p.url), bodyStart + m.range.first, bodyStart + m.range.last + 1)
                    }
                }
            }
        }
    }

    private fun highlightHeaderLine(
        builder: AnnotatedString.Builder,
        line: String,
        lineStart: Int,
        p: SyntaxPalette,
        onContentType: (String) -> Unit
    ) {
        val colon = line.indexOf(':')
        if (colon > 0) {
            val name = line.substring(0, colon)
            val value = line.substring(colon + 1)
            builder.addStyle(SpanStyle(color = p.headerName, fontWeight = FontWeight.Medium), lineStart, lineStart + colon)
            builder.addStyle(SpanStyle(color = p.punctuation), lineStart + colon, lineStart + colon + 1)
            builder.addStyle(SpanStyle(color = p.string), lineStart + colon + 1, lineStart + line.length)
            if (name.equals("Content-Type", ignoreCase = true)) {
                onContentType(value.trim())
            }
        }
    }

    private fun applyJsonOffset(builder: AnnotatedString.Builder, text: String, p: SyntaxPalette, offset: Int) {
        val sub = highlight(text, SyntaxLanguage.JSON, "", lightTheme = (p == SyntaxPalette.LIGHT))
        sub.spanStyles.forEach { s ->
            builder.addStyle(s.item, offset + s.start, offset + s.end)
        }
    }

    private fun applyMarkupOffset(builder: AnnotatedString.Builder, text: String, p: SyntaxPalette, offset: Int) {
        val sub = highlight(text, SyntaxLanguage.HTML, "", lightTheme = (p == SyntaxPalette.LIGHT))
        sub.spanStyles.forEach { s ->
            builder.addStyle(s.item, offset + s.start, offset + s.end)
        }
    }
}

/**
 * Live syntax-highlighting VisualTransformation for Compose TextFields.
 * Keeps cursor, selection, copy/paste, and scrolling 100% native via OffsetMapping.Identity.
 */
class SyntaxHighlightVisualTransformation(
    private val language: SyntaxLanguage = SyntaxLanguage.AUTO,
    private val contentType: String = "",
    private val lightTheme: Boolean = false
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val highlighted = SyntaxHighlighter.highlight(
            text = text.text,
            language = language,
            contentType = contentType,
            lightTheme = lightTheme
        )
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}
