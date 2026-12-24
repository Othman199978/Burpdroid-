package com.example.common

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.InflaterInputStream

object HttpFormatters {

    private val prettyJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    fun parseHeadersText(headersText: String): List<ParsedHeader> {
        return headersText.lines()
            .map { it.trimEnd('\r') }
            .filter { it.isNotBlank() && it.contains(':') }
            .map { line ->
                val idx = line.indexOf(':')
                ParsedHeader(
                    name = line.substring(0, idx).trim(),
                    value = line.substring(idx + 1).trim()
                )
            }
    }

    fun headersListToText(headers: List<ParsedHeader>): String =
        headers.joinToString("\n") { "${it.name}: ${it.value}" }

    fun headersMapToText(headers: Map<String, String>): String =
        headers.entries.joinToString("\n") { "${it.key}: ${it.value}" }

    fun parseHeadersMap(headersText: String): Map<String, String> {
        val map = linkedMapOf<String, String>()
        parseHeadersText(headersText).forEach { map[it.name] = it.value }
        return map
    }

    fun formatRawRequest(method: String, pathOrUrl: String, headersText: String, body: String): String {
        val sb = StringBuilder()
        sb.append("$method $pathOrUrl HTTP/1.1\n")
        if (headersText.isNotBlank()) sb.append(headersText.trimEnd()).append('\n')
        sb.append('\n')
        if (body.isNotEmpty()) sb.append(body)
        return sb.toString()
    }

    fun formatRawResponse(statusCode: Int, reason: String, headersText: String, body: String): String {
        val sb = StringBuilder()
        sb.append("HTTP/1.1 $statusCode ${reason.ifBlank { statusReason(statusCode) }}\n")
        if (headersText.isNotBlank()) sb.append(headersText.trimEnd()).append('\n')
        sb.append('\n')
        if (body.isNotEmpty()) sb.append(body)
        return sb.toString()
    }

    fun prettyPrintBody(body: String, contentType: String = ""): String {
        if (body.isBlank()) return ""
        val trimmed = body.trim()
        // Try JSON first
        if (contentType.contains("json", ignoreCase = true) ||
            trimmed.startsWith("{") || trimmed.startsWith("[")
        ) {
            try {
                val element: JsonElement = prettyJson.parseToJsonElement(trimmed)
                return prettyJson.encodeToString(JsonElement.serializer(), element)
            } catch (_: Exception) {
                // fallback below
            }
        }
        // Simple XML / HTML indentation
        if (contentType.contains("xml", ignoreCase = true) ||
            contentType.contains("html", ignoreCase = true) ||
            trimmed.startsWith("<")
        ) {
            return prettyPrintMarkup(trimmed)
        }
        // Form urlencoded
        if (contentType.contains("x-www-form-urlencoded", ignoreCase = true) && trimmed.contains("=")) {
            return trimmed.split("&").joinToString("\n") { pair ->
                val parts = pair.split("=", limit = 2)
                if (parts.size == 2) "${DecoderEngine.urlDecode(parts[0])} = ${DecoderEngine.urlDecode(parts[1])}"
                else pair
            }
        }
        return body
    }

    private fun prettyPrintMarkup(input: String): String {
        val tokens = Regex("(<[^>]+>|[^<]+)").findAll(input).map { it.value.trim() }.filter { it.isNotEmpty() }
        val sb = StringBuilder()
        var indent = 0
        for (tok in tokens) {
            if (tok.startsWith("</")) {
                indent = (indent - 1).coerceAtLeast(0)
                sb.append("  ".repeat(indent)).append(tok).append('\n')
            } else if (tok.startsWith("<") && !tok.endsWith("/>") && !tok.startsWith("<!") && !tok.startsWith("<?")) {
                sb.append("  ".repeat(indent)).append(tok).append('\n')
                indent++
            } else {
                sb.append("  ".repeat(indent)).append(tok).append('\n')
            }
        }
        return sb.toString().trimEnd()
    }

    fun toHexDump(text: String, maxBytes: Int = 4096): String {
        val bytes = text.toByteArray(Charsets.UTF_8)
        return toHexDump(bytes, maxBytes)
    }

    fun toHexDump(bytes: ByteArray, maxBytes: Int = 4096): String {
        if (bytes.isEmpty()) return "(empty)"
        val limit = bytes.size.coerceAtMost(maxBytes)
        val sb = StringBuilder()
        var offset = 0
        while (offset < limit) {
            sb.append("%08X  ".format(offset))
            val lineEnd = (offset + 16).coerceAtMost(limit)
            for (i in offset until offset + 16) {
                if (i < lineEnd) {
                    sb.append("%02X ".format(bytes[i].toInt() and 0xFF))
                } else {
                    sb.append("   ")
                }
                if (i == offset + 7) sb.append(' ')
            }
            sb.append(" |")
            for (i in offset until lineEnd) {
                val b = bytes[i].toInt() and 0xFF
                sb.append(if (b in 32..126) b.toChar() else '.')
            }
            sb.append("|\n")
            offset += 16
        }
        if (bytes.size > maxBytes) {
            sb.append("... (${bytes.size - maxBytes} more bytes truncated)")
        }
        return sb.toString().trimEnd()
    }

    fun decodeBodyBytes(raw: ByteArray, contentEncoding: String?): ByteArray {
        val enc = contentEncoding?.lowercase()?.trim().orEmpty()
        return try {
            when {
                enc.contains("gzip") -> GZIPInputStream(ByteArrayInputStream(raw)).use { it.readBytes() }
                enc.contains("deflate") -> InflaterInputStream(ByteArrayInputStream(raw)).use { it.readBytes() }
                else -> raw
            }
        } catch (_: Exception) {
            raw
        }
    }

    fun decodeChunked(raw: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        var pos = 0
        while (pos < raw.size) {
            var lineEnd = pos
            while (lineEnd + 1 < raw.size && !(raw[lineEnd] == '\r'.code.toByte() && raw[lineEnd + 1] == '\n'.code.toByte())) {
                lineEnd++
            }
            if (lineEnd + 1 >= raw.size) break
            val sizeToken = String(raw, pos, lineEnd - pos, Charsets.US_ASCII)
                .substringBefore(';').trim()
            val chunkSize = sizeToken.toIntOrNull(16) ?: break
            pos = lineEnd + 2
            if (chunkSize == 0) break
            if (pos + chunkSize > raw.size) {
                out.write(raw, pos, raw.size - pos)
                break
            }
            out.write(raw, pos, chunkSize)
            pos += chunkSize + 2 // skip trailing CRLF
        }
        return out.toByteArray()
    }

    fun statusReason(code: Int): String = when (code) {
        101 -> "Switching Protocols"
        200 -> "OK"
        201 -> "Created"
        204 -> "No Content"
        301 -> "Moved Permanently"
        302 -> "Found"
        304 -> "Not Modified"
        307 -> "Temporary Redirect"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        403 -> "Forbidden"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        409 -> "Conflict"
        429 -> "Too Many Requests"
        500 -> "Internal Server Error"
        502 -> "Bad Gateway"
        503 -> "Service Unavailable"
        else -> ""
    }
}
