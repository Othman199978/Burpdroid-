package com.example.common

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.Inflater

enum class CodecMode(val label: String) {
    URL("URL"),
    BASE64("Base64"),
    BASE64_URL("Base64URL"),
    HEX("Hex"),
    BINARY("Binary"),
    HTML("HTML"),
    UNICODE("Unicode"),
    JSON_ESCAPE("JSON Esc"),
    GZIP("GZIP (B64)"),
    DEFLATE("Deflate (B64)"),
    JWT("JWT")
}

object DecoderEngine {

    fun encode(input: String, mode: CodecMode): String = try {
        when (mode) {
            CodecMode.URL -> URLEncoder.encode(input, Charsets.UTF_8.name())
            CodecMode.BASE64 -> Base64.getEncoder().encodeToString(input.toByteArray(Charsets.UTF_8))
            CodecMode.BASE64_URL -> Base64.getUrlEncoder().withoutPadding()
                .encodeToString(input.toByteArray(Charsets.UTF_8))
            CodecMode.HEX -> input.toByteArray(Charsets.UTF_8).joinToString("") { "%02x".format(it) }
            CodecMode.BINARY -> input.toByteArray(Charsets.UTF_8).joinToString(" ") {
                (it.toInt() and 0xFF).toString(2).padStart(8, '0')
            }
            CodecMode.HTML -> htmlEncode(input)
            CodecMode.UNICODE -> input.map { ch ->
                if (ch.code > 127 || ch == '<' || ch == '>' || ch == '"' || ch == '\'')
                    "\\u%04x".format(ch.code)
                else ch.toString()
            }.joinToString("")
            CodecMode.JSON_ESCAPE -> jsonEscape(input)
            CodecMode.GZIP -> Base64.getEncoder().encodeToString(gzipCompress(input.toByteArray(Charsets.UTF_8)))
            CodecMode.DEFLATE -> Base64.getEncoder().encodeToString(deflateCompress(input.toByteArray(Charsets.UTF_8)))
            CodecMode.JWT -> "JWT is decode-only here (use Inspect)."
        }
    } catch (e: Exception) {
        "Encode error: ${e.message}"
    }

    fun decode(input: String, mode: CodecMode): String = try {
        when (mode) {
            CodecMode.URL -> urlDecode(input)
            CodecMode.BASE64 -> String(Base64.getDecoder().decode(input.trim()), Charsets.UTF_8)
            CodecMode.BASE64_URL -> {
                val cleaned = input.trim()
                val padded = when (cleaned.length % 4) {
                    2 -> "$cleaned=="
                    3 -> "$cleaned="
                    else -> cleaned
                }
                String(Base64.getUrlDecoder().decode(padded), Charsets.UTF_8)
            }
            CodecMode.HEX -> hexDecode(input)
            CodecMode.BINARY -> binaryDecode(input)
            CodecMode.HTML -> htmlDecode(input)
            CodecMode.UNICODE -> unicodeDecode(input)
            CodecMode.JSON_ESCAPE -> jsonUnescape(input)
            CodecMode.GZIP -> String(gzipDecompress(Base64.getDecoder().decode(input.trim())), Charsets.UTF_8)
            CodecMode.DEFLATE -> String(deflateDecompress(Base64.getDecoder().decode(input.trim())), Charsets.UTF_8)
            CodecMode.JWT -> {
                val info = JwtInspector.inspect(input.trim())
                if (!info.validFormat) info.error ?: "Invalid JWT"
                else "=== HEADER ===\n${info.headerJson}\n\n=== PAYLOAD ===\n${info.payloadJson}\n\n=== SIGNATURE ===\n${info.signature}"
            }
        }
    } catch (e: Exception) {
        "Decode error: ${e.message}"
    }

    /**
     * Applies a sequence of (mode, isEncode) steps from left to right.
     */
    fun applyChain(input: String, steps: List<Pair<CodecMode, Boolean>>): String {
        var current = input
        for ((mode, encodeOp) in steps) {
            current = if (encodeOp) encode(current, mode) else decode(current, mode)
            if (current.startsWith("Encode error:") || current.startsWith("Decode error:")) break
        }
        return current
    }

    fun urlDecode(input: String): String =
        URLDecoder.decode(input, Charsets.UTF_8.name())

    private fun hexDecode(input: String): String {
        val clean = input.replace(Regex("0[xX]|[\\s:\\-]+"), "")
        if (clean.length % 2 != 0) throw IllegalArgumentException("Hex string length must be even")
        val bytes = ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return String(bytes, Charsets.UTF_8)
    }

    private fun htmlEncode(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }

    private fun htmlDecode(input: String): String {
        var out = input
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
        out = Regex("&#x([0-9a-fA-F]+);").replace(out) { m ->
            m.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: m.value
        }
        out = Regex("&#([0-9]+);").replace(out) { m ->
            m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: m.value
        }
        return out.replace("&amp;", "&")
    }

    private fun unicodeDecode(input: String): String {
        return Regex("\\\\u([0-9a-fA-F]{4})").replace(input) { m ->
            m.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: m.value
        }
    }

