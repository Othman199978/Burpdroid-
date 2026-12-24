package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BurpDroidApplication
import com.example.common.CaptureFilterConfig
import com.example.common.InterceptAction
import com.example.common.InterceptFilter
import com.example.common.IntruderMode
import com.example.common.MatchReplaceRuleModel
import com.example.common.MatchReplaceTarget
import com.example.common.OpenApiEndpoint
import com.example.common.OpenApiParser
import com.example.common.ProxyConfig
import com.example.common.RepeaterHistoryEntry
import com.example.common.RepeaterTab
import com.example.common.ReportFindingItem
import com.example.common.ReportGenerator
import com.example.common.ReportHistoryItem
import com.example.common.ResourceCategory
import com.example.common.ScopeEngine
import com.example.common.ScopeEvaluation
import com.example.common.SiteMapNode
import com.example.common.SiteMapPathItem
import com.example.data.CookieEntryEntity
import com.example.data.HttpHistoryEntity
import com.example.data.MatchReplaceRuleEntity
import com.example.data.NoteEntity
import com.example.data.ScopeRuleEntity
import com.example.data.SessionPresetEntity
import com.example.engine.AppSecurityInspector
import com.example.engine.AppTrustAssessment
import com.example.engine.CaHealthReport
import com.example.engine.ConformanceCheckType
import com.example.engine.ConformanceEngine
import com.example.engine.ConformanceRunOptions
import com.example.engine.InstalledAppEntry
import com.example.engine.LeafVerificationResult
import com.example.engine.MagiskRootManager
import com.example.engine.NetworkRestoreReport
import com.example.engine.PassiveAnalyzer
import com.example.engine.PayloadProcessingRule
import com.example.engine.QuettaExtensionArtifact
import com.example.engine.QuettaExtensionGenerator
import com.example.engine.WebViewJsScriptExecutor
import com.example.service.BurpDroidVpnService
import com.example.service.ProxyForegroundService
import com.example.ui.i18n.AppStrings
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
    APP_INTERCEPTION,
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
    PLUGINS,
    LOGGER,
    GLOBAL_SEARCH,
    NOTES,
    API_WORKSPACE,
    SESSION_INSPECTOR,
    WORKFLOWS,
    NETWORK_DIAGNOSTICS,
    CONFORMANCE,
    COLLABORATOR
}

data class NavEntry(
    val nav: MainNavDestination,
    val tool: ToolScreen = ToolScreen.HUB
)

