package com.example.data

import com.example.common.CaptureClass
import com.example.common.CaptureFilterConfig
import com.example.common.CaptureFilterEngine
import com.example.common.MatchReplaceRuleModel
import com.example.common.MatchReplaceTarget
import com.example.common.ScopeRuleModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

@OptIn(ExperimentalCoroutinesApi::class)
class BurpDroidRepository(
    private val db: BurpDroidDatabase,
    private val prefs: AppPreferences
) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    val activeProjectId = prefs.activeProjectId
    val proxyConfig = prefs.proxyConfig
    val autoAnalyze = prefs.autoAnalyze
    val captureFilterConfig = prefs.captureFilterConfig
    val showAllCaptures = prefs.showAllCaptures

    val projects: Flow<List<ProjectEntity>> = db.projectDao().observeAll()

    val history: Flow<List<HttpHistoryEntity>> = activeProjectId.flatMapLatest { pid ->
        db.historyDao().observeByProject(pid)
    }

    val scopeRules: Flow<List<ScopeRuleEntity>> = activeProjectId.flatMapLatest { pid ->
        db.scopeRuleDao().observeByProject(pid)
    }

    val scopeRuleModels: Flow<List<ScopeRuleModel>> = scopeRules.map { list ->
        list.map { ScopeRuleModel(it.id, it.pattern, it.isInclude, it.enabled, it.note) }
    }

    val matchReplaceRules: Flow<List<MatchReplaceRuleEntity>> = activeProjectId.flatMapLatest { pid ->
        db.matchReplaceDao().observeByProject(pid)
    }

    val findings: Flow<List<FindingEntity>> = activeProjectId.flatMapLatest { pid ->
        db.findingDao().observeByProject(pid)
    }

    val sessionPresets: Flow<List<SessionPresetEntity>> = activeProjectId.flatMapLatest { pid ->
        db.sessionPresetDao().observeByProject(pid)
    }

    val cookies: Flow<List<CookieEntryEntity>> = activeProjectId.flatMapLatest { pid ->
        db.cookieEntryDao().observeByProject(pid)
    }

    val auditLogs: Flow<List<AuditLogEntity>> = activeProjectId.flatMapLatest { pid ->
        db.auditLogDao().observeByProject(pid)
    }

    val notes: Flow<List<NoteEntity>> = activeProjectId.flatMapLatest { pid ->
        db.noteDao().observeByProject(pid)
    }

    val observations: Flow<List<ObservationEntity>> = activeProjectId.flatMapLatest { pid ->
        db.observationDao().observeByProject(pid)
    }

    suspend fun ensureDefaultProject() {
        if (db.projectDao().count() == 0) {
            val id = db.projectDao().insert(
                ProjectEntity(name = "Default Lab", description = "Local authorized QA workspace")
            )
            prefs.setActiveProjectId(id)
        }
    }

    suspend fun createProject(name: String, description: String = ""): Long {
        val id = db.projectDao().insert(ProjectEntity(name = name.trim(), description = description.trim()))
        prefs.setActiveProjectId(id)
        return id
    }

    fun switchProject(id: Long) = prefs.setActiveProjectId(id)

    suspend fun renameProject(id: Long, newName: String, newDescription: String = "") {
        if (newName.isBlank()) return
        db.projectDao().rename(id, newName.trim(), newDescription.trim())
    }

    suspend fun deleteProject(id: Long) {
        if (id == activeProjectId.value) return
        db.projectDao().deleteById(id)
    }

    suspend fun currentScopeModels(): List<ScopeRuleModel> {
        return db.scopeRuleDao().getAllByProject(activeProjectId.value).map {
            ScopeRuleModel(it.id, it.pattern, it.isInclude, it.enabled, it.note)
        }
    }

    suspend fun currentMatchReplaceModels(): List<MatchReplaceRuleModel> {
        return db.matchReplaceDao().getAllByProject(activeProjectId.value).map { e ->
            val target = MatchReplaceTarget.entries.firstOrNull { it.name == e.target }
                ?: MatchReplaceTarget.REQUEST_HEADER
            MatchReplaceRuleModel(
                id = e.id, name = e.name, target = target, pattern = e.pattern,
                replacement = e.replacement, isRegex = e.isRegex, enabled = e.enabled,
                priority = e.priority, urlFilterRegex = e.urlFilterRegex,
                methodFilter = e.methodFilter, contentTypeFilter = e.contentTypeFilter
            )
        }
    }

    private val recentHistorySignatures = java.util.concurrent.ConcurrentHashMap<String, Long>()

    suspend fun addHistory(entity: HttpHistoryEntity): Long {
        val enriched = if (entity.captureClass == "UNKNOWN" && entity.captureReason.isBlank()) {
            val result = CaptureFilterEngine.classify(
                method = entity.method,
                url = entity.url,
                path = entity.path,
                query = entity.query,
                contentType = entity.contentType.ifBlank { entity.mimeType },
                requestBody = entity.requestBody,
                source = entity.source,
                starred = entity.starred,
                config = prefs.captureFilterConfig.value
            )
            entity.copy(
                projectId = activeProjectId.value,
                captureClass = result.captureClass.name,
                captureReason = result.reason
            )
        } else {
            entity.copy(projectId = activeProjectId.value)
        }
        return db.historyDao().insert(enriched)
    }

    suspend fun toggleHistoryStar(item: HttpHistoryEntity) {
        val nextStarred = !item.starred
        val result = CaptureFilterEngine.classify(
            method = item.method,
            url = item.url,
            path = item.path,
            query = item.query,
            contentType = item.contentType.ifBlank { item.mimeType },
            requestBody = item.requestBody,
            source = item.source,
            starred = nextStarred,
            config = prefs.captureFilterConfig.value
        )
        db.historyDao().updateStarredAndClass(
            id = item.id,
            starred = nextStarred,
            captureClass = result.captureClass.name,
            captureReason = result.reason
        )
    }

    suspend fun reclassifyProjectHistory(): Int {
        val items = db.historyDao().getAllByProject(activeProjectId.value)
        val cfg = prefs.captureFilterConfig.value
        var updated = 0
        items.forEach { item ->
            val result = CaptureFilterEngine.classify(
                method = item.method,
                url = item.url,
                path = item.path,
                query = item.query,
                contentType = item.contentType.ifBlank { item.mimeType },
                requestBody = item.requestBody,
                source = item.source,
                starred = item.starred,
                config = cfg
            )
            if (result.captureClass.name != item.captureClass || result.reason != item.captureReason) {
                db.historyDao().updateStarredAndClass(
                    id = item.id,
                    starred = item.starred,
                    captureClass = result.captureClass.name,
                    captureReason = result.reason
                )
                updated++
            }
        }
        return updated
    }

    /**
     * Suppresses duplicate records when the same exchange is observed by both the
     * local proxy AND the Quetta extension within [windowMs] milliseconds.
     * Returns the inserted row ID, or -1L if suppressed as duplicate.
     */
    suspend fun addHistoryIfNotDuplicate(
        entity: HttpHistoryEntity,
        windowMs: Long = 1_500L
    ): Long {
        val now = System.currentTimeMillis()
        val key = "${entity.method.uppercase()}|${entity.url}|${entity.statusCode}"
        val prev = recentHistorySignatures[key]
        if (prev != null && (now - prev) < windowMs) {
            return -1L
        }
        recentHistorySignatures[key] = now
        if (recentHistorySignatures.size > 400) {
            val cutoff = now - (windowMs * 4)
            recentHistorySignatures.entries.removeIf { it.value < cutoff }
        }
        return addHistory(entity)
    }

    fun recordHistorySignature(method: String, url: String, statusCode: Int) {
        val key = "${method.uppercase()}|$url|$statusCode"
        recentHistorySignatures[key] = System.currentTimeMillis()
    }

    suspend fun deleteHistory(id: Long) = db.historyDao().deleteById(id)

    suspend fun clearHistory() = db.historyDao().clearProject(activeProjectId.value)

    suspend fun allHistorySnapshot(): List<HttpHistoryEntity> =
        db.historyDao().getAllByProject(activeProjectId.value)

    suspend fun addScopeRule(pattern: String, isInclude: Boolean, note: String = "") =
        db.scopeRuleDao().insert(
            ScopeRuleEntity(
                projectId = activeProjectId.value,
                pattern = pattern.trim(),
                isInclude = isInclude,
                enabled = true,
                note = note.trim()
            )
        )

    suspend fun updateScopeRule(rule: ScopeRuleEntity) = db.scopeRuleDao().update(rule)

    suspend fun deleteScopeRule(id: Long) = db.scopeRuleDao().deleteById(id)

    suspend fun addMatchReplaceRule(rule: MatchReplaceRuleEntity) =
        db.matchReplaceDao().insert(rule.copy(projectId = activeProjectId.value))

    suspend fun updateMatchReplaceRule(rule: MatchReplaceRuleEntity) =
        db.matchReplaceDao().update(rule)

    suspend fun deleteMatchReplaceRule(id: Long) = db.matchReplaceDao().deleteById(id)

    suspend fun replaceFindingsForHistory(historyId: Long, list: List<FindingEntity>) {
        db.findingDao().deleteByHistoryId(historyId)
        if (list.isNotEmpty()) {
            db.findingDao().insertAll(list.map { it.copy(projectId = activeProjectId.value, historyId = historyId) })
        }
    }

    suspend fun clearFindings() = db.findingDao().clearProject(activeProjectId.value)

    suspend fun addSessionPreset(name: String, headersText: String, cookiesText: String, description: String = "") =
        db.sessionPresetDao().insert(
            SessionPresetEntity(
                projectId = activeProjectId.value,
                name = name.trim(),
                headersText = headersText,
                cookiesText = cookiesText,
                description = description.trim()
            )
        )

    suspend fun deleteSessionPreset(id: Long) = db.sessionPresetDao().deleteById(id)

    suspend fun upsertCookie(cookie: CookieEntryEntity) =
        db.cookieEntryDao().insert(cookie.copy(projectId = activeProjectId.value, updatedAt = System.currentTimeMillis()))

    suspend fun deleteCookie(id: Long) = db.cookieEntryDao().deleteById(id)

    suspend fun logAudit(level: String, category: String, message: String, url: String = "") {
        db.auditLogDao().insert(
            AuditLogEntity(
                projectId = activeProjectId.value,
                level = level,
                category = category,
                message = message,
                url = url
            )
        )
    }

    suspend fun clearAuditLogs() = db.auditLogDao().clearProject(activeProjectId.value)

    // --- Notes & Evidence ---
    suspend fun addNote(note: NoteEntity): Long =
        db.noteDao().insert(note.copy(projectId = activeProjectId.value, updatedAt = System.currentTimeMillis()))

    suspend fun updateNote(note: NoteEntity) =
        db.noteDao().update(note.copy(updatedAt = System.currentTimeMillis()))

    suspend fun deleteNote(id: Long) = db.noteDao().deleteById(id)

    // --- Conformance Observations (Room v5) ---
    suspend fun addObservations(list: List<ObservationEntity>) {
        if (list.isEmpty()) return
        val pid = activeProjectId.value
        db.observationDao().insertAll(list.map { it.copy(projectId = pid) })
    }

    suspend fun deleteObservation(id: Long) = db.observationDao().deleteById(id)

    suspend fun clearObservations() = db.observationDao().clearProject(activeProjectId.value)

    // --- Export / Import JSON ---

    suspend fun exportProjectJson(): String {
        val pid = activeProjectId.value
        val scope = db.scopeRuleDao().getAllByProject(pid)
        val rules = db.matchReplaceDao().getAllByProject(pid)
        val sessions = db.sessionPresetDao().getAllByProject(pid)
        val findingsList = db.findingDao().getAllByProject(pid)
        val historyList = db.historyDao().getAllByProject(pid)
        val notesList = db.noteDao().getAllByProject(pid)

        val root = buildJsonObject {
            put("schema", "burpdroid-export-v2")
            put("exportedAt", System.currentTimeMillis())
            put("scope", buildJsonArray {
                scope.forEach { r ->
                    add(buildJsonObject {
                        put("pattern", r.pattern)
                        put("isInclude", r.isInclude)
                        put("enabled", r.enabled)
                        put("note", r.note)
                    })
                }
            })
            put("matchReplaceRules", buildJsonArray {
                rules.forEach { r ->
                    add(buildJsonObject {
                        put("name", r.name)
                        put("target", r.target)
                        put("pattern", r.pattern)
                        put("replacement", r.replacement)
                        put("isRegex", r.isRegex)
                        put("enabled", r.enabled)
                        put("priority", r.priority)
                        put("urlFilterRegex", r.urlFilterRegex)
                        put("methodFilter", r.methodFilter)
                        put("contentTypeFilter", r.contentTypeFilter)
                    })
                }
            })
            put("sessions", buildJsonArray {
                sessions.forEach { s ->
                    add(buildJsonObject {
                        put("name", s.name)
                        put("headersText", s.headersText)
                        put("cookiesText", s.cookiesText)
                        put("description", s.description)
                    })
                }
            })
            put("findings", buildJsonArray {
                findingsList.forEach { f ->
                    add(buildJsonObject {
                        put("severity", f.severity)
                        put("category", f.category)
                        put("title", f.title)
                        put("host", f.host)
                        put("url", f.url)
                        put("evidence", f.evidence)
                        put("recommendation", f.recommendation)
                        put("confidence", f.confidence)
                        put("owaspCategory", f.owaspCategory)
                        put("cweId", f.cweId)
                    })
                }
            })
            put("notes", buildJsonArray {
                notesList.forEach { n ->
                    add(buildJsonObject {
                        put("title", n.title)
                        put("contentMarkdown", n.contentMarkdown)
                        put("tags", n.tags)
                        put("attachmentUri", n.attachmentUri)
                        put("createdAt", n.createdAt)
                        put("updatedAt", n.updatedAt)
                    })
                }
            })
            put("history", buildJsonArray {
                historyList.take(500).forEach { h ->
                    add(buildJsonObject {
                        put("method", h.method)
                        put("scheme", h.scheme)
                        put("host", h.host)
                        put("port", h.port)
                        put("path", h.path)
                        put("query", h.query)
                        put("url", h.url)
                        put("isHttps", h.isHttps)
                        put("requestHeaders", h.requestHeaders)
                        put("requestBody", h.requestBody)
                        put("statusCode", h.statusCode)
                        put("reasonPhrase", h.reasonPhrase)
                        put("responseHeaders", h.responseHeaders)
                        put("responseBody", h.responseBody)
                        put("contentType", h.contentType)
                        put("contentLength", h.contentLength)
                        put("durationMs", h.durationMs)
                        put("inScope", h.inScope)
                        put("source", h.source)
                        put("resourceCategory", h.resourceCategory)
                        put("mimeType", h.mimeType)
                        put("sourceApp", h.sourceApp)
                        put("captureClass", h.captureClass)
                        put("captureReason", h.captureReason)
                        put("starred", h.starred)
                        put("timestamp", h.timestamp)
                    })
                }
            })
        }
        return json.encodeToString(JsonObject.serializer(), root)
    }

    suspend fun exportRulesJson(): String {
        val rules = db.matchReplaceDao().getAllByProject(activeProjectId.value)
        val arr = buildJsonArray {
            rules.forEach { r ->
                add(buildJsonObject {
                    put("name", r.name)
                    put("target", r.target)
                    put("pattern", r.pattern)
                    put("replacement", r.replacement)
                    put("isRegex", r.isRegex)
                    put("enabled", r.enabled)
                    put("priority", r.priority)
                    put("urlFilterRegex", r.urlFilterRegex)
                    put("methodFilter", r.methodFilter)
                    put("contentTypeFilter", r.contentTypeFilter)
                })
            }
        }
        return json.encodeToString(JsonArray.serializer(), arr)
    }

    suspend fun importRulesJson(rawJson: String): Int {
        val arr = json.parseToJsonElement(rawJson.trim()).jsonArray
        val pid = activeProjectId.value
        var count = 0
        arr.forEach { el ->
            val o = el.jsonObject
            db.matchReplaceDao().insert(
                MatchReplaceRuleEntity(
                    projectId = pid,
                    name = o["name"]?.jsonPrimitive?.contentOrNull ?: "Rule",
                    target = o["target"]?.jsonPrimitive?.contentOrNull ?: MatchReplaceTarget.REQUEST_HEADER.name,
                    pattern = o["pattern"]?.jsonPrimitive?.contentOrNull ?: "",
                    replacement = o["replacement"]?.jsonPrimitive?.contentOrNull ?: "",
                    isRegex = o["isRegex"]?.jsonPrimitive?.booleanOrNull ?: false,
                    enabled = o["enabled"]?.jsonPrimitive?.booleanOrNull ?: true,
                    priority = o["priority"]?.jsonPrimitive?.intOrNull ?: count,
                    urlFilterRegex = o["urlFilterRegex"]?.jsonPrimitive?.contentOrNull ?: "",
                    methodFilter = o["methodFilter"]?.jsonPrimitive?.contentOrNull ?: "",
                    contentTypeFilter = o["contentTypeFilter"]?.jsonPrimitive?.contentOrNull ?: ""
                )
            )
            count++
        }
        return count
    }

    suspend fun importProjectJson(rawJson: String): String {
        val root = json.parseToJsonElement(rawJson.trim()).jsonObject
        val pid = activeProjectId.value
        var scopeCount = 0
        var rulesCount = 0
        var sessionsCount = 0
        var findingsCount = 0
        var historyCount = 0

        (root["scope"] as? JsonArray)?.forEach { el ->
            val o = el.jsonObject
            db.scopeRuleDao().insert(
                ScopeRuleEntity(
                    projectId = pid,
                    pattern = o["pattern"]?.jsonPrimitive?.contentOrNull ?: return@forEach,
                    isInclude = o["isInclude"]?.jsonPrimitive?.booleanOrNull ?: true,
                    enabled = o["enabled"]?.jsonPrimitive?.booleanOrNull ?: true,
                    note = o["note"]?.jsonPrimitive?.contentOrNull ?: ""
                )
            )
            scopeCount++
        }
        (root["matchReplaceRules"] as? JsonArray)?.forEach { el ->
            val o = el.jsonObject
            db.matchReplaceDao().insert(
                MatchReplaceRuleEntity(
                    projectId = pid,
                    name = o["name"]?.jsonPrimitive?.contentOrNull ?: "Rule",
                    target = o["target"]?.jsonPrimitive?.contentOrNull ?: MatchReplaceTarget.REQUEST_HEADER.name,
                    pattern = o["pattern"]?.jsonPrimitive?.contentOrNull ?: "",
                    replacement = o["replacement"]?.jsonPrimitive?.contentOrNull ?: "",
                    isRegex = o["isRegex"]?.jsonPrimitive?.booleanOrNull ?: false,
                    enabled = o["enabled"]?.jsonPrimitive?.booleanOrNull ?: true,
                    priority = o["priority"]?.jsonPrimitive?.intOrNull ?: rulesCount,
                    urlFilterRegex = o["urlFilterRegex"]?.jsonPrimitive?.contentOrNull ?: "",
                    methodFilter = o["methodFilter"]?.jsonPrimitive?.contentOrNull ?: "",
                    contentTypeFilter = o["contentTypeFilter"]?.jsonPrimitive?.contentOrNull ?: ""
                )
            )
            rulesCount++
        }
        (root["sessions"] as? JsonArray)?.forEach { el ->
            val o = el.jsonObject
            db.sessionPresetDao().insert(
                SessionPresetEntity(
                    projectId = pid,
                    name = o["name"]?.jsonPrimitive?.contentOrNull ?: "Session",
                    headersText = o["headersText"]?.jsonPrimitive?.contentOrNull ?: "",
                    cookiesText = o["cookiesText"]?.jsonPrimitive?.contentOrNull ?: "",
                    description = o["description"]?.jsonPrimitive?.contentOrNull ?: ""
                )
            )
            sessionsCount++
        }
        (root["findings"] as? JsonArray)?.forEach { el ->
            val o = el.jsonObject
            db.findingDao().insert(
                FindingEntity(
                    projectId = pid,
                    severity = o["severity"]?.jsonPrimitive?.contentOrNull ?: "INFO",
                    category = o["category"]?.jsonPrimitive?.contentOrNull ?: "General",
                    title = o["title"]?.jsonPrimitive?.contentOrNull ?: "Finding",
                    host = o["host"]?.jsonPrimitive?.contentOrNull ?: "",
                    url = o["url"]?.jsonPrimitive?.contentOrNull ?: "",
                    evidence = o["evidence"]?.jsonPrimitive?.contentOrNull ?: "",
                    recommendation = o["recommendation"]?.jsonPrimitive?.contentOrNull ?: "",
                    confidence = o["confidence"]?.jsonPrimitive?.contentOrNull ?: "MEDIUM",
                    owaspCategory = o["owaspCategory"]?.jsonPrimitive?.contentOrNull ?: "",
                    cweId = o["cweId"]?.jsonPrimitive?.contentOrNull ?: ""
                )
            )
            findingsCount++
        }
        (root["notes"] as? JsonArray)?.forEach { el ->
            val o = el.jsonObject
            db.noteDao().insert(
                NoteEntity(
                    projectId = pid,
                    title = o["title"]?.jsonPrimitive?.contentOrNull ?: "Note",
                    contentMarkdown = o["contentMarkdown"]?.jsonPrimitive?.contentOrNull ?: "",
                    tags = o["tags"]?.jsonPrimitive?.contentOrNull ?: "",
                    attachmentUri = o["attachmentUri"]?.jsonPrimitive?.contentOrNull ?: ""
                )
            )
        }
        (root["history"] as? JsonArray)?.forEach { el ->
            val o = el.jsonObject
            db.historyDao().insert(
                HttpHistoryEntity(
                    projectId = pid,
                    method = o["method"]?.jsonPrimitive?.contentOrNull ?: "GET",
                    scheme = o["scheme"]?.jsonPrimitive?.contentOrNull ?: "http",
                    host = o["host"]?.jsonPrimitive?.contentOrNull ?: "",
                    port = o["port"]?.jsonPrimitive?.intOrNull ?: 80,
                    path = o["path"]?.jsonPrimitive?.contentOrNull ?: "/",
                    query = o["query"]?.jsonPrimitive?.contentOrNull ?: "",
                    url = o["url"]?.jsonPrimitive?.contentOrNull ?: "",
                    isHttps = o["isHttps"]?.jsonPrimitive?.booleanOrNull ?: false,
                    requestHeaders = o["requestHeaders"]?.jsonPrimitive?.contentOrNull ?: "",
                    requestBody = o["requestBody"]?.jsonPrimitive?.contentOrNull ?: "",
                    statusCode = o["statusCode"]?.jsonPrimitive?.intOrNull ?: 0,
                    reasonPhrase = o["reasonPhrase"]?.jsonPrimitive?.contentOrNull ?: "",
                    responseHeaders = o["responseHeaders"]?.jsonPrimitive?.contentOrNull ?: "",
                    responseBody = o["responseBody"]?.jsonPrimitive?.contentOrNull ?: "",
                    contentType = o["contentType"]?.jsonPrimitive?.contentOrNull ?: "",
                    contentLength = o["contentLength"]?.jsonPrimitive?.intOrNull ?: 0,
                    durationMs = o["durationMs"]?.jsonPrimitive?.longOrNull ?: 0,
                    inScope = o["inScope"]?.jsonPrimitive?.booleanOrNull ?: false,
                    source = o["source"]?.jsonPrimitive?.contentOrNull ?: "IMPORT",
                    resourceCategory = o["resourceCategory"]?.jsonPrimitive?.contentOrNull ?: "OTHER",
                    mimeType = o["mimeType"]?.jsonPrimitive?.contentOrNull ?: "",
                    sourceApp = o["sourceApp"]?.jsonPrimitive?.contentOrNull ?: "",
                    captureClass = o["captureClass"]?.jsonPrimitive?.contentOrNull ?: CaptureClass.UNKNOWN.name,
                    captureReason = o["captureReason"]?.jsonPrimitive?.contentOrNull ?: "",
                    starred = o["starred"]?.jsonPrimitive?.booleanOrNull ?: false,
                    timestamp = o["timestamp"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis()
                )
            )
            historyCount++
        }
        return "Imported: $scopeCount scope, $rulesCount rules, $sessionsCount sessions, $findingsCount findings, $historyCount history."
    }
}
