package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BurpDroidApplication
import com.example.common.InterceptAction
import com.example.common.InterceptFilter
import com.example.common.IntruderMode
import com.example.common.MatchReplaceRuleModel
import com.example.common.MatchReplaceTarget
import com.example.common.OpenApiEndpoint
import com.example.common.OpenApiParser
import com.example.common.ProxyConfig
import com.example.common.RepeaterTab
import com.example.common.ReportFindingItem
import com.example.common.ReportGenerator
import com.example.common.ReportHistoryItem
import com.example.common.ScopeEngine
import com.example.common.ScopeEvaluation
import com.example.common.ScopeRuleModel
import com.example.common.SiteMapNode
import com.example.common.SiteMapPathItem
import com.example.data.CookieEntryEntity
import com.example.data.FindingEntity
import com.example.data.HttpHistoryEntity
import com.example.data.MatchReplaceRuleEntity
import com.example.data.ScopeRuleEntity
import com.example.data.SessionPresetEntity
import com.example.engine.InstalledAppEntry
import com.example.engine.MagiskRootManager
import com.example.engine.PassiveAnalyzer
import com.example.engine.QuettaExtensionArtifact
import com.example.engine.QuettaExtensionGenerator
import com.example.service.ProxyForegroundService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MainNavDestination(val label: String) {
    DASHBOARD("Dashboard"),
    TRAFFIC("Traffic"),
    REPEATER("Repeater"),
    TOOLS("Tools"),
    SCOPE("Scope")
}

enum class ToolScreen {
    HUB,
    SETTINGS,
    WEBVIEW_BROWSER,
    QUETTA_EXTENSION,
    ROOT_FEATURES,
    INTRUDER,
    DECODER,
    JWT_INSPECTOR,
    COMPARER,
    FINDINGS,
    MATCH_REPLACE,
    COOKIE_EDITOR,
    SESSION_MANAGER,
    SEQUENCER,
    REPORT_GENERATOR,
    EXPORT_IMPORT,
    PLUGINS
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as BurpDroidApplication
    val container = app.container
    val repository = container.repository

    val projects = repository.projects.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val activeProjectId = repository.activeProjectId
    val proxyConfig = repository.proxyConfig
    val autoAnalyze = repository.autoAnalyze
    val languageCode = container.preferences.languageCode

    val history = repository.history.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val scopeRules = repository.scopeRules.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val scopeRuleModels = repository.scopeRuleModels.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val matchReplaceRules = repository.matchReplaceRules.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val findings = repository.findings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val sessionPresets = repository.sessionPresets.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val cookies = repository.cookies.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val auditLogs = repository.auditLogs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val proxyRunning = container.proxyServer.isRunning
    val proxyStatusText = container.proxyServer.statusText
    val activeConnections = container.proxyServer.activeConnections
    val wsFrames = container.proxyServer.wsFrames
    val extensionIngestCount = container.proxyServer.extensionIngestCount

    val rootStatus = container.magiskRootManager.status
    val redirectedApps = container.magiskRootManager.redirectedApps
    val rootCommandLogs = container.magiskRootManager.commandLogs

    val interceptEnabled = container.interceptManager.isEnabled
    val interceptFilter = container.interceptManager.filter
    val interceptQueue = container.interceptManager.queue
    val interceptedCount = container.interceptManager.interceptedCount

    val matchReplaceEvents = container.matchReplaceEngine.recentEvents
    val plugins = container.pluginManager.plugins
    val pluginLogs = container.pluginManager.logs

    val intruderRunning = container.intruderEngine.isRunning
    val intruderProgress = container.intruderEngine.progress
    val intruderTotal = container.intruderEngine.totalRequests
    val intruderResults = container.intruderEngine.results
    val intruderStatus = container.intruderEngine.statusMessage
    val intruderScopeBlocked = container.intruderEngine.scopeBlocked

