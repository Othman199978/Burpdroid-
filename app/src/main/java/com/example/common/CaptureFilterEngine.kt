package com.example.common

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

enum class CaptureClass(val labelEn: String, val labelAr: String) {
    MEANINGFUL("Meaningful", "مهم"),
    NOISE("Noise", "ضوضاء"),
    UNKNOWN("Unknown", "غير محدد")
}

data class CaptureFilterRule(
    val id: String,
    val pattern: String,
    val enabled: Boolean = true
)

data class CaptureFilterConfig(
    val enabled: Boolean = true,
    val excludedExtensions: List<CaptureFilterRule> = defaultExtensionRules(),
    val excludedSubstrings: List<CaptureFilterRule> = defaultSubstringRules(),
    val excludedMimeTypes: List<CaptureFilterRule> = defaultMimeRules(),
    val filterOptionsPreflightWithoutBody: Boolean = true,
    val watchListSubstrings: List<String> = emptyList()
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        val DEFAULT_EXTENSIONS = listOf(
            ".js", ".mjs", ".css", ".png", ".jpg", ".jpeg", ".gif", ".svg", ".ico", ".webp",
            ".bmp", ".woff", ".woff2", ".ttf", ".eot", ".otf", ".map", ".mp4", ".webm",
            ".mp3", ".ogg", ".pdf", ".zip", ".gz", ".br"
        )

        val DEFAULT_SUBSTRINGS = listOf(
            // Known noise endpoints
            "/favicon.ico", "/robots.txt", "/manifest.json", "/apple-touch-icon",
            "/sitemap.xml", "/service-worker.js", "/sw.js",
            // Telemetry and analytics beacons
            "/beacon", "/collect", "/analytics", "/telemetry", "/track", "/tracking",
            "/pixel", "/gtag", "/gtm", "/stats", "/ping", "/metrics",
            // Polling and callback endpoints
            "/heartbeat", "/keepalive", "/poll", "/long-poll", "?var=callBack", "callback="
        )

        val DEFAULT_MIMES = listOf(
            "image/*", "font/*", "audio/*", "video/*"
        )

        fun defaultExtensionRules(): List<CaptureFilterRule> =
            DEFAULT_EXTENSIONS.map { CaptureFilterRule(id = "ext:$it", pattern = it, enabled = true) }

        fun defaultSubstringRules(): List<CaptureFilterRule> =
            DEFAULT_SUBSTRINGS.map { CaptureFilterRule(id = "sub:$it", pattern = it, enabled = true) }

        fun defaultMimeRules(): List<CaptureFilterRule> =
            DEFAULT_MIMES.map { CaptureFilterRule(id = "mime:$it", pattern = it, enabled = true) }

        fun defaults(): CaptureFilterConfig = CaptureFilterConfig()

        fun toJson(config: CaptureFilterConfig): String {
            fun rulesArray(rules: List<CaptureFilterRule>): JsonArray = buildJsonArray {
                rules.forEach { r ->
                    add(
                        buildJsonObject {
                            put("id", r.id)
                            put("pattern", r.pattern)
                            put("enabled", r.enabled)
                        }
                    )
                }
            }
            val root = buildJsonObject {
                put("enabled", config.enabled)
                put("excludedExtensions", rulesArray(config.excludedExtensions))
                put("excludedSubstrings", rulesArray(config.excludedSubstrings))
                put("excludedMimeTypes", rulesArray(config.excludedMimeTypes))
                put("filterOptionsPreflightWithoutBody", config.filterOptionsPreflightWithoutBody)
                put(
                    "watchListSubstrings",
                    buildJsonArray {
                        config.watchListSubstrings.forEach { add(JsonPrimitive(it)) }
                    }
                )
            }
            return json.encodeToString(JsonObject.serializer(), root)
        }

        fun fromJson(raw: String?): CaptureFilterConfig {
            if (raw.isNullOrBlank()) return defaults()
            return runCatching {
                val obj = json.parseToJsonElement(raw).jsonObject
                fun parseRules(key: String, fallback: List<CaptureFilterRule>): List<CaptureFilterRule> {
                    val arr = obj[key]?.jsonArray ?: return fallback
                    return arr.mapNotNull { el ->
                        val item = el as? JsonObject ?: return@mapNotNull null
                        val pattern = item["pattern"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                        if (pattern.isEmpty()) return@mapNotNull null
                        val id = item["id"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "$key:$pattern" }
                        val enabled = item["enabled"]?.jsonPrimitive?.booleanOrNull ?: true
                        CaptureFilterRule(id = id, pattern = pattern, enabled = enabled)
                    }
                }
                val watchList = obj["watchListSubstrings"]?.jsonArray?.mapNotNull {
                    it.jsonPrimitive.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() }
                } ?: emptyList()

                CaptureFilterConfig(
                    enabled = obj["enabled"]?.jsonPrimitive?.booleanOrNull ?: true,
                    excludedExtensions = parseRules("excludedExtensions", defaultExtensionRules()),
                    excludedSubstrings = parseRules("excludedSubstrings", defaultSubstringRules()),
                    excludedMimeTypes = parseRules("excludedMimeTypes", defaultMimeRules()),
                    filterOptionsPreflightWithoutBody = obj["filterOptionsPreflightWithoutBody"]?.jsonPrimitive?.booleanOrNull ?: true,
                    watchListSubstrings = watchList
                )
            }.getOrDefault(defaults())
        }
    }
}

data class CaptureClassificationResult(
    val captureClass: CaptureClass,
    val reason: String
)