data class HistoryFilterState(
    val search: String = "",
    val inScopeOnly: Boolean = false,
    val selectedMethod: String = "ALL",
    val selectedStatusClass: String = "ALL", // ALL, 2xx, 3xx, 4xx, 5xx
    val selectedCategory: ResourceCategory? = null,
    val mimeFilter: String = "",
    val hideStatic: Boolean = false,
    val showAllUnfiltered: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as BurpDroidApplication
    val container = app.container
    val repository = container.repository

    val projects = repository.projects.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val activeProjectId = repository.activeProjectId
    val proxyConfig = repository.proxyConfig
    val autoAnalyze = repository.autoAnalyze
    val languageCode = container.preferences.languageCode
    val darkAppTheme = container.preferences.darkAppTheme
    val syntaxLightTheme = container.preferences.syntaxLightTheme
    val selectedInterceptPackages = container.preferences.selectedInterceptPackages
    val captureFilterConfig = container.preferences.captureFilterConfig
    val showAllCaptures = container.preferences.showAllCaptures
    val vpnCaptureAllApps = container.preferences.vpnCaptureAllApps
    val vpnDnsResolver = container.preferences.vpnDnsResolver
    val vpnStrictQuicDropRoute = container.preferences.vpnStrictQuicDropRoute
    val diagnosticsSnapshot = container.diagnosticsBus.snapshot

    val history = repository.history.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val scopeRules = repository.scopeRules.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val scopeRuleModels = repository.scopeRuleModels.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val matchReplaceRules = repository.matchReplaceRules.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val findings = repository.findings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val sessionPresets = repository.sessionPresets.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val cookies = repository.cookies.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val auditLogs = repository.auditLogs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val notes = repository.notes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val observations = repository.observations.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _conformanceRunning = MutableStateFlow(false)
    val conformanceRunning: StateFlow<Boolean> = _conformanceRunning.asStateFlow()
    private val _conformanceStatus = MutableStateFlow<String?>(null)
    val conformanceStatus: StateFlow<String?> = _conformanceStatus.asStateFlow()

    val collaboratorRunning = container.collaboratorServer.isRunning
    val collaboratorPort = container.collaboratorServer.boundPort
    val collaboratorLanIp = container.collaboratorServer.lanIp
    val collaboratorTokens = container.collaboratorServer.tokens
    val collaboratorInteractions = container.collaboratorServer.interactions
    val collaboratorUnknownLogs = container.collaboratorServer.unknownPathLogs
    val collaboratorLastError = container.collaboratorServer.lastError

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
    val matchReplaceHitCounts = container.matchReplaceEngine.hitCounts
    val plugins = container.pluginManager.plugins
    val pluginLogs = container.pluginManager.logs

    val intruderRunning = container.intruderEngine.isRunning
    val intruderProgress = container.intruderEngine.progress
    val intruderTotal = container.intruderEngine.totalRequests
    val intruderResults = container.intruderEngine.results
    val intruderStatus = container.intruderEngine.statusMessage
    val intruderScopeBlocked = container.intruderEngine.scopeBlocked
    val intruderCanResume = container.intruderEngine.canResume

    val siteMap: StateFlow<List<SiteMapNode>> = history.map { list ->
        list.groupBy { "${it.scheme}://${it.host}" }
            .map { (_, entries) ->
                val sample = entries.first()
                val pathItems = entries.groupBy { it.path.ifBlank { "/" } }
                    .map { (path, group) ->
                        SiteMapPathItem(
                            path = path,
                            methods = group.map { it.method }.toSet(),
                            count = group.size,
                            lastStatus = group.maxByOrNull { it.timestamp }?.statusCode ?: 0,
                            contentTypes = group.map { it.contentType.substringBefore(';').trim() }.filter { it.isNotBlank() }.toSet(),
                            lastObserved = group.maxOfOrNull { it.timestamp } ?: 0L,
                            sourceApps = group.map { it.sourceApp.ifBlank { it.source } }.filter { it.isNotBlank() }.toSet()
                        )
                    }
                    .sortedBy { it.path }
                SiteMapNode(host = sample.host, scheme = sample.scheme, paths = pathItems)
            }
            .sortedBy { it.host }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Proper full navigation back stack (Issue 6)
    private val _backStack = MutableStateFlow(listOf(NavEntry(MainNavDestination.DASHBOARD, ToolScreen.HUB)))
    val backStack: StateFlow<List<NavEntry>> = _backStack.asStateFlow()

    val currentNav: StateFlow<MainNavDestination> = _backStack.map { it.last().nav }
        .stateIn(viewModelScope, SharingStarted.Eagerly, MainNavDestination.DASHBOARD)

    val currentTool: StateFlow<ToolScreen> = _backStack.map { it.last().tool }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ToolScreen.HUB)

    // Preserved Traffic tab, filter & selected history ID across screen switches (Issue 6)
    private val _trafficTabIndex = MutableStateFlow(0)
    val trafficTabIndex: StateFlow<Int> = _trafficTabIndex.asStateFlow()

    private val _selectedHistoryId = MutableStateFlow<Long?>(null)
    val selectedHistoryId: StateFlow<Long?> = _selectedHistoryId.asStateFlow()

    private val _historyFilter = MutableStateFlow(
        HistoryFilterState(hideStatic = container.preferences.historyHideStatic.value)
    )
    val historyFilter: StateFlow<HistoryFilterState> = _historyFilter.asStateFlow()

    // Preserved scroll positions keyed by screen name (firstVisibleItemIndex to firstVisibleItemScrollOffset)
    private val scrollPositions = mutableMapOf<String, Pair<Int, Int>>()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _isRestoringNetwork = MutableStateFlow(false)
    val isRestoringNetwork: StateFlow<Boolean> = _isRestoringNetwork.asStateFlow()

    private val _lastRestoreReport = MutableStateFlow<NetworkRestoreReport?>(null)
    val lastRestoreReport: StateFlow<NetworkRestoreReport?> = _lastRestoreReport.asStateFlow()

    // Repeater multi-tab state (immutable copies from history)
    private val _repeaterTabs = MutableStateFlow(listOf(RepeaterTab(title = "Tab 1")))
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
    private val _caHealth = MutableStateFlow<CaHealthReport?>(null)
    val caHealth: StateFlow<CaHealthReport?> = _caHealth.asStateFlow()
    private val _lastLeafVerification = MutableStateFlow<LeafVerificationResult?>(null)
    val lastLeafVerification: StateFlow<LeafVerificationResult?> = _lastLeafVerification.asStateFlow()

    private val _lastExportResult = MutableStateFlow("")
    val lastExportResult: StateFlow<String> = _lastExportResult.asStateFlow()

    private val _generatedReport = MutableStateFlow("")
    val generatedReport: StateFlow<String> = _generatedReport.asStateFlow()
    private val _generatedReportFormat = MutableStateFlow("MD")
    val generatedReportFormat: StateFlow<String> = _generatedReportFormat.asStateFlow()

    private val _extensionArtifact = MutableStateFlow<QuettaExtensionArtifact?>(null)
    val extensionArtifact: StateFlow<QuettaExtensionArtifact?> = _extensionArtifact.asStateFlow()

    private val _launchableApps = MutableStateFlow<List<InstalledAppEntry>>(emptyList())
    val launchableApps: StateFlow<List<InstalledAppEntry>> = _launchableApps.asStateFlow()

    private val _appTrustAssessments = MutableStateFlow<Map<String, AppTrustAssessment>>(emptyMap())
    val appTrustAssessments: StateFlow<Map<String, AppTrustAssessment>> = _appTrustAssessments.asStateFlow()

    private fun s(): AppStrings = AppStrings.forCode(languageCode.value)

    init {
        refreshCaInfo()
        // Collect Send-to-Repeater handoffs from InterceptManager
        viewModelScope.launch {
            container.interceptManager.repeaterHandoffs.collect { handoff ->
                val pathPart = handoff.url.substringAfter("://", handoff.url).substringAfter("/", "/").take(14)
                addRepeaterTab(
                    RepeaterTab(
                        title = "${handoff.method} $pathPart",
                        method = handoff.method,
                        url = handoff.url,
                        headersText = handoff.headersText,
                        bodyText = handoff.bodyText
                    )
                )
                navigateTo(MainNavDestination.REPEATER)
                showToast(s().toastCopiedToRepeater)
            }
        }
    }

    // --- Navigation Back Stack ---
    fun navigateTo(dest: MainNavDestination) {
        val current = _backStack.value
        val target = NavEntry(dest, if (dest == MainNavDestination.TOOLS) ToolScreen.HUB else ToolScreen.HUB)
        if (current.last() == target) return
        _backStack.value = (current + target).takeLast(30)
    }

    fun openTool(tool: ToolScreen) {
        val current = _backStack.value
        val target = NavEntry(MainNavDestination.TOOLS, tool)
        if (current.last() == target) return
        _backStack.value = (current + target).takeLast(30)
    }

    fun closeTool(): Boolean = popBack()

    fun popBack(): Boolean {
        val current = _backStack.value
        if (current.size <= 1) return false
        _backStack.value = current.dropLast(1)
        return true
    }

    fun canPopBack(): Boolean = _backStack.value.size > 1

    // --- Scroll & Filter State Preservation ---
    fun saveScrollPosition(key: String, index: Int, offset: Int) {
        scrollPositions[key] = index to offset
    }

    fun getScrollPosition(key: String): Pair<Int, Int> = scrollPositions[key] ?: (0 to 0)

    fun setTrafficTabIndex(index: Int) {
        _trafficTabIndex.value = index.coerceIn(0, 3)
    }

    fun setSelectedHistoryId(id: Long?) {
        _selectedHistoryId.value = id
    }

    fun updateHistoryFilter(transform: (HistoryFilterState) -> HistoryFilterState) {
        val next = transform(_historyFilter.value)
        _historyFilter.value = next
        container.preferences.setHistoryHideStatic(next.hideStatic)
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
        showToast(s().toastProxySaved)
    }

    fun setAutoAnalyze(enabled: Boolean) {
        container.preferences.setAutoAnalyze(enabled)
    }

    fun setLanguageCode(code: String) {
        container.preferences.setLanguageCode(code)
    }

    fun setDarkAppTheme(dark: Boolean) {
        container.preferences.setDarkAppTheme(dark)
    }

    fun setSyntaxLightTheme(light: Boolean) {
        container.preferences.setSyntaxLightTheme(light)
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
                showToast("burpdroid.crx (${artifact.crxBytes.size / 1024} KB)")
            } catch (e: Exception) {
                showToast(e.message ?: "Extension generation failed")
            }
        }
    }

    // --- Magisk Root & Per-App Interception ---
    fun detectRoot() {
        viewModelScope.launch { container.magiskRootManager.detectRoot() }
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
            val apps = container.magiskRootManager.listLaunchableApps(app)
            _launchableApps.value = apps
            val map = HashMap<String, AppTrustAssessment>(apps.size)
            apps.forEach { entry ->
                map[entry.packageName] = AppSecurityInspector.assess(app, entry.packageName)
            }
            _appTrustAssessments.value = map
            val conflict = BurpDroidVpnService.detectExternalVpnConflict(app)
            if (container.diagnosticsBus.snapshot.value.tunnelState != com.example.engine.TunnelState.ACTIVE) {
                container.diagnosticsBus.setVpnConflict(conflict != null, conflict.orEmpty())
            }
            container.diagnosticsBus.setPrivateDnsWarning(BurpDroidVpnService.isPrivateDnsActive(app))
        }
    }

    fun updateCaptureFilterConfig(config: CaptureFilterConfig) {
        container.preferences.updateCaptureFilterConfig(config)
    }

    fun resetCaptureFilterConfig() {
        container.preferences.resetCaptureFilterConfig()
        showToast(s().captureFilterResetDefaults)
    }

    fun setShowAllCaptures(showAll: Boolean) {
        container.preferences.setShowAllCaptures(showAll)
    }

    fun toggleHistoryStar(item: HttpHistoryEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.toggleHistoryStar(item)
        }
    }

    fun reclassifyExistingHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            val count = repository.reclassifyProjectHistory()
            showToast("${s().captureFilterReclassifyBtn}: $count")
        }
    }

    fun setVpnCaptureAllApps(enabled: Boolean) {
        container.preferences.setVpnCaptureAllApps(enabled)
    }

    fun setVpnDnsResolver(resolver: String) {
        container.preferences.setVpnDnsResolver(resolver)
    }

    fun setVpnStrictQuicDropRoute(enabled: Boolean) {
        container.preferences.setVpnStrictQuicDropRoute(enabled)
    }

    fun startOrRebuildVpn() {
        BurpDroidVpnService.startOrRebuild(app)
    }

    fun stopVpn() {
        BurpDroidVpnService.stop(app)
    }

    fun clearDiagnostics() {
        container.diagnosticsBus.clear()
    }

    fun toggleSelectedInterceptPackage(packageName: String, enabled: Boolean) {
        container.preferences.toggleSelectedInterceptPackage(packageName, enabled)
    }

    fun clearSelectedInterceptPackages() {
        container.preferences.setSelectedInterceptPackages(emptySet())
    }

    fun applySelectedAppRedirects(port: Int) {
        viewModelScope.launch {
            val apps = _launchableApps.value.ifEmpty {
                withContext(Dispatchers.IO) {
                    container.magiskRootManager.listLaunchableApps(app).also { _launchableApps.value = it }
                }
            }
            val selected = selectedInterceptPackages.value
            val res = container.magiskRootManager.applySelectedAppRedirects(apps, selected, port)
            showToast(
                if (res.exitCode == 0) "${selected.size} → BURPDROID_NAT :$port"
                else res.stderr.ifBlank { "iptables failed" }
            )
        }
    }

    fun emergencyRestoreNetwork() {
        if (_isRestoringNetwork.value) return
        _isRestoringNetwork.value = true
        viewModelScope.launch {
            try {
                container.interceptManager.setEnabled(false)
                container.interceptManager.forwardAll()
                val report = container.magiskRootManager.emergencyRestoreNetwork(includeTempCa = true)
                _lastRestoreReport.value = report
                repository.logAudit(
                    if (report.success) "INFO" else "WARN",
                    "NETWORK",
                    "Emergency restore: ${report.summary()}"
                )
                showToast(
                    if (report.success) s().toastNetworkRestored
                    else "${s().toastNetworkRestoreFailed}: ${report.errors.firstOrNull().orEmpty()}"
                )
            } finally {
                _isRestoringNetwork.value = false
            }
        }
    }

    fun applyRootSystemProxy(host: String, port: Int) {
        viewModelScope.launch {
            val res = container.magiskRootManager.applySystemProxy(host, port)
            showToast(if (res.exitCode == 0) "$host:$port" else res.stderr)
        }
    }

    fun clearRootSystemProxy() {
        viewModelScope.launch {
            val res = container.magiskRootManager.clearSystemProxy()
            showToast(if (res.exitCode == 0) s().toastNetworkRestored else res.stderr)
        }
    }

    fun enableAppRedirect(entry: InstalledAppEntry, port: Int) {
        viewModelScope.launch {
            val res = container.magiskRootManager.enableAppRedirect(entry.uid, entry.packageName, entry.label, port)
            if (res.exitCode == 0) container.preferences.toggleSelectedInterceptPackage(entry.packageName, true)
            showToast(if (res.exitCode == 0) "${entry.label} → :$port" else res.stderr)
        }
    }

    fun disableAppRedirect(uid: Int) {
        viewModelScope.launch {
            val existing = redirectedApps.value.firstOrNull { it.uid == uid }
            container.magiskRootManager.disableAppRedirect(uid)
            if (existing != null) container.preferences.toggleSelectedInterceptPackage(existing.packageName, false)
            showToast(s().toastNetworkRestored)
        }
    }

    fun clearAllAppRedirects() {
        viewModelScope.launch {
            val res = container.magiskRootManager.clearAllAppRedirects()
            showToast(if (res.exitCode == 0) s().toastNetworkRestored else res.stderr)
        }
    }

    fun installTempSystemCa() {
        viewModelScope.launch(Dispatchers.IO) {
            container.certificateAuthority.ensureInitialized()
            val cert = container.certificateAuthority.caCertificate ?: run {
                showToast("CA unavailable")
                return@launch
            }
            val pem = container.certificateAuthority.exportCaPem()
            val res = container.magiskRootManager.installSystemCaTemp(pem, cert)
            showToast(if (res.exitCode == 0) s().rootMountedLabel else res.stderr)
        }
    }

    fun removeTempSystemCa() {
        viewModelScope.launch {
            container.magiskRootManager.removeSystemCaTemp()
            showToast(s().rootNotMountedLabel)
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

    fun restoreAllRootChanges() = emergencyRestoreNetwork()

    fun clearRootLogs() = container.magiskRootManager.clearLogs()

    fun refreshCaInfo() {
        viewModelScope.launch(Dispatchers.IO) {
            container.certificateAuthority.ensureInitialized()
            _caFingerprint.value = container.certificateAuthority.fingerprintSha256
            _caSubject.value = container.certificateAuthority.subjectDn
            _caHealth.value = container.certificateAuthority.inspectHealth()
        }
    }

    fun verifyLeafHost(host: String) {
        if (host.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val res = container.certificateAuthority.verifyLeafForHost(host.trim())
            _lastLeafVerification.value = res
            _caHealth.value = container.certificateAuthority.inspectHealth()
        }
    }

    fun regenerateCa() {
        viewModelScope.launch(Dispatchers.IO) {
            container.certificateAuthority.regenerateCa()
            _caFingerprint.value = container.certificateAuthority.fingerprintSha256
            _caSubject.value = container.certificateAuthority.subjectDn
            _caHealth.value = container.certificateAuthority.inspectHealth()
            _lastLeafVerification.value = null
            repository.logAudit("INFO", "PROXY", "Local Root CA regenerated")
            showToast(s().toastCaRegenerated)
        }
    }

    suspend fun getCaPem(): String = withContext(Dispatchers.IO) {
        container.certificateAuthority.exportCaPem()
    }

    // --- Intercept ---
    fun setInterceptEnabled(enabled: Boolean) {
        container.interceptManager.setEnabled(enabled)
        showToast(if (enabled) s().toastInterceptEnabled else s().toastInterceptDisabled)
    }

    fun updateInterceptFilter(f: InterceptFilter) = container.interceptManager.updateFilter(f)

    fun resolveIntercept(
        id: String,
        action: InterceptAction,
        headers: String,
        body: String,
        method: String? = null,
        url: String? = null,
        sendToRepeater: Boolean = false
    ) {
        container.interceptManager.resolve(
            id = id,
            action = action,
            editedHeaders = headers,
            editedBody = body,
            editedMethod = method,
            editedUrl = url,
            sendToRepeater = sendToRepeater
        )
        viewModelScope.launch {
            repository.logAudit("INFO", "INTERCEPT", "Message ${action.name}")
        }
    }

    fun copyInterceptToRepeater(
        id: String,
        headers: String,
        body: String,
        method: String?,
        url: String?
    ) {
        container.interceptManager.copyToRepeater(id, headers, body, method, url)
    }

    fun forwardAllIntercepted() = container.interceptManager.forwardAll()
    fun dropAllIntercepted() = container.interceptManager.dropAll()

    // --- History ---
    fun deleteHistoryItem(id: Long) = viewModelScope.launch { repository.deleteHistory(id) }
    fun clearHistory() = viewModelScope.launch {
        repository.clearHistory()
        _selectedHistoryId.value = null
        showToast(s().toastHistoryCleared)
    }

    fun runPassiveScanAll() = viewModelScope.launch(Dispatchers.IO) {
        val items = repository.allHistorySnapshot()
        var total = 0
        items.forEach { h ->
            val found = PassiveAnalyzer.analyze(h)
            repository.replaceFindingsForHistory(h.id, found)
            total += found.size
        }
        showToast("${s().findingsLabel}: $total / ${items.size}")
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

    fun duplicateRepeaterTab(index: Int) {
        val src = _repeaterTabs.value.getOrNull(index) ?: return
        addRepeaterTab(
            src.copy(
                id = java.util.UUID.randomUUID().toString(),
                title = "${src.title} copy",
                isSending = false,
                errorMessage = null,
                scopeBlocked = false
            )
        )
    }

    fun toggleRepeaterFollowRedirects() {
        updateActiveRepeaterTab { it.copy(followRedirects = !it.followRedirects) }
    }

    fun restoreRepeaterHistoryEntry(entry: RepeaterHistoryEntry) {
        updateActiveRepeaterTab {
            it.copy(
                method = entry.method,
                url = entry.url,
                headersText = entry.headersText,
                bodyText = entry.bodyText
            )
        }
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
        navigateTo(MainNavDestination.REPEATER)
        showToast(s().toastCopiedToRepeater)
    }

    fun sendRawToRepeater(method: String, url: String, headers: String, body: String) {
        val pathPart = url.substringAfter("://", url).substringAfter("/", "/").take(12)
        addRepeaterTab(
            RepeaterTab(
                title = "${method.uppercase()} $pathPart",
                method = method.uppercase(),
                url = url,
                headersText = headers,
                bodyText = body
            )
        )
        navigateTo(MainNavDestination.REPEATER)
        showToast(s().toastCopiedToRepeater)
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
        showToast(preset.name)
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
                recordHistory = true,
                followRedirects = tab.followRedirects
            )
            val entry = RepeaterHistoryEntry(
                method = tab.method,
                url = tab.url,
                headersText = tab.headersText,
                bodyText = tab.bodyText,
                statusCode = if (result.success) result.statusCode else null,
                durationMs = result.durationMs,
                sizeBytes = result.sizeBytes
            )
            _repeaterTabs.value = _repeaterTabs.value.mapIndexed { i, t ->
                if (i == idx) {
                    val updatedHist = (listOf(entry) + t.requestHistory).take(20)
                    if (result.success) {
                        t.copy(
                            isSending = false,
                            responseStatus = result.statusCode,
                            responseReason = result.reasonPhrase,
                            responseHeadersText = result.headersText,
                            responseBodyText = result.bodyText,
                            responseTimeMs = result.durationMs,
                            responseSizeBytes = result.sizeBytes,
                            responseProtocol = result.protocol,
                            errorMessage = null,
                            scopeBlocked = false,
                            requestHistory = updatedHist
                        )
                    } else {
                        t.copy(
                            isSending = false,
                            errorMessage = result.errorMessage,
                            scopeBlocked = result.scopeBlocked,
                            requestHistory = updatedHist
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
        showToast("${endpoints.size.coerceAtMost(25)} endpoints")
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
        rateDelayMs: Long,
        processingRule: PayloadProcessingRule = PayloadProcessingRule()
    ) {
        container.intruderEngine.start(
            method = _intruderMethod.value,
            urlTemplate = _intruderUrl.value,
            headersTemplate = _intruderHeaders.value,
            bodyTemplate = _intruderBody.value,
            mode = mode,
            payloadLists = payloadLists,
            concurrency = concurrency,
            rateLimitDelayMs = rateDelayMs,
            processingRule = processingRule
        )
    }

    fun sendRawToIntruder(method: String, url: String, headers: String, body: String) {
        _intruderMethod.value = method
        _intruderUrl.value = url
        _intruderHeaders.value = headers
        _intruderBody.value = body
        openTool(ToolScreen.INTRUDER)
    }

    fun stopIntruder() = container.intruderEngine.stop()
    fun resumeIntruder() = container.intruderEngine.resumeLastRun()
    fun clearIntruder() = container.intruderEngine.clearResults()
    fun exportIntruderCsv(): String = container.intruderEngine.exportCsv()
    fun exportIntruderJson(): String = container.intruderEngine.exportJson()

    // --- Scope ---
    fun evaluateScope(url: String): ScopeEvaluation = ScopeEngine.evaluate(url, scopeRuleModels.value)

    fun addScopeRule(pattern: String, isInclude: Boolean, note: String = "") {
        if (pattern.isBlank()) return
        viewModelScope.launch {
            repository.addScopeRule(pattern, isInclude, note)
            repository.logAudit("INFO", "SCOPE", "${if (isInclude) "Included" else "Excluded"}: $pattern")
            showToast(s().toastScopeRuleAdded)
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
        showToast(s().toastRuleSaved)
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
        showToast(s().toastCookieSaved)
    }

    fun deleteCookie(id: Long) = viewModelScope.launch { repository.deleteCookie(id) }

    fun addSessionPreset(name: String, headersText: String, cookiesText: String, desc: String = "") = viewModelScope.launch {
        if (name.isBlank()) return@launch
        repository.addSessionPreset(name, headersText, cookiesText, desc)
        showToast(s().toastSessionSaved)
    }

    fun deleteSessionPreset(id: Long) = viewModelScope.launch { repository.deleteSessionPreset(id) }

    // --- Projects ---
    fun createProject(name: String, desc: String = "") = viewModelScope.launch {
        if (name.isBlank()) return@launch
        repository.createProject(name, desc)
        showToast(s().toastProjectSwitched)
    }

    fun switchProject(id: Long) {
        repository.switchProject(id)
        showToast(s().toastProjectSwitched)
    }

    fun renameProject(id: Long, newName: String, newDesc: String = "") = viewModelScope.launch {
        repository.renameProject(id, newName, newDesc)
        showToast(s().save)
    }

    fun deleteProject(id: Long) = viewModelScope.launch { repository.deleteProject(id) }

    // --- Notes & Evidence ---
    fun addNote(title: String, contentMarkdown: String, tags: String, historyId: Long? = null, attachmentUri: String = "") = viewModelScope.launch {
        if (title.isBlank()) return@launch
        repository.addNote(
            NoteEntity(
                title = title.trim(),
                contentMarkdown = contentMarkdown,
                tags = tags.trim(),
                historyId = historyId,
                attachmentUri = attachmentUri
            )
        )
        showToast(s().save)
    }

    fun updateNote(note: NoteEntity) = viewModelScope.launch {
        repository.updateNote(note)
        showToast(s().save)
    }

    fun deleteNote(id: Long) = viewModelScope.launch {
        repository.deleteNote(id)
    }

    // --- Plugins ---
    fun togglePlugin(id: String, enabled: Boolean) = container.pluginManager.setEnabled(id, enabled)
    fun clearPluginLogs() = container.pluginManager.clearLogs()
    fun importJsPlugin(manifestJson: String, scriptSource: String): String {
        val result = container.pluginManager.registerJsPluginFromManifest(
            manifestJson = manifestJson,
            scriptSource = scriptSource,
            executor = WebViewJsScriptExecutor(app),
            enabled = false
        )
        return if (result.error != null) {
            result.error
        } else {
            val warns = if (result.warnings.isNotEmpty()) " (${result.warnings.size} warning(s))" else ""
            "Loaded ${result.manifest?.name}$warns"
        }.also { showToast(it) }
    }

    // --- Conformance Engine (Room v5) ---
    fun runConformanceChecks(
        url: String,
        checks: Set<ConformanceCheckType>,
        includeRateLimit: Boolean,
        userConfirmed: Boolean
    ) {
        if (_conformanceRunning.value) return
        _conformanceRunning.value = true
        _conformanceStatus.value = null
        viewModelScope.launch {
            try {
                val res = container.conformanceEngine.run(
                    rawUrl = url,
                    scopeRules = repository.currentScopeModels(),
                    options = ConformanceRunOptions(
                        userConfirmed = userConfirmed,
                        enabledChecks = checks,
                        includeRateLimitCheck = includeRateLimit
                    )
                )
                if (res.refused) {
                    _conformanceStatus.value = res.refusalReason ?: "Refused"
                } else {
                    repository.addObservations(res.observations)
                    _conformanceStatus.value = "Completed (${res.requestsSent} request(s), ${res.observations.size} observation(s))."
                }
            } finally {
                _conformanceRunning.value = false
            }
        }
    }

    fun deleteObservation(id: Long) = viewModelScope.launch { repository.deleteObservation(id) }
    fun clearObservations() = viewModelScope.launch { repository.clearObservations() }
    fun exportObservationsJson(): String = ConformanceEngine.exportJson(observations.value)

    // --- Local Collaborator ---
    fun startCollaborator(port: Int = 0, listenOnLan: Boolean = false) {
        container.collaboratorServer.start(port = port, listenOnLan = listenOnLan)
    }

    fun stopCollaborator() = container.collaboratorServer.stop()
    fun generateCollaboratorToken() = container.collaboratorServer.generateToken()
    fun collaboratorCallbackUrl(token: String, useLanIp: Boolean): String =
        container.collaboratorServer.callbackUrlFor(token, useLanIp = useLanIp)
    fun clearCollaboratorLogs() = container.collaboratorServer.clearLogs()
    fun exportCollaboratorJson(): String = container.collaboratorServer.exportJson()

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
            showToast(e.message ?: "Import error")
        }
    }

    fun importRulesJson(rawJson: String) = viewModelScope.launch {
        try {
            val count = repository.importRulesJson(rawJson)
            showToast("+$count rules")
        } catch (e: Exception) {
            showToast(e.message ?: "Rule import error")
        }
    }

    fun generateMarkdownReport(selectedFindingIds: Set<Long>, selectedHistoryIds: Set<Long>) {
        generateReport("MD", selectedFindingIds, selectedHistoryIds)
    }

    fun generateReport(format: String, selectedFindingIds: Set<Long>, selectedHistoryIds: Set<Long>) {
        val activeProj = projects.value.firstOrNull { it.id == activeProjectId.value }?.name ?: "Default Lab"
        val scopePatterns = scopeRules.value.filter { it.enabled && it.isInclude }.map { it.pattern }
        val fItems = findings.value.filter { selectedFindingIds.isEmpty() || it.id in selectedFindingIds }.map {
            ReportFindingItem(
                severity = it.severity,
                category = it.category,
                title = it.title,
                host = it.host,
                url = it.url,
                evidence = it.evidence,
                recommendation = it.recommendation,
                confidence = it.confidence,
                owaspCategory = it.owaspCategory,
                cweId = it.cweId,
                explanation = it.explanation,
                reproductionSteps = it.reproductionSteps
            )
        }
        val hItems = history.value.filter { it.id in selectedHistoryIds }.map {
            ReportHistoryItem(it.method, it.url, it.statusCode, it.durationMs, it.requestHeaders, it.responseHeaders)
        }
        val fmt = format.uppercase()
        _generatedReportFormat.value = fmt
        _generatedReport.value = when (fmt) {
            "HTML" -> ReportGenerator.generateHtml(activeProj, scopePatterns, fItems, hItems)
            "JSON" -> ReportGenerator.generateJson(activeProj, scopePatterns, fItems, hItems)
            "CSV" -> ReportGenerator.generateCsv(fItems)
            else -> ReportGenerator.generateMarkdown(activeProj, scopePatterns, fItems, hItems)
        }
    }
}