    val siteMap: StateFlow<List<SiteMapNode>> = history.map { list ->
        list.groupBy { "${it.scheme}://${it.host}" }
            .map { (key, entries) ->
                val sample = entries.first()
                val pathItems = entries.groupBy { it.path.ifBlank { "/" } }
                    .map { (path, group) ->
                        SiteMapPathItem(
                            path = path,
                            methods = group.map { it.method }.toSet(),
                            count = group.size,
                            lastStatus = group.maxByOrNull { it.timestamp }?.statusCode ?: 0
                        )
                    }
                    .sortedBy { it.path }
                SiteMapNode(host = sample.host, scheme = sample.scheme, paths = pathItems)
            }
            .sortedBy { it.host }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Navigation state
    private val _currentNav = MutableStateFlow(MainNavDestination.DASHBOARD)
    val currentNav: StateFlow<MainNavDestination> = _currentNav.asStateFlow()

    private val _currentTool = MutableStateFlow(ToolScreen.HUB)
    val currentTool: StateFlow<ToolScreen> = _currentTool.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    // Repeater multi-tab state (immutable copies from history)
    private val _repeaterTabs = MutableStateFlow(
        listOf(RepeaterTab(title = "Tab 1"))
    )
    val repeaterTabs: StateFlow<List<RepeaterTab>> = _repeaterTabs.asStateFlow()

    private val _activeRepeaterIndex = MutableStateFlow(0)
    val activeRepeaterIndex: StateFlow<Int> = _activeRepeaterIndex.asStateFlow()

    // Prefill buffers for cross-tool handoff
    private val _comparerLeft = MutableStateFlow("")
    val comparerLeft: StateFlow<String> = _comparerLeft.asStateFlow()
    private val _comparerRight = MutableStateFlow("")
    val comparerRight: StateFlow<String> = _comparerRight.asStateFlow()

    private val _intruderUrl = MutableStateFlow("http://127.0.0.1:8080/search?q=§test§")
    val intruderUrl: StateFlow<String> = _intruderUrl.asStateFlow()
    private val _intruderMethod = MutableStateFlow("GET")
    val intruderMethod: StateFlow<String> = _intruderMethod.asStateFlow()
    private val _intruderHeaders = MutableStateFlow("Accept: */*\nUser-Agent: BurpDroid/1.0")
    val intruderHeaders: StateFlow<String> = _intruderHeaders.asStateFlow()
    private val _intruderBody = MutableStateFlow("")
    val intruderBody: StateFlow<String> = _intruderBody.asStateFlow()

    private val _caFingerprint = MutableStateFlow("Loading...")
    val caFingerprint: StateFlow<String> = _caFingerprint.asStateFlow()
    private val _caSubject = MutableStateFlow("")
    val caSubject: StateFlow<String> = _caSubject.asStateFlow()

    private val _lastExportResult = MutableStateFlow("")
    val lastExportResult: StateFlow<String> = _lastExportResult.asStateFlow()

    private val _generatedReport = MutableStateFlow("")
    val generatedReport: StateFlow<String> = _generatedReport.asStateFlow()

    private val _extensionArtifact = MutableStateFlow<QuettaExtensionArtifact?>(null)
    val extensionArtifact: StateFlow<QuettaExtensionArtifact?> = _extensionArtifact.asStateFlow()

    private val _launchableApps = MutableStateFlow<List<InstalledAppEntry>>(emptyList())
    val launchableApps: StateFlow<List<InstalledAppEntry>> = _launchableApps.asStateFlow()

    init {
        refreshCaInfo()
    }

    fun navigateTo(dest: MainNavDestination) {
        _currentNav.value = dest
        if (dest == MainNavDestination.TOOLS) _currentTool.value = ToolScreen.HUB
    }

    fun openTool(tool: ToolScreen) {
        _currentNav.value = MainNavDestination.TOOLS
        _currentTool.value = tool
    }

    fun closeTool() {
        _currentTool.value = ToolScreen.HUB
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    // --- Proxy & CA ---
    fun toggleProxy() {
        if (proxyRunning.value) {
            ProxyForegroundService.stop(app)
        } else {
            ProxyForegroundService.start(app)
        }
    }

    fun updateProxyConfig(cfg: ProxyConfig) {
        container.preferences.updateProxyConfig(cfg)
        showToast("Proxy settings saved")
    }

    fun setAutoAnalyze(enabled: Boolean) {
        container.preferences.setAutoAnalyze(enabled)
    }

    fun setLanguageCode(code: String) {
        container.preferences.setLanguageCode(code)
    }

    // --- Quetta Extension ---
    fun generateQuettaExtension(host: String, port: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val artifact = QuettaExtensionGenerator.generate(
                    outputDir = container.extensionExportsDir,
                    host = host,
                    port = port
                )
                _extensionArtifact.value = artifact
                repository.logAudit("INFO", "EXT", "Generated burpdroid.crx (${artifact.crxBytes.size} B) for $host:$port")
                showToast("Generated burpdroid.crx (${artifact.crxBytes.size / 1024} KB)")
            } catch (e: Exception) {
                showToast("Extension generation failed: ${e.message}")
            }
        }
    }