    private fun binaryDecode(input: String): String {
        val bits = input.replace(Regex("[\\s,_\\-]+"), "")
        if (bits.isEmpty() || !bits.all { it == '0' || it == '1' }) {
            throw IllegalArgumentException("Binary input must contain only 0 and 1")
        }
        if (bits.length % 8 != 0) throw IllegalArgumentException("Binary length must be a multiple of 8 bits")
        val bytes = ByteArray(bits.length / 8) { i ->
            bits.substring(i * 8, i * 8 + 8).toInt(2).toByte()
        }
        return String(bytes, Charsets.UTF_8)
    }

    private fun jsonEscape(input: String): String = buildString(input.length + 8) {
        for (ch in input) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
            }
        }
    }

    private fun jsonUnescape(input: String): String = buildString(input.length) {
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            if (ch == '\\' && i + 1 < input.length) {
                val next = input[i + 1]
                when (next) {
                    '\\' -> { append('\\'); i += 2 }
                    '"' -> { append('"'); i += 2 }
                    '/' -> { append('/'); i += 2 }
                    'n' -> { append('\n'); i += 2 }
                    'r' -> { append('\r'); i += 2 }
                    't' -> { append('\t'); i += 2 }
                    'b' -> { append('\b'); i += 2 }
                    'f' -> { append('\u000C'); i += 2 }
                    'u' -> if (i + 5 < input.length) {
                        val hex = input.substring(i + 2, i + 6)
                        val code = hex.toIntOrNull(16)
                        if (code != null) { append(code.toChar()); i += 6 } else { append(ch); i++ }
                    } else { append(ch); i++ }
                    else -> { append(next); i += 2 }
                }
            } else {
                append(ch)
                i++
            }
        }
    }

    private fun gzipCompress(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(data) }
        return out.toByteArray()
    }

    private fun gzipDecompress(data: ByteArray): ByteArray {
        GZIPInputStream(ByteArrayInputStream(data)).use { gis ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            var total = 0
            while (true) {
                val n = gis.read(buf)
                if (n <= 0) break
                total += n
                if (total > 2_000_000) throw IllegalStateException("Decompressed output exceeds 2MB safety cap")
                out.write(buf, 0, n)
            }
            return out.toByteArray()
        }
    }

    private fun deflateCompress(data: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, false)
        deflater.setInput(data)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        try {
            while (!deflater.finished()) {
                val n = deflater.deflate(buf)
                if (n > 0) out.write(buf, 0, n) else break
            }
        } finally {
            deflater.end()
        }
        return out.toByteArray()
    }

    private fun deflateDecompress(data: ByteArray): ByteArray {
        val inflater = Inflater(false)
        inflater.setInput(data)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0
        try {
            while (!inflater.finished() && !inflater.needsInput()) {
                val n = inflater.inflate(buf)
                if (n <= 0) break
                total += n
                if (total > 2_000_000) throw IllegalStateException("Decompressed output exceeds 2MB safety cap")
                out.write(buf, 0, n)
            }
        } finally {
            inflater.end()
        }
        return out.toByteArray()
    }

    fun smartDecode(input: String): List<Pair<CodecMode, String>> {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return emptyList()
        val results = mutableListOf<Pair<CodecMode, String>>()
        if (trimmed.contains("%")) {
            val d = decode(trimmed, CodecMode.URL)
            if (d != trimmed && !d.startsWith("Decode error:")) results.add(CodecMode.URL to d)
        }
        if (trimmed.count { it == '.' } == 2 && JwtInspector.inspect(trimmed).validFormat) {
            results.add(CodecMode.JWT to decode(trimmed, CodecMode.JWT))
        }
        if (trimmed.length >= 4 && trimmed.matches(Regex("^[A-Za-z0-9+/=_-]+$"))) {
            val d = decode(trimmed, CodecMode.BASE64_URL)
            if (!d.startsWith("Decode error:") && d.all { it.code >= 9 && it.code <= 126 || it.code > 160 }) {
                results.add(CodecMode.BASE64_URL to d)
            }
        }
        if (trimmed.matches(Regex("^([0-9a-fA-F]{2}[\\s:]?)+$")) && trimmed.length >= 4) {
            val d = decode(trimmed, CodecMode.HEX)
            if (!d.startsWith("Decode error:")) results.add(CodecMode.HEX to d)
        }
        if (trimmed.contains("&")) {
            val d = decode(trimmed, CodecMode.HTML)
            if (d != trimmed) results.add(CodecMode.HTML to d)
        }
        if (trimmed.contains("\\u")) {
            val d = decode(trimmed, CodecMode.UNICODE)
            if (d != trimmed) results.add(CodecMode.UNICODE to d)
        }
        if (trimmed.contains("\\u") || trimmed.contains("\\n") || trimmed.contains("\\\"")) {
            val d = decode(trimmed, CodecMode.JSON_ESCAPE)
            if (d != trimmed && !d.startsWith("Decode error:")) results.add(CodecMode.JSON_ESCAPE to d)
        }
        if (trimmed.length >= 8 && trimmed.matches(Regex("^([01]{8}\\s*)+$"))) {
            val d = decode(trimmed, CodecMode.BINARY)
            if (!d.startsWith("Decode error:")) results.add(CodecMode.BINARY to d)
        }
        if (trimmed.startsWith("H4sI")) {
            val d = decode(trimmed, CodecMode.GZIP)
            if (!d.startsWith("Decode error:")) results.add(CodecMode.GZIP to d)
        }
        return results
    }
}
