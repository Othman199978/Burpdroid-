package com.example.common

import java.net.URI

/**
 * Strict Target Scope enforcement engine.
 * Active tools MUST call evaluate(url) before issuing any network request.
 * Default-deny: if no enabled include rule matches, the URL is OUT OF SCOPE.
 * Any matching exclude rule overrides include rules.
 */
object ScopeEngine {

    fun evaluate(rawUrl: String, rules: List<ScopeRuleModel>): ScopeEvaluation {
        val normalized = normalizeUrl(rawUrl)
            ?: return ScopeEvaluation(
                url = rawUrl,
                host = "",
                isInScope = false,
                reason = "Invalid URL format. Use http:// or https:// URL."
            )

        val host = normalized.host?.lowercase()?.trim()
            ?: return ScopeEvaluation(
                url = rawUrl,
                host = "",
                isInScope = false,
                reason = "URL is missing a valid host."
            )

        val port = normalized.port
        val hostWithPort = if (port > 0) "$host:$port" else host
        val fullString = normalized.toString().lowercase()
        val enabledRules = rules.filter { it.enabled && it.pattern.isNotBlank() }

        if (enabledRules.none { it.isInclude }) {
            return ScopeEvaluation(
                url = rawUrl,
                host = host,
                isInScope = false,
                reason = "No enabled Include rules in Target Scope. Add '$host' to Scope first."
            )
        }

        // Check exclude rules first (exclude always wins)
        for (rule in enabledRules.filter { !it.isInclude }) {
            if (matchesRule(rule.pattern, host, hostWithPort, fullString)) {
                return ScopeEvaluation(
                    url = rawUrl,
                    host = host,
                    isInScope = false,
                    reason = "Excluded by rule '${rule.pattern}'.",
                    matchedRule = rule.pattern
                )
            }
        }

        // Check include rules
        for (rule in enabledRules.filter { it.isInclude }) {
            if (matchesRule(rule.pattern, host, hostWithPort, fullString)) {
                return ScopeEvaluation(
                    url = rawUrl,
                    host = host,
                    isInScope = true,
                    reason = "Matched include rule '${rule.pattern}'.",
                    matchedRule = rule.pattern
                )
            }
        }

        return ScopeEvaluation(
            url = rawUrl,
            host = host,
            isInScope = false,
            reason = "Host '$host' does not match any Include rule in Target Scope."
        )
    }

    private fun normalizeUrl(rawUrl: String): URI? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val withScheme = if (trimmed.contains("://")) trimmed else "http://$trimmed"
        return try {
            val uri = URI(withScheme)
            if (uri.scheme?.lowercase() !in setOf("http", "https", "ws", "wss")) null
            else if (uri.host.isNullOrBlank()) null
            else uri
        } catch (_: Exception) {
            null
        }
    }

    fun matchesRule(rawPattern: String, host: String, hostWithPort: String, fullUrl: String): Boolean {
        val pattern = rawPattern.trim().lowercase()
        if (pattern.isEmpty()) return false

        // Regex rule prefixed with re:
        if (pattern.startsWith("re:")) {
            return try {
                Regex(pattern.removePrefix("re:")).containsMatchIn(fullUrl)
            } catch (_: Exception) {
                false
            }
        }

        // Full URL pattern (contains scheme or path slash)
        if (pattern.contains("://") || pattern.contains("/")) {
            val regex = wildcardToRegex(pattern)
            return regex.matches(fullUrl) || fullUrl.startsWith(pattern.trimEnd('*'))
        }

        // Wildcard subdomain support: *.example.com also matches subdomains
        val regex = wildcardToRegex(pattern)
        if (pattern.contains(":")) {
            return regex.matches(hostWithPort)
        }
        return regex.matches(host) || regex.matches(hostWithPort)
    }

    fun wildcardToRegex(pattern: String): Regex {
        val sb = StringBuilder("^")
        for (ch in pattern) {
            when (ch) {
                '*' -> sb.append(".*")
                '?' -> sb.append(".")
                '.', '(', ')', '+', '|', '^', '$', '@', '%', '[', ']', '{', '}', '\\' -> {
                    sb.append('\\').append(ch)
                }
                else -> sb.append(ch)
            }
        }
        sb.append("$")
        return Regex(sb.toString(), RegexOption.IGNORE_CASE)
    }

    fun extractHost(rawUrl: String): String {
        return normalizeUrl(rawUrl)?.host?.lowercase().orEmpty()
    }
}