    // --- Magisk Root Integration ---
    fun detectRoot() {
        viewModelScope.launch {
            container.magiskRootManager.detectRoot()
        }
    }

    fun requestRoot() {
        viewModelScope.launch {
            val st = container.magiskRootManager.requestRoot()
            repository.logAudit("INFO", "ROOT", "Root request result: ${st.state.name}")
            showToast(st.detailMessage.ifBlank { st.state.name })
        }
    }

    fun loadLaunchableApps() {
        viewModelScope.launch(Dispatchers.IO) {
            _launchableApps.value = container.magiskRootManager.listLaunchableApps(app)
        }
    }

    fun applyRootSystemProxy(host: String, port: Int) {
        viewModelScope.launch {
            val res = container.magiskRootManager.applySystemProxy(host, port)
            showToast(if (res.exitCode == 0) "System proxy set to $host:$port" else "Failed: ${res.stderr}")
        }
    }

    fun clearRootSystemProxy() {
        viewModelScope.launch {
            val res = container.magiskRootManager.clearSystemProxy()
            showToast(if (res.exitCode == 0) "System proxy cleared" else "Failed: ${res.stderr}")
        }
    }

    fun enableAppRedirect(entry: InstalledAppEntry, port: Int) {
        viewModelScope.launch {
            val res = container.magiskRootManager.enableAppRedirect(entry.uid, entry.packageName, entry.label, port)
            showToast(if (res.exitCode == 0) "Redirecting ${entry.label} → :$port" else "iptables failed: ${res.stderr}")
        }
    }

    fun disableAppRedirect(uid: Int) {
        viewModelScope.launch {
            container.magiskRootManager.disableAppRedirect(uid)
            showToast("Redirect rule removed")
        }
    }

    fun clearAllAppRedirects() {
        viewModelScope.launch {
            container.magiskRootManager.clearAllAppRedirects()
            showToast("All tracked iptables rules cleared")
        }
    }

    fun installTempSystemCa() {
        viewModelScope.launch(Dispatchers.IO) {
            container.certificateAuthority.ensureInitialized()
            val cert = container.certificateAuthority.caCertificate ?: run {
                showToast("CA certificate unavailable")
                return@launch
            }
            val pem = container.certificateAuthority.exportCaPem()
            val res = container.magiskRootManager.installSystemCaTemp(pem, cert)
            showToast(if (res.exitCode == 0) "Temp CA mounted for system trust" else "CA mount failed: ${res.stderr}")
        }
    }

    fun removeTempSystemCa() {
        viewModelScope.launch {
            container.magiskRootManager.removeSystemCaTemp()
            showToast("Temp CA unmounted")
        }
    }

    suspend fun buildMagiskCaModuleZip(): Pair<String, ByteArray>? = withContext(Dispatchers.IO) {
        container.certificateAuthority.ensureInitialized()
        val cert = container.certificateAuthority.caCertificate ?: return@withContext null
        val pem = container.certificateAuthority.exportCaPem()
        val hashFile = MagiskRootManager.computeOpenSslSubjectHashFileName(cert)
        val zipBytes = MagiskRootManager.buildMagiskModuleZip(pem, hashFile)
        "burpdroid-magisk-ca.zip" to zipBytes
    }

    fun restoreAllRootChanges() {
        viewModelScope.launch {
            container.magiskRootManager.restoreAllSystemChanges()
            showToast("Restored proxy, iptables & temp CA")
        }
    }

    fun clearRootLogs() = container.magiskRootManager.clearLogs()

    fun refreshCaInfo() {
        viewModelScope.launch(Dispatchers.IO) {
            container.certificateAuthority.ensureInitialized()
            _caFingerprint.value = container.certificateAuthority.fingerprintSha256
            _caSubject.value = container.certificateAuthority.subjectDn
        }
    }

