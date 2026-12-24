package com.example.engine

import com.example.common.ScopeEngine
import com.example.common.ScopeRuleModel
import com.example.data.ObservationEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class ConformanceCheckType(val displayName: String, val isActive: Boolean) {
    PASSIVE_SECURITY_HEADERS("Security Headers", isActive = false),
    PASSIVE_COOKIE_CONFORMANCE("Cookie Conformance", isActive = false),
    REFLECTED_CANARY("Reflected Canary", isActive = true),
    PATH_NORMALIZATION_CANARY("Path Normalization Canary", isActive = true),
    REDIRECT_TARGET_VALIDATION("Redirect Target Validation", isActive = true),
    CORS_ORIGIN_REFLECTION("CORS Origin Reflection", isActive = true),
    HTTP_METHOD_ALLOW_LIST("HTTP Method Allow-List", isActive = true),
    RATE_LIMIT_OBSERVATION("Rate-Limit Observation", isActive = true)
}

data class ConformanceRunOptions(
    val userConfirmed: Boolean = false,
    val enabledChecks: Set<ConformanceCheckType> = ConformanceCheckType.entries
        .filterNot { it == ConformanceCheckType.RATE_LIMIT_OBSERVATION }
        .toSet(),
    val includeRateLimitCheck: Boolean = false,
    val redirectParamName: String = "next",
    val canaryParamName: String = "bd_canary",
    val maxRequestsPerSecond: Int = 2,
    val cooldownMs: Long = 30_000L
)

data class ConformanceRunResult(
    val targetUrl: String,
    val observations: List<ObservationEntity>,
    val requestsSent: Int = 0,
    val refused: Boolean = false,
    val scopeBlocked: Boolean = false,
    val refusalReason: String? = null
)

/**
 * Defensive HTTP conformance verifier using strictly benign canary markers.
 *
 * Safety invariants:
 * 1. Scope-gated: refuses any target outside the configured Scope rules.
 * 2. Confirmation-gated: refuses active checks unless userConfirmed == true.
 * 3. Rate-limited: capped at 2 req/s (500 ms minimum interval) by default.
 * 4. Cooldown-protected: enforces a 30 s per-URL cooldown between active runs.
 * 5. Non-destructive: uses only benign canary tokens and read-only HTTP verbs.
 */
