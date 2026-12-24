package com.example.common

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object OpenApiParser {

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Parses OpenAPI 3.x / Swagger 2.x or Postman Collection v2.1 JSON into replay endpoints.
     */
    fun parse(rawJson: String): List<OpenApiEndpoint> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return emptyList()
        val root = try {
            json.parseToJsonElement(trimmed).jsonObject
        } catch (_: Exception) {
            return emptyList()
        }

        return when {
            root.containsKey("openapi") || root.containsKey("swagger") -> parseOpenApi(root)
            root.containsKey("item") -> parsePostman(root)
            else -> emptyList()
        }
    }

    private fun parseOpenApi(root: JsonObject): List<OpenApiEndpoint> {
        val baseUrl = when {
            root["servers"] is JsonArray -> {
                root["servers"]!!.jsonArray.firstOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                    ?: "https://api.example.com"
            }
            root.containsKey("host") -> {
                val scheme = (root["schemes"] as? JsonArray)?.firstOrNull()?.jsonPrimitive?.contentOrNull ?: "https"
                val host = root["host"]?.jsonPrimitive?.contentOrNull ?: "api.example.com"
                val basePath = root["basePath"]?.jsonPrimitive?.contentOrNull ?: ""
                "$scheme://$host$basePath"
            }
            else -> "https://api.example.com"
        }.trimEnd('/')

        val paths = root["paths"] as? JsonObject ?: return emptyList()
        val endpoints = mutableListOf<OpenApiEndpoint>()
        val httpMethods = setOf("get", "post", "put", "patch", "delete", "head", "options")

        for ((path, pathItemEl) in paths) {
            val pathItem = pathItemEl as? JsonObject ?: continue
            for ((methodKey, opEl) in pathItem) {
                val m = methodKey.lowercase()
                if (m !in httpMethods) continue
                val op = opEl as? JsonObject
                val summary = op?.get("summary")?.jsonPrimitive?.contentOrNull
                    ?: op?.get("operationId")?.jsonPrimitive?.contentOrNull
                    ?: "${m.uppercase()} $path"
                val hasBody = m in setOf("post", "put", "patch")
                val headers = if (hasBody) "Content-Type: application/json\nAccept: application/json"
                else "Accept: application/json"
                endpoints.add(
                    OpenApiEndpoint(
                        name = summary.take(24),
                        method = m.uppercase(),
                        url = "$baseUrl$path",
                        headersText = headers,
                        bodyText = if (hasBody) "{\n  \n}" else ""
                    )
                )
            }
        }
        return endpoints
    }

    private fun parsePostman(root: JsonObject): List<OpenApiEndpoint> {
        val items = root["item"] as? JsonArray ?: return emptyList()
        val endpoints = mutableListOf<OpenApiEndpoint>()
        walkPostmanItems(items, endpoints)
        return endpoints
    }

    private fun walkPostmanItems(items: JsonArray, out: MutableList<OpenApiEndpoint>) {
        for (el in items) {
            val obj = el as? JsonObject ?: continue
            val subItems = obj["item"] as? JsonArray
            if (subItems != null) {
                walkPostmanItems(subItems, out)
                continue
            }
            val req = obj["request"] as? JsonObject ?: continue
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: "Request"
            val method = req["method"]?.jsonPrimitive?.contentOrNull?.uppercase() ?: "GET"
            val urlStr = when (val u = req["url"]) {
                is JsonObject -> u["raw"]?.jsonPrimitive?.contentOrNull ?: ""
                else -> u?.jsonPrimitive?.contentOrNull ?: ""
            }
            val headersArr = req["header"] as? JsonArray
            val headersText = headersArr?.mapNotNull { h ->
                val ho = h as? JsonObject ?: return@mapNotNull null
                val k = ho["key"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val v = ho["value"]?.jsonPrimitive?.contentOrNull ?: ""
                "$k: $v"
            }?.joinToString("\n") ?: "Accept: */*"
            val bodyRaw = (req["body"] as? JsonObject)?.get("raw")?.jsonPrimitive?.contentOrNull ?: ""
            if (urlStr.isNotBlank()) {
                out.add(
                    OpenApiEndpoint(
                        name = name.take(24),
                        method = method,
                        url = urlStr,
                        headersText = headersText,
                        bodyText = bodyRaw
                    )
                )
            }
        }
    }
}

data class ReportFindingItem(
    val severity: String,
    val category: String,
    val title: String,
    val host: String,
    val url: String,
    val evidence: String,
    val recommendation: String,
    val confidence: String = "MEDIUM",
    val owaspCategory: String = "",
    val cweId: String = "",
    val explanation: String = "",
    val reproductionSteps: String = ""
)

data class ReportHistoryItem(
    val method: String,
    val url: String,
    val statusCode: Int,
    val durationMs: Long,
    val requestHeaders: String,
    val responseHeaders: String
)

