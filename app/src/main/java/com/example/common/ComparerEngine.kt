package com.example.common

enum class DiffType { EQUAL, ADDED, REMOVED, MODIFIED }

data class CharDiffSegment(
    val text: String,
    val type: DiffType
)

data class DiffLine(
    val type: DiffType,
    val leftLineNo: Int?,
    val rightLineNo: Int?,
    val leftText: String,
    val rightText: String,
    val charDiffLeft: List<CharDiffSegment> = emptyList(),
    val charDiffRight: List<CharDiffSegment> = emptyList()
)

data class DiffSummary(
    val lines: List<DiffLine>,
    val addedCount: Int,
    val removedCount: Int,
    val modifiedCount: Int,
    val equalCount: Int
)

object ComparerEngine {

    fun diff(leftText: String, rightText: String): DiffSummary {
        val left = if (leftText.isEmpty()) emptyList() else leftText.replace("\r\n", "\n").split("\n")
        val right = if (rightText.isEmpty()) emptyList() else rightText.replace("\r\n", "\n").split("\n")
        val m = left.size
        val n = right.size

        // Guard against huge texts: fallback to positional comparison
        if (m * n > 250_000) {
            return positionalDiff(left, right)
        }

        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in m - 1 downTo 0) {
            for (j in n - 1 downTo 0) {
                dp[i][j] = if (left[i] == right[j]) dp[i + 1][j + 1] + 1
                else maxOf(dp[i + 1][j], dp[i][j + 1])
            }
        }

        val rawOps = mutableListOf<DiffLine>()
        var i = 0
        var j = 0
        while (i < m && j < n) {
            when {
                left[i] == right[j] -> {
                    rawOps.add(DiffLine(DiffType.EQUAL, i + 1, j + 1, left[i], right[j]))
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    rawOps.add(DiffLine(DiffType.REMOVED, i + 1, null, left[i], ""))
                    i++
                }
                else -> {
                    rawOps.add(DiffLine(DiffType.ADDED, null, j + 1, "", right[j]))
                    j++
                }
            }
        }
        while (i < m) {
            rawOps.add(DiffLine(DiffType.REMOVED, i + 1, null, left[i], ""))
            i++
        }
        while (j < n) {
            rawOps.add(DiffLine(DiffType.ADDED, null, j + 1, "", right[j]))
            j++
        }

        // Collapse adjacent REMOVED + ADDED pairs into MODIFIED with inline char diff
        val merged = mutableListOf<DiffLine>()
        var idx = 0
        while (idx < rawOps.size) {
            if (idx + 1 < rawOps.size &&
                rawOps[idx].type == DiffType.REMOVED &&
                rawOps[idx + 1].type == DiffType.ADDED
            ) {
                val l = rawOps[idx]
                val r = rawOps[idx + 1]
                val (cLeft, cRight) = charDiff(l.leftText, r.rightText)
                merged.add(
                    DiffLine(
                        type = DiffType.MODIFIED,
                        leftLineNo = l.leftLineNo,
                        rightLineNo = r.rightLineNo,
                        leftText = l.leftText,
                        rightText = r.rightText,
                        charDiffLeft = cLeft,
                        charDiffRight = cRight
                    )
                )
                idx += 2
            } else {
                merged.add(rawOps[idx])
                idx++
            }
        }

