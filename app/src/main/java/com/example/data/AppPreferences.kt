package com.example.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.common.CaptureFilterConfig
import com.example.common.ProxyConfig
import com.example.common.UpstreamProxyType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persists proxy settings, active project ID, and optional upstream proxy credentials
 * using EncryptedSharedPreferences (with safe standard SharedPreferences fallback on devices/robolectric).
 */
class AppPreferences(context: Context) {

    private val prefs: SharedPreferences = createSecurePrefs(context)

    private val _activeProjectId = MutableStateFlow(prefs.getLong(KEY_ACTIVE_PROJECT, 1L))
    val activeProjectId: StateFlow<Long> = _activeProjectId.asStateFlow()

    private val _proxyConfig = MutableStateFlow(loadProxyConfig())
    val proxyConfig: StateFlow<ProxyConfig> = _proxyConfig.asStateFlow()

    private val _autoAnalyze = MutableStateFlow(prefs.getBoolean(KEY_AUTO_ANALYZE, true))
    val autoAnalyze: StateFlow<Boolean> = _autoAnalyze.asStateFlow()

    private val _languageCode = MutableStateFlow(loadInitialLanguage())
    val languageCode: StateFlow<String> = _languageCode.asStateFlow()

    private val _selectedInterceptPackages = MutableStateFlow(
        prefs.getStringSet(KEY_SELECTED_INTERCEPT_PKGS, emptySet())?.toSet() ?: emptySet()
    )
    val selectedInterceptPackages: StateFlow<Set<String>> = _selectedInterceptPackages.asStateFlow()

    private val _historyHideStatic = MutableStateFlow(prefs.getBoolean(KEY_HISTORY_HIDE_STATIC, false))
    val historyHideStatic: StateFlow<Boolean> = _historyHideStatic.asStateFlow()

    private val _syntaxLightTheme = MutableStateFlow(prefs.getBoolean(KEY_SYNTAX_LIGHT_THEME, false))
    val syntaxLightTheme: StateFlow<Boolean> = _syntaxLightTheme.asStateFlow()

    private val _darkAppTheme = MutableStateFlow(prefs.getBoolean(KEY_DARK_APP_THEME, true))
    val darkAppTheme: StateFlow<Boolean> = _darkAppTheme.asStateFlow()

    private val _interceptEnabledPersisted = MutableStateFlow(prefs.getBoolean(KEY_INTERCEPT_ENABLED, false))
    val interceptEnabledPersisted: StateFlow<Boolean> = _interceptEnabledPersisted.asStateFlow()

    private val _captureFilterConfig = MutableStateFlow(
        CaptureFilterConfig.fromJson(prefs.getString(KEY_CAPTURE_FILTER_JSON, null))
    )
    val captureFilterConfig: StateFlow<CaptureFilterConfig> = _captureFilterConfig.asStateFlow()

    private val _showAllCaptures = MutableStateFlow(prefs.getBoolean(KEY_SHOW_ALL_CAPTURES, false))
    val showAllCaptures: StateFlow<Boolean> = _showAllCaptures.asStateFlow()

    private val _vpnCaptureAllApps = MutableStateFlow(prefs.getBoolean(KEY_VPN_CAPTURE_ALL, false))
    val vpnCaptureAllApps: StateFlow<Boolean> = _vpnCaptureAllApps.asStateFlow()

    private val _vpnDnsResolver = MutableStateFlow(prefs.getString(KEY_VPN_DNS_RESOLVER, "1.1.1.1") ?: "1.1.1.1")
    val vpnDnsResolver: StateFlow<String> = _vpnDnsResolver.asStateFlow()

    private val _vpnStrictQuicDropRoute = MutableStateFlow(prefs.getBoolean(KEY_VPN_STRICT_QUIC_ROUTE, false))
    val vpnStrictQuicDropRoute: StateFlow<Boolean> = _vpnStrictQuicDropRoute.asStateFlow()

    private fun loadInitialLanguage(): String {
        val saved = prefs.getString(KEY_LANGUAGE, null)
        if (saved == "ar" || saved == "en") return saved
        val sysLang = java.util.Locale.getDefault().language.lowercase()
        val initial = if (sysLang.startsWith("ar")) "ar" else "en"
        prefs.edit().putString(KEY_LANGUAGE, initial).apply()
        return initial
    }

