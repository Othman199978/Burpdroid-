package com.example.ui.i18n

import androidx.compose.runtime.staticCompositionLocalOf

interface AppStrings {
    val isRtl: Boolean
    val languageCode: String
    // Navigation
    val navDashboard: String
    val navTraffic: String
    val navRepeater: String
    val navTools: String
    val navScope: String
    // Common
    val back: String
    val close: String
    val save: String
    val cancel: String
    val clear: String
    val delete: String
    val add: String
    val start: String
    val stop: String
    val retry: String
    val copy: String
    val share: String
    val export: String
    val importAction: String
    val settings: String
    val active: String
    val standby: String
    val switchAction: String
    val create: String
    val search: String
    val all: String
    val apply: String
    val reset: String
    val refresh: String
    val open: String
    val enabled: String
    val disabled: String
    val emptyLabel: String
    val inScopeBadge: String
    val outOfScopeBadge: String
    val wrapLines: String
    val toggleSyntaxTheme: String
    val lineNumbers: String
    val languageLabel: String
    val languageSubtitle: String
    val english: String
    val arabic: String
    // Global Intercept & Emergency Restore
    val globalInterceptOn: String
    val globalInterceptOff: String
    val emergencyRestore: String
    val emergencyRestoreShort: String
    val emergencyRestoreConfirmTitle: String
    val emergencyRestoreConfirmBody: String
    val restoringNetwork: String
    // Dashboard
    val proxyActive: String
    val proxyStandby: String
    val scopeRulesSuffix: String
    val historyLabel: String
    val interceptedLabel: String
    val findingsLabel: String
    val inScopeHits: String
    val localRootCa: String
    val exportPem: String
    val regenerateCa: String
    val quickLaunch: String
    val scopeEmptyTitle: String
    val scopeEmptySubtitle: String
    val recentAuditTitle: String
    val noAuditEvents: String
    val connectionsSuffix: String
    val pausedSuffix: String
    val appRedirectBadge: String
    // Traffic
    val tabHistory: String
    val tabIntercept: String
    val tabSiteMap: String
    val tabWs: String
    val searchPlaceholder: String
    val inScopeChip: String
    val hideStaticChip: String
    val showAllChip: String
    val statusFilterLabel: String
    val categoryFilterLabel: String
    val mimeFilterPlaceholder: String
    val noHistoryTitle: String
    val noHistorySubtitle: String
    val historyCountShown: String
    val requestTab: String
    val responseTab: String
    val sendToRepeater: String
    val sendToIntruder: String
    val diffLeft: String
    val diffRight: String
    val sourceAppLabel: String
    val interceptOnTitle: String
    val interceptOffTitle: String
    val interceptDesc: String
    val interceptRequests: String
    val interceptResponses: String
    val forward: String
    val drop: String
    val forwardAll: String
    val dropAll: String
    val methodLabel: String
    val pathLabel: String
    val queryLabel: String
    val urlFilterRegex: String
    val methodFilterHint: String
    val contentTypeFilter: String
    val queueEmptyTitle: String
    val queueEmptySubtitle: String
    val siteMapEmptyTitle: String
    val siteMapEmptySubtitle: String
    val wsEmptyTitle: String
    val wsEmptySubtitle: String
    // Repeater
    val targetUrl: String
    val sendRequest: String
    val sending: String
    val addToScope: String
    val sessionLabel: String
    val headersLabel: String
    val paramsLabel: String
    val bodyLabel: String
    val importOpenApi: String
    val newTab: String
    val queryParamsTitle: String
    val noQueryParams: String
    val addParam: String
    val responseWaiting: String
    val responseTitle: String
    val syntaxHighlightLabel: String
    val openApiHint: String
    // Scope & Settings
    val targetScopeTitle: String
    val targetScopeSubtitle: String
    val addScopePattern: String
    val quickPresets: String
    val noteOptional: String
    val include: String
    val exclude: String
    val addRule: String
    val scopeTester: String
    val urlToEvaluate: String
    val configuredRules: String
    val noScopeRules: String
    val blockedAuditLog: String
    val settingsTitle: String
    val localProxyServer: String
    val bindHost: String
    val port: String
    val connectMs: String
    val readMs: String
    val keepAlive: String
    val autoPassiveAnalysis: String
    val upstreamProxy: String
    val upstreamHost: String
    val upstreamPort: String
    val upstreamNone: String
    val saveProxySettings: String
    val projectManager: String
    val newProjectName: String
    val activeBadge: String
    val syntaxThemeTitle: String
    val syntaxThemeSubtitle: String
    val syntaxDark: String
    val syntaxLight: String
    // Tools Hub
    val toolsTitle: String
    val toolsSubtitle: String
    val toolsGroupActive: String
    val toolsGroupAnalysis: String
    val toolsGroupWorkspace: String
    val toolBrowserTitle: String
    val toolBrowserSub: String
    val toolAppInterceptTitle: String
    val toolAppInterceptSub: String
    val toolQuettaTitle: String
    val toolQuettaSub: String
    val toolRootTitle: String
    val toolRootSub: String
    val toolIntruderTitle: String
    val toolIntruderSub: String
    val toolMatchReplaceTitle: String
    val toolMatchReplaceSub: String
    val toolCookiesTitle: String
    val toolCookiesSub: String
    val toolFindingsTitle: String
    val toolFindingsSub: String
    val toolDecoderTitle: String
    val toolDecoderSub: String
    val toolJwtTitle: String
    val toolJwtSub: String
    val toolComparerTitle: String
    val toolComparerSub: String
    val toolSequencerTitle: String
    val toolSequencerSub: String
    val toolSessionsTitle: String
    val toolSessionsSub: String
    val toolReportsTitle: String
    val toolReportsSub: String
    val toolExportTitle: String
    val toolExportSub: String
    val toolPluginsTitle: String
    val toolPluginsSub: String
    // Browser
    val browserTitle: String
    val browserProxyOn: String
    val browserProxyOff: String
    val browserStartProxy: String
    val browserModeRendered: String
    val browserModeRaw: String
    val browserRawSourceTitle: String
    val browserRawFromProxy: String
    val browserRawFromDom: String
    val browserRawEmpty: String
    val browserSslTitle: String
    val browserSslWarning: String
    val browserSslCancel: String
    val browserSslProceedOnce: String
    val browserErrorTitle: String
    val browserDownloadStarted: String
    val browserCaptured: String
    val browserHome: String
    val browserReload: String
    val browserGo: String
    // Per-App Interception
    val appInterceptTitle: String
    val appInterceptSubtitle: String
    val appInterceptBrowsersOnly: String
    val appInterceptApplyBtn: String
    val appInterceptClearAll: String
    val appInterceptSelectedCount: String
    val appInterceptActiveCount: String
    val appInterceptSearchHint: String
    val appInterceptNoApps: String
    val appInterceptRootNote: String
    val appInterceptNonRootNote: String
    val appInterceptUninstallNote: String
    val appInterceptBrowserTag: String
    // Quetta Extension
    val quettaTitle: String
    val quettaSubtitle: String
    val quettaGenerateCrx: String
    val quettaExportCrx: String
    val quettaExportZip: String
    val quettaCompatTitle: String
    val quettaInstallTitle: String
    val quettaBridgeTitle: String
    val quettaIngestCount: String
    val quettaStatusRunning: String
    val quettaStatusStopped: String
    val quettaInstallSteps: String
    // Magisk Root
    val rootTitle: String
    val rootSubtitle: String
    val rootDetectBtn: String
    val rootRequestBtn: String
    val rootStatusLabel: String
    val rootSystemProxyTitle: String
    val rootApplyProxy: String
    val rootClearProxy: String
    val rootPerAppTitle: String
    val rootClearIptables: String
    val rootCaTitle: String
    val rootInstallTempCa: String
    val rootRemoveTempCa: String
    val rootExportMagiskModule: String
    val rootCleanupAll: String
    val rootLogTitle: String
    val rootNoLogs: String
    val rootNotRootedMsg: String
    val rootDeniedMsg: String
    val rootBinaryLabel: String
    val rootMountedLabel: String
    val rootNotMountedLabel: String
    val rootCurrentProxyLabel: String
    val rootNoneLabel: String
    // Offline Analyzers & Intruder & QA Tools
    val decoderInputLabel: String
    val decoderOutputLabel: String
    val decoderChainLabel: String
    val jwtInputLabel: String
    val jwtHeaderLabel: String
    val jwtPayloadLabel: String
    val jwtWarningsLabel: String
    val jwtInvalidMsg: String
    val comparerLeftLabel: String
    val comparerRightLabel: String
    val comparerRunDiff: String
    val comparerNoDiff: String
    val sequencerInputLabel: String
    val sequencerAnalyzeBtn: String
    val sequencerHint: String
    val intruderTemplateTitle: String
    val intruderModeTitle: String
    val intruderPayloadsLabel: String
    val intruderPayloads2Label: String
    val intruderConcurrency: String
    val intruderDelayMs: String
    val intruderStartBtn: String
    val intruderStopBtn: String
    val intruderExportCsv: String
    val intruderNoResults: String
    val findingsScanAll: String
    val findingsEmptyTitle: String
    val findingsEmptySubtitle: String
    val matchReplaceTitle: String
    val matchReplaceName: String
    val matchReplacePattern: String
    val matchReplaceReplacement: String
    val matchReplaceRegex: String
    val matchReplacePreview: String
    val matchReplaceEmpty: String
    val cookieDomainLabel: String
    val cookieNameLabel: String
    val cookieValueLabel: String
    val cookieEmpty: String
    val sessionNameLabel: String
    val sessionDescLabel: String
    val sessionApplyActive: String
    val sessionEmpty: String
    val reportGenerateBtn: String
    val reportIncludeHistory: String
    val reportEmpty: String
    val exportProjectBtn: String
    val exportRulesBtn: String
    val importJsonLabel: String
    val importProjectBtn: String
    val importRulesBtn: String
    val pluginsNotice: String
    val pluginsLogsTitle: String
    val pluginsNoLogs: String
    // Toasts / status feedback
    val toastProxySaved: String
    val toastHistoryCleared: String
    val toastCopiedToRepeater: String
    val toastScopeRuleAdded: String
    val toastRuleSaved: String
    val toastCookieSaved: String
    val toastSessionSaved: String
    val toastCaRegenerated: String
    val toastProjectSwitched: String
    val toastNetworkRestored: String
    val toastNetworkRestoreFailed: String
    val toastInterceptEnabled: String
    val toastInterceptDisabled: String
    // Master Spec additions
    val appThemeTitle: String
    val appThemeSubtitle: String
    val appThemeDark: String
    val appThemeLight: String
    val renameAction: String
    val deleteConfirmTitle: String
    val deleteConfirmProjectBody: String
    val toolLoggerTitle: String
    val toolLoggerSub: String
    val toolGlobalSearchTitle: String
    val toolGlobalSearchSub: String
    val toolNotesTitle: String
    val toolNotesSub: String
    val toolApiWorkspaceTitle: String
    val toolApiWorkspaceSub: String
    val toolSessionInspectorTitle: String
    val toolSessionInspectorSub: String
    val toolWorkflowsTitle: String
    val toolWorkflowsSub: String
    val caVerifyLeafBtn: String
    val caVerifyHostHint: String
    val duplicateTab: String
    val followRedirects: String
    val requestHistoryLabel: String
    // Section 5.13 Smart Capture Filtering
    val tabMainCaptures: String
    val tabAllCaptures: String
    val showAllCapturesToggle: String
    val captureFilterTitle: String
    val captureFilterSubtitle: String
    val captureFilterExtensions: String
    val captureFilterSubstrings: String
    val captureFilterMimes: String
    val captureFilterAddRule: String
    val captureFilterResetDefaults: String
    val captureFilterOptionsRule: String
    val captureReasonPrefix: String
    val starRequest: String
    val unstarRequest: String
    val captureFilterWatchList: String
    val captureFilterReclassifyBtn: String
    val captureNoiseHiddenBanner: String
    // Section 5.14 Per-App VPN & Diagnostics
    val vpnTunnelLabel: String
    val vpnStartApplyBtn: String
    val vpnStopBtn: String
    val vpnCaptureAllLabel: String
    val vpnCaptureAllWarn: String
    val vpnDnsResolverLabel: String
    val vpnStrictQuicLabel: String
    val vpnStrictQuicWarn: String
    val vpnConflictOpenSettings: String
    val vpnShowSystemApps: String
    val vpnInstallMagiskCa: String
    val vpnInstallMagiskCaConfirm: String
    val networkDiagnosticsTitle: String
    val networkDiagnosticsSub: String
    val diagnosticsExportBtn: String
    val diagnosticsPrivateDnsWarn: String
    val diagnosticsKnownLimits: String
    // Gap Closure: ALPN, Conformance, JS Plugins, Local Collaborator
    val forceHttp11Label: String
    val forceHttp11Note: String
    val toolConformanceTitle: String
    val toolConformanceSub: String
    val conformanceRunBtn: String
    val conformanceConfirmTitle: String
    val conformanceConfirmBody: String
    val conformanceEmpty: String
    val conformanceRateLimitToggle: String
    val toolCollaboratorTitle: String
    val toolCollaboratorSub: String
    val collaboratorStartBtn: String
    val collaboratorStopBtn: String
    val collaboratorGenTokenBtn: String
    val collaboratorLanToggle: String
    val collaboratorTunnelNote: String
    val collaboratorEmpty: String
    val collaboratorUnknownTitle: String
    val pluginsImportJsBtn: String
    val pluginsSandboxNote: String