    fun regenerateCa() {
        viewModelScope.launch(Dispatchers.IO) {
            container.certificateAuthority.regenerateCa()
            _caFingerprint.value = container.certificateAuthority.fingerprintSha256
            _caSubject.value = container.certificateAuthority.subjectDn
            repository.logAudit("INFO", "PROXY", "Local Root CA regenerated")
            showToast("Root CA regenerated")
        }
    }

    suspend fun getCaPem(): String = withContext(Dispatchers.IO) {
        container.certificateAuthority.exportCaPem()
    }

    // --- Intercept ---
    fun setInterceptEnabled(enabled: Boolean) = container.interceptManager.setEnabled(enabled)
    fun updateInterceptFilter(f: InterceptFilter) = container.interceptManager.updateFilter(f)
    fun resolveIntercept(id: String, action: InterceptAction, headers: String, body: String) {
        container.interceptManager.resolve(id, action, headers, body)
        viewModelScope.launch {
            repository.logAudit("INFO", "INTERCEPT", "Message ${action.name}")
        }
    }
    fun forwardAllIntercepted() = container.interceptManager.forwardAll()
    fun dropAllIntercepted() = container.interceptManager.dropAll()

    // --- History ---
    fun deleteHistoryItem(id: Long) = viewModelScope.launch { repository.deleteHistory(id) }
    fun clearHistory() = viewModelScope.launch {
        repository.clearHistory()
        showToast("History cleared")
    }

    fun runPassiveScanAll() = viewModelScope.launch(Dispatchers.IO) {
        val items = repository.allHistorySnapshot()
        var total = 0
        items.forEach { h ->
            val found = PassiveAnalyzer.analyze(h)
            repository.replaceFindingsForHistory(h.id, found)
            total += found.size
        }
        showToast("Passive scan complete: $total findings across ${items.size} entries")
    }

    fun clearFindings() = viewModelScope.launch { repository.clearFindings() }
    fun clearWsFrames() = container.proxyServer.clearWsFrames()

    // --- Repeater (immutable copy from history) ---
    fun selectRepeaterTab(index: Int) {
        if (index in _repeaterTabs.value.indices) _activeRepeaterIndex.value = index
    }

    fun addRepeaterTab(tab: RepeaterTab? = null) {
        val list = _repeaterTabs.value
        val newTab = tab ?: RepeaterTab(title = "Tab ${list.size + 1}")
        _repeaterTabs.value = list + newTab
        _activeRepeaterIndex.value = list.size
    }

    fun closeRepeaterTab(index: Int) {
        val list = _repeaterTabs.value
        if (list.size <= 1) return
        val updated = list.filterIndexed { i, _ -> i != index }
        _repeaterTabs.value = updated
        _activeRepeaterIndex.value = _activeRepeaterIndex.value.coerceIn(0, updated.lastIndex)
    }

    fun updateActiveRepeaterTab(transform: (RepeaterTab) -> RepeaterTab) {
        val idx = _activeRepeaterIndex.value
        _repeaterTabs.value = _repeaterTabs.value.mapIndexed { i, t -> if (i == idx) transform(t) else t }
    }

    fun sendToRepeater(item: HttpHistoryEntity) {
        val copyTab = RepeaterTab(
            title = "${item.method} ${item.path.take(12)}",
            method = item.method,
            url = item.url,
            headersText = item.requestHeaders,
            bodyText = item.requestBody,
            sourceHistoryId = item.id
        )
        addRepeaterTab(copyTab)
        _currentNav.value = MainNavDestination.REPEATER
        showToast("Copied to new Repeater tab")
    }

    fun applySessionToActiveTab(preset: SessionPresetEntity) {
        updateActiveRepeaterTab { tab ->
            val merged = buildString {
                if (tab.headersText.isNotBlank()) appendLine(tab.headersText.trimEnd())
                if (preset.headersText.isNotBlank()) appendLine(preset.headersText.trimEnd())
                if (preset.cookiesText.isNotBlank()) append("Cookie: ${preset.cookiesText.trim()}")
            }.trim()
            tab.copy(headersText = merged)
        }
        showToast("Applied session '${preset.name}'")
    }

