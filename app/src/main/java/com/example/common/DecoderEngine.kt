package com.example.common

import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Base64

enum class CodecMode(val label: String) {
    URL("URL"),
    BASE64("Base64"),
    BASE64_URL("Base64URL"),
    HEX("Hex"),
    HTML("HTML"),
    UNICODE("Unicode"),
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
            CodecMode.HTML -> htmlEncode(input)
            CodecMode.UNICODE -> input.map { ch ->
                if (ch.code > 127 || ch == '<' || ch == '>' || ch == '"' || ch == '\'')
                    "\\u%04x".format(ch.code)
                else ch.toString()
            }.joinToString("")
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
            CodecMode.HTML -> htmlDecode(input)
            CodecMode.UNICODE -> unicodeDecode(input)
            CodecMode.JWT -> {
                val info = JwtInspector.inspect(input.trim())
                if (!info.validFormat) info.error ?: "Invalid JWT"
                else "=== HEADER ===\n${info.headerJson}\n\n=== PAYLOAD ===\n${info.payloadJson}\n\n=== SIGNATURE ===\n${info.signature}"
            }
        }
    } catch (e: Exception) {
        "Decode error: ${e.message}"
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
        return results
    }
}