    companion object {
        val EN: AppStrings = object : AppStrings {
            override val isRtl = false
            override val languageCode = "en"
            override val navDashboard = "Dashboard"
            override val navTraffic = "Traffic"
            override val navRepeater = "Repeater"
            override val navTools = "Tools"
            override val navScope = "Scope"
            override val back = "Back"
            override val close = "Close"
            override val save = "Save"
            override val cancel = "Cancel"
            override val clear = "Clear"
            override val delete = "Delete"
            override val add = "Add"
            override val start = "Start"
            override val stop = "Stop"
            override val retry = "Retry"
            override val copy = "Copy"
            override val share = "Share"
            override val export = "Export"
            override val importAction = "Import"
            override val settings = "Settings"
            override val active = "ACTIVE"
            override val standby = "STANDBY"
            override val switchAction = "Switch"
            override val create = "Create"
            override val search = "Search"
            override val all = "All"
            override val apply = "Apply"
            override val reset = "Reset"
            override val refresh = "Refresh"
            override val open = "Open"
            override val enabled = "ON"
            override val disabled = "OFF"
            override val emptyLabel = "(empty)"
            override val inScopeBadge = "IN SCOPE"
            override val outOfScopeBadge = "OUT OF SCOPE"
            override val wrapLines = "Wrap lines"
            override val toggleSyntaxTheme = "Toggle syntax theme"
            override val lineNumbers = "Lines"
            override val languageLabel = "Language / اللغة"
            override val languageSubtitle = "Switch between English (LTR) and Arabic (RTL). Saved permanently."
            override val english = "English"
            override val arabic = "العربية"
            override val globalInterceptOn = "Intercept ON"
            override val globalInterceptOff = "Intercept OFF"
            override val emergencyRestore = "Emergency Network Restoration"
            override val emergencyRestoreShort = "Restore Net"
            override val emergencyRestoreConfirmTitle = "Restore Device Network?"
            override val emergencyRestoreConfirmBody = "This removes ONLY BurpDroid's BURPDROID_NAT iptables chain, restores the previous global http_proxy (or clears it), unmounts any temporary CA overlay, and releases paused requests. Unrelated firewall rules are never touched."
            override val restoringNetwork = "Restoring network settings…"
            override val proxyActive = "PROXY ACTIVE"
            override val proxyStandby = "PROXY STANDBY"
            override val scopeRulesSuffix = "scope rules"
            override val historyLabel = "History"
            override val interceptedLabel = "Intercepted"
            override val findingsLabel = "Findings"
            override val inScopeHits = "In-Scope Hits"
            override val localRootCa = "Local Root CA (TLS Intercept)"
            override val exportPem = "Export PEM"
            override val regenerateCa = "Regenerate CA"
            override val quickLaunch = "Quick Launch"
            override val scopeEmptyTitle = "Target Scope is Empty (Default-Deny)"
            override val scopeEmptySubtitle = "Add your authorized test domain in Scope before using Repeater or Intruder."
            override val recentAuditTitle = "Recent Activity & Scope Audit"
            override val noAuditEvents = "No audit events yet. Start the proxy or test a scoped request."
            override val connectionsSuffix = "conns"
            override val pausedSuffix = "paused"
            override val appRedirectBadge = "apps redirected"
            override val tabHistory = "History"
            override val tabIntercept = "Intercept"
            override val tabSiteMap = "Site Map"
            override val tabWs = "WS"
            override val searchPlaceholder = "Search domain, URL, status, body…"
            override val inScopeChip = "In Scope"
            override val hideStaticChip = "Hide Static"
            override val showAllChip = "Show All"
            override val statusFilterLabel = "Status"
            override val categoryFilterLabel = "Type"
            override val mimeFilterPlaceholder = "MIME filter (e.g. json, html)"
            override val noHistoryTitle = "No HTTP History"
            override val noHistorySubtitle = "Start the proxy and browse through 127.0.0.1:8080, or send a scoped request from Repeater."
            override val historyCountShown = "shown"
            override val requestTab = "Request"
            override val responseTab = "Response"
            override val sendToRepeater = "Repeater"
            override val sendToIntruder = "Intruder"
            override val diffLeft = "Diff L"
            override val diffRight = "Diff R"
            override val sourceAppLabel = "Source"
            override val interceptOnTitle = "Intercept ON — Pausing Traffic"
            override val interceptOffTitle = "Intercept OFF — Passing Through"
            override val interceptDesc = "Edit method, URL, path, query, headers, and body before forwarding, dropping, or sending to Repeater. Turning OFF keeps proxy & history running."
            override val interceptRequests = "Requests"
            override val interceptResponses = "Responses"
            override val forward = "Forward"
            override val drop = "Drop"
            override val forwardAll = "Forward All"
            override val dropAll = "Drop All"
            override val methodLabel = "Method"
            override val pathLabel = "Path"
            override val queryLabel = "Query"
            override val urlFilterRegex = "URL regex filter"
            override val methodFilterHint = "Methods (GET,POST)"
            override val contentTypeFilter = "Content-Type filter"
            override val queueEmptyTitle = "Intercept Queue is Empty"
            override val queueEmptySubtitle = "When Intercept is ON, matching traffic pauses here for live editing."
            override val siteMapEmptyTitle = "Site Map is Empty"
            override val siteMapEmptySubtitle = "Captured hosts and paths appear here automatically."
            override val wsEmptyTitle = "No WebSocket Frames"
            override val wsEmptySubtitle = "WS/WSS upgrade frames (101) appear here while proxying."
            override val targetUrl = "Target URL"
            override val sendRequest = "Send Request"
            override val sending = "Sending…"
            override val addToScope = "Add to Scope"
            override val sessionLabel = "Session"
            override val headersLabel = "Headers"
            override val paramsLabel = "Params"
            override val bodyLabel = "Body"
            override val importOpenApi = "Import OpenAPI"
            override val newTab = "New Tab"
            override val queryParamsTitle = "Query Parameters"
            override val noQueryParams = "No query parameters in URL."
            override val addParam = "Add Param"
            override val responseWaiting = "Send the request to inspect the response here."
            override val responseTitle = "Response"
            override val syntaxHighlightLabel = "Syntax Highlighting"
            override val openApiHint = "Paste OpenAPI 3.x / Swagger JSON"
            override val targetScopeTitle = "Target Scope"
            override val targetScopeSubtitle = "Strict default-deny gate for all active replay tools."
            override val addScopePattern = "Add Scope Pattern"
            override val quickPresets = "Quick Presets"
            override val noteOptional = "Note (optional)"
            override val include = "Include"
            override val exclude = "Exclude"
            override val addRule = "Add Rule"
            override val scopeTester = "Scope Tester"
            override val urlToEvaluate = "URL to evaluate"
            override val configuredRules = "Configured Rules"
            override val noScopeRules = "No scope rules configured yet."
            override val blockedAuditLog = "Blocked / Audit Log"
            override val settingsTitle = "Settings & Projects"
            override val localProxyServer = "Local Proxy Server"
            override val bindHost = "Bind Host"
            override val port = "Port"
            override val connectMs = "Connect ms"
            override val readMs = "Read ms"
            override val keepAlive = "HTTP Keep-Alive"
            override val autoPassiveAnalysis = "Auto Passive Analysis"
            override val upstreamProxy = "Upstream Proxy (Optional)"
            override val upstreamHost = "Upstream Host"
            override val upstreamPort = "Upstream Port"
            override val upstreamNone = "None"
            override val saveProxySettings = "Save Proxy Settings"
            override val projectManager = "Project Manager (Namespaces)"
            override val newProjectName = "New project name"
            override val activeBadge = "ACTIVE"
            override val syntaxThemeTitle = "Code Syntax Theme"
            override val syntaxThemeSubtitle = "Choose dark or light colors for HTTP/HTML/JSON/JS/CSS viewers and editors."
            override val syntaxDark = "Dark Theme"
            override val syntaxLight = "Light Theme"
            override val toolsTitle = "QA & Analysis Tools"
            override val toolsSubtitle = "Offline inspectors and scope-enforced replay utilities."
            override val toolsGroupActive = "Proxy, Browser & Root"
            override val toolsGroupAnalysis = "Analysis & Codecs"
            override val toolsGroupWorkspace = "Workspace & Automation"
            override val toolBrowserTitle = "Proxied Browser"
            override val toolBrowserSub = "Rendered view & raw HTTP source"
            override val toolAppInterceptTitle = "Per-App Interception"
            override val toolAppInterceptSub = "Pick apps with icons (root NAT)"
            override val toolQuettaTitle = "Quetta Extension"
            override val toolQuettaSub = "Generate signed burpdroid.crx"
            override val toolRootTitle = "Magisk Root"
            override val toolRootSub = "System proxy, iptables & CA"
            override val toolIntruderTitle = "Intruder"
            override val toolIntruderSub = "Wordlist replay (§markers§)"
            override val toolMatchReplaceTitle = "Match & Replace"
            override val toolMatchReplaceSub = "Ordered header/body rules"
            override val toolCookiesTitle = "Cookie Editor"
            override val toolCookiesSub = "Per-domain flags & values"
            override val toolFindingsTitle = "Passive Findings"
            override val toolFindingsSub = "Headers, cookies, CORS, errors"
            override val toolDecoderTitle = "Decoder"
            override val toolDecoderSub = "URL, B64, Hex, HTML, Unicode"
            override val toolJwtTitle = "JWT Inspector"
            override val toolJwtSub = "Claims, expiry & alg audit"
            override val toolComparerTitle = "Comparer"
            override val toolComparerSub = "Line & char diff tool"
            override val toolSequencerTitle = "Sequencer"
            override val toolSequencerSub = "Token entropy & frequency"
            override val toolSessionsTitle = "Session Manager"
            override val toolSessionsSub = "Saved header/cookie presets"
            override val toolReportsTitle = "Report Generator"
            override val toolReportsSub = "Export Markdown report"
            override val toolExportTitle = "Export / Import"
            override val toolExportSub = "Project & rules JSON"
            override val toolPluginsTitle = "Plugins"
            override val toolPluginsSub = "In-process request hooks"
            override val browserTitle = "BurpDroid Browser"
            override val browserProxyOn = "Proxy ON"
            override val browserProxyOff = "Proxy OFF"
            override val browserStartProxy = "Start Proxy"
            override val browserModeRendered = "Browser View"
            override val browserModeRaw = "Raw Response"
            override val browserRawSourceTitle = "Raw HTTP Response"
            override val browserRawFromProxy = "Captured via Proxy Engine"
            override val browserRawFromDom = "DOM HTML Snapshot (Start proxy for exact HTTP headers/body)"
            override val browserRawEmpty = "No response captured for this URL yet. Reload with Proxy ON for full HTTP response."
            override val browserSslTitle = "TLS Certificate Untrusted"
            override val browserSslWarning = "SSL validation is NEVER bypassed silently. Install the BurpDroid Root CA for clean HTTPS inspection, or proceed once only if this is your authorized local test host."
            override val browserSslCancel = "Cancel (Safe)"
            override val browserSslProceedOnce = "Proceed Once"
            override val browserErrorTitle = "Page Load Error"
            override val browserDownloadStarted = "Download started"
            override val browserCaptured = "captured"
            override val browserHome = "Home"
            override val browserReload = "Reload"
            override val browserGo = "Go"
            override val appInterceptTitle = "Per-App Interception"
            override val appInterceptSubtitle = "Choose which apps route HTTP/HTTPS traffic through BurpDroid's isolated BURPDROID_NAT chain."
            override val appInterceptBrowsersOnly = "Browsers"
            override val appInterceptApplyBtn = "Apply Rules"
            override val appInterceptClearAll = "Clear All Rules"
            override val appInterceptSelectedCount = "selected"
            override val appInterceptActiveCount = "active NAT rules"
            override val appInterceptSearchHint = "Search app name or package…"
            override val appInterceptNoApps = "No matching installed apps found."
            override val appInterceptRootNote = "Requires Magisk root for UID-based iptables NAT redirection. Only selected app UIDs are redirected inside the isolated BURPDROID_NAT chain."
            override val appInterceptNonRootNote = "Root is not granted. Non-root Android restricts redirecting other apps without a VPN tunnel; the built-in browser and Quetta extension still work without root."
            override val appInterceptUninstallNote = "Android OS does not allow an app's code to run during uninstall. Stop/Disable interception before uninstalling, or use Emergency Network Restoration."
            override val appInterceptBrowserTag = "Browser"
            override val quettaTitle = "Quetta Extension (burpdroid.crx)"
            override val quettaSubtitle = "Signed Chromium MV3 extension with live proxy & loopback ingest"
            override val quettaGenerateCrx = "Generate burpdroid.crx"
            override val quettaExportCrx = "Share / Save .crx"
            override val quettaExportZip = "Share / Save .zip"
            override val quettaCompatTitle = "Quetta API Compatibility"
            override val quettaInstallTitle = "Installation in Quetta Browser"
            override val quettaBridgeTitle = "Live Loopback Companion Bridge"
            override val quettaIngestCount = "Extension captures"
            override val quettaStatusRunning = "Bridge Listening"
            override val quettaStatusStopped = "Proxy Stopped"
            override val quettaInstallSteps = "1. Tap Generate burpdroid.crx\n2. Tap Share / Save .crx (or .zip for unpacked)\n3. Open Quetta → Extensions → Developer mode → Install CRX / Load unpacked\n4. Start BurpDroid Proxy, then toggle Interception inside the extension popup"
            override val rootTitle = "Magisk Root Features"
            override val rootSubtitle = "System proxy, isolated BURPDROID_NAT per-app redirect & CA tools"
            override val rootDetectBtn = "Re-check Root"
            override val rootRequestBtn = "Request Root (Magisk)"
            override val rootStatusLabel = "Root Status"
            override val rootSystemProxyTitle = "System Global HTTP Proxy"
            override val rootApplyProxy = "Apply Global Proxy"
            override val rootClearProxy = "Clear Global Proxy"
            override val rootPerAppTitle = "Per-App TCP Redirection (iptables)"
            override val rootClearIptables = "Clear All Rules"
            override val rootCaTitle = "System CA Certificate (Authorized Labs)"
            override val rootInstallTempCa = "Mount Temp CA"
            override val rootRemoveTempCa = "Unmount Temp CA"
            override val rootExportMagiskModule = "Export Magisk CA Module (.zip)"
            override val rootCleanupAll = "Restore All System Changes"
            override val rootLogTitle = "Root Command Log"
            override val rootNoLogs = "No root commands executed yet."
            override val rootNotRootedMsg = "No su/Magisk binary detected. All non-root features (proxy, browser, Repeater, Quetta extension, analyzers) remain fully functional."
            override val rootDeniedMsg = "Root permission was denied by Magisk. Grant permission in Magisk Manager to unlock system proxy, iptables redirection, and CA mount."
            override val rootBinaryLabel = "Binary"
            override val rootMountedLabel = "MOUNTED"
            override val rootNotMountedLabel = "Not mounted"
            override val rootCurrentProxyLabel = "Current global http_proxy"
            override val rootNoneLabel = "(none)"
            override val decoderInputLabel = "Input"
            override val decoderOutputLabel = "Output"
            override val decoderChainLabel = "Transform Chain"
            override val jwtInputLabel = "Paste JWT token"
            override val jwtHeaderLabel = "Header"
            override val jwtPayloadLabel = "Payload / Claims"
            override val jwtWarningsLabel = "Security Warnings"
            override val jwtInvalidMsg = "Invalid JWT format (expected 3 dot-separated Base64URL parts)."
            override val comparerLeftLabel = "Left Text"
            override val comparerRightLabel = "Right Text"
            override val comparerRunDiff = "Compare"
            override val comparerNoDiff = "Texts are identical."
            override val sequencerInputLabel = "Sample tokens (one per line)"
            override val sequencerAnalyzeBtn = "Analyze Entropy"
            override val sequencerHint = "Paste multiple session IDs, CSRF tokens, or nonces (one per line)."
            override val intruderTemplateTitle = "Request Template (use §markers§)"
            override val intruderModeTitle = "Attack Mode"
            override val intruderPayloadsLabel = "Payload Set 1 (one per line)"
            override val intruderPayloads2Label = "Payload Set 2 (Pitchfork / Cluster Bomb)"
            override val intruderConcurrency = "Concurrency"
            override val intruderDelayMs = "Delay (ms)"
            override val intruderStartBtn = "Start Attack"
            override val intruderStopBtn = "Stop"
            override val intruderExportCsv = "Export CSV"
            override val intruderNoResults = "No results yet. Ensure the target URL is in Scope before starting."
            override val findingsScanAll = "Scan All History"
            override val findingsEmptyTitle = "No Passive Findings"
            override val findingsEmptySubtitle = "Run passive analysis or capture traffic to detect header/cookie/CORS issues."
            override val matchReplaceTitle = "Add Match & Replace Rule"
            override val matchReplaceName = "Rule name"
            override val matchReplacePattern = "Match pattern"
            override val matchReplaceReplacement = "Replacement"
            override val matchReplaceRegex = "Regex"
            override val matchReplacePreview = "Live Preview"
            override val matchReplaceEmpty = "No Match & Replace rules configured."
            override val cookieDomainLabel = "Domain"
            override val cookieNameLabel = "Name"
            override val cookieValueLabel = "Value"
            override val cookieEmpty = "No cookies stored yet."
            override val sessionNameLabel = "Session name"
            override val sessionDescLabel = "Description"
            override val sessionApplyActive = "Apply to Repeater"
            override val sessionEmpty = "No session presets saved yet."
            override val reportGenerateBtn = "Generate Markdown Report"
            override val reportIncludeHistory = "Include HTTP history sample"
            override val reportEmpty = "Tap Generate to create a Markdown security & QA report."
            override val exportProjectBtn = "Export Project JSON"
            override val exportRulesBtn = "Export Rules JSON"
            override val importJsonLabel = "JSON Payload"
            override val importProjectBtn = "Import Project"
            override val importRulesBtn = "Import Rules"
            override val pluginsNotice = "In-process Kotlin hooks only. External dynamic code loading (.dex/.jar/.so) is prohibited on Android for security."
            override val pluginsLogsTitle = "Plugin Execution Log"
            override val pluginsNoLogs = "No plugin executions yet."
            override val toastProxySaved = "Proxy settings saved"
            override val toastHistoryCleared = "History cleared"
            override val toastCopiedToRepeater = "Copied to new Repeater tab"
            override val toastScopeRuleAdded = "Scope rule added"
            override val toastRuleSaved = "Rule saved"
            override val toastCookieSaved = "Cookie saved"
            override val toastSessionSaved = "Session preset saved"
            override val toastCaRegenerated = "Root CA regenerated"
            override val toastProjectSwitched = "Project switched"
            override val toastNetworkRestored = "Network restored cleanly"
            override val toastNetworkRestoreFailed = "Network restoration incomplete"
            override val toastInterceptEnabled = "Intercept ON — holding requests"
            override val toastInterceptDisabled = "Intercept OFF — passing traffic"
            override val appThemeTitle = "App Theme"
            override val appThemeSubtitle = "Switch between BurpSuite Dark and clean Light workbench modes."
            override val appThemeDark = "Dark"
            override val appThemeLight = "Light"
            override val renameAction = "Rename"
            override val deleteConfirmTitle = "Delete Project?"
            override val deleteConfirmProjectBody = "This permanently removes this project's captured history, scope rules, findings, and notes."
            override val toolLoggerTitle = "Traffic Logger"
            override val toolLoggerSub = "Unified HTTP, WS & audit stream"
            override val toolGlobalSearchTitle = "Global Search"
            override val toolGlobalSearchSub = "Search history, findings & notes"
            override val toolNotesTitle = "Notes & Evidence"
            override val toolNotesSub = "Markdown notes & photo links"
            override val toolApiWorkspaceTitle = "API Workspace"
            override val toolApiWorkspaceSub = "Grouped endpoints & OpenAPI"
            override val toolSessionInspectorTitle = "Session Inspector"
            override val toolSessionInspectorSub = "Auth headers & cookie diff"
            override val toolWorkflowsTitle = "Workflows"
            override val toolWorkflowsSub = "Reusable local QA sequences"
            override val caVerifyLeafBtn = "Verify Leaf"
            override val caVerifyHostHint = "Hostname (e.g. localhost)"
            override val duplicateTab = "Duplicate"
            override val followRedirects = "Follow Redirects"
            override val requestHistoryLabel = "Tab History"
            override val tabMainCaptures = "Main Captures"
            override val tabAllCaptures = "All Captures"
            override val showAllCapturesToggle = "Show all captures"
            override val captureFilterTitle = "Smart Capture Filtering"
            override val captureFilterSubtitle = "Nothing is deleted from the database. Noise rules only hide low-value traffic from Main Captures."
            override val captureFilterExtensions = "Excluded Extensions"
            override val captureFilterSubstrings = "Excluded URL Substrings"
            override val captureFilterMimes = "Excluded MIME Types"
            override val captureFilterAddRule = "Add Rule"
            override val captureFilterResetDefaults = "Reset to defaults"
            override val captureFilterOptionsRule = "Filter OPTIONS preflight without body"
            override val captureReasonPrefix = "Rule:"
            override val starRequest = "Pin"
            override val unstarRequest = "Unpin"
            override val captureFilterWatchList = "Watch List"
            override val captureFilterReclassifyBtn = "Reclassify existing history"
            override val captureNoiseHiddenBanner = "noise hidden — tap to show all"
            override val vpnTunnelLabel = "VPN Tunnel"
            override val vpnStartApplyBtn = "Apply VPN"
            override val vpnStopBtn = "Stop VPN"
            override val vpnCaptureAllLabel = "Capture all apps"
            override val vpnCaptureAllWarn = "Routing all apps increases battery and data usage. BurpDroid itself is excluded to prevent loops."
            override val vpnDnsResolverLabel = "DNS Resolver (UDP/53)"
            override val vpnStrictQuicLabel = "Strict QUIC Drop Route (Experimental)"
            override val vpnStrictQuicWarn = "Adds a 0.0.0.0/0 route to drop UDP/443 inside the TUN. May block non-HTTP raw TCP apps (e.g. 1DM) unless root BURPDROID_NAT is used."
            override val vpnConflictOpenSettings = "Open VPN Settings"
            override val vpnShowSystemApps = "Show system apps"
            override val vpnInstallMagiskCa = "Install system CA (Magisk)"
            override val vpnInstallMagiskCaConfirm = "Temporarily mount BurpDroid Root CA into the Android system trust store via Magisk tmpfs? This is reversible and resets on reboot."
            override val networkDiagnosticsTitle = "Network Diagnostics"
            override val networkDiagnosticsSub = "VPN state, QUIC drops, DNS & TLS"
            override val diagnosticsExportBtn = "Export Report"
            override val diagnosticsPrivateDnsWarn = "Android Private DNS (DoT TCP/853) is active and may bypass UDP/53 DNS interception."
            override val diagnosticsKnownLimits = "Limits: Pinned apps need root-level tooling; VPN-aware apps may refuse tunneling; Private DNS bypasses UDP/53; download managers like 1DM may open raw sockets; only one Android VPN can run at a time."
            override val forceHttp11Label = "Force HTTP/1.1 on client side"
            override val forceHttp11Note = "When ON, BurpDroid advertises only http/1.1 to proxied clients for full request inspection. Upstream servers may still use HTTP/2 when supported by OkHttp."
            override val toolConformanceTitle = "Conformance"
            override val toolConformanceSub = "Non-destructive HTTP checks"
            override val conformanceRunBtn = "Run Conformance Checks"
            override val conformanceConfirmTitle = "Confirm Authorized Check"
            override val conformanceConfirmBody = "Active checks send only benign BURPDROID_CANARY tokens (max 2 req/s, 30s cooldown) to this in-scope URL. Confirm you are authorized to test this target."
            override val conformanceEmpty = "No conformance observations recorded yet."
            override val conformanceRateLimitToggle = "Include optional 3-GET rate-limit observation"
            override val toolCollaboratorTitle = "Collaborator"
            override val toolCollaboratorSub = "Local OOB HTTP callback listener"
            override val collaboratorStartBtn = "Start Listener"
            override val collaboratorStopBtn = "Stop Listener"
            override val collaboratorGenTokenBtn = "Generate Token"
            override val collaboratorLanToggle = "Listen on LAN (0.0.0.0)"
            override val collaboratorTunnelNote = "For external targets, expose this port via your own authorized tunnel (e.g., reverse SSH / lab VPN)."
            override val collaboratorEmpty = "No callbacks received yet."
            override val collaboratorUnknownTitle = "Unknown Path Requests"
            override val pluginsImportJsBtn = "Import JS Plugin"
            override val pluginsSandboxNote = "JS plugins run in an isolated WebView sandbox (no file/content/network access, 500ms timeout). External .dex/.jar/.so loading is disabled."
        }

        val AR: AppStrings = object : AppStrings {
            override val isRtl = true
            override val languageCode = "ar"
            override val navDashboard = "الرئيسية"
            override val navTraffic = "الحركة"
            override val navRepeater = "المُكرِّر"
            override val navTools = "الأدوات"
            override val navScope = "النطاق"
            override val back = "رجوع"
            override val close = "إغلاق"
            override val save = "حفظ"
            override val cancel = "إلغاء"
            override val clear = "مسح"
            override val delete = "حذف"
            override val add = "إضافة"
            override val start = "تشغيل"
            override val stop = "إيقاف"
            override val retry = "إعادة"
            override val copy = "نسخ"
            override val share = "مشاركة"
            override val export = "تصدير"
            override val importAction = "استيراد"
            override val settings = "الإعدادات"
            override val active = "نشط"
            override val standby = "متوقف"
            override val switchAction = "تبديل"
            override val create = "إنشاء"
            override val search = "بحث"
            override val all = "الكل"
            override val apply = "تطبيق"
            override val reset = "إعادة ضبط"
            override val refresh = "تحديث"
            override val open = "فتح"
            override val enabled = "مُفعَّل"
            override val disabled = "معطَّل"
            override val emptyLabel = "(فارغ)"
            override val inScopeBadge = "ضمن النطاق"
            override val outOfScopeBadge = "خارج النطاق"
            override val wrapLines = "التفاف الأسطر"
            override val toggleSyntaxTheme = "تبديل سمة التلوين"
            override val lineNumbers = "أرقام الأسطر"
            override val languageLabel = "اللغة / Language"
            override val languageSubtitle = "التبديل بين العربية (من اليمين لليسار) والإنجليزية. يُحفظ تلقائياً."
            override val english = "English"
            override val arabic = "العربية"
            override val globalInterceptOn = "الاعتراض مُفعَّل"
            override val globalInterceptOff = "الاعتراض متوقف"
            override val emergencyRestore = "استعادة الشبكة الطارئة"
            override val emergencyRestoreShort = "استعادة الشبكة"
            override val emergencyRestoreConfirmTitle = "استعادة شبكة الجهاز؟"
            override val emergencyRestoreConfirmBody = "سيؤدي هذا إلى إزالة سلسلة BURPDROID_NAT الخاصة بـ BurpDroid فقط، واستعادة إعداد وكيل النظام السابق (أو حذفه)، وفك تركيب الشهادة المؤقتة، وتمرير الطلبات الموقوفة. لن تُمس أي قواعد جدار حماية أخرى."
            override val restoringNetwork = "جارٍ استعادة إعدادات الشبكة…"
            override val proxyActive = "الوكيل نشط"
            override val proxyStandby = "الوكيل متوقف"
            override val scopeRulesSuffix = "قواعد نطاق"
            override val historyLabel = "السجل"
            override val interceptedLabel = "مُعترَض"
            override val findingsLabel = "النتائج"
            override val inScopeHits = "ضمن النطاق"
            override val localRootCa = "شهادة الجذر المحلية (TLS)"
            override val exportPem = "تصدير PEM"
            override val regenerateCa = "إعادة توليد CA"
            override val quickLaunch = "وصول سريع"
            override val scopeEmptyTitle = "نطاق الهدف فارغ (حظر افتراضي)"
            override val scopeEmptySubtitle = "أضف نطاق الاختبار المصرّح به في تبويب النطاق قبل استخدام المُكرِّر أو أداة Intruder."
            override val recentAuditTitle = "النشاط الأخير وسجل التدقيق"
            override val noAuditEvents = "لا توجد أحداث تدقيق بعد. شغّل الوكيل أو اختبر طلباً ضمن النطاق."
            override val connectionsSuffix = "اتصال"
            override val pausedSuffix = "موقوف"
            override val appRedirectBadge = "تطبيقات موجّهة"
            override val tabHistory = "السجل"
            override val tabIntercept = "الاعتراض"
            override val tabSiteMap = "خريطة الموقع"
            override val tabWs = "WS"
            override val searchPlaceholder = "بحث في النطاق أو الرابط أو الحالة أو المحتوى…"
            override val inScopeChip = "ضمن النطاق"
            override val hideStaticChip = "إخفاء الثابتة"
            override val showAllChip = "عرض الكل"
            override val statusFilterLabel = "الحالة"
            override val categoryFilterLabel = "النوع"
            override val mimeFilterPlaceholder = "تصفية MIME (مثال: json, html)"
            override val noHistoryTitle = "لا يوجد سجل HTTP"
            override val noHistorySubtitle = "شغّل الوكيل وتصفح عبر 127.0.0.1:8080 أو أرسل طلباً من المُكرِّر."
            override val historyCountShown = "معروض"
            override val requestTab = "الطلب"
            override val responseTab = "الاستجابة"
            override val sendToRepeater = "المُكرِّر"
            override val sendToIntruder = "Intruder"
            override val diffLeft = "مقارنة ي"
            override val diffRight = "مقارنة ش"
            override val sourceAppLabel = "المصدر"
            override val interceptOnTitle = "الاعتراض مُفعَّل — إيقاف مؤقت للحركة"
            override val interceptOffTitle = "الاعتراض متوقف — تمرير مباشر"
            override val interceptDesc = "عدّل الطريقة والرابط والمسار والمعاملات والترويسات والمحتوى قبل التمرير أو الإسقاط أو الإرسال للمُكرِّر. عند الإيقاف يستمر الوكيل والسجل بالعمل."
            override val interceptRequests = "الطلبات"
            override val interceptResponses = "الاستجابات"
            override val forward = "تمرير"
            override val drop = "إسقاط"
            override val forwardAll = "تمرير الكل"
            override val dropAll = "إسقاط الكل"
            override val methodLabel = "الطريقة"
            override val pathLabel = "المسار"
            override val queryLabel = "الاستعلام"
            override val urlFilterRegex = "تصفية الرابط (Regex)"
            override val methodFilterHint = "الطرق (GET,POST)"
            override val contentTypeFilter = "تصفية نوع المحتوى"
            override val queueEmptyTitle = "قائمة الاعتراض فارغة"
            override val queueEmptySubtitle = "عند تفعيل الاعتراض ستتوقف الطلبات المطابقة هنا للتعديل المباشر."
            override val siteMapEmptyTitle = "خريطة الموقع فارغة"
            override val siteMapEmptySubtitle = "تظهر النطاقات والمسارات المُلتقطة هنا تلقائياً."
            override val wsEmptyTitle = "لا توجد إطارات WebSocket"
            override val wsEmptySubtitle = "تظهر إطارات WS/WSS هنا أثناء التمرير عبر الوكيل."
            override val targetUrl = "الرابط الهدف"
            override val sendRequest = "إرسال الطلب"
            override val sending = "جارٍ الإرسال…"
            override val addToScope = "إضافة للنطاق"
            override val sessionLabel = "جلسة"
            override val headersLabel = "الترويسات"
            override val paramsLabel = "المعاملات"
            override val bodyLabel = "المحتوى"
            override val importOpenApi = "استيراد OpenAPI"
            override val newTab = "تبويب جديد"
            override val queryParamsTitle = "معاملات الاستعلام"
            override val noQueryParams = "لا توجد معاملات استعلام في الرابط."
            override val addParam = "إضافة معامل"
            override val responseWaiting = "أرسل الطلب لعرض الاستجابة هنا."
            override val responseTitle = "الاستجابة"
            override val syntaxHighlightLabel = "تلوين الشيفرة"
            override val openApiHint = "الصق ملف OpenAPI 3.x / Swagger JSON"
            override val targetScopeTitle = "نطاق الهدف"
            override val targetScopeSubtitle = "بوابة حماية إلزامية تمنع إرسال أي طلب خارج النطاق المصرّح به."
            override val addScopePattern = "إضافة قاعدة نطاق"
            override val quickPresets = "إعدادات سريعة"
            override val noteOptional = "ملاحظة (اختياري)"
            override val include = "تضمين"
            override val exclude = "استبعاد"
            override val addRule = "إضافة قاعدة"
            override val scopeTester = "مُختبر النطاق"
            override val urlToEvaluate = "الرابط المراد فحصه"
            override val configuredRules = "القواعد المُعدَّة"
            override val noScopeRules = "لم يتم إعداد أي قواعد نطاق بعد."
            override val blockedAuditLog = "سجل الحظر والتدقيق"
            override val settingsTitle = "الإعدادات والمشاريع"
            override val localProxyServer = "خادم الوكيل المحلي"
            override val bindHost = "عنوان الاستماع"
            override val port = "المنفذ"
            override val connectMs = "مهلة الاتصال (ms)"
            override val readMs = "مهلة القراءة (ms)"
            override val keepAlive = "إبقاء الاتصال HTTP Keep-Alive"
            override val autoPassiveAnalysis = "التحليل السلبي التلقائي"
            override val upstreamProxy = "وكيل علوي (اختياري)"
            override val upstreamHost = "عنوان الوكيل العلوي"
            override val upstreamPort = "منفذ الوكيل العلوي"
            override val upstreamNone = "بدون"
            override val saveProxySettings = "حفظ إعدادات الوكيل"
            override val projectManager = "إدارة المشاريع"
            override val newProjectName = "اسم المشروع الجديد"
            override val activeBadge = "نشط"
            override val syntaxThemeTitle = "سمة تلوين الشيفرة"
            override val syntaxThemeSubtitle = "اختر ألواناً داكنة أو فاتحة لعرض وتحرير HTTP/HTML/JSON/JS/CSS."
            override val syntaxDark = "سمة داكنة"
            override val syntaxLight = "سمة فاتحة"
            override val toolsTitle = "أدوات الجودة والتحليل"
            override val toolsSubtitle = "أدوات فحص محلية وأدوات إعادة إرسال محمية بالنطاق."
            override val toolsGroupActive = "الوكيل والمتصفح والجذر"
            override val toolsGroupAnalysis = "التحليل وفك الترميز"
            override val toolsGroupWorkspace = "المشاريع والأتمتة"
            override val toolBrowserTitle = "المتصفح المدمج"
            override val toolBrowserSub = "عرض الصفحة والمصدر الخام"
            override val toolAppInterceptTitle = "اعتراض التطبيقات"
            override val toolAppInterceptSub = "اختيار التطبيقات بالأيقونات"
            override val toolQuettaTitle = "إضافة Quetta"
            override val toolQuettaSub = "توليد إضافة burpdroid.crx"
            override val toolRootTitle = "صلاحيات Magisk"
            override val toolRootSub = "وكيل النظام و iptables و CA"
            override val toolIntruderTitle = "Intruder"
            override val toolIntruderSub = "إعادة إرسال قوائم §علامات§"
            override val toolMatchReplaceTitle = "مطابقة واستبدال"
            override val toolMatchReplaceSub = "قواعد مرتبة للترويسات والمحتوى"
            override val toolCookiesTitle = "محرر الكوكيز"
            override val toolCookiesSub = "عرض وتعديل خصائص الكوكيز"
            override val toolFindingsTitle = "النتائج السلبية"
            override val toolFindingsSub = "الترويسات والكوكيز و CORS"
            override val toolDecoderTitle = "فك الترميز"
            override val toolDecoderSub = "URL, B64, Hex, HTML, Unicode"
            override val toolJwtTitle = "فاحص JWT"
            override val toolJwtSub = "تحليل الصلاحيات والخوارزمية"
            override val toolComparerTitle = "المُقارِن"
            override val toolComparerSub = "مقارنة سطرية وحرفية"
            override val toolSequencerTitle = "تحليل العشوائية"
            override val toolSequencerSub = "الإنتروبي وتكرار الرموز"
            override val toolSessionsTitle = "إدارة الجلسات"
            override val toolSessionsSub = "قوالب الترويسات والكوكيز"
            override val toolReportsTitle = "مولّد التقارير"
            override val toolReportsSub = "تصدير تقرير Markdown"
            override val toolExportTitle = "تصدير / استيراد"
            override val toolExportSub = "ملفات JSON للمشروع والقواعد"
            override val toolPluginsTitle = "الإضافات الداخلية"
            override val toolPluginsSub = "خطافات فحص داخلية"
            override val browserTitle = "متصفح BurpDroid"
            override val browserProxyOn = "الوكيل نشط"
            override val browserProxyOff = "الوكيل متوقف"
            override val browserStartProxy = "تشغيل الوكيل"
            override val browserModeRendered = "عرض المتصفح"
            override val browserModeRaw = "الاستجابة الخام"
            override val browserRawSourceTitle = "استجابة HTTP الخام"
            override val browserRawFromProxy = "مُلتقطة عبر محرك الوكيل"
            override val browserRawFromDom = "لقطة DOM HTML (شغّل الوكيل للحصول على الترويسات الخام)"
            override val browserRawEmpty = "لا توجد استجابة مُلتقطة لهذا الرابط بعد. أعد التحميل أثناء تشغيل الوكيل."
            override val browserSslTitle = "شهادة TLS غير موثوقة"
            override val browserSslWarning = "لا يقوم التطبيق بتجاوز أخطاء SSL بصمت أبداً. قم بتثبيت شهادة BurpDroid CA للفحص الآمن، أو المتابعة لمرة واحدة فقط لبيئة اختبارك المحلية المصرّح بها."
            override val browserSslCancel = "إلغاء (آمن)"
            override val browserSslProceedOnce = "متابعة لمرة واحدة"
            override val browserErrorTitle = "خطأ في تحميل الصفحة"
            override val browserDownloadStarted = "بدأ التنزيل"
            override val browserCaptured = "مُلتقطة"
            override val browserHome = "الرئيسية"
            override val browserReload = "إعادة تحميل"
            override val browserGo = "انتقال"
            override val appInterceptTitle = "اعتراض التطبيقات"
            override val appInterceptSubtitle = "اختر التطبيقات التي يتم توجيه حركة HTTP/HTTPS الخاصة بها عبر سلسلة BURPDROID_NAT المعزولة."
            override val appInterceptBrowsersOnly = "المتصفحات"
            override val appInterceptApplyBtn = "تطبيق القواعد"
            override val appInterceptClearAll = "مسح كل القواعد"
            override val appInterceptSelectedCount = "محدد"
            override val appInterceptActiveCount = "قواعد NAT نشطة"
            override val appInterceptSearchHint = "بحث باسم التطبيق أو الحزمة…"
            override val appInterceptNoApps = "لم يتم العثور على تطبيقات مطابقة."
            override val appInterceptRootNote = "يتطلب صلاحية Magisk Root لتوجيه التطبيقات حسب UID داخل سلسلة BURPDROID_NAT المعزولة فقط."
            override val appInterceptNonRootNote = "لم تُمنح صلاحية Root. لا يسمح Android بدون Root بتوجيه تطبيقات خارجية بدون VPN؛ يعمل المتصفح المدمج وإضافة Quetta بدون Root."
            override val appInterceptUninstallNote = "لا يسمح نظام Android بتشغيل شيفرة التطبيق أثناء إزالته. أوقف الاعتراض قبل حذف التطبيق أو استخدم استعادة الشبكة الطارئة."
            override val appInterceptBrowserTag = "متصفح"
            override val quettaTitle = "إضافة Quetta (burpdroid.crx)"
            override val quettaSubtitle = "إضافة Chromium MV3 موقَّعة ومتصلة فعلياً بمحرك الاعتراض المحلي"
            override val quettaGenerateCrx = "توليد burpdroid.crx"
            override val quettaExportCrx = "مشاركة / حفظ .crx"
            override val quettaExportZip = "مشاركة / حفظ .zip"
            override val quettaCompatTitle = "توافق واجهات Quetta"
            override val quettaInstallTitle = "خطوات التثبيت في متصفح Quetta"
            override val quettaBridgeTitle = "جسر الاتصال المحلي المباشر"
            override val quettaIngestCount = "التقاطات الإضافة"
            override val quettaStatusRunning = "الجسر يستمع"
            override val quettaStatusStopped = "الوكيل متوقف"
            override val quettaInstallSteps = "1. اضغط توليد burpdroid.crx\n2. اضغط مشاركة / حفظ .crx (أو .zip غير المضغوط)\n3. افتح Quetta ← الإضافات ← وضع المطور ← تثبيت CRX أو تحميل مجلد\n4. شغّل وكيل BurpDroid ثم فعّل الاعتراض من داخل الإضافة"
            override val rootTitle = "ميزات Magisk Root"
            override val rootSubtitle = "وكيل النظام، إعادة توجيه التطبيقات عبر BURPDROID_NAT، وشهادة CA"
            override val rootDetectBtn = "إعادة الفحص"
            override val rootRequestBtn = "طلب صلاحية Root"
            override val rootStatusLabel = "حالة Root"
            override val rootSystemProxyTitle = "وكيل HTTP العالمي للنظام"
            override val rootApplyProxy = "تطبيق وكيل النظام"
            override val rootClearProxy = "إزالة وكيل النظام"
            override val rootPerAppTitle = "توجيه تطبيقات مختارة (iptables)"
            override val rootClearIptables = "مسح كل القواعد"
            override val rootCaTitle = "شهادة الجذر للنظام (مختبرات مصرّح بها)"
            override val rootInstallTempCa = "تركيب CA مؤقت"
            override val rootRemoveTempCa = "إزالة CA المؤقت"
            override val rootExportMagiskModule = "تصدير وحدة Magisk (.zip)"
            override val rootCleanupAll = "استعادة كافة إعدادات النظام"
            override val rootLogTitle = "سجل أوامر Root"
            override val rootNoLogs = "لم يتم تنفيذ أي أوامر Root بعد."
            override val rootNotRootedMsg = "لم يتم العثور على Magisk أو su. جميع الميزات بدون Root (الوكيل، المتصفح، المُكرِّر، إضافة Quetta، المحللات) تعمل بالكامل."
            override val rootDeniedMsg = "تم رفض صلاحية Root من Magisk. اسمح للصلاحية من تطبيق Magisk لتفعيل وكيل النظام و iptables وتركيب CA."
            override val rootBinaryLabel = "الملف التنفيذي"
            override val rootMountedLabel = "مُركَّب"
            override val rootNotMountedLabel = "غير مُركَّب"
            override val rootCurrentProxyLabel = "وكيل النظام الحالي http_proxy"
            override val rootNoneLabel = "(لا يوجد)"
            override val decoderInputLabel = "الإدخال"
            override val decoderOutputLabel = "المُخرج"
            override val decoderChainLabel = "سلسلة التحويل"
            override val jwtInputLabel = "الصق رمز JWT"
            override val jwtHeaderLabel = "الترويسة"
            override val jwtPayloadLabel = "الحمولة / الادعاءات"
            override val jwtWarningsLabel = "تحذيرات أمنية"
            override val jwtInvalidMsg = "صيغة JWT غير صالحة (المتوقع 3 أجزاء مفصولة بنقطة)."
            override val comparerLeftLabel = "النص الأول"
            override val comparerRightLabel = "النص الثاني"
            override val comparerRunDiff = "مقارنة"
            override val comparerNoDiff = "النصان متطابقان."
            override val sequencerInputLabel = "عينات الرموز (رمز لكل سطر)"
            override val sequencerAnalyzeBtn = "تحليل العشوائية"
            override val sequencerHint = "الصق عدة معرّفات جلسة أو رموز CSRF (رمز لكل سطر)."
            override val intruderTemplateTitle = "قالب الطلب (استخدم §علامات§)"
            override val intruderModeTitle = "وضع الهجوم"
            override val intruderPayloadsLabel = "قائمة القيم 1 (قيمة لكل سطر)"
            override val intruderPayloads2Label = "قائمة القيم 2 (Pitchfork / Cluster Bomb)"
            override val intruderConcurrency = "التزامن"
            override val intruderDelayMs = "التأخير (ms)"
            override val intruderStartBtn = "بدء التشغيل"
            override val intruderStopBtn = "إيقاف"
            override val intruderExportCsv = "تصدير CSV"
            override val intruderNoResults = "لا توجد نتائج بعد. تأكد أن الرابط الهدف ضمن النطاق قبل البدء."
            override val findingsScanAll = "فحص كل السجل"
            override val findingsEmptyTitle = "لا توجد نتائج سلبية"
            override val findingsEmptySubtitle = "شغّل التحليل السلبي أو التقط حركة لاكتشاف مشاكل الترويسات والكوكيز و CORS."
            override val matchReplaceTitle = "إضافة قاعدة مطابقة واستبدال"
            override val matchReplaceName = "اسم القاعدة"
            override val matchReplacePattern = "نمط البحث"
            override val matchReplaceReplacement = "النص البديل"
            override val matchReplaceRegex = "Regex"
            override val matchReplacePreview = "معاينة مباشرة"
            override val matchReplaceEmpty = "لا توجد قواعد مطابقة واستبدال بعد."
            override val cookieDomainLabel = "النطاق"
            override val cookieNameLabel = "الاسم"
            override val cookieValueLabel = "القيمة"
            override val cookieEmpty = "لا توجد ملفات تعريف ارتباط محفوظة."
            override val sessionNameLabel = "اسم الجلسة"
            override val sessionDescLabel = "الوصف"
            override val sessionApplyActive = "تطبيق على المُكرِّر"
            override val sessionEmpty = "لا توجد قوالب جلسات محفوظة بعد."
            override val reportGenerateBtn = "توليد تقرير Markdown"
            override val reportIncludeHistory = "تضمين عينة من سجل HTTP"
            override val reportEmpty = "اضغط توليد لإنشاء تقرير جودة وأمن بصيغة Markdown."
            override val exportProjectBtn = "تصدير المشروع JSON"
            override val exportRulesBtn = "تصدير القواعد JSON"
            override val importJsonLabel = "بيانات JSON"
            override val importProjectBtn = "استيراد المشروع"
            override val importRulesBtn = "استيراد القواعد"
            override val pluginsNotice = "خطافات Kotlin داخلية فقط. يُمنع تحميل الشيفرات التنفيذية الخارجية (.dex/.jar/.so) على Android لأسباب أمنية."
            override val pluginsLogsTitle = "سجل تنفيذ الإضافات"
            override val pluginsNoLogs = "لم يتم تشغيل أي إضافة بعد."
            override val toastProxySaved = "تم حفظ إعدادات الوكيل"
            override val toastHistoryCleared = "تم مسح السجل"
            override val toastCopiedToRepeater = "تم النسخ إلى تبويب جديد في المُكرِّر"
            override val toastScopeRuleAdded = "تمت إضافة قاعدة النطاق"
            override val toastRuleSaved = "تم حفظ القاعدة"
            override val toastCookieSaved = "تم حفظ الكوكي"
            override val toastSessionSaved = "تم حفظ قالب الجلسة"
            override val toastCaRegenerated = "تمت إعادة توليد شهادة الجذر"
            override val toastProjectSwitched = "تم تبديل المشروع"
            override val toastNetworkRestored = "تمت استعادة الشبكة بنجاح"
            override val toastNetworkRestoreFailed = "فشلت استعادة بعض إعدادات الشبكة"
            override val toastInterceptEnabled = "الاعتراض مُفعَّل — إيقاف الطلبات مؤقتاً"
            override val toastInterceptDisabled = "الاعتراض متوقف — تمرير الحركة"
            override val appThemeTitle = "سمة التطبيق"
            override val appThemeSubtitle = "التبديل بين الوضع الداكن الاحترافي والوضع الفاتح."
            override val appThemeDark = "داكن"
            override val appThemeLight = "فاتح"
            override val renameAction = "إعادة تسمية"
            override val deleteConfirmTitle = "حذف المشروع؟"
            override val deleteConfirmProjectBody = "سيؤدي هذا إلى حذف سجل المشروع وقواعد النطاق والنتائج والملاحظات نهائياً."
            override val toolLoggerTitle = "مسجّل الأحداث"
            override val toolLoggerSub = "سجل موحّد لـ HTTP و WS والتدقيق"
            override val toolGlobalSearchTitle = "البحث الشامل"
            override val toolGlobalSearchSub = "البحث في السجل والنتائج والملاحظات"
            override val toolNotesTitle = "الملاحظات والأدلة"
            override val toolNotesSub = "ملاحظات Markdown ومرفقات الصور"
            override val toolApiWorkspaceTitle = "مساحة API"
            override val toolApiWorkspaceSub = "تجميع النقاط واستيراد OpenAPI"
            override val toolSessionInspectorTitle = "فاحص الجلسات"
            override val toolSessionInspectorSub = "تحليل ترويسات المصادقة والكوكيز"
            override val toolWorkflowsTitle = "سير العمل"
            override val toolWorkflowsSub = "تسلسلات فحص محلية قابلة لإعادة الاستخدام"
            override val caVerifyLeafBtn = "فحص الشهادة"
            override val caVerifyHostHint = "اسم المضيف (مثال: localhost)"
            override val duplicateTab = "نسخ التبويب"
            override val followRedirects = "تتبع التحويلات"
            override val requestHistoryLabel = "سجل التبويب"
            override val tabMainCaptures = "الالتقاطات الرئيسية"
            override val tabAllCaptures = "كل الالتقاطات"
            override val showAllCapturesToggle = "عرض كل الالتقاطات"
            override val captureFilterTitle = "تصفية الالتقاط الذكية"
            override val captureFilterSubtitle = "لا يُحذف أي طلب من قاعدة البيانات. قواعد الضوضاء تُخفي الطلبات الثانوية فقط من العرض الرئيسي."
            override val captureFilterExtensions = "الامتدادات المستبعدة"
            override val captureFilterSubstrings = "مقاطع الرابط المستبعدة"
            override val captureFilterMimes = "أنواع MIME المستبعدة"
            override val captureFilterAddRule = "إضافة قاعدة"
            override val captureFilterResetDefaults = "استعادة الافتراضي"
            override val captureFilterOptionsRule = "تصفية طلبات OPTIONS بدون محتوى"
            override val captureReasonPrefix = "القاعدة:"
            override val starRequest = "تثبيت"
            override val unstarRequest = "إلغاء التثبيت"
            override val captureFilterWatchList = "قائمة المراقبة"
            override val captureFilterReclassifyBtn = "إعادة تصنيف السجل الحالي"
            override val captureNoiseHiddenBanner = "طلب ضوضاء مخفي — اضغط لعرض الكل"
            override val vpnTunnelLabel = "نفق VPN"
            override val vpnStartApplyBtn = "تطبيق VPN"
            override val vpnStopBtn = "إيقاف VPN"
            override val vpnCaptureAllLabel = "التقاط جميع التطبيقات"
            override val vpnCaptureAllWarn = "توجيه كل التطبيقات يزيد استهلاك البطارية والبيانات. يُستثنى BurpDroid تلقائياً لمنع الحلقات."
            override val vpnDnsResolverLabel = "محلل DNS (UDP/53)"
            override val vpnStrictQuicLabel = "مسار إسقاط QUIC الصارم (تجريبي)"
            override val vpnStrictQuicWarn = "يضيف مسار 0.0.0.0/0 لإسقاط UDP/443 داخل النفق، وقد يحجب تطبيقات TCP الخام مثل 1DM ما لم يُستخدم root BURPDROID_NAT."
            override val vpnConflictOpenSettings = "فتح إعدادات VPN"
            override val vpnShowSystemApps = "إظهار تطبيقات النظام"
            override val vpnInstallMagiskCa = "تثبيت CA للنظام (Magisk)"
            override val vpnInstallMagiskCaConfirm = "هل تريد تركيب شهادة الجذر مؤقتاً في مخزن النظام عبر Magisk tmpfs؟ يمكن عكس التغيير ويُزال عند إعادة التشغيل."
            override val networkDiagnosticsTitle = "تشخيص الشبكة"
            override val networkDiagnosticsSub = "حالة VPN وإسقاط QUIC و DNS و TLS"
            override val diagnosticsExportBtn = "تصدير التقرير"
            override val diagnosticsPrivateDnsWarn = "نظام DNS الخاص (DoT TCP/853) مُفعّل وقد يتجاوز اعتراض UDP/53."
            override val diagnosticsKnownLimits = "القيود: التطبيقات ذات تثبيت الشهادة تحتاج أدوات root؛ بعض التطبيقات ترفض VPN؛ DNS الخاص يتجاوز UDP/53؛ مديرو التحميل مثل 1DM قد يفتحون مقابس خام؛ لا يعمل سوى VPN واحد في وقت واحد."
            override val forceHttp11Label = "فرض HTTP/1.1 لجهة العميل"
            override val forceHttp11Note = "عند التفعيل يُعلن BurpDroid عن http/1.1 فقط للتطبيقات عبر الوكيل لفحص الطلبات بالكامل، بينما قد يستمر الاتصال بالخادم عبر HTTP/2."
            override val toolConformanceTitle = "التوافق"
            override val toolConformanceSub = "فحوص HTTP غير تدميرية"
            override val conformanceRunBtn = "تشغيل فحوص التوافق"
            override val conformanceConfirmTitle = "تأكيد الفحص المصرّح"
            override val conformanceConfirmBody = "ترسل الفحوص النشطة رموز BURPDROID_CANARY غير ضارة فقط (بحد أقصى طلبين/ثانية وتهدئة 30 ثانية) إلى هذا الرابط ضمن النطاق. أكد أن لديك تصريحاً لاختبار هذا الهدف."
            override val conformanceEmpty = "لا توجد ملاحظات توافق مسجّلة بعد."
            override val conformanceRateLimitToggle = "تضمين ملاحظة معدل الطلبات (3 طلبات GET)"
            override val toolCollaboratorTitle = "المُتعاون المحلي"
            override val toolCollaboratorSub = "مستمع HTTP محلي للاستدعاءات"
            override val collaboratorStartBtn = "تشغيل المستمع"
            override val collaboratorStopBtn = "إيقاف المستمع"
            override val collaboratorGenTokenBtn = "توليد رمز"
            override val collaboratorLanToggle = "الاستماع على الشبكة المحلية (0.0.0.0)"
            override val collaboratorTunnelNote = "للأهداف الخارجية، مرّر هذا المنفذ عبر نفقك المصرّح به (مثل SSH عكسي أو VPN مخبري)."
            override val collaboratorEmpty = "لم تُستقبل أي استدعاءات بعد."
            override val collaboratorUnknownTitle = "طلبات لمسارات غير معروفة"
            override val pluginsImportJsBtn = "استيراد إضافة JS"
            override val pluginsSandboxNote = "تعمل إضافات JS داخل بيئة WebView معزولة (دون ملفات أو شبكة وبمهلة 500ms). يُحظر تحميل .dex/.jar/.so."
        }

        fun forCode(code: String): AppStrings = if (code.lowercase().startsWith("ar")) AR else EN
    }
}

val LocalAppStrings = staticCompositionLocalOf { AppStrings.EN }
