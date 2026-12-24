package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Retains the live embedded WebView instance and its navigation/UI state across Compose
 * screen and tab transitions so leaving the Browser tool never reloads or destroys the page.
 * Also supports Bundle save/restore for configuration or process recreation.
 */
object BrowserSessionHolder {
    const val HOME_URL = "about:burpdroid-home"

    @Volatile
    private var retainedWebView: WebView? = null
    private var savedBundle: Bundle? = null

    private val _urlBar = MutableStateFlow(HOME_URL)
    val urlBar: StateFlow<String> = _urlBar.asStateFlow()

    private val _pageTitle = MutableStateFlow("")
    val pageTitle: StateFlow<String> = _pageTitle.asStateFlow()

    private val _rawMode = MutableStateFlow(false)
    val rawMode: StateFlow<Boolean> = _rawMode.asStateFlow()

    private val _domSnapshot = MutableStateFlow("")
    val domSnapshot: StateFlow<String> = _domSnapshot.asStateFlow()

    private val _canGoBack = MutableStateFlow(false)
    val canGoBack: StateFlow<Boolean> = _canGoBack.asStateFlow()

    private val _canGoForward = MutableStateFlow(false)
    val canGoForward: StateFlow<Boolean> = _canGoForward.asStateFlow()

    private val _initialized = MutableStateFlow(false)
    val initialized: StateFlow<Boolean> = _initialized.asStateFlow()

    private val _scrollY = MutableStateFlow(0)
    val scrollY: StateFlow<Int> = _scrollY.asStateFlow()

    fun setUrlBar(url: String) { _urlBar.value = url }
    fun setPageTitle(title: String) { _pageTitle.value = title }
    fun setRawMode(raw: Boolean) { _rawMode.value = raw }
    fun setDomSnapshot(html: String) { _domSnapshot.value = html }
    fun setNavState(back: Boolean, forward: Boolean) {
        _canGoBack.value = back
        _canGoForward.value = forward
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun obtainOrCreate(
        context: Context,
        configure: (WebView) -> Unit
    ): Pair<WebView, Boolean> {
        val existing = retainedWebView
        if (existing != null) {
            (existing.parent as? ViewGroup)?.removeView(existing)
            configure(existing)
            return existing to true
        }
        val appCtx = context.applicationContext
        val wv = WebView(appCtx)
        configure(wv)
        val bundle = savedBundle
        var restored = false
        if (bundle != null) {
            try {
                restored = wv.restoreState(bundle) != null
            } catch (_: Exception) {
                restored = false
            }
        }
        retainedWebView = wv
        _initialized.value = true
        return wv to restored
    }

    fun persistSnapshot() {
        val wv = retainedWebView ?: return
        try {
            _scrollY.value = wv.scrollY
            val b = Bundle()
            wv.saveState(b)
            savedBundle = b
            CookieManager.getInstance().flush()
        } catch (_: Exception) {
            // Best-effort snapshot
        }
    }

    fun detachOnly(wv: WebView?) {
        persistSnapshot()
        if (wv != null) {
            (wv.parent as? ViewGroup)?.removeView(wv)
        }
    }

    fun peek(): WebView? = retainedWebView

    fun resetSession() {
        try {
            retainedWebView?.apply {
                stopLoading()
                clearHistory()
                destroy()
            }
        } catch (_: Exception) {}
        retainedWebView = null
        savedBundle = null
        _initialized.value = false
        _urlBar.value = HOME_URL
        _pageTitle.value = ""
        _rawMode.value = false
        _domSnapshot.value = ""
        _canGoBack.value = false
        _canGoForward.value = false
        _scrollY.value = 0
    }
}
