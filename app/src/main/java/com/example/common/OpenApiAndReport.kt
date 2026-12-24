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
    val recommendation: String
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
                sb.appendLine("- **URL:** `${f.url}`")
                sb.appendLine("- **Evidence:** `${f.evidence}`")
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
        return sb.toString()
    }
}