object ReportGenerator {
    fun generateMarkdown(
        projectName: String,
        scopePatterns: List<String>,
        findings: List<ReportFindingItem>,
        history: List<ReportHistoryItem>
    ): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val sb = StringBuilder()
        sb.appendLine("# BurpDroid QA & Security Inspection Report")
        sb.appendLine()
        sb.appendLine("- **Project:** $projectName")
        sb.appendLine("- **Generated:** $dateStr")
        sb.appendLine("- **Authorized Scope:** ${if (scopePatterns.isEmpty()) "(none)" else scopePatterns.joinToString(", ")}")
        sb.appendLine("- **Total Findings:** ${findings.size}")
        sb.appendLine("- **Captured Exchanges Included:** ${history.size}")
        sb.appendLine()

        val high = findings.count { it.severity == "HIGH" }
        val med = findings.count { it.severity == "MEDIUM" }
        val low = findings.count { it.severity == "LOW" }
        val info = findings.count { it.severity == "INFO" }
        sb.appendLine("## Summary by Severity")
        sb.appendLine("| Severity | Count |")
        sb.appendLine("| --- | --- |")
        sb.appendLine("| HIGH | $high |")
        sb.appendLine("| MEDIUM | $med |")
        sb.appendLine("| LOW | $low |")
        sb.appendLine("| INFO | $info |")
        sb.appendLine()

        sb.appendLine("## Passive Analysis Findings")
        if (findings.isEmpty()) {
            sb.appendLine("_No findings selected._")
        } else {
            findings.forEachIndexed { i, f ->
                sb.appendLine("### ${i + 1}. [${f.severity}] ${f.title}")
                sb.appendLine("- **Category:** ${f.category}")
                sb.appendLine("- **Confidence:** ${f.confidence}")
                if (f.owaspCategory.isNotBlank()) sb.appendLine("- **OWASP:** ${f.owaspCategory}")
                if (f.cweId.isNotBlank()) sb.appendLine("- **CWE:** ${f.cweId}")
                sb.appendLine("- **URL:** `${f.url}`")
                sb.appendLine("- **Evidence:** `${f.evidence}`")
                if (f.explanation.isNotBlank()) sb.appendLine("- **Details:** ${f.explanation}")
                if (f.reproductionSteps.isNotBlank()) sb.appendLine("- **Context:** ${f.reproductionSteps}")
                sb.appendLine("- **Recommendation:** ${f.recommendation}")
                sb.appendLine()
            }
        }

