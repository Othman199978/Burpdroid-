package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "http_history")
data class HttpHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long = 1L,
    val method: String,
    val scheme: String,
    val host: String,
    val port: Int,
    val path: String,
    val query: String = "",
    val url: String,
    val isHttps: Boolean,
    val requestHeaders: String,
    val requestBody: String,
    val statusCode: Int,
    val reasonPhrase: String = "",
    val responseHeaders: String,
    val responseBody: String,
    val contentType: String = "",
    val contentLength: Int = 0,
    val durationMs: Long = 0,
    val inScope: Boolean = false,
    val source: String = "PROXY", // PROXY, REPEATER, INTRUDER, WEBVIEW, QUETTA_EXT
    val resourceCategory: String = "OTHER", // ResourceCategory.name
    val mimeType: String = "",
    val sourceApp: String = "",
    val captureClass: String = "UNKNOWN", // CaptureClass.name: MEANINGFUL, NOISE, UNKNOWN
    val captureReason: String = "",
    val starred: Boolean = false,
    val notes: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "scope_rules")
data class ScopeRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long = 1L,
    val pattern: String,
    val isInclude: Boolean = true,
    val enabled: Boolean = true,
    val note: String = ""
)

@Entity(tableName = "match_replace_rules")
data class MatchReplaceRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long = 1L,
    val name: String,
    val target: String, // MatchReplaceTarget.name
    val pattern: String,
    val replacement: String,
    val isRegex: Boolean = false,
    val enabled: Boolean = true,
    val priority: Int = 0,
    val urlFilterRegex: String = "",
    val methodFilter: String = "",
    val contentTypeFilter: String = ""
)

@Entity(tableName = "findings")
data class FindingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long = 1L,
    val historyId: Long? = null,
    val severity: String, // HIGH, MEDIUM, LOW, INFO
    val category: String,
    val title: String,
    val host: String,
    val url: String,
    val evidence: String,
    val recommendation: String,
    val confidence: String = "MEDIUM", // HIGH, MEDIUM, LOW
    val owaspCategory: String = "",
    val cweId: String = "",
    val explanation: String = "",
    val reproductionSteps: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long = 1L,
    val historyId: Long? = null,
    val title: String,
    val contentMarkdown: String,
    val tags: String = "",
    val attachmentUri: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "session_presets")
data class SessionPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long = 1L,
    val name: String,
    val headersText: String,
    val cookiesText: String = "",
    val description: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "cookie_entries")
data class CookieEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long = 1L,
    val domain: String,
    val name: String,
    val value: String,
    val path: String = "/",
    val secure: Boolean = false,
    val httpOnly: Boolean = false,
    val sameSite: String = "None",
    val expires: String = "Session",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long = 1L,
    val level: String, // BLOCKED, INFO, WARN
    val category: String, // SCOPE, INTERCEPT, PROXY, MATCH_REPLACE, PLUGIN
    val message: String,
    val url: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "observations")
data class ObservationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long = 1L,
    val url: String,
    val method: String,
    val checkName: String,
    val severity: String, // INFO, LOW, MEDIUM
    val confidence: String, // HIGH, MEDIUM, LOW
    val evidenceRequest: String,
    val evidenceResponse: String,
    val timestamp: Long = System.currentTimeMillis(),
    val userConfirmed: Boolean = false,
    val owaspCategory: String = "",
    val cweId: String = ""
)
