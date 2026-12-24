package com.example.engine

import com.example.common.HttpFormatters
import com.example.data.FindingEntity
import com.example.data.HttpHistoryEntity

/**
 * Purely passive HTTP Header, Cookie, CORS, Banner & Error Page Analyzer.
 * Inspects recorded responses only — NEVER sends network requests.
 */
object PassiveAnalyzer {

    private val verboseErrorPatterns = listOf(
        "java.lang.NullPointerException" to "Java stack trace",
        "at org.springframework" to "Spring Framework stack trace",
        "Traceback (most recent call last):" to "Python traceback",
        "Fatal error:" to "PHP fatal error",
        "SQL syntax" to "SQL error message",
        "ORA-" to "Oracle DB error code",
        "SQLITE_ERROR" to "SQLite error message",
        "Exception in thread" to "JVM thread exception",
        "Microsoft OLE DB" to "OLE DB error disclosure",
        "__webpack_require__" to "Unminified bundler trace"
    )

    fun analyze(history: HttpHistoryEntity): List<FindingEntity> {
        val findings = mutableListOf<FindingEntity>()
        val headers = HttpFormatters.parseHeadersText(history.responseHeaders)
        val lowerMap = headers.groupBy { it.name.lowercase() }
            .mapValues { entry -> entry.value.map { it.value } }

        val contentType = lowerMap["content-type"]?.firstOrNull().orEmpty().lowercase()
        val isHtml = contentType.contains("text/html")

        // 1. Missing Security Headers
        if (history.isHttps && !lowerMap.containsKey("strict-transport-security")) {
            findings.add(
                FindingEntity(
                    historyId = history.id, severity = "MEDIUM", category = "Security Headers",
                    title = "Missing Strict-Transport-Security (HSTS)",
                    host = history.host, url = history.url,
                    evidence = "No HSTS header on HTTPS response (${history.statusCode})",
                    recommendation = "Set Strict-Transport-Security: max-age=31536000; includeSubDomains"
                )
            )
        }
        if (isHtml && !lowerMap.containsKey("content-security-policy")) {
            findings.add(
                FindingEntity(
                    historyId = history.id, severity = "MEDIUM", category = "Security Headers",
                    title = "Missing Content-Security-Policy (CSP)",
                    host = history.host, url = history.url,
                    evidence = "HTML response lacks Content-Security-Policy header",
                    recommendation = "Define a restrictive Content-Security-Policy to mitigate script injection."
                )
            )
        }
        if (!lowerMap.containsKey("x-content-type-options")) {
            findings.add(
                FindingEntity(
                    historyId = history.id, severity = "LOW", category = "Security Headers",
                    title = "Missing X-Content-Type-Options",
                    host = history.host, url = history.url,
                    evidence = "Response missing 'X-Content-Type-Options: nosniff'",
                    recommendation = "Add X-Content-Type-Options: nosniff to prevent MIME sniffing."
                )
            )
        }
        if (isHtml && !lowerMap.containsKey("x-frame-options") &&
            lowerMap["content-security-policy"]?.none { it.contains("frame-ancestors", ignoreCase = true) } != false
        ) {
            findings.add(
                FindingEntity(
                    historyId = history.id, severity = "LOW", category = "Security Headers",
                    title = "Missing Clickjacking Protection",
                    host = history.host, url = history.url,
                    evidence = "No X-Frame-Options or CSP frame-ancestors directive",
                    recommendation = "Add X-Frame-Options: DENY or CSP frame-ancestors 'none'."
                )
            )
        }
        if (isHtml && !lowerMap.containsKey("referrer-policy")) {
            findings.add(
                FindingEntity(
                    historyId = history.id, severity = "INFO", category = "Security Headers",
                    title = "Missing Referrer-Policy",
                    host = history.host, url = history.url,
                    evidence = "HTML response omits Referrer-Policy",
                    recommendation = "Set Referrer-Policy: strict-origin-when-cross-origin"
                )
            )
        }
        if (isHtml && !lowerMap.containsKey("permissions-policy")) {
            findings.add(
                FindingEntity(
                    historyId = history.id, severity = "INFO", category = "Security Headers",
                    title = "Missing Permissions-Policy",
                    host = history.host, url = history.url,
                    evidence = "HTML response omits Permissions-Policy",
                    recommendation = "Restrict unneeded browser APIs with Permissions-Policy."
                )
            )
        }

        // 2. Cookie Security Flags
        val setCookies = lowerMap["set-cookie"].orEmpty()
        for (cookieLine in setCookies) {
            val name = cookieLine.substringBefore('=').trim().ifBlank { "cookie" }
            val lower = cookieLine.lowercase()
            val missing = mutableListOf<String>()
            if (history.isHttps && !lower.contains("; secure") && !lower.contains(";secure")) missing.add("Secure")
            if (!lower.contains("httponly")) missing.add("HttpOnly")
            if (!lower.contains("samesite")) missing.add("SameSite")
            if (missing.isNotEmpty()) {
                val sev = if ("HttpOnly" in missing || "Secure" in missing) "MEDIUM" else "LOW"
                findings.add(
                    FindingEntity(
                        historyId = history.id, severity = sev, category = "Cookie Flags",
                        title = "Cookie '$name' missing ${missing.joinToString(", ")}",
                        host = history.host, url = history.url,
                        evidence = cookieLine.take(180),
                        recommendation = "Set ${missing.joinToString(", ")} attributes on sensitive cookies."
                    )
                )
            }
        }

        // 3. Server / Tech Banner Disclosure
        listOf("server", "x-powered-by", "x-aspnet-version", "x-runtime").forEach { headerName ->
            lowerMap[headerName]?.forEach { value ->
                if (value.isNotBlank() && value.any { it.isDigit() || it == '/' }) {
                    findings.add(
                        FindingEntity(
                            historyId = history.id, severity = "INFO", category = "Information Disclosure",
                            title = "Version banner disclosed in '$headerName'",
                            host = history.host, url = history.url,
                            evidence = "$headerName: $value",
                            recommendation = "Suppress detailed version banners in production responses."
                        )
                    )
                }
            }
        }

        // 4. CORS Wildcard
        val acao = lowerMap["access-control-allow-origin"]?.firstOrNull()?.trim()
        val acac = lowerMap["access-control-allow-credentials"]?.firstOrNull()?.trim()
        if (acao == "*") {
            val withCreds = acac.equals("true", ignoreCase = true)
            findings.add(
                FindingEntity(
                    historyId = history.id,
                    severity = if (withCreds) "HIGH" else "LOW",
                    category = "CORS",
                    title = if (withCreds) "Wildcard CORS with credentials enabled" else "Permissive CORS wildcard (*)",
                    host = history.host, url = history.url,
                    evidence = "Access-Control-Allow-Origin: *${if (withCreds) " | Credentials: true" else ""}",
                    recommendation = "Restrict Access-Control-Allow-Origin to explicit trusted origins."
                )
            )
        }

        // 5. Verbose Error Pages
        val bodySnippet = history.responseBody.take(16_000)
        for ((pattern, label) in verboseErrorPatterns) {
            if (bodySnippet.contains(pattern, ignoreCase = true)) {
                val idx = bodySnippet.indexOf(pattern, ignoreCase = true)
                val evidence = bodySnippet.substring((idx - 20).coerceAtLeast(0), (idx + 120).coerceAtMost(bodySnippet.length))
                    .replace("\n", " ").trim()
                findings.add(
                    FindingEntity(
                        historyId = history.id, severity = "MEDIUM", category = "Verbose Error",
                        title = "Possible $label in response",
                        host = history.host, url = history.url,
                        evidence = evidence,
                        recommendation = "Return generic error pages and log detailed traces server-side only."
                    )
                )
                break
            }
        }

        return findings
    }
}