    fun sendActiveRepeaterRequest() {
        val idx = _activeRepeaterIndex.value
        val tab = _repeaterTabs.value.getOrNull(idx) ?: return
        _repeaterTabs.value = _repeaterTabs.value.mapIndexed { i, t ->
            if (i == idx) t.copy(isSending = true, errorMessage = null, scopeBlocked = false) else t
        }
        viewModelScope.launch {
            val result = container.replayEngine.send(
                method = tab.method,
                rawUrl = tab.url,
                headersText = tab.headersText,
                bodyText = tab.bodyText,
                source = "REPEATER",
                recordHistory = true
            )
            _repeaterTabs.value = _repeaterTabs.value.mapIndexed { i, t ->
                if (i == idx) {
                    if (result.success) {
                        t.copy(
                            isSending = false,
                            responseStatus = result.statusCode,
                            responseReason = result.reasonPhrase,
                            responseHeadersText = result.headersText,
                            responseBodyText = result.bodyText,
                            responseTimeMs = result.durationMs,
                            responseSizeBytes = result.sizeBytes,
                            errorMessage = null,
                            scopeBlocked = false
                        )
                    } else {
                        t.copy(
                            isSending = false,
                            errorMessage = result.errorMessage,
                            scopeBlocked = result.scopeBlocked
                        )
                    }
                } else t
            }
        }
    }

    fun importOpenApiSpec(rawJson: String): Int {
        val endpoints: List<OpenApiEndpoint> = OpenApiParser.parse(rawJson)
        if (endpoints.isEmpty()) return 0
        endpoints.take(25).forEach { ep ->
            addRepeaterTab(
                RepeaterTab(
                    title = ep.name.ifBlank { ep.method },
                    method = ep.method,
                    url = ep.url,
                    headersText = ep.headersText,
                    bodyText = ep.bodyText
                )
            )
        }
        showToast("Imported ${endpoints.size.coerceAtMost(25)} endpoints into Repeater")
        return endpoints.size
    }

    // --- Comparer & Intruder handoffs ---
    fun sendToComparer(text: String, toRight: Boolean = false) {
        if (toRight) _comparerRight.value = text else _comparerLeft.value = text
        openTool(ToolScreen.COMPARER)
    }

    fun updateComparerTexts(left: String, right: String) {
        _comparerLeft.value = left
        _comparerRight.value = right
    }

    fun sendToIntruder(item: HttpHistoryEntity) {
        _intruderMethod.value = item.method
        _intruderUrl.value = item.url
        _intruderHeaders.value = item.requestHeaders
        _intruderBody.value = item.requestBody
        openTool(ToolScreen.INTRUDER)
    }

    fun updateIntruderTemplate(method: String, url: String, headers: String, body: String) {
        _intruderMethod.value = method
        _intruderUrl.value = url
        _intruderHeaders.value = headers
        _intruderBody.value = body
    }

    fun startIntruder(
        mode: IntruderMode,
        payloadLists: List<List<String>>,
        concurrency: Int,
        rateDelayMs: Long
    ) {
        container.intruderEngine.start(
            method = _intruderMethod.value,
            urlTemplate = _intruderUrl.value,
            headersTemplate = _intruderHeaders.value,
            bodyTemplate = _intruderBody.value,
            mode = mode,
            payloadLists = payloadLists,
            concurrency = concurrency,
            rateLimitDelayMs = rateDelayMs
        )
    }

    fun stopIntruder() = container.intruderEngine.stop()
    fun clearIntruder() = container.intruderEngine.clearResults()
    fun exportIntruderCsv(): String = container.intruderEngine.exportCsv()

    // --- Scope ---
    fun evaluateScope(url: String): ScopeEvaluation = ScopeEngine.evaluate(url, scopeRuleModels.value)

    fun addScopeRule(pattern: String, isInclude: Boolean, note: String = "") {
        if (pattern.isBlank()) return
        viewModelScope.launch {
            repository.addScopeRule(pattern, isInclude, note)
            repository.logAudit("INFO", "SCOPE", "${if (isInclude) "Included" else "Excluded"}: $pattern")
            showToast("Scope rule added")
        }
    }

    fun toggleScopeRule(rule: ScopeRuleEntity) = viewModelScope.launch {
        repository.updateScopeRule(rule.copy(enabled = !rule.enabled))
    }

    fun deleteScopeRule(id: Long) = viewModelScope.launch { repository.deleteScopeRule(id) }
    fun clearAuditLogs() = viewModelScope.launch { repository.clearAuditLogs() }