    private fun createSecurePrefs(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                "burpdroid_secure_prefs",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            context.getSharedPreferences("burpdroid_prefs_fallback", Context.MODE_PRIVATE)
        }
    }

    private fun loadProxyConfig(): ProxyConfig {
        val typeName = prefs.getString(KEY_UPSTREAM_TYPE, UpstreamProxyType.NONE.name)
        val type = UpstreamProxyType.entries.firstOrNull { it.name == typeName } ?: UpstreamProxyType.NONE
        return ProxyConfig(
            bindHost = prefs.getString(KEY_BIND_HOST, "127.0.0.1") ?: "127.0.0.1",
            port = prefs.getInt(KEY_PORT, 8080),
            connectTimeoutMs = prefs.getInt(KEY_CONNECT_TIMEOUT, 15_000),
            readTimeoutMs = prefs.getInt(KEY_READ_TIMEOUT, 30_000),
            keepAlive = prefs.getBoolean(KEY_KEEP_ALIVE, true),
            upstreamType = type,
            upstreamHost = prefs.getString(KEY_UPSTREAM_HOST, "") ?: "",
            upstreamPort = prefs.getInt(KEY_UPSTREAM_PORT, 8888),
            upstreamUser = prefs.getString(KEY_UPSTREAM_USER, "") ?: "",
            upstreamPass = prefs.getString(KEY_UPSTREAM_PASS, "") ?: "",
            forceHttp11ClientSide = prefs.getBoolean(KEY_FORCE_HTTP11_CLIENT, true)
        )
    }

    fun setActiveProjectId(id: Long) {
        prefs.edit().putLong(KEY_ACTIVE_PROJECT, id).apply()
        _activeProjectId.value = id
    }

    fun updateProxyConfig(config: ProxyConfig) {
        prefs.edit()
            .putString(KEY_BIND_HOST, config.bindHost.trim().ifBlank { "127.0.0.1" })
            .putInt(KEY_PORT, config.port.coerceIn(1024, 65535))
            .putInt(KEY_CONNECT_TIMEOUT, config.connectTimeoutMs.coerceIn(1000, 120_000))
            .putInt(KEY_READ_TIMEOUT, config.readTimeoutMs.coerceIn(1000, 180_000))
            .putBoolean(KEY_KEEP_ALIVE, config.keepAlive)
            .putString(KEY_UPSTREAM_TYPE, config.upstreamType.name)
            .putString(KEY_UPSTREAM_HOST, config.upstreamHost.trim())
            .putInt(KEY_UPSTREAM_PORT, config.upstreamPort.coerceIn(1, 65535))
            .putString(KEY_UPSTREAM_USER, config.upstreamUser)
            .putString(KEY_UPSTREAM_PASS, config.upstreamPass)
            .putBoolean(KEY_FORCE_HTTP11_CLIENT, config.forceHttp11ClientSide)
            .apply()
        _proxyConfig.value = config
    }

    fun setAutoAnalyze(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_ANALYZE, enabled).apply()
        _autoAnalyze.value = enabled
    }

    fun setLanguageCode(code: String) {
        val normalized = if (code.lowercase().startsWith("ar")) "ar" else "en"
        prefs.edit().putString(KEY_LANGUAGE, normalized).apply()
        _languageCode.value = normalized
    }

    fun setInterceptEnabledPersisted(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_INTERCEPT_ENABLED, enabled).apply()
        _interceptEnabledPersisted.value = enabled
    }

    fun setHistoryHideStatic(hide: Boolean) {
        prefs.edit().putBoolean(KEY_HISTORY_HIDE_STATIC, hide).apply()
        _historyHideStatic.value = hide
    }

    fun setSyntaxLightTheme(light: Boolean) {
        prefs.edit().putBoolean(KEY_SYNTAX_LIGHT_THEME, light).apply()
        _syntaxLightTheme.value = light
    }

    fun setDarkAppTheme(dark: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_APP_THEME, dark).apply()
        _darkAppTheme.value = dark
    }

    fun setSelectedInterceptPackages(packages: Set<String>) {
        val clean = packages.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        prefs.edit().putStringSet(KEY_SELECTED_INTERCEPT_PKGS, clean).apply()
        _selectedInterceptPackages.value = clean
    }

    fun toggleSelectedInterceptPackage(packageName: String, enabled: Boolean) {
        val updated = _selectedInterceptPackages.value.toMutableSet()
        if (enabled) updated.add(packageName) else updated.remove(packageName)
        setSelectedInterceptPackages(updated)
    }

    fun updateCaptureFilterConfig(config: CaptureFilterConfig) {
        prefs.edit().putString(KEY_CAPTURE_FILTER_JSON, CaptureFilterConfig.toJson(config)).apply()
        _captureFilterConfig.value = config
    }

    fun resetCaptureFilterConfig() = updateCaptureFilterConfig(CaptureFilterConfig.defaults())

    fun setShowAllCaptures(showAll: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_ALL_CAPTURES, showAll).apply()
        _showAllCaptures.value = showAll
    }

    fun setVpnCaptureAllApps(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VPN_CAPTURE_ALL, enabled).apply()
        _vpnCaptureAllApps.value = enabled
    }

    fun setVpnDnsResolver(resolver: String) {
        val clean = resolver.trim().ifBlank { "1.1.1.1" }
        prefs.edit().putString(KEY_VPN_DNS_RESOLVER, clean).apply()
        _vpnDnsResolver.value = clean
    }

    fun setVpnStrictQuicDropRoute(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VPN_STRICT_QUIC_ROUTE, enabled).apply()
        _vpnStrictQuicDropRoute.value = enabled
    }

    // --- Network modification tracking (for crash/force-stop safe restoration) ---
    fun getAppliedSystemProxy(): String = prefs.getString(KEY_APPLIED_SYS_PROXY, "") ?: ""

    fun getPreviousSystemProxy(): String = prefs.getString(KEY_PREV_SYS_PROXY, "") ?: ""

    fun hasRecordedPreviousSystemProxy(): Boolean = prefs.getBoolean(KEY_HAS_PREV_SYS_PROXY, false)

    fun saveSystemProxyMarker(previousValue: String, appliedValue: String) {
        val editor = prefs.edit()
        if (!hasRecordedPreviousSystemProxy()) {
            editor.putString(KEY_PREV_SYS_PROXY, previousValue)
            editor.putBoolean(KEY_HAS_PREV_SYS_PROXY, true)
        }
        editor.putString(KEY_APPLIED_SYS_PROXY, appliedValue).commit()
    }

    fun clearSystemProxyMarker() {
        prefs.edit()
            .remove(KEY_APPLIED_SYS_PROXY)
            .remove(KEY_PREV_SYS_PROXY)
            .putBoolean(KEY_HAS_PREV_SYS_PROXY, false)
            .commit()
    }

    fun getActiveRedirectSpecs(): Set<String> =
        prefs.getStringSet(KEY_ACTIVE_REDIRECT_SPECS, emptySet())?.toSet() ?: emptySet()

    fun saveActiveRedirectSpecs(specs: Set<String>) {
        prefs.edit().putStringSet(KEY_ACTIVE_REDIRECT_SPECS, specs.toSet()).commit()
    }

    fun isTempCaInstalled(): Boolean = prefs.getBoolean(KEY_TEMP_CA_INSTALLED, false)

    fun getTempCaHashFile(): String = prefs.getString(KEY_TEMP_CA_HASH, "") ?: ""

    fun saveTempCaMarker(installed: Boolean, hashFile: String) {
        prefs.edit()
            .putBoolean(KEY_TEMP_CA_INSTALLED, installed)
            .putString(KEY_TEMP_CA_HASH, hashFile)
            .commit()
    }

    fun hasAnyActiveSystemModification(): Boolean {
        return getAppliedSystemProxy().isNotBlank() ||
            getActiveRedirectSpecs().isNotEmpty() ||
            isTempCaInstalled()
    }

    companion object {
        private const val KEY_ACTIVE_PROJECT = "active_project_id"
        private const val KEY_BIND_HOST = "proxy_bind_host"
        private const val KEY_PORT = "proxy_port"
        private const val KEY_CONNECT_TIMEOUT = "proxy_connect_timeout"
        private const val KEY_READ_TIMEOUT = "proxy_read_timeout"
        private const val KEY_KEEP_ALIVE = "proxy_keep_alive"
        private const val KEY_UPSTREAM_TYPE = "upstream_type"
        private const val KEY_UPSTREAM_HOST = "upstream_host"
        private const val KEY_UPSTREAM_PORT = "upstream_port"
        private const val KEY_UPSTREAM_USER = "upstream_user"
        private const val KEY_UPSTREAM_PASS = "upstream_pass"
        private const val KEY_AUTO_ANALYZE = "auto_analyze"
        private const val KEY_LANGUAGE = "app_language_code"
        private const val KEY_INTERCEPT_ENABLED = "intercept_enabled"
        private const val KEY_HISTORY_HIDE_STATIC = "history_hide_static"
        private const val KEY_SYNTAX_LIGHT_THEME = "syntax_light_theme"
        private const val KEY_DARK_APP_THEME = "dark_app_theme"
        private const val KEY_SELECTED_INTERCEPT_PKGS = "selected_intercept_pkgs"
        private const val KEY_APPLIED_SYS_PROXY = "applied_sys_proxy"
        private const val KEY_PREV_SYS_PROXY = "prev_sys_proxy"
        private const val KEY_HAS_PREV_SYS_PROXY = "has_prev_sys_proxy"
        private const val KEY_ACTIVE_REDIRECT_SPECS = "active_redirect_specs"
        private const val KEY_TEMP_CA_INSTALLED = "temp_ca_installed"
        private const val KEY_TEMP_CA_HASH = "temp_ca_hash"
        private const val KEY_CAPTURE_FILTER_JSON = "capture_filter_json"
        private const val KEY_SHOW_ALL_CAPTURES = "show_all_captures"
        private const val KEY_VPN_CAPTURE_ALL = "vpn_capture_all"
        private const val KEY_VPN_DNS_RESOLVER = "vpn_dns_resolver"
        private const val KEY_VPN_STRICT_QUIC_ROUTE = "vpn_strict_quic_route"
        private const val KEY_FORCE_HTTP11_CLIENT = "proxy_force_http11_client"
    }
}
