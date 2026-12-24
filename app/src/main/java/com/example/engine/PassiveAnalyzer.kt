package com.example.engine

import com.example.common.HttpFormatters
import com.example.data.FindingEntity
import com.example.data.HttpHistoryEntity

/**
 * Purely defensive, passive HTTP Header, Cookie, CORS, Banner, Cache, Mixed-Content,
 * Redirect, Debug & Secret-Exposure Analyzer.
 *
 * Inspects recorded traffic ONLY — NEVER sends network requests or active probes.
 * Detected secret-like patterns are always masked before storing in evidence.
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

    private val sensitivePatterns: List<Pair<Regex, String>> = listOf(
        Regex("""-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----""") to "PEM private key marker",
        Regex("""AKIA[0-9A-Z]{16}""") to "AWS Access Key ID pattern",
        Regex("""eyJ[A-Za-z0-9_-]{10,}\.eyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{8,}""") to "Embedded JWT token in response body",
        Regex("""(?i)["']?(?:api[_-]?key|client[_-]?secret|access[_-]?token)["']?\s*[:=]\s*["'][A-Za-z0-9_\-]{16,}["']""") to "Possible hardcoded API key/secret"
    )

    private val debugPatterns = listOf(
        "\"debug\":true" to "Debug flag enabled in JSON response",
        "\"debug\": true" to "Debug flag enabled in JSON response",
        "APP_DEBUG=true" to "Framework debug mode disclosure",
        "X-Debug-Token" to "Debug profiler token",
        "\"stackTrace\"" to "Stack trace field in JSON response",
        "sourceMappingURL=" to "JavaScript source map reference"
    )

    fun maskSecret(raw: String): String {
        val clean = raw.replace("\n", " ").trim()
        if (clean.length <= 12) return "***REDACTED***"
        return "${clean.take(6)}***REDACTED***${clean.takeLast(4)}"
    }

    fun analyze(history: HttpHistoryEntity): List<FindingEntity> {
        val findings = mutableListOf<FindingEntity>()
        val headers = HttpFormatters.parseHeadersText(history.responseHeaders)
        val reqHeaders = HttpFormatters.parseHeadersText(history.requestHeaders)
        val lowerMap = headers.groupBy { it.name.lowercase() }
            .mapValues { entry -> entry.value.map { it.value } }
        val reqLowerMap = reqHeaders.groupBy { it.name.lowercase() }
            .mapValues { entry -> entry.value.map { it.value } }

        val contentType = lowerMap["content-type"]?.firstOrNull().orEmpty().lowercase()
        val isHtml = contentType.contains("text/html")
        val hasAuthContext = reqLowerMap.containsKey("authorization") || reqLowerMap.containsKey("cookie")

        // 1. Missing Security Headers
        if (history.isHttps && !lowerMap.containsKey("strict-transport-security")) {
            findings.add(
                FindingEntity(
                    historyId = history.id,
                    severity = "MEDIUM",
                    category = "Security Headers",
                    title = "Missing Strict-Transport-Security (HSTS)",
                    host = history.host,
                    url = history.url,
                    evidence = "No HSTS header on HTTPS response (${history.statusCode})",
                    recommendation = "Set Strict-Transport-Security: max-age=31536000; includeSubDomains",
                    confidence = "HIGH",
                    owaspCategory = "A05:2021 Security Misconfiguration",
                    cweId = "CWE-319",
                    explanation = "Without HSTS, browsers may initially connect over plaintext HTTP and expose users to downgrade attacks.",
                    reproductionSteps = "Observe response headers for ${history.method} ${history.url} over HTTPS."
                )
            )
        }
        if (isHtml && !lowerMap.containsKey("content-security-policy")) {
            findings.add(
                FindingEntity(
                    historyId = history.id,
                    severity = "MEDIUM",
                    category = "Security Headers",
                    title = "Missing Content-Security-Policy (CSP)",
                    host = history.host,
                    url = history.url,
                    evidence = "HTML response lacks Content-Security-Policy header",
                    recommendation = "Define a restrictive Content-Security-Policy to limit script and resource origins.",
                    confidence = "HIGH",
                    owaspCategory = "A05:2021 Security Misconfiguration",
                    cweId = "CWE-693",
                    explanation = "CSP provides defense-in-depth against unintended script execution and unauthorized data exfiltration.",
                    reproductionSteps = "Inspect response headers on HTML document ${history.url}."
                )
            )
        }
        if (!lowerMap.containsKey("x-content-type-options")) {
            findings.add(
                FindingEntity(
                    historyId = history.id,
                    severity = "LOW",
                    category = "Security Headers",
                    title = "Missing X-Content-Type-Options",
                    host = history.host,
                    url = history.url,
                    evidence = "Response missing 'X-Content-Type-Options: nosniff'",
                    recommendation = "Add X-Content-Type-Options: nosniff to prevent MIME sniffing.",
                    confidence = "HIGH",
                    owaspCategory = "A05:2021 Security Misconfiguration",
                    cweId = "CWE-16",
                    explanation = "Browsers may interpret responses with ambiguous MIME types as executable content without nosniff.",
                    reproductionSteps = "Inspect response headers for ${history.url}."
                )
            )
        }
        if (isHtml && !lowerMap.containsKey("x-frame-options") &&
            lowerMap["content-security-policy"]?.none { it.contains("frame-ancestors", ignoreCase = true) } != false
        ) {
            findings.add(
                FindingEntity(
                    historyId = history.id,
                    severity = "LOW",
                    category = "Security Headers",
                    title = "Missing Clickjacking Protection",
                    host = history.host,
                    url = history.url,
                    evidence = "No X-Frame-Options or CSP frame-ancestors directive",
                    recommendation = "Add X-Frame-Options: DENY or CSP frame-ancestors 'none'.",
                    confidence = "HIGH",
                    owaspCategory = "A05:2021 Security Misconfiguration",
                    cweId = "CWE-1021",
                    explanation = "Pages without framing restrictions may be embedded inside attacker-controlled iframes.",
                    reproductionSteps = "Check X-Frame-Options and CSP frame-ancestors on ${history.url}."
                )
            )
        }
        if (isHtml && !lowerMap.containsKey("referrer-policy")) {
            findings.add(
                FindingEntity(
                    historyId = history.id,
                    severity = "INFO",
                    category = "Security Headers",
                    title = "Missing Referrer-Policy",
                    host = history.host,
                    url = history.url,
                    evidence = "HTML response omits Referrer-Policy",
                    recommendation = "Set Referrer-Policy: strict-origin-when-cross-origin",
                    confidence = "MEDIUM",
                    owaspCategory = "A05:2021 Security Misconfiguration",
                    cweId = "CWE-200",
                    explanation = "Full URLs including sensitive query parameters may be leaked in Referer headers.",
                    reproductionSteps = "Inspect response headers for ${history.url}."
                )
            )
        }
        if (isHtml && !lowerMap.containsKey("permissions-policy")) {
            findings.add(
                FindingEntity(
                    historyId = history.id,
                    severity = "INFO",
                    category = "Security Headers",
                    title = "Missing Permissions-Policy",
                    host = history.host,
                    url = history.url,
                    evidence = "HTML response omits Permissions-Policy",
                    recommendation = "Restrict unneeded browser APIs with Permissions-Policy.",
                    confidence = "MEDIUM",
                    owaspCategory = "A05:2021 Security Misconfiguration",
                    cweId = "CWE-693",
                    explanation = "Explicitly disabling unused sensors and APIs reduces the surface exposed to third-party scripts.",
                    reproductionSteps = "Inspect response headers for ${history.url}."
                )
            )
        }

        // 2. Weak Cache-Control on authenticated or sensitive responses
        val cacheControl = lowerMap["cache-control"]?.joinToString(", ").orEmpty().lowercase()
        val isJson = contentType.contains("application/json")
        if ((hasAuthContext || isJson) && history.statusCode in 200..299 &&
            !cacheControl.contains("no-store") && !cacheControl.contains("private")
        ) {
            findings.add(
                FindingEntity(
                    historyId = history.id,
                    severity = "LOW",
                    category = "Caching",
                    title = "Missing private/no-store Cache-Control on authenticated/JSON response",
                    host = history.host,
                    url = history.url,
                    evidence = "Cache-Control: ${cacheControl.ifBlank { "(absent)" }}",
                    recommendation = "Add 'Cache-Control: no-store, private' on sensitive or authenticated endpoints.",
                    confidence = "MEDIUM",
                    owaspCategory = "A04:2021 Insecure Design",
                    cweId = "CWE-524",
                    explanation = "Shared or disk caches may retain sensitive response data when caching directives are omitted.",
                    reproductionSteps = "Send authenticated ${history.method} request to ${history.url} and review Cache-Control."
                )
            )
        }

        // 3. Insecure Redirect (HTTPS -> HTTP)
        val location = lowerMap["location"]?.firstOrNull()?.trim().orEmpty()
        if (history.isHttps && history.statusCode in 300..399 && location.startsWith("http://", ignoreCase = true)) {
            findings.add(
                FindingEntity(
                    historyId = history.id,
                    severity = "MEDIUM",
                    category = "Transport Security",
                    title = "HTTPS response redirects to plaintext HTTP",
                    host = history.host,
                    url = history.url,
                    evidence = "Status ${history.statusCode} Location: ${location.take(180)}",
                    recommendation = "Update redirect targets to use HTTPS URLs exclusively.",
                    confidence = "HIGH",
                    owaspCategory = "A02:2021 Cryptographic Failures",
                    cweId = "CWE-319",
                    explanation = "Redirecting from HTTPS to HTTP downgrades transport encryption and can expose cookies or tokens.",
                    reproductionSteps = "Observe Location header on ${history.statusCode} response from ${history.url}."
                )
            )
        }

        // 4. Cookie Security Flags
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
                        historyId = history.id,
                        severity = sev,
                        category = "Cookie Flags",
                        title = "Cookie '$name' missing ${missing.joinToString(", ")}",
                        host = history.host,
                        url = history.url,
                        evidence = cookieLine.substringBefore('=') + "=***REDACTED***;" + cookieLine.substringAfter(';', ""),
                        recommendation = "Set ${missing.joinToString(", ")} attributes on sensitive cookies.",
                        confidence = "HIGH",
                        owaspCategory = "A07:2021 Identification and Authentication Failures",
                        cweId = "CWE-614",
                        explanation = "Missing cookie security attributes increase exposure to interception, script access, or cross-site requests.",
                        reproductionSteps = "Inspect Set-Cookie header for '$name' returned by ${history.url}."
                    )
                )
            }
        }

        // 5. Server / Tech Banner Disclosure
        listOf("server", "x-powered-by", "x-aspnet-version", "x-runtime").forEach { headerName ->
            lowerMap[headerName]?.forEach { value ->
                if (value.isNotBlank() && value.any { it.isDigit() || it == '/' }) {
                    findings.add(
                        FindingEntity(
                            historyId = history.id,
                            severity = "INFO",
                            category = "Information Disclosure",
                            title = "Version banner disclosed in '$headerName'",
                            host = history.host,
                            url = history.url,
                            evidence = "$headerName: $value",
                            recommendation = "Suppress detailed version banners in production responses.",
                            confidence = "HIGH",
                            owaspCategory = "A05:2021 Security Misconfiguration",
                            cweId = "CWE-200",
                            explanation = "Detailed server or framework versions help map known software advisories.",
                            reproductionSteps = "Inspect '$headerName' response header from ${history.url}."
                        )
                    )
                }
            }
        }

        // 6. CORS Wildcard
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
                    host = history.host,
                    url = history.url,
                    evidence = "Access-Control-Allow-Origin: *${if (withCreds) " | Credentials: true" else ""}",
                    recommendation = "Restrict Access-Control-Allow-Origin to explicit trusted origins.",
                    confidence = "HIGH",
                    owaspCategory = "A01:2021 Broken Access Control",
                    cweId = "CWE-942",
                    explanation = "Overly broad CORS policies may allow unintended third-party origins to read responses.",
                    reproductionSteps = "Inspect Access-Control-Allow-Origin header on ${history.url}."
                )
            )
        }

        val bodySnippet = history.responseBody.take(24_000)

        // 7. Mixed Content (active/passive http:// references inside https:// HTML)
        if (history.isHttps && isHtml) {
            val mixedRegex = Regex("""(?:src|href|action)\s*=\s*["'](http://[^"']+)["']""", RegexOption.IGNORE_CASE)
            val mixedMatch = mixedRegex.find(bodySnippet)
            if (mixedMatch != null) {
                findings.add(
                    FindingEntity(
                        historyId = history.id,
                        severity = "LOW",
                        category = "Transport Security",
                        title = "Possible mixed content reference in HTTPS HTML",
                        host = history.host,
                        url = history.url,
                        evidence = mixedMatch.groupValues[1].take(180),
                        recommendation = "Load sub-resources and form targets over HTTPS.",
                        confidence = "MEDIUM",
                        owaspCategory = "A02:2021 Cryptographic Failures",
                        cweId = "CWE-319",
                        explanation = "Referencing plaintext HTTP resources from an HTTPS page weakens transport integrity.",
                        reproductionSteps = "Search HTML body of ${history.url} for http:// asset or action links."
                    )
                )
            }
        }

        // 8. Verbose Error Pages
        for ((pattern, label) in verboseErrorPatterns) {
            if (bodySnippet.contains(pattern, ignoreCase = true)) {
                val idx = bodySnippet.indexOf(pattern, ignoreCase = true)
                val evidence = bodySnippet.substring((idx - 20).coerceAtLeast(0), (idx + 120).coerceAtMost(bodySnippet.length))
                    .replace("\n", " ").trim()
                findings.add(
                    FindingEntity(
                        historyId = history.id,
                        severity = "MEDIUM",
                        category = "Verbose Error",
                        title = "Possible $label in response",
                        host = history.host,
                        url = history.url,
                        evidence = evidence,
                        recommendation = "Return generic error pages and log detailed traces server-side only.",
                        confidence = "MEDIUM",
                        owaspCategory = "A05:2021 Security Misconfiguration",
                        cweId = "CWE-209",
                        explanation = "Internal stack traces and SQL errors reveal code structure and database details.",
                        reproductionSteps = "Review response body captured from ${history.method} ${history.url}."
                    )
                )
                break
            }
        }

        // 9. Exposed Debug Information
        for ((pattern, label) in debugPatterns) {
            if (bodySnippet.contains(pattern, ignoreCase = true) ||
                lowerMap.keys.any { it.equals(pattern, ignoreCase = true) }
            ) {
                findings.add(
                    FindingEntity(
                        historyId = history.id,
                        severity = "LOW",
                        category = "Debug Exposure",
                        title = label,
                        host = history.host,
                        url = history.url,
                        evidence = "Matched indicator: $pattern",
                        recommendation = "Disable debug flags, profilers, and source map exposure in production builds.",
                        confidence = "MEDIUM",
                        owaspCategory = "A05:2021 Security Misconfiguration",
                        cweId = "CWE-489",
                        explanation = "Production debug metadata can disclose internal endpoints, parameters, or source code.",
                        reproductionSteps = "Check response body/headers of ${history.url} for '$pattern'."
                    )
                )
                break
            }
        }

        // 10. Sensitive Data Exposure Pattern Hints (ALWAYS masked!)
        for ((regex, label) in sensitivePatterns) {
            val match = regex.find(bodySnippet)
            if (match != null) {
                findings.add(
                    FindingEntity(
                        historyId = history.id,
                        severity = "HIGH",
                        category = "Sensitive Data Exposure",
                        title = label,
                        host = history.host,
                        url = history.url,
                        evidence = "Masked match: ${maskSecret(match.value)}",
                        recommendation = "Remove secrets/keys from client-visible responses and rotate any exposed credentials immediately.",
                        confidence = "MEDIUM",
                        owaspCategory = "A02:2021 Cryptographic Failures",
                        cweId = "CWE-200",
                        explanation = "Sensitive token or key patterns were detected inside a recorded HTTP response body.",
                        reproductionSteps = "Review response body of ${history.url} manually (value redacted here)."
                    )
                )
                break
            }
        }

        return findings
    }
}