    // --- Match & Replace ---
    fun addMatchReplaceRule(rule: MatchReplaceRuleEntity) = viewModelScope.launch {
        repository.addMatchReplaceRule(rule)
        showToast("Rule saved")
    }

    fun toggleMatchReplaceRule(rule: MatchReplaceRuleEntity) = viewModelScope.launch {
        repository.updateMatchReplaceRule(rule.copy(enabled = !rule.enabled))
    }

    fun moveMatchReplaceRule(rule: MatchReplaceRuleEntity, delta: Int) = viewModelScope.launch {
        repository.updateMatchReplaceRule(rule.copy(priority = (rule.priority + delta).coerceAtLeast(0)))
    }

    fun deleteMatchReplaceRule(id: Long) = viewModelScope.launch { repository.deleteMatchReplaceRule(id) }

    fun previewMatchReplace(pattern: String, replacement: String, isRegex: Boolean, sample: String): String {
        val m = MatchReplaceRuleModel(name = "Preview", target = MatchReplaceTarget.REQUEST_BODY, pattern = pattern, replacement = replacement, isRegex = isRegex)
        return container.matchReplaceEngine.previewSingle(m, sample)
    }

    // --- Cookies & Sessions ---
    fun upsertCookie(cookie: CookieEntryEntity) = viewModelScope.launch {
        repository.upsertCookie(cookie)
        showToast("Cookie saved")
    }

    fun deleteCookie(id: Long) = viewModelScope.launch { repository.deleteCookie(id) }

    fun addSessionPreset(name: String, headersText: String, cookiesText: String, desc: String = "") = viewModelScope.launch {
        if (name.isBlank()) return@launch
        repository.addSessionPreset(name, headersText, cookiesText, desc)
        showToast("Session preset saved")
    }

    fun deleteSessionPreset(id: Long) = viewModelScope.launch { repository.deleteSessionPreset(id) }

    // --- Projects ---
    fun createProject(name: String, desc: String = "") = viewModelScope.launch {
        if (name.isBlank()) return@launch
        repository.createProject(name, desc)
        showToast("Switched to project '$name'")
    }

    fun switchProject(id: Long) {
        repository.switchProject(id)
        showToast("Project switched")
    }

    fun deleteProject(id: Long) = viewModelScope.launch {
        repository.deleteProject(id)
    }

    // --- Plugins ---
    fun togglePlugin(id: String, enabled: Boolean) = container.pluginManager.setEnabled(id, enabled)
    fun clearPluginLogs() = container.pluginManager.clearLogs()

    // --- Export / Import & Report ---
    suspend fun exportProjectJson(): String = withContext(Dispatchers.IO) {
        repository.exportProjectJson().also { _lastExportResult.value = it }
    }

    suspend fun exportRulesJson(): String = withContext(Dispatchers.IO) {
        repository.exportRulesJson().also { _lastExportResult.value = it }
    }

    fun importProjectJson(rawJson: String) = viewModelScope.launch {
        try {
            val summary = repository.importProjectJson(rawJson)
            showToast(summary)
        } catch (e: Exception) {
            showToast("Import error: ${e.message}")
        }
    }

    fun importRulesJson(rawJson: String) = viewModelScope.launch {
        try {
            val count = repository.importRulesJson(rawJson)
            showToast("Imported $count Match & Replace rules")
        } catch (e: Exception) {
            showToast("Rule import error: ${e.message}")
        }
    }

    fun generateMarkdownReport(selectedFindingIds: Set<Long>, selectedHistoryIds: Set<Long>) {
        val activeProj = projects.value.firstOrNull { it.id == activeProjectId.value }?.name ?: "Default Lab"
        val scopePatterns = scopeRules.value.filter { it.enabled && it.isInclude }.map { it.pattern }
        val fItems = findings.value.filter { selectedFindingIds.isEmpty() || it.id in selectedFindingIds }.map {
            ReportFindingItem(it.severity, it.category, it.title, it.host, it.url, it.evidence, it.recommendation)
        }
        val hItems = history.value.filter { it.id in selectedHistoryIds }.map {
            ReportHistoryItem(it.method, it.url, it.statusCode, it.durationMs, it.requestHeaders, it.responseHeaders)
        }
        _generatedReport.value = ReportGenerator.generateMarkdown(activeProj, scopePatterns, fItems, hItems)
    }
}
