package com.example.common

import java.util.UUID

enum class HttpDirection { REQUEST, RESPONSE }

enum class InterceptAction { FORWARD, DROP }

enum class UpstreamProxyType { NONE, HTTP, SOCKS5 }

enum class FindingSeverity(val rank: Int, val label: String) {
    HIGH(3, "HIGH"),
    MEDIUM(2, "MEDIUM"),
    LOW(1, "LOW"),
    INFO(0, "INFO")
}

enum class IntruderMode(val title: String, val subtitle: String) {
    SINGLE_POSITION("Single (Sniper)", "Test each §marker§ one at a time"),
    SAME_ALL("Same All (Battering Ram)", "Put same payload in all §markers§"),
    PARALLEL_LISTS("Parallel (Pitchfork)", "Zip payload lists by index"),
    CARTESIAN("Cartesian (Cluster Bomb)", "All combinations across §markers§")
}

enum class MatchReplaceTarget(val label: String) {
    URL("URL"),
    REQUEST_HEADER("Req Header"),
    REQUEST_BODY("Req Body"),
    RESPONSE_HEADER("Resp Header"),
    RESPONSE_BODY("Resp Body")
}

enum class BodyViewMode(val label: String) {
    RAW("Raw"),
    PRETTY("Pretty"),
    HEX("Hex")
}

data class ScopeRuleModel(
    val id: Long = 0,
    val pattern: String,
    val isInclude: Boolean = true,
    val enabled: Boolean = true,
    val note: String = ""
)

data class ScopeEvaluation(
    val url: String,
    val host: String,
    val isInScope: Boolean,
    val reason: String,
    val matchedRule: String? = null
)

data class MatchReplaceRuleModel(
    val id: Long = 0,
    val name: String,
    val target: MatchReplaceTarget,
    val pattern: String,
    val replacement: String,
    val isRegex: Boolean = false,
    val enabled: Boolean = true,
    val priority: Int = 0,
    val urlFilterRegex: String = "",
    val methodFilter: String = "",
    val contentTypeFilter: String = ""
)

data class MatchReplaceEvent(
    val ruleName: String,
    val target: MatchReplaceTarget,
    val url: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class InterceptFilter(
    val urlRegex: String = "",
    val methodFilter: String = "",
    val contentTypeFilter: String = "",
    val interceptRequests: Boolean = true,
    val interceptResponses: Boolean = false,
    val inScopeOnly: Boolean = false
)

data class InterceptedMessage(
    val id: String = UUID.randomUUID().toString(),
    val direction: HttpDirection,
    val method: String,
    val url: String,
    val statusCode: Int = 0,
    val reasonPhrase: String = "",
    val headersText: String,
    val bodyText: String,
    val sourceApp: String = "",
    val resourceCategory: ResourceCategory = ResourceCategory.OTHER,
    val captureClass: CaptureClass = CaptureClass.UNKNOWN,
    val captureReason: String = "",
    val matchedExplicitRule: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

data class InterceptDecision(
    val action: InterceptAction,
    val editedHeadersText: String,
    val editedBodyText: String,
    val editedMethod: String? = null,
    val editedUrl: String? = null,
    val sendToRepeater: Boolean = false
)

data class ProxyConfig(
    val bindHost: String = "127.0.0.1",
    val port: Int = 8080,
    val connectTimeoutMs: Int = 15_000,
    val readTimeoutMs: Int = 30_000,
    val keepAlive: Boolean = true,
    val upstreamType: UpstreamProxyType = UpstreamProxyType.NONE,
    val upstreamHost: String = "",
    val upstreamPort: Int = 8888,
    val upstreamUser: String = "",
    val upstreamPass: String = "",
    val forceHttp11ClientSide: Boolean = true
)

data class ParsedHeader(
    val name: String,
    val value: String
)

data class ParsedHttpMessage(
    val startLine: String,
    val headers: List<ParsedHeader>,
    val body: String
)

data class RepeaterHistoryEntry(
    val id: String = UUID.randomUUID().toString(),
    val method: String,
    val url: String,
    val headersText: String,
    val bodyText: String,
    val statusCode: Int?,
    val durationMs: Long,
    val sizeBytes: Int,
    val timestamp: Long = System.currentTimeMillis()
)

data class RepeaterTab(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Tab",
    val method: String = "GET",
    val url: String = "http://127.0.0.1:8080/",
    val headersText: String = "Accept: application/json\nUser-Agent: BurpDroid/1.0",
    val bodyText: String = "",
    val followRedirects: Boolean = false,
    val responseStatus: Int? = null,
    val responseReason: String = "",
    val responseHeadersText: String = "",
    val responseBodyText: String = "",
    val responseTimeMs: Long = 0,
    val responseSizeBytes: Int = 0,
    val responseProtocol: String = "",
    val errorMessage: String? = null,
    val scopeBlocked: Boolean = false,
    val isSending: Boolean = false,
    val sourceHistoryId: Long? = null,
    val requestHistory: List<RepeaterHistoryEntry> = emptyList()
)

data class IntruderResultRow(
    val index: Int,
    val payloads: List<String>,
    val statusCode: Int,
    val lengthBytes: Int,
    val timeMs: Long,
    val url: String,
    val protocol: String = "",
    val responsePreview: String = "",
    val error: String? = null
) {
    val payloadDisplay: String get() = payloads.joinToString(" | ")
}

data class WsFrameRecord(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val direction: String, // "CLIENT→SERVER" or "SERVER→CLIENT"
    val opcode: Int,
    val opcodeName: String,
    val payloadPreview: String,
    val lengthBytes: Int,
    val timestamp: Long = System.currentTimeMillis()
)

data class OpenApiEndpoint(
    val name: String,
    val method: String,
    val url: String,
    val headersText: String,
    val bodyText: String
)

data class SiteMapNode(
    val host: String,
    val scheme: String,
    val paths: List<SiteMapPathItem>
)

data class SiteMapPathItem(
    val path: String,
    val methods: Set<String>,
    val count: Int,
    val lastStatus: Int,
    val contentTypes: Set<String> = emptySet(),
    val lastObserved: Long = 0L,
    val sourceApps: Set<String> = emptySet()
)

/**
 * In-process plugin hook interface.
 * External dynamic code loading (.dex/.jar/.so) is intentionally prohibited on Android.
 */
data class PluginMessageContext(
    val url: String,
    val method: String,
    val headers: Map<String, String>,
    val body: String,
    val statusCode: Int = 0
)

data class PluginHookResult(
    val modifiedHeaders: Map<String, String>? = null,
    val modifiedBody: String? = null,
    val logMessage: String? = null
)

interface BurpDroidPlugin {
    val id: String
    val name: String
    val version: String
    val description: String
    val author: String get() = "BurpDroid Built-in"
    val declaredPermissions: List<String> get() = emptyList()
    val apiVersion: String get() = "1.0"
    fun onRequest(context: PluginMessageContext): PluginHookResult? = null
    fun onResponse(context: PluginMessageContext): PluginHookResult? = null
}
