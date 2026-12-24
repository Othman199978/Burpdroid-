package com.example.ui.screens

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.net.http.SslError
import android.os.Environment
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JsResult
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AddModerator
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.webkit.ProxyConfig as WebProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.example.common.ScopeEngine
import com.example.ui.MainNavDestination
import com.example.ui.MainViewModel
import com.example.ui.components.CodePanel
import com.example.ui.components.MethodBadge
import com.example.ui.components.PillTag
import com.example.ui.components.ShareHelper
import com.example.ui.components.StatusBadge
import com.example.ui.components.SyntaxLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BurpOrange
import com.example.ui.theme.CoralRed
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch
import org.json.JSONTokener

private const val HOME_URL = "about:burpdroid-home"

private data class PendingSslPrompt(
    val handler: SslErrorHandler,
    val url: String,
    val primaryError: Int,
    val issuer: String
)

private data class JsAlertPrompt(
    val message: String,
    val result: JsResult,
    val isConfirm: Boolean
)

/**
 * Full-featured integrated WebView browser wired directly to BurpDroid's local proxy engine.
 *
 * Supports two clean modes (Issue 8):
 * - Mode A: Normal Browser View (real rendered webpage with JS/CSS/images/cookies/navigation).
 * - Mode B: Raw Response View (syntax-highlighted HTTP headers/body captured by the proxy,
 *   or honestly labeled DOM HTML snapshot fallback when no proxy record exists for the URL).
 *
 * The AndroidView(WebView) stays mounted at all times so toggling Mode A <-> Mode B preserves
 * scroll position, DOM state, JavaScript state, cookies, and navigation history cleanly.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewBrowserToolScreen(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = LocalAppStrings.current

    val cfg by vm.proxyConfig.collectAsStateWithLifecycle()
    val proxyRunning by vm.proxyRunning.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val syntaxLight by vm.syntaxLightTheme.collectAsStateWithLifecycle()

    val capturedCount = remember(history) { history.count { it.source == "PROXY" } }

    val urlBar by BrowserSessionHolder.urlBar.collectAsStateWithLifecycle()
    val pageTitleState by BrowserSessionHolder.pageTitle.collectAsStateWithLifecycle()
    val pageTitle = pageTitleState.ifBlank { s.browserTitle }
    val rawMode by BrowserSessionHolder.rawMode.collectAsStateWithLifecycle()
    val domSnapshot by BrowserSessionHolder.domSnapshot.collectAsStateWithLifecycle()
    val canGoBack by BrowserSessionHolder.canGoBack.collectAsStateWithLifecycle()
    val canGoForward by BrowserSessionHolder.canGoForward.collectAsStateWithLifecycle()

    var urlInput by remember(urlBar) { mutableStateOf(urlBar) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var proxyOverrideActive by remember { mutableStateOf(false) }
    var proxyOverrideStatus by remember { mutableStateOf(if (s.isRtl) "تهيئة وكيل المتصفح…" else "Initializing ProxyController…") }
    var lastErrorText by remember { mutableStateOf<String?>(null) }
    var lastErrorUrl by remember { mutableStateOf<String?>(null) }
    var pendingSsl by remember { mutableStateOf<PendingSslPrompt?>(null) }
    var pendingJs by remember { mutableStateOf<JsAlertPrompt?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(BrowserSessionHolder.peek()) }

    val matchingHistory = remember(history, urlBar) {
        val target = urlBar.trim().trimEnd('/')
        if (target.isEmpty() || target == HOME_URL) null
        else {
            history.firstOrNull { it.url.trimEnd('/') == target }
                ?: history.firstOrNull {
                    val clean = it.url.substringBefore('#').substringBefore('?').trimEnd('/')
                    clean == target.substringBefore('#').substringBefore('?')
                }
        }
    }

    val homeHtml = remember(cfg.bindHost, cfg.port, proxyRunning, s.languageCode) {
        buildBrowserHomeHtml(cfg.bindHost, cfg.port, proxyRunning, s.isRtl)
    }

    fun captureDomSnapshot() {
        val wv = webViewRef ?: return
        try {
            wv.evaluateJavascript("document.documentElement ? document.documentElement.outerHTML : ''") { rawJson ->
                val decoded = try {
                    if (rawJson.isNullOrBlank() || rawJson == "null") ""
                    else JSONTokener(rawJson).nextValue()?.toString().orEmpty()
                } catch (_: Exception) {
                    rawJson.orEmpty()
                }
                BrowserSessionHolder.setDomSnapshot(decoded)
            }
        } catch (_: Exception) {
            BrowserSessionHolder.setDomSnapshot("")
        }
    }

    fun navigateToInput(rawInput: String) {
        val wv = webViewRef ?: return
        val trimmed = rawInput.trim()
        lastErrorText = null
        BrowserSessionHolder.setRawMode(false)
        if (trimmed.isEmpty() || trimmed == HOME_URL) {
            BrowserSessionHolder.setUrlBar(HOME_URL)
            urlInput = HOME_URL
            wv.loadDataWithBaseURL(HOME_URL, homeHtml, "text/html", "UTF-8", null)
            return
        }
        val target = when {
            trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
            trimmed.contains(".") || trimmed.startsWith("localhost") || trimmed.matches(Regex("^\\d+\\.\\d+\\.\\d+\\.\\d+.*")) -> "https://$trimmed"
            else -> "https://duckduckgo.com/?q=${Uri.encode(trimmed)}"
        }
        BrowserSessionHolder.setUrlBar(target)
        urlInput = target
        wv.loadUrl(target)
    }

    BackHandler {
        if (rawMode) {
            BrowserSessionHolder.setRawMode(false)
        } else {
            val wv = webViewRef
            if (wv != null && wv.canGoBack()) {
                wv.goBack()
            } else {
                onBack()
            }
        }
    }

    DisposableEffect(cfg.bindHost, cfg.port, proxyRunning, s.browserProxyOff) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            if (proxyRunning) {
                try {
                    val proxyCfg = WebProxyConfig.Builder()
                        .addProxyRule("${cfg.bindHost}:${cfg.port}")
                        .removeImplicitRules()
                        .build()
                    ProxyController.getInstance().setProxyOverride(
                        proxyCfg,
                        { it.run() },
                        {
                            proxyOverrideActive = true
                            proxyOverrideStatus = "${cfg.bindHost}:${cfg.port}"
                        }
                    )
                } catch (e: Exception) {
                    proxyOverrideActive = false
                    proxyOverrideStatus = "Error: ${e.message}"
                }
            } else {
                try {
                    ProxyController.getInstance().clearProxyOverride(
                        { it.run() },
                        {
                            proxyOverrideActive = false
                            proxyOverrideStatus = s.browserProxyOff
                        }
                    )
                } catch (_: Exception) {
                    proxyOverrideActive = false
                    proxyOverrideStatus = s.browserProxyOff
                }
            }
        } else {
            proxyOverrideActive = false
            proxyOverrideStatus = if (s.isRtl) "ميزة PROXY_OVERRIDE غير مدعومة" else "PROXY_OVERRIDE unsupported"
        }
        onDispose {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
                try {
                    ProxyController.getInstance().clearProxyOverride({ it.run() }, {})
                } catch (_: Exception) {}
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingSsl?.handler?.cancel()
            pendingSsl = null
            pendingJs?.result?.cancel()
            pendingJs = null
            // Detach and snapshot instead of destroying so navigating back preserves page, DOM & scroll!
            BrowserSessionHolder.detachOnly(webViewRef)
            webViewRef = null
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Browser Bar
        ToolTopBar(
            title = pageTitle.ifBlank { s.browserTitle },
            subtitle = if (proxyRunning && proxyOverrideActive) {
                "${s.browserProxyOn} · $proxyOverrideStatus"
            } else {
                proxyOverrideStatus
            },
            onBack = onBack,
            trailing = {
                Surface(
                    color = CyberCyan.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .clickable { vm.navigateTo(MainNavDestination.TRAFFIC) }
                        .padding(horizontal = 4.dp)
                        .testTag("browser_history_count_pill")
                ) {
                    Text(
                        text = "$capturedCount ${s.browserCaptured}",
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        color = CyberCyan,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
                IconButton(
                    onClick = {
                        val host = ScopeEngine.extractHost(urlBar)
                        if (host.isNotBlank() && urlBar != HOME_URL) {
                            vm.addScopeRule(host, true, "Added from Browser")
                        }
                    },
                    modifier = Modifier.testTag("browser_add_scope_btn")
                ) {
                    Icon(Icons.Outlined.AddModerator, contentDescription = s.addToScope, tint = EmeraldOk)
                }
            }
        )

        // Address Bar + Scrollable Navigation & Mode Toggle Toolbar
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            singleLine = true,
                            textStyle = MonoCodeStyle.copy(fontSize = 12.sp),
                            leadingIcon = {
                                val isHttps = urlInput.startsWith("https://", true)
                                Icon(
                                    imageVector = if (isHttps) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                                    contentDescription = if (isHttps) "HTTPS" else "HTTP",
                                    tint = if (isHttps) EmeraldOk else AmberWarn,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            placeholder = { Text("https://example.com") },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(onGo = { navigateToInput(urlInput) }),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("webview_url_input")
                        )
                    }
                    IconButton(
                        onClick = { navigateToInput(urlInput) },
                        modifier = Modifier.testTag("webview_go_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = s.browserGo,
                            tint = BurpOrange
                        )
                    }
                }

                // Horizontally scrollable browser toolbar (prevents crowded/clipped controls on phones)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(top = 4.dp)
                ) {
                    IconButton(
                        onClick = {
                            BrowserSessionHolder.setRawMode(false)
                            webViewRef?.goBack()
                        },
                        enabled = canGoBack,
                        modifier = Modifier.testTag("browser_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = s.back)
                    }
                    IconButton(
                        onClick = {
                            BrowserSessionHolder.setRawMode(false)
                            webViewRef?.goForward()
                        },
                        enabled = canGoForward,
                        modifier = Modifier.testTag("browser_forward_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = s.forward)
                    }
                    IconButton(
                        onClick = {
                            if (isLoading) webViewRef?.stopLoading()
                            else {
                                lastErrorText = null
                                if (urlBar == HOME_URL) navigateToInput(HOME_URL)
                                else webViewRef?.reload()
                            }
                        },
                        modifier = Modifier.testTag("browser_reload_stop_button")
                    ) {
                        Icon(
                            imageVector = if (isLoading) Icons.Outlined.Close else Icons.Outlined.Refresh,
                            contentDescription = if (isLoading) s.stop else s.browserReload
                        )
                    }
                    IconButton(
                        onClick = { navigateToInput(HOME_URL) },
                        modifier = Modifier.testTag("browser_home_button")
                    ) {
                        Icon(Icons.Outlined.Home, contentDescription = s.browserHome)
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // Prominent Mode A (Normal Browser View) / Mode B (Raw Response View) toggle
                    FilterChip(
                        selected = !rawMode,
                        onClick = { BrowserSessionHolder.setRawMode(false) },
                        leadingIcon = {
                            Icon(Icons.Outlined.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(s.browserModeRendered, maxLines = 1) },
                        modifier = Modifier.testTag("browser_mode_rendered_chip")
                    )
                    FilterChip(
                        selected = rawMode,
                        onClick = {
                            BrowserSessionHolder.setRawMode(true)
                            if (matchingHistory == null) captureDomSnapshot()
                        },
                        leadingIcon = {
                            Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(s.browserModeRaw, maxLines = 1) },
                        modifier = Modifier.testTag("browser_mode_raw_chip")
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    if (!proxyRunning) {
                        OutlinedButton(
                            onClick = { vm.toggleProxy() },
                            modifier = Modifier.height(40.dp).testTag("browser_start_proxy_btn")
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp), tint = BurpOrange)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(s.browserStartProxy, fontSize = 11.sp, color = BurpOrange, maxLines = 1)
                        }
                    } else {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            PillTag(text = "PROXY ${cfg.bindHost}:${cfg.port}", color = EmeraldOk)
                        }
                    }
                }
            }
        }

        if (isLoading && loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                color = BurpOrange,
                modifier = Modifier.fillMaxWidth().height(3.dp)
            )
        }

        // Main container keeping WebView MOUNTED at all times so toggling Raw <-> Browser preserves state
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            AndroidView(
                modifier = Modifier.fillMaxSize().testTag("browser_webview"),
                factory = { ctx ->
                    val (wv, reusedOrRestored) = BrowserSessionHolder.obtainOrCreate(ctx) { view ->
                        view.apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setBackgroundColor(AndroidColor.parseColor("#0D111A"))

                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                @Suppress("DEPRECATION")
                                databaseEnabled = true
                                loadsImagesAutomatically = true
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                builtInZoomControls = true
                                displayZoomControls = false
                                setSupportMultipleWindows(false)
                                allowFileAccess = false
                                allowContentAccess = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                cacheMode = WebSettings.LOAD_DEFAULT
                                if (!userAgentString.contains("BurpDroid/1.0")) {
                                    userAgentString = "$userAgentString BurpDroid/1.0"
                                }
                            }

                            CookieManager.getInstance().apply {
                                setAcceptCookie(true)
                                setAcceptThirdPartyCookies(view, true)
                            }

                            setDownloadListener { downloadUrl, userAgent, contentDisposition, mimetype, _ ->
                                enqueueBrowserDownload(context, downloadUrl, userAgent, contentDisposition, mimetype)
                                vm.showToast("${s.browserDownloadStarted}: ${URLUtil.guessFileName(downloadUrl, contentDisposition, mimetype)}")
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(v: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                    isLoading = newProgress in 1..99
                                }

                                override fun onReceivedTitle(v: WebView?, title: String?) {
                                    if (!title.isNullOrBlank()) BrowserSessionHolder.setPageTitle(title)
                                }

                                override fun onJsAlert(v: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                                    if (result != null) {
                                        pendingJs = JsAlertPrompt(message.orEmpty(), result, isConfirm = false)
                                        return true
                                    }
                                    return false
                                }

                                override fun onJsConfirm(v: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                                    if (result != null) {
                                        pendingJs = JsAlertPrompt(message.orEmpty(), result, isConfirm = true)
                                        return true
                                    }
                                    return false
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(v: WebView?, request: WebResourceRequest?): Boolean {
                                    val nextUrl = request?.url?.toString() ?: return false
                                    if (nextUrl == HOME_URL) {
                                        v?.loadDataWithBaseURL(HOME_URL, homeHtml, "text/html", "UTF-8", null)
                                        return true
                                    }
                                    if (nextUrl.startsWith("http://", true) || nextUrl.startsWith("https://", true)) {
                                        lastErrorText = null
                                        return false
                                    }
                                    return true
                                }

                                override fun onPageStarted(v: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                    if (!url.isNullOrBlank()) {
                                        BrowserSessionHolder.setUrlBar(url)
                                        urlInput = url
                                    }
                                    isLoading = true
                                    lastErrorText = null
                                    BrowserSessionHolder.setNavState(v?.canGoBack() == true, v?.canGoForward() == true)
                                }

                                override fun onPageFinished(v: WebView?, url: String?) {
                                    if (!url.isNullOrBlank()) {
                                        BrowserSessionHolder.setUrlBar(url)
                                        urlInput = url
                                    }
                                    isLoading = false
                                    loadProgress = 100
                                    BrowserSessionHolder.setNavState(v?.canGoBack() == true, v?.canGoForward() == true)
                                    CookieManager.getInstance().flush()
                                    if (BrowserSessionHolder.rawMode.value && matchingHistory == null) captureDomSnapshot()
                                }

                                override fun onReceivedError(
                                    v: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        isLoading = false
                                        lastErrorUrl = request.url?.toString()
                                        lastErrorText = "${error?.description ?: "Network error"} (code ${error?.errorCode ?: -1})"
                                    }
                                }

                                override fun onReceivedSslError(
                                    v: WebView?,
                                    handler: SslErrorHandler?,
                                    error: SslError?
                                ) {
                                    // NEVER silently bypass SSL validation. Always prompt the user explicitly.
                                    if (handler != null && error != null) {
                                        pendingSsl = PendingSslPrompt(
                                            handler = handler,
                                            url = error.url.orEmpty(),
                                            primaryError = error.primaryError,
                                            issuer = error.certificate?.issuedBy?.dName.orEmpty()
                                        )
                                    } else {
                                        handler?.cancel()
                                    }
                                }
                            }
                        }
                    }
                    webViewRef = wv
                    BrowserSessionHolder.setNavState(wv.canGoBack(), wv.canGoForward())
                    if (!reusedOrRestored) {
                        wv.loadDataWithBaseURL(HOME_URL, homeHtml, "text/html", "UTF-8", null)
                    } else {
                        wv.post {
                            val sy = BrowserSessionHolder.scrollY.value
                            if (sy > 0 && wv.scrollY == 0) wv.scrollTo(0, sy)
                        }
                    }
                    wv
                }
            )

            // Mode B: Raw Response View Overlay (preserves underlying WebView state completely!)
            if (rawMode) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("browser_raw_response_overlay")
                ) {
                    val rec = matchingHistory
                    val rawHeadersText = rec?.responseHeaders.orEmpty()
                    val rawBodyText = when {
                        rec != null -> rec.responseBody
                        domSnapshot.isNotBlank() -> domSnapshot
                        else -> ""
                    }
                    val sourceBadge = when {
                        rec != null -> s.browserRawFromProxy
                        domSnapshot.isNotBlank() -> s.browserRawFromDom
                        else -> s.browserRawEmpty
                    }
                    val sourceColor = if (rec != null) EmeraldOk else AmberWarn

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, sourceColor.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = s.browserRawSourceTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (rec != null) {
                                        MethodBadge(rec.method)
                                        StatusBadge(rec.statusCode)
                                    }
                                }
                                PillTag(sourceBadge, sourceColor)
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = urlBar,
                                        fontFamily = MonoFontFamily,
                                        fontSize = 11.sp,
                                        color = CyberCyan,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { BrowserSessionHolder.setRawMode(false) },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Outlined.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(s.browserModeRendered, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            if (rec != null) {
                                                val full = buildString {
                                                    appendLine("HTTP/1.1 ${rec.statusCode}")
                                                    if (rawHeadersText.isNotBlank()) appendLine(rawHeadersText)
                                                    appendLine()
                                                    append(rawBodyText)
                                                }
                                                ShareHelper.copyToClipboard(context, s.browserRawSourceTitle, full)
                                            } else {
                                                ShareHelper.copyToClipboard(context, s.browserRawSourceTitle, rawBodyText)
                                            }
                                        },
                                        enabled = rawBodyText.isNotBlank() || rawHeadersText.isNotBlank(),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(s.copy, maxLines = 1)
                                    }
                                    if (rec != null) {
                                        Button(
                                            onClick = { vm.sendToRepeater(rec) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = BurpOrange,
                                                contentColor = Color(0xFF1A0900)
                                            ),
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(s.sendToRepeater, fontWeight = FontWeight.Bold, maxLines = 1)
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = { captureDomSnapshot() },
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(s.refresh, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }

                        if (rec != null && rawHeadersText.isNotBlank()) {
                            Text(s.headersLabel, style = MaterialTheme.typography.titleSmall, color = CyberCyan)
                            CodePanel(
                                text = "HTTP/1.1 ${rec.statusCode}\n$rawHeadersText",
                                language = SyntaxLanguage.HTTP,
                                showToolbar = true,
                                showLineNumbers = false,
                                defaultLightTheme = syntaxLight,
                                copyLabel = s.headersLabel
                            )
                        }

                        if (rawBodyText.isNotBlank()) {
                            Text(s.bodyLabel, style = MaterialTheme.typography.titleSmall, color = BurpOrange)
                            CodePanel(
                                text = rawBodyText,
                                language = SyntaxLanguage.AUTO,
                                contentType = rec?.mimeType.orEmpty().ifBlank { if (rec == null) "text/html" else "" },
                                showToolbar = true,
                                showLineNumbers = true,
                                defaultLightTheme = syntaxLight,
                                copyLabel = s.bodyLabel
                            )
                        } else {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, BorderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = s.browserRawEmpty,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Network Error Overlay (shown only in Mode A)
            if (!rawMode && lastErrorText != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, CoralRed.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(20.dp)
                        .fillMaxWidth()
                        .testTag("browser_error_overlay")
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = CoralRed, modifier = Modifier.size(34.dp))
                        Text(s.browserErrorTitle, style = MaterialTheme.typography.titleMedium, color = CoralRed)
                        if (!lastErrorUrl.isNullOrBlank()) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    lastErrorUrl!!,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    color = CyberCyan,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Text(lastErrorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val retryUrl = lastErrorUrl ?: urlBar
                                    lastErrorText = null
                                    navigateToInput(retryUrl)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = BurpOrange, contentColor = Color(0xFF1A0900))
                            ) {
                                Text(s.retry, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(onClick = {
                                lastErrorText = null
                                navigateToInput(HOME_URL)
                            }) {
                                Text(s.browserHome)
                            }
                        }
                    }
                }
            }
        }
    }

    // Explicit SSL Error Dialog (never silent bypass)
    pendingSsl?.let { prompt ->
        val errLabel = when (prompt.primaryError) {
            SslError.SSL_UNTRUSTED -> "SSL_UNTRUSTED"
            SslError.SSL_EXPIRED -> "SSL_EXPIRED"
            SslError.SSL_IDMISMATCH -> "SSL_IDMISMATCH"
            SslError.SSL_NOTYETVALID -> "SSL_NOTYETVALID"
            SslError.SSL_DATE_INVALID -> "SSL_DATE_INVALID"
            else -> "TLS_ERROR (${prompt.primaryError})"
        }
        AlertDialog(
            onDismissRequest = {
                prompt.handler.cancel()
                pendingSsl = null
            },
            icon = { Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = CoralRed) },
            title = { Text(s.browserSslTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(prompt.url, fontFamily = MonoFontFamily, fontSize = 11.sp, color = CyberCyan)
                    }
                    PillTag(errLabel, CoralRed)
                    if (prompt.issuer.isNotBlank()) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                "Issuer: ${prompt.issuer}",
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(s.browserSslWarning, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        prompt.handler.proceed()
                        pendingSsl = null
                    },
                    modifier = Modifier.testTag("ssl_proceed_once_btn")
                ) {
                    Text(s.browserSslProceedOnce, color = AmberWarn)
                }
            },
            dismissButton = {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TextButton(onClick = {
                        scope.launch {
                            val pem = vm.getCaPem()
                            ShareHelper.shareTextFile(context, "burpdroid_ca.pem", pem, "application/x-pem-file")
                        }
                    }) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(s.exportPem, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            prompt.handler.cancel()
                            pendingSsl = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldOk, contentColor = Color(0xFF002116)),
                        modifier = Modifier.testTag("ssl_cancel_safe_btn")
                    ) {
                        Text(s.browserSslCancel, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        )
    }

    // JS Alert / Confirm Dialog
    pendingJs?.let { prompt ->
        AlertDialog(
            onDismissRequest = {
                prompt.result.cancel()
                pendingJs = null
            },
            title = { Text(pageTitle) },
            text = { Text(prompt.message) },
            confirmButton = {
                Button(onClick = {
                    prompt.result.confirm()
                    pendingJs = null
                }) {
                    Text(if (s.isRtl) "موافق" else "OK")
                }
            },
            dismissButton = if (prompt.isConfirm) {
                {
                    TextButton(onClick = {
                        prompt.result.cancel()
                        pendingJs = null
                    }) {
                        Text(s.cancel)
                    }
                }
            } else null
        )
    }
}

private fun enqueueBrowserDownload(
    context: Context,
    url: String,
    userAgent: String,
    contentDisposition: String,
    mimeType: String
) {
    try {
        val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
        val req = DownloadManager.Request(Uri.parse(url)).apply {
            setMimeType(mimeType)
            addRequestHeader("User-Agent", userAgent)
            val cookie = CookieManager.getInstance().getCookie(url)
            if (!cookie.isNullOrBlank()) addRequestHeader("Cookie", cookie)
            setTitle(fileName)
            setDescription("Downloaded via BurpDroid Browser")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
        }
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        dm.enqueue(req)
    } catch (_: Exception) {
        // Fallback silently ignored if DownloadManager unavailable on restricted profile
    }
}

private fun buildBrowserHomeHtml(host: String, port: Int, proxyRunning: Boolean, isRtl: Boolean): String {
    val dir = if (isRtl) "rtl" else "ltr"
    val statusColor = if (proxyRunning) "#10B981" else "#F59E0B"
    val statusLabel = if (proxyRunning) {
        if (isRtl) "الوكيل نشط: $host:$port" else "Proxy Active: $host:$port"
    } else {
        if (isRtl) "الوكيل متوقف — اضغط تشغيل الوكيل بالأعلى" else "Proxy Stopped — tap Start Proxy above"
    }
    val heading = if (isRtl) "متصفح BurpDroid المدمج" else "BurpDroid Integrated Browser"
    val sub = if (isRtl) {
        "جميع طلبات HTTP/HTTPS تمر عبر محرك الوكيل وتُسجَّل مباشرة في سجل الحركة."
    } else {
        "All HTTP/HTTPS traffic routes through BurpDroid's proxy engine and logs directly to HTTP History."
    }
    val quickTitle = if (isRtl) "روابط اختبار سريعة" else "Quick Lab Targets"
    return """
<!DOCTYPE html>
<html dir="$dir">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0" />
<title>BurpDroid Browser</title>
<style>
  body { background:#0D111A; color:#E2E8F0; font-family:system-ui,-apple-system,sans-serif; margin:0; padding:24px 18px; }
  .card { background:#151B28; border:1px solid #263147; border-radius:14px; padding:18px; margin-bottom:14px; }
  h1 { color:#F97316; font-size:22px; margin:0 0 8px 0; }
  p { color:#94A3B8; font-size:14px; line-height:1.5; margin:0; }
  .badge { display:inline-block; margin-top:12px; padding:6px 12px; border-radius:999px; font-family:monospace; font-size:12px; font-weight:bold; color:#0D111A; background:$statusColor; }
  h2 { font-size:14px; color:#22D3EE; margin:0 0 10px 0; }
  .grid { display:grid; grid-template-columns:1fr 1fr; gap:10px; }
  a.tile { display:block; background:#0D111A; border:1px solid #263147; border-radius:10px; padding:12px; color:#E2E8F0; text-decoration:none; font-size:13px; }
  a.tile span { display:block; color:#22D3EE; font-family:monospace; font-size:11px; margin-top:4px; }
</style>
</head>
<body>
  <div class="card">
    <h1>$heading</h1>
    <p>$sub</p>
    <div class="badge">$statusLabel</div>
  </div>
  <div class="card">
    <h2>$quickTitle</h2>
    <div class="grid">
      <a class="tile" href="http://httpbin.org/get">httpbin GET<span>HTTP</span></a>
      <a class="tile" href="https://httpbin.org/anything">httpbin TLS<span>HTTPS</span></a>
      <a class="tile" href="http://example.com/">example.com<span>HTTP</span></a>
      <a class="tile" href="http://10.0.2.2:8080/WebGoat">WebGoat Lab<span>10.0.2.2</span></a>
    </div>
  </div>
</body>
</html>
""".trimIndent()
}
