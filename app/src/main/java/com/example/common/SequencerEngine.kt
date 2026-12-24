package com.example.common

import kotlin.math.log2

data class CharFrequency(
    val label: String,
    val count: Int,
    val ratio: Float
)

data class SequencerAnalysis(
    val sampleCount: Int,
    val uniqueCount: Int,
    val avgLength: Double,
    val shannonEntropyPerChar: Double,
    val estimatedTotalBits: Double,
    val charsetSize: Int,
    val hasLower: Boolean,
    val hasUpper: Boolean,
    val hasDigits: Boolean,
    val hasSymbols: Boolean,
    val bitBalanceRatio: Double,
    val rating: String,
    val topFrequencies: List<CharFrequency>
)

object SequencerEngine {

    fun analyze(rawSamples: String): SequencerAnalysis {
        val samples = rawSamples.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (samples.isEmpty()) {
            return SequencerAnalysis(0, 0, 0.0, 0.0, 0.0, 0, false, false, false, false, 0.0, "No Data", emptyList())
        }

        val combined = samples.joinToString("")
        val freq = mutableMapOf<Char, Int>()
        var hasLower = false
        var hasUpper = false
        var hasDigits = false
        var hasSymbols = false
        var ones = 0
        var totalBitsCount = 0

        for (ch in combined) {
            freq[ch] = (freq[ch] ?: 0) + 1
            when {
                ch in 'a'..'z' -> hasLower = true
                ch in 'A'..'Z' -> hasUpper = true
                ch in '0'..'9' -> hasDigits = true
                else -> hasSymbols = true
            }
            val code = ch.code and 0xFF
            ones += Integer.bitCount(code)
            totalBitsCount += 8
        }

        val totalChars = combined.length.toDouble()
        var entropy = 0.0
        for (count in freq.values) {
            val p = count / totalChars
            entropy -= p * log2(p)
        }

        val avgLen = samples.map { it.length }.average()
        val totalEntropyBits = entropy * avgLen
        val bitBalance = if (totalBitsCount > 0) ones.toDouble() / totalBitsCount else 0.0
        val uniqueCount = samples.toSet().size
        val duplicatePenalty = if (uniqueCount < samples.size) 0.5 else 1.0
        val effectiveBits = totalEntropyBits * duplicatePenalty

        val rating = when {
            uniqueCount < samples.size -> "Weak (Duplicates Found)"
            effectiveBits >= 128.0 -> "Excellent (>=128 bits)"
            effectiveBits >= 80.0 -> "Strong (80-127 bits)"
            effectiveBits >= 48.0 -> "Fair (48-79 bits)"
            else -> "Weak (<48 bits)"
        }

        val maxCount = freq.values.maxOrNull()?.toFloat() ?: 1f
        val top = freq.entries
            .sortedByDescending { it.value }
            .take(18)
            .map { (ch, count) ->
                CharFrequency(
                    label = when (ch) {
                        ' ' -> "SP"
                        '\t' -> "TAB"
                        else -> ch.toString()
                    },
                    count = count,
                    ratio = count / maxCount
                )
            }

        return SequencerAnalysis(
            sampleCount = samples.size,
            uniqueCount = uniqueCount,
            avgLength = avgLen,
            shannonEntropyPerChar = entropy,
            estimatedTotalBits = effectiveBits,
            charsetSize = freq.size,
            hasLower = hasLower,
            hasUpper = hasUpper,
            hasDigits = hasDigits,
            hasSymbols = hasSymbols,
            bitBalanceRatio = bitBalance,
            rating = rating,
            topFrequencies = top
        )
    }

    fun sampleSizeDisclaimer(sampleCount: Int): String = when {
        sampleCount == 0 -> "No token samples provided."
        sampleCount < 30 -> "Low sample size ($sampleCount). Statistical entropy estimates are indicative only — collect 100+ samples for meaningful analysis."
        sampleCount < 100 -> "Moderate sample size ($sampleCount). Patterns can still be missed without larger captures."
        else -> "Sample size ($sampleCount) is suitable for preliminary randomness screening (not a formal FIPS/NIST certification)."
    }

    fun extractFromCookieHeader(responseHeadersList: List<String>, cookieName: String): List<String> {
        val target = cookieName.trim().lowercase()
        if (target.isEmpty()) return emptyList()
        val out = mutableListOf<String>()
        responseHeadersList.forEach { headers ->
            headers.lines().forEach { line ->
                if (line.startsWith("set-cookie:", ignoreCase = true)) {
                    val valuePart = line.substringAfter(':').trim().substringBefore(';')
                    val k = valuePart.substringBefore('=').trim().lowercase()
                    if (k == target && valuePart.contains('=')) {
                        val v = valuePart.substringAfter('=').trim()
                        if (v.isNotEmpty()) out.add(v)
                    }
                }
            }
        }
        return out
    }

    fun extractFromHeader(responseHeadersList: List<String>, headerName: String): List<String> {
        val target = headerName.trim().lowercase()
        if (target.isEmpty()) return emptyList()
        val out = mutableListOf<String>()
        responseHeadersList.forEach { headers ->
            headers.lines().forEach { line ->
                val colon = line.indexOf(':')
                if (colon > 0 && line.substring(0, colon).trim().lowercase() == target) {
                    val v = line.substring(colon + 1).trim()
                    if (v.isNotEmpty()) out.add(v)
                }
            }
        }
        return out
    }

    fun extractFromJsonField(bodies: List<String>, fieldName: String): List<String> {
        val key = Regex.escape(fieldName.trim())
        if (key.isEmpty()) return emptyList()
        val rx = Regex("""["']$key["']\s*:\s*["']([^"']+)["']""")
        return bodies.flatMap { body -> rx.findAll(body).map { it.groupValues[1] }.toList() }
    }

    fun extractFromRegex(texts: List<String>, pattern: String): List<String> {
        if (pattern.isBlank()) return emptyList()
        return try {
            val rx = Regex(pattern)
            texts.flatMap { t ->
                rx.findAll(t).mapNotNull { m ->
                    (m.groups[1]?.value ?: m.value).takeIf { it.isNotEmpty() }
                }.toList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