class ConformanceEngine(
    private val client: OkHttpClient = defaultClient(),
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val delayFn: suspend (Long) -> Unit = { delay(it) }
) {
    private val lastRunByUrl = ConcurrentHashMap<String, Long>()
    private var lastRequestTimestampMs: Long = 0L

    fun clearCooldowns() {
        lastRunByUrl.clear()
        lastRequestTimestampMs = 0L
    }

    /**
     * Evaluates passive conformance checks against an already captured response.
     * Never performs network traffic and does not require active confirmation.
     */
    fun analyzePassive(
        url: String,
        method: String,
        requestHeaders: Map<String, String>,
        responseStatus: Int,
        responseHeaders: Map<String, List<String>>,
        responseBody: String,
        enabledChecks: Set<ConformanceCheckType> = setOf(
            ConformanceCheckType.PASSIVE_SECURITY_HEADERS,
            ConformanceCheckType.PASSIVE_COOKIE_CONFORMANCE
        )
    ): List<ObservationEntity> {
        val out = mutableListOf<ObservationEntity>()
        val reqEvidence = buildRequestEvidence(method, url, requestHeaders)
        val respEvidence = buildResponseEvidence(responseStatus, responseHeaders, responseBody)
        val ts = clockMs()

        if (ConformanceCheckType.PASSIVE_SECURITY_HEADERS in enabledChecks) {
            val lowerHeaders = responseHeaders.mapKeys { it.key.lowercase() }
            val isHttps = url.lowercase().startsWith("https://")
            val missing = mutableListOf<String>()
            if (!lowerHeaders.containsKey("content-security-policy")) missing.add("Content-Security-Policy")
            if (!lowerHeaders.containsKey("x-content-type-options")) missing.add("X-Content-Type-Options")
            if (isHttps && !lowerHeaders.containsKey("strict-transport-security")) missing.add("Strict-Transport-Security")
            val hasFrameOptions = lowerHeaders.containsKey("x-frame-options")
            val csp = lowerHeaders["content-security-policy"]?.joinToString(" ").orEmpty().lowercase()
            if (!hasFrameOptions && !csp.contains("frame-ancestors")) missing.add("X-Frame-Options")
            if (!lowerHeaders.containsKey("referrer-policy")) missing.add("Referrer-Policy")

            if (missing.isNotEmpty()) {
                out.add(
                    ObservationEntity(
                        url = url,
                        method = method,
                        checkName = "OBSERVATION: ${ConformanceCheckType.PASSIVE_SECURITY_HEADERS.displayName}",
                        severity = if (missing.size >= 3) "LOW" else "INFO",
                        confidence = "HIGH",
                        evidenceRequest = reqEvidence,
                        evidenceResponse = "Missing headers: ${missing.joinToString(", ")}\n\n$respEvidence",
                        timestamp = ts,
                        userConfirmed = false,
                        owaspCategory = "A05:2021 Security Misconfiguration",
                        cweId = "CWE-693"
                    )
                )
            }
        }

        if (ConformanceCheckType.PASSIVE_COOKIE_CONFORMANCE in enabledChecks) {
            val setCookies = responseHeaders.entries
                .filter { it.key.equals("Set-Cookie", ignoreCase = true) }
                .flatMap { it.value }
            setCookies.forEach { cookieLine ->
                val cookieName = cookieLine.substringBefore('=').trim().ifBlank { "cookie" }
                val lower = cookieLine.lowercase()
                val issues = mutableListOf<String>()
                if (!lower.contains("; secure") && !lower.endsWith("secure")) issues.add("missing Secure")
                if (!lower.contains("httponly")) issues.add("missing HttpOnly")
                if (!lower.contains("samesite=")) issues.add("missing SameSite")
                if (issues.isNotEmpty()) {
                    out.add(
                        ObservationEntity(
                            url = url,
                            method = method,
                            checkName = "OBSERVATION: ${ConformanceCheckType.PASSIVE_COOKIE_CONFORMANCE.displayName} ($cookieName)",
                            severity = "INFO",
                            confidence = "HIGH",
                            evidenceRequest = reqEvidence,
                            evidenceResponse = "Cookie '$cookieName': ${issues.joinToString(", ")}\nSet-Cookie: $cookieLine",
                            timestamp = ts,
                            userConfirmed = false,
                            owaspCategory = "A07:2021 Identification and Authentication Failures",
                            cweId = "CWE-614"
                        )
                    )
                }
            }
        }

        return out
    }

    /**
     * Runs selected passive and active conformance checks against [rawUrl].
     * Strictly gated by [scopeRules], [ConformanceRunOptions.userConfirmed], rate limit, and cooldown.
     */
    suspend fun run(
        rawUrl: String,
        scopeRules: List<ScopeRuleModel>,
        options: ConformanceRunOptions = ConformanceRunOptions()
    ): ConformanceRunResult = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        val scopeEval = ScopeEngine.evaluate(url, scopeRules)
        if (!scopeEval.isInScope) {
            return@withContext ConformanceRunResult(
                targetUrl = url,
                observations = emptyList(),
                refused = true,
                scopeBlocked = true,
                refusalReason = "OUT OF SCOPE — ${scopeEval.reason}"
            )
        }

        val effectiveChecks = options.enabledChecks.toMutableSet().apply {
            if (options.includeRateLimitCheck) add(ConformanceCheckType.RATE_LIMIT_OBSERVATION)
            else remove(ConformanceCheckType.RATE_LIMIT_OBSERVATION)
        }
        val wantsActive = effectiveChecks.any { it.isActive }
        if (wantsActive && !options.userConfirmed) {
            return@withContext ConformanceRunResult(
                targetUrl = url,
                observations = emptyList(),
                refused = true,
                refusalReason = "Explicit confirmation required before running active conformance checks."
            )
        }

        if (wantsActive && options.cooldownMs > 0L) {
            val now = clockMs()
            val prev = lastRunByUrl[url]
            if (prev != null && (now - prev) < options.cooldownMs) {
                val remainSec = ((options.cooldownMs - (now - prev) + 999) / 1000).coerceAtLeast(1)
                return@withContext ConformanceRunResult(
                    targetUrl = url,
                    observations = emptyList(),
                    refused = true,
                    refusalReason = "Cooldown active for this URL (${remainSec}s remaining)."
                )
            }
            lastRunByUrl[url] = now
        }

        val minIntervalMs = (1000L / options.maxRequestsPerSecond.coerceIn(1, 2)).coerceAtLeast(500L)
        val observations = mutableListOf<ObservationEntity>()
        var sentCount = 0

        suspend fun executeWithBody(req: Request): Triple<Int, Map<String, List<String>>, String>? {
            val now = clockMs()
            val waitMs = (lastRequestTimestampMs + minIntervalMs) - now
            if (lastRequestTimestampMs > 0L && waitMs > 0L) {
                delayFn(waitMs)
            }
            lastRequestTimestampMs = clockMs()
            sentCount++
            return try {
                client.newCall(req).execute().use { resp ->
                    val hdrMap = resp.headers.toMultimap()
                    val body = resp.body?.string().orEmpty().take(MAX_BODY_CAPTURE)
                    Triple(resp.code, hdrMap, body)
                }
            } catch (_: Exception) {
                null
            }
        }

        // Baseline GET for passive checks
        val passiveWanted = effectiveChecks.any { !it.isActive }
        if (passiveWanted) {
            val baseReq = Request.Builder().url(url).get().header("User-Agent", USER_AGENT).build()
            val baseResp = executeWithBody(baseReq)
            if (baseResp != null) {
                observations.addAll(
                    analyzePassive(
                        url = url,
                        method = "GET",
                        requestHeaders = mapOf("User-Agent" to USER_AGENT),
                        responseStatus = baseResp.first,
                        responseHeaders = baseResp.second,
                        responseBody = baseResp.third,
                        enabledChecks = effectiveChecks
                    )
                )
            }
        }

        if (ConformanceCheckType.REFLECTED_CANARY in effectiveChecks) {
            val canary = generateCanaryToken()
            val probeUrl = appendQueryParam(url, options.canaryParamName.ifBlank { "bd_canary" }, canary)
            val req = Request.Builder().url(probeUrl).get().header("User-Agent", USER_AGENT).build()
            val resp = executeWithBody(req)
            if (resp != null && resp.third.contains(canary)) {
                observations.add(
                    ObservationEntity(
                        url = probeUrl,
                        method = "GET",
                        checkName = "OBSERVATION: ${ConformanceCheckType.REFLECTED_CANARY.displayName}",
                        severity = "INFO",
                        confidence = "HIGH",
                        evidenceRequest = buildRequestEvidence("GET", probeUrl, mapOf("User-Agent" to USER_AGENT)),
                        evidenceResponse = "Benign canary token '$canary' appeared verbatim in response body.\n\n${buildResponseEvidence(resp.first, resp.second, resp.third)}",
                        timestamp = clockMs(),
                        userConfirmed = options.userConfirmed,
                        owaspCategory = "A03:2021 Output Encoding Review",
                        cweId = "CWE-79"
                    )
                )
            }
        }

        if (ConformanceCheckType.PATH_NORMALIZATION_CANARY in effectiveChecks) {
            val canary = generateCanaryToken()
            val probeUrl = buildNormalizationProbeUrl(url, canary)
            val req = Request.Builder().url(probeUrl).get().header("User-Agent", USER_AGENT).build()
            val resp = executeWithBody(req)
            if (resp != null && resp.first in 200..299 && resp.third.isNotBlank()) {
                observations.add(
                    ObservationEntity(
                        url = probeUrl,
                        method = "GET",
                        checkName = "OBSERVATION: ${ConformanceCheckType.PATH_NORMALIZATION_CANARY.displayName}",
                        severity = "INFO",
                        confidence = "MEDIUM",
                        evidenceRequest = buildRequestEvidence("GET", probeUrl, mapOf("User-Agent" to USER_AGENT)),
                        evidenceResponse = "Server returned HTTP ${resp.first} for non-canonical path containing benign canary '$canary'. Review path normalization handling.\n\n${buildResponseEvidence(resp.first, resp.second, resp.third)}",
                        timestamp = clockMs(),
                        userConfirmed = options.userConfirmed,
                        owaspCategory = "A01:2021 Broken Access Control",
                        cweId = "CWE-22"
                    )
                )
            }
        }

        if (ConformanceCheckType.REDIRECT_TARGET_VALIDATION in effectiveChecks) {
            val target = "https://example.com/"
            val probeUrl = appendQueryParam(url, options.redirectParamName.ifBlank { "next" }, target)
            val req = Request.Builder().url(probeUrl).get().header("User-Agent", USER_AGENT).build()
            val resp = executeWithBody(req)
            val location = resp?.second?.entries
                ?.firstOrNull { it.key.equals("Location", ignoreCase = true) }
                ?.value?.firstOrNull().orEmpty()
            if (resp != null && resp.first in 300..399 && location.startsWith("https://example.com")) {
                observations.add(
                    ObservationEntity(
                        url = probeUrl,
                        method = "GET",
                        checkName = "OBSERVATION: ${ConformanceCheckType.REDIRECT_TARGET_VALIDATION.displayName}",
                        severity = "LOW",
                        confidence = "HIGH",
                        evidenceRequest = buildRequestEvidence("GET", probeUrl, mapOf("User-Agent" to USER_AGENT)),
                        evidenceResponse = "Redirect status ${resp.first} returned Location: $location\n\n${buildResponseEvidence(resp.first, resp.second, resp.third)}",
                        timestamp = clockMs(),
                        userConfirmed = options.userConfirmed,
                        owaspCategory = "A01:2021 Broken Access Control",
                        cweId = "CWE-601"
                    )
                )
            }
        }

        if (ConformanceCheckType.CORS_ORIGIN_REFLECTION in effectiveChecks) {
            val probeOrigin = "https://burpdroid-canary.invalid"
            val req = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", USER_AGENT)
                .header("Origin", probeOrigin)
                .build()
            val resp = executeWithBody(req)
            val allowOrigin = resp?.second?.entries
                ?.firstOrNull { it.key.equals("Access-Control-Allow-Origin", ignoreCase = true) }
                ?.value?.firstOrNull().orEmpty()
            val allowCreds = resp?.second?.entries
                ?.firstOrNull { it.key.equals("Access-Control-Allow-Credentials", ignoreCase = true) }
                ?.value?.firstOrNull().orEmpty()
            if (resp != null && allowOrigin.equals(probeOrigin, ignoreCase = true)) {
                val sev = if (allowCreds.equals("true", ignoreCase = true)) "MEDIUM" else "LOW"
                observations.add(
                    ObservationEntity(
                        url = url,
                        method = "GET",
                        checkName = "OBSERVATION: ${ConformanceCheckType.CORS_ORIGIN_REFLECTION.displayName}",
                        severity = sev,
                        confidence = "HIGH",
                        evidenceRequest = buildRequestEvidence("GET", url, mapOf("User-Agent" to USER_AGENT, "Origin" to probeOrigin)),
                        evidenceResponse = "Access-Control-Allow-Origin echoed '$allowOrigin' (Allow-Credentials: ${allowCreds.ifBlank { "not set" }})\n\n${buildResponseEvidence(resp.first, resp.second, resp.third)}",
                        timestamp = clockMs(),
                        userConfirmed = options.userConfirmed,
                        owaspCategory = "A05:2021 Security Misconfiguration",
                        cweId = "CWE-942"
                    )
                )
            }
        }

        if (ConformanceCheckType.HTTP_METHOD_ALLOW_LIST in effectiveChecks) {
            val req = Request.Builder()
                .url(url)
                .method("OPTIONS", null)
                .header("User-Agent", USER_AGENT)
                .build()
            val resp = executeWithBody(req)
            val allowHeader = resp?.second?.entries
                ?.firstOrNull { it.key.equals("Allow", ignoreCase = true) }
                ?.value?.joinToString(", ").orEmpty()
            if (resp != null && allowHeader.isNotBlank()) {
                val methods = allowHeader.split(",").map { it.trim().uppercase() }.filter { it.isNotBlank() }
                val unusual = methods.filter { it in setOf("TRACE", "PUT", "DELETE") }
                observations.add(
                    ObservationEntity(
                        url = url,
                        method = "OPTIONS",
                        checkName = "OBSERVATION: ${ConformanceCheckType.HTTP_METHOD_ALLOW_LIST.displayName}",
                        severity = if (unusual.isNotEmpty()) "LOW" else "INFO",
                        confidence = "HIGH",
                        evidenceRequest = buildRequestEvidence("OPTIONS", url, mapOf("User-Agent" to USER_AGENT)),
                        evidenceResponse = "Allow: $allowHeader" + (if (unusual.isNotEmpty()) "\nReview methods: ${unusual.joinToString(", ")}" else "") + "\n\n${buildResponseEvidence(resp.first, resp.second, resp.third)}",
                        timestamp = clockMs(),
                        userConfirmed = options.userConfirmed,
                        owaspCategory = "A05:2021 Security Misconfiguration",
                        cweId = "CWE-749"
                    )
                )
            }
        }

        if (ConformanceCheckType.RATE_LIMIT_OBSERVATION in effectiveChecks) {
            val statuses = mutableListOf<Int>()
            var sawRateHeaders = false
            var lastResp: Triple<Int, Map<String, List<String>>, String>? = null
            repeat(MAX_RATE_LIMIT_PROBES) {
                val req = Request.Builder().url(url).get().header("User-Agent", USER_AGENT).build()
                val resp = executeWithBody(req)
                if (resp != null) {
                    statuses.add(resp.first)
                    val lower = resp.second.keys.map { it.lowercase() }
                    if (resp.first == 429 || lower.any { it.contains("ratelimit") || it == "retry-after" }) {
                        sawRateHeaders = true
                    }
                    lastResp = resp
                }
            }
            if (statuses.isNotEmpty()) {
                val note = if (sawRateHeaders) {
                    "Rate-limit indicator observed across ${statuses.size} benign GET requests: $statuses"
                } else {
                    "No 429 or rate-limit headers observed across ${statuses.size} benign GET requests: $statuses"
                }
                observations.add(
                    ObservationEntity(
                        url = url,
                        method = "GET",
                        checkName = "OBSERVATION: ${ConformanceCheckType.RATE_LIMIT_OBSERVATION.displayName}",
                        severity = "INFO",
                        confidence = "MEDIUM",
                        evidenceRequest = buildRequestEvidence("GET", url, mapOf("User-Agent" to USER_AGENT)) + "\n(Sent ${statuses.size} benign requests, max $MAX_RATE_LIMIT_PROBES)",
                        evidenceResponse = note + (lastResp?.let { "\n\n${buildResponseEvidence(it.first, it.second, it.third)}" } ?: ""),
                        timestamp = clockMs(),
                        userConfirmed = options.userConfirmed,
                        owaspCategory = "A04:2021 Insecure Design",
                        cweId = "CWE-770"
                    )
                )
            }
        }

        ConformanceRunResult(
            targetUrl = url,
            observations = observations,
            requestsSent = sentCount
        )
    }

    companion object {
        const val USER_AGENT = "BurpDroid-Conformance/1.0"
        const val MAX_RATE_LIMIT_PROBES = 3
        private const val MAX_BODY_CAPTURE = 8_192

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        fun generateCanaryToken(): String {
            val hex = UUID.randomUUID().toString().replace("-", "").take(8).uppercase()
            return "BURPDROID_CANARY_$hex"
        }

        internal fun appendQueryParam(rawUrl: String, key: String, value: String): String {
            val encKey = URLEncoder.encode(key, "UTF-8")
            val encVal = URLEncoder.encode(value, "UTF-8")
            val fragment = rawUrl.substringAfter('#', "")
            val withoutFrag = rawUrl.substringBefore('#')
            val sep = if (withoutFrag.contains('?')) {
                if (withoutFrag.endsWith('?') || withoutFrag.endsWith('&')) "" else "&"
            } else "?"
            val updated = "$withoutFrag$sep$encKey=$encVal"
            return if (fragment.isNotEmpty()) "$updated#$fragment" else updated
        }

        internal fun buildNormalizationProbeUrl(rawUrl: String, canary: String): String {
            return try {
                val uri = URI(rawUrl)
                val portPart = if (uri.port > 0) ":${uri.port}" else ""
                "${uri.scheme}://${uri.host}$portPart/$canary/../CONFORMANCE"
            } catch (_: Exception) {
                val base = rawUrl.substringBefore('?').trimEnd('/')
                "$base/$canary/../CONFORMANCE"
            }
        }

        fun exportJson(observations: List<ObservationEntity>): String {
            val json = Json { prettyPrint = true }
            val arr = buildJsonArray {
                observations.forEach { obs ->
                    add(buildJsonObject {
                        put("id", obs.id)
                        put("url", obs.url)
                        put("method", obs.method)
                        put("checkName", obs.checkName)
                        put("severity", obs.severity)
                        put("confidence", obs.confidence)
                        put("evidenceRequest", obs.evidenceRequest)
                        put("evidenceResponse", obs.evidenceResponse)
                        put("timestamp", obs.timestamp)
                        put("userConfirmed", obs.userConfirmed)
                        put("owaspCategory", obs.owaspCategory)
                        put("cweId", obs.cweId)
                    })
                }
            }
            return json.encodeToString(JsonArray.serializer(), arr)
        }

        private fun buildRequestEvidence(method: String, url: String, headers: Map<String, String>): String {
            return buildString {
                appendLine("$method $url HTTP/1.1")
                headers.forEach { (k, v) -> appendLine("$k: $v") }
            }.trimEnd()
        }

        private fun buildResponseEvidence(status: Int, headers: Map<String, List<String>>, body: String): String {
            return buildString {
                appendLine("HTTP/1.1 $status")
                headers.forEach { (k, vs) ->
                    vs.forEach { v -> appendLine("$k: $v") }
                }
                if (body.isNotBlank()) {
                    appendLine()
                    append(body.take(1024))
                }
            }.trimEnd()
        }
    }
}