        return DiffSummary(
            lines = merged,
            addedCount = merged.count { it.type == DiffType.ADDED },
            removedCount = merged.count { it.type == DiffType.REMOVED },
            modifiedCount = merged.count { it.type == DiffType.MODIFIED },
            equalCount = merged.count { it.type == DiffType.EQUAL }
        )
    }

    private fun positionalDiff(left: List<String>, right: List<String>): DiffSummary {
        val max = maxOf(left.size, right.size)
        val lines = mutableListOf<DiffLine>()
        for (k in 0 until max) {
            val l = left.getOrNull(k)
            val r = right.getOrNull(k)
            when {
                l != null && r != null && l == r -> lines.add(DiffLine(DiffType.EQUAL, k + 1, k + 1, l, r))
                l != null && r != null -> {
                    val (cl, cr) = charDiff(l, r)
                    lines.add(DiffLine(DiffType.MODIFIED, k + 1, k + 1, l, r, cl, cr))
                }
                l != null -> lines.add(DiffLine(DiffType.REMOVED, k + 1, null, l, ""))
                r != null -> lines.add(DiffLine(DiffType.ADDED, null, k + 1, "", r))
            }
        }
        return DiffSummary(
            lines = lines,
            addedCount = lines.count { it.type == DiffType.ADDED },
            removedCount = lines.count { it.type == DiffType.REMOVED },
            modifiedCount = lines.count { it.type == DiffType.MODIFIED },
            equalCount = lines.count { it.type == DiffType.EQUAL }
        )
    }

    fun charDiff(a: String, b: String): Pair<List<CharDiffSegment>, List<CharDiffSegment>> {
        var prefix = 0
        val minLen = minOf(a.length, b.length)
        while (prefix < minLen && a[prefix] == b[prefix]) prefix++
        var suffix = 0
        while (suffix < (minLen - prefix) && a[a.length - 1 - suffix] == b[b.length - 1 - suffix]) suffix++

        val aMid = a.substring(prefix, a.length - suffix)
        val bMid = b.substring(prefix, b.length - suffix)
        val pre = a.substring(0, prefix)
        val post = a.substring(a.length - suffix)

        val leftSegs = buildList {
            if (pre.isNotEmpty()) add(CharDiffSegment(pre, DiffType.EQUAL))
            if (aMid.isNotEmpty()) add(CharDiffSegment(aMid, DiffType.REMOVED))
            if (post.isNotEmpty()) add(CharDiffSegment(post, DiffType.EQUAL))
        }
        val rightSegs = buildList {
            if (pre.isNotEmpty()) add(CharDiffSegment(pre, DiffType.EQUAL))
            if (bMid.isNotEmpty()) add(CharDiffSegment(bMid, DiffType.ADDED))
            if (post.isNotEmpty()) add(CharDiffSegment(post, DiffType.EQUAL))
        }
        return leftSegs to rightSegs
    }

    data class HttpComparisonSummary(
        val leftStatus: String,
        val rightStatus: String,
        val statusChanged: Boolean,
        val leftLength: Int,
        val rightLength: Int,
        val lengthDelta: Int,
        val changedHeaders: List<String>
    )

    fun summarizeHttpComparison(leftText: String, rightText: String): HttpComparisonSummary {
        fun extractMeta(raw: String): Triple<String, Map<String, String>, Int> {
            val normalized = raw.replace("\r\n", "\n")
            val sep = normalized.indexOf("\n\n")
            val head = if (sep >= 0) normalized.substring(0, sep) else normalized
            val bodyLen = if (sep >= 0) normalized.length - (sep + 2) else raw.length
            val lines = head.lines()
            val first = lines.firstOrNull().orEmpty().trim()
            val headers = mutableMapOf<String, String>()
            lines.drop(1).forEach { l ->
                val c = l.indexOf(':')
                if (c > 0) headers[l.substring(0, c).trim().lowercase()] = l.substring(c + 1).trim()
            }
            val status = if (first.startsWith("HTTP/", true)) first else "—"
            return Triple(status, headers, raw.toByteArray(Charsets.UTF_8).size.coerceAtLeast(bodyLen))
        }
        val (lStatus, lHeaders, lLen) = extractMeta(leftText)
        val (rStatus, rHeaders, rLen) = extractMeta(rightText)
        val allKeys = (lHeaders.keys + rHeaders.keys).sorted()
        val changed = allKeys.filter { lHeaders[it] != rHeaders[it] }
        return HttpComparisonSummary(
            leftStatus = lStatus,
            rightStatus = rStatus,
            statusChanged = lStatus != rStatus,
            leftLength = lLen,
            rightLength = rLen,
            lengthDelta = rLen - lLen,
            changedHeaders = changed
        )
    }
}