/**
 * Deterministic, rule-based capture classifier (Section 5.13).
 *
 * - Never drops entries from storage; computes classification once at record time.
 * - Every NOISE result carries an explicit rule-based reason.
 * - Meaningful rules (active tools, starred/pinned, watch-list, HTML/JSON/XML/form,
 *   non-empty write bodies) take precedence cleanly.
 */
object CaptureFilterEngine {

    private val ACTIVE_SOURCES = setOf("REPEATER", "INTRUDER", "WORKFLOW")
    private val BODY_METHODS = setOf("POST", "PUT", "PATCH")
    private val MEANINGFUL_MIMES = setOf(
        "text/html",
        "application/xhtml+xml",
        "application/json",
        "application/ld+json",
        "application/xml",
        "text/xml",
        "application/graphql",
        "application/x-www-form-urlencoded",
        "multipart/form-data"
    )

    fun classify(
        method: String,
        url: String,
        path: String = "",
        query: String = "",
        contentType: String = "",
        requestBody: String = "",
        source: String = "PROXY",
        starred: Boolean = false,
        config: CaptureFilterConfig = CaptureFilterConfig.defaults()
    ): CaptureClassificationResult {
        val upperMethod = method.trim().uppercase()
        val upperSource = source.trim().uppercase()
        val lowerUrl = url.lowercase()
        val cleanPath = (path.ifBlank {
            url.substringAfter("://", url).substringAfter("/", "")
        }).substringBefore('?').substringBefore('#').lowercase()
        val fullPathWithQuery = buildString {
            append(cleanPath)
            val q = query.ifBlank { url.substringAfter('?', "") }.substringBefore('#')
            if (q.isNotEmpty()) append("?$q")
        }.lowercase()
        val mime = ResourceClassifier.shortMime(contentType)

        // 1. Explicit inclusions (always meaningful)
        if (starred) {
            return CaptureClassificationResult(CaptureClass.MEANINGFUL, "Starred / pinned by user")
        }
        if (upperSource in ACTIVE_SOURCES) {
            return CaptureClassificationResult(CaptureClass.MEANINGFUL, "Active tool source ($upperSource)")
        }
        for (watch in config.watchListSubstrings) {
            val w = watch.trim().lowercase()
            if (w.isNotEmpty() && lowerUrl.contains(w)) {
                return CaptureClassificationResult(CaptureClass.MEANINGFUL, "Matches watch list: $watch")
            }
        }

        // If global noise filtering is disabled, classify non-excluded exchanges as MEANINGFUL
        if (!config.enabled) {
            return CaptureClassificationResult(CaptureClass.MEANINGFUL, "Smart noise filter disabled")
        }

        // 2. Explicit OPTIONS preflight without body
        if (config.filterOptionsPreflightWithoutBody && upperMethod == "OPTIONS" && requestBody.isBlank()) {
            return CaptureClassificationResult(CaptureClass.NOISE, "Rule: OPTIONS preflight without body")
        }

        // 3. Substring noise rules (known noise endpoints, telemetry, beacons, polling/callbacks)
        for (rule in config.excludedSubstrings) {
            if (!rule.enabled) continue
            val p = rule.pattern.trim().lowercase()
            if (p.isEmpty()) continue
            if (lowerUrl.contains(p) || fullPathWithQuery.contains(p)) {
                return CaptureClassificationResult(CaptureClass.NOISE, "Excluded substring: ${rule.pattern}")
            }
        }

        // 4. Static asset file extension rules
        for (rule in config.excludedExtensions) {
            if (!rule.enabled) continue
            val ext = rule.pattern.trim().lowercase().let { if (it.startsWith(".")) it else ".$it" }
            if (ext.length > 1 && cleanPath.endsWith(ext)) {
                return CaptureClassificationResult(CaptureClass.NOISE, "Excluded extension: $ext")
            }
        }

        // 5. Response MIME type rules
        if (mime.isNotEmpty()) {
            for (rule in config.excludedMimeTypes) {
                if (!rule.enabled) continue
                val m = rule.pattern.trim().lowercase()
                if (m.isEmpty()) continue
                val matches = if (m.endsWith("/*")) {
                    mime.startsWith(m.removeSuffix("*"))
                } else {
                    mime == m
                }
                if (matches) {
                    return CaptureClassificationResult(CaptureClass.NOISE, "Excluded MIME: ${rule.pattern}")
                }
            }
        }

        // 6. Meaningful traffic signals
        if (upperMethod in BODY_METHODS && requestBody.isNotBlank()) {
            return CaptureClassificationResult(CaptureClass.MEANINGFUL, "$upperMethod request with body")
        }
        if (mime in MEANINGFUL_MIMES || mime.endsWith("+json") || mime.endsWith("+xml")) {
            return CaptureClassificationResult(CaptureClass.MEANINGFUL, "Application data MIME: $mime")
        }
        if (cleanPath.startsWith("/api/") || cleanPath.contains("/api/") || cleanPath.contains("/graphql")) {
            return CaptureClassificationResult(CaptureClass.MEANINGFUL, "API endpoint path")
        }
        if (cleanPath.endsWith(".html") || cleanPath.endsWith(".htm") || cleanPath.endsWith(".php") ||
            cleanPath.endsWith(".jsp") || cleanPath.endsWith(".aspx")
        ) {
            return CaptureClassificationResult(CaptureClass.MEANINGFUL, "Document path")
        }
        if (upperMethod in BODY_METHODS) {
            return CaptureClassificationResult(CaptureClass.MEANINGFUL, "State-changing method: $upperMethod")
        }

        // 7. Unknown (shown in Main Captures so nothing potentially useful is hidden silently)
        return CaptureClassificationResult(CaptureClass.UNKNOWN, "No exclusion or inclusion rule matched")
    }
}
