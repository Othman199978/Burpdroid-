package com.example.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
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
            upstreamPass = prefs.getString(KEY_UPSTREAM_PASS, "") ?: ""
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
    }
}