        sb.appendLine("## Selected HTTP History")
        if (history.isEmpty()) {
            sb.appendLine("_No HTTP entries selected._")
        } else {
            sb.appendLine("| Method | URL | Status | Time |")
            sb.appendLine("| --- | --- | --- | --- |")
            history.forEach { h ->
                sb.appendLine("| ${h.method} | `${h.url}` | ${h.statusCode} | ${h.durationMs} ms |")
            }
        }
        sb.appendLine()
        sb.appendLine("## Methodology & Limitations")
        sb.appendLine("Findings in this report are generated strictly by passive analysis of recorded HTTP traffic. No automated active injection or exploit probes were sent. Manual verification on authorized systems is required before finalizing any finding.")
        return sb.toString()
    }

    fun generateHtml(
        projectName: String,
        scopePatterns: List<String>,
        findings: List<ReportFindingItem>,
        history: List<ReportHistoryItem>
    ): String {
        fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val high = findings.count { it.severity == "HIGH" }
        val med = findings.count { it.severity == "MEDIUM" }
        val low = findings.count { it.severity == "LOW" }
        val info = findings.count { it.severity == "INFO" }
        return buildString {
            appendLine("<!DOCTYPE html><html><head><meta charset='utf-8'><title>BurpDroid Report - ${esc(projectName)}</title>")
            appendLine("<style>body{font-family:system-ui,sans-serif;background:#0f172a;color:#e2e8f0;padding:24px;line-height:1.5}")
            appendLine("h1,h2{color:#ff7a2f}table{border-collapse:collapse;width:100%;margin:12px 0}th,td{border:1px solid #334155;padding:8px;text-align:left;font-size:13px}")
            appendLine(".card{background:#1e293b;border:1px solid #334155;border-radius:8px;padding:14px;margin:10px 0}.tag{display:inline-block;padding:2px 8px;border-radius:99px;font-size:11px;font-weight:700;background:#334155}</style></head><body>")
            appendLine("<h1>BurpDroid QA &amp; Security Inspection Report</h1>")
            appendLine("<p><b>Project:</b> ${esc(projectName)} | <b>Generated:</b> $dateStr</p>")
            appendLine("<p><b>Authorized Scope:</b> ${esc(if (scopePatterns.isEmpty()) "(none)" else scopePatterns.joinToString(", "))}</p>")
            appendLine("<h2>Severity Summary</h2><table><tr><th>HIGH</th><th>MEDIUM</th><th>LOW</th><th>INFO</th></tr>")
            appendLine("<tr><td>$high</td><td>$med</td><td>$low</td><td>$info</td></tr></table>")
            appendLine("<h2>Passive Analysis Findings (${findings.size})</h2>")
            if (findings.isEmpty()) appendLine("<p><em>No findings selected.</em></p>")
            findings.forEach { f ->
                appendLine("<div class='card'><span class='tag'>${esc(f.severity)}</span> <b>${esc(f.title)}</b>")
                appendLine("<p><small>${esc(f.category)} · ${esc(f.confidence)} ${if (f.cweId.isNotBlank()) "· ${esc(f.cweId)}" else ""} ${if (f.owaspCategory.isNotBlank()) "· ${esc(f.owaspCategory)}" else ""}</small></p>")
                appendLine("<p><code>${esc(f.url)}</code></p><pre style='white-space:pre-wrap;background:#0b0e14;padding:8px;border-radius:6px'>${esc(f.evidence)}</pre>")
                appendLine("<p><b>Recommendation:</b> ${esc(f.recommendation)}</p></div>")
            }
            appendLine("<h2>Selected HTTP History (${history.size})</h2>")
            if (history.isNotEmpty()) {
                appendLine("<table><tr><th>Method</th><th>URL</th><th>Status</th><th>Time</th></tr>")
                history.forEach { h ->
                    appendLine("<tr><td>${esc(h.method)}</td><td><code>${esc(h.url)}</code></td><td>${h.statusCode}</td><td>${h.durationMs} ms</td></tr>")
                }
                appendLine("</table>")
            }
            appendLine("<h2>Limitations</h2><p>Passive analysis only — no active injection probes were executed. Verify findings manually in authorized environments.</p></body></html>")
        }
    }

    fun generateJson(
        projectName: String,
        scopePatterns: List<String>,
        findings: List<ReportFindingItem>,
        history: List<ReportHistoryItem>
    ): String {
        val j = Json { prettyPrint = true }
        val root = kotlinx.serialization.json.buildJsonObject {
            put("project", kotlinx.serialization.json.JsonPrimitive(projectName))
            put("generatedAt", kotlinx.serialization.json.JsonPrimitive(System.currentTimeMillis()))
            put("scope", kotlinx.serialization.json.buildJsonArray {
                scopePatterns.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
            })
            put("findings", kotlinx.serialization.json.buildJsonArray {
                findings.forEach { f ->
                    add(kotlinx.serialization.json.buildJsonObject {
                        put("severity", kotlinx.serialization.json.JsonPrimitive(f.severity))
                        put("category", kotlinx.serialization.json.JsonPrimitive(f.category))
                        put("confidence", kotlinx.serialization.json.JsonPrimitive(f.confidence))
                        put("owaspCategory", kotlinx.serialization.json.JsonPrimitive(f.owaspCategory))
                        put("cweId", kotlinx.serialization.json.JsonPrimitive(f.cweId))
                        put("title", kotlinx.serialization.json.JsonPrimitive(f.title))
                        put("host", kotlinx.serialization.json.JsonPrimitive(f.host))
                        put("url", kotlinx.serialization.json.JsonPrimitive(f.url))
                        put("evidence", kotlinx.serialization.json.JsonPrimitive(f.evidence))
                        put("recommendation", kotlinx.serialization.json.JsonPrimitive(f.recommendation))
                    })
                }
            })
            put("history", kotlinx.serialization.json.buildJsonArray {
                history.forEach { h ->
                    add(kotlinx.serialization.json.buildJsonObject {
                        put("method", kotlinx.serialization.json.JsonPrimitive(h.method))
                        put("url", kotlinx.serialization.json.JsonPrimitive(h.url))
                        put("statusCode", kotlinx.serialization.json.JsonPrimitive(h.statusCode))
                        put("durationMs", kotlinx.serialization.json.JsonPrimitive(h.durationMs))
                    })
                }
            })
        }
        return j.encodeToString(JsonObject.serializer(), root)
    }

    fun generateCsv(findings: List<ReportFindingItem>): String {
        fun csv(s: String) = "\"${s.replace("\"", "\"\"").replace("\n", " ")}\""
        val sb = StringBuilder()
        sb.appendLine("severity,confidence,category,owasp,cwe,title,host,url,evidence,recommendation")
        findings.forEach { f ->
            sb.appendLine(
                listOf(
                    csv(f.severity), csv(f.confidence), csv(f.category), csv(f.owaspCategory),
                    csv(f.cweId), csv(f.title), csv(f.host), csv(f.url), csv(f.evidence), csv(f.recommendation)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }
}
