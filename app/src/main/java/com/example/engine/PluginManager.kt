package com.example.engine

import com.example.common.BurpDroidPlugin
import com.example.common.PluginHookResult
import com.example.common.PluginMessageContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class RegisteredPluginState(
    val plugin: BurpDroidPlugin,
    val enabled: Boolean,
    val invocationCount: Int = 0
)

/**
 * In-process plugin host. Only registered Kotlin implementations are executed —
 * no external dynamic code loading (.dex/.jar/.so) is permitted on Android.
 */
class PluginManager {

    private val _plugins = MutableStateFlow<List<RegisteredPluginState>>(
        listOf(
            RegisteredPluginState(plugin = HeaderAuditLoggerPlugin(), enabled = false),
            RegisteredPluginState(plugin = RequestTaggingPlugin(), enabled = false)
        )
    )
    val plugins: StateFlow<List<RegisteredPluginState>> = _plugins.asStateFlow()

    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    fun register(plugin: BurpDroidPlugin, enabled: Boolean = false) {
        if (_plugins.value.any { it.plugin.id == plugin.id }) return
        _plugins.value = _plugins.value + RegisteredPluginState(plugin, enabled)
    }

    fun registerJsPluginFromManifest(
        manifestJson: String,
        scriptSource: String,
        executor: JsScriptExecutor,
        enabled: Boolean = false,
        timeoutMs: Long = JsPluginSandbox.HOOK_TIMEOUT_MS
    ): ManifestParseResult {
        val parsed = JsPluginManifestParser.parse(manifestJson)
        if (parsed.error != null || parsed.manifest == null) {
            appendLog("[PluginLoader] Rejected invalid manifest: ${parsed.error}")
            return parsed
        }
        parsed.warnings.forEach { w ->
            appendLog("[${parsed.manifest.name}] WARN: $w")
        }
        val jsPlugin = JsSandboxedPlugin(
            manifest = parsed.manifest,
            scriptSource = scriptSource,
            executor = executor,
            loadWarnings = parsed.warnings,
            timeoutMs = timeoutMs
        )
        register(jsPlugin, enabled = enabled)
        appendLog("[${parsed.manifest.name}] Loaded JS plugin (hooks=${parsed.supportedHooks.joinToString(",")}, enabled=$enabled)")
        return parsed
    }

    fun loadBundledJsPlugins(context: android.content.Context) {
        val executor = WebViewJsScriptExecutor(context)
        val am = context.assets
        val dirs = try {
            am.list(JsPluginSandbox.ASSETS_PLUGINS_DIR)
                ?.map { it.substringBefore('/').trim() }
                ?.filter { it.isNotEmpty() }
                ?.distinct()
                .orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
        dirs.forEach { dir ->
            try {
                val manifestRaw = am.open("${JsPluginSandbox.ASSETS_PLUGINS_DIR}/$dir/manifest.json")
                    .bufferedReader(Charsets.UTF_8).use { it.readText() }
                val parsed = JsPluginManifestParser.parse(manifestRaw)
                val entry = parsed.manifest?.entryFile ?: "plugin.js"
                val script = if (parsed.manifest != null) {
                    JsPluginSandbox.readBundledScript(context, dir, entry)
                } else ""
                registerJsPluginFromManifest(manifestRaw, script, executor, enabled = false)
            } catch (e: Exception) {
                appendLog("[PluginLoader] Failed to load asset plugin '$dir': ${e.message}")
            }
        }
    }

    private fun appendLog(entry: String) {
        _logs.value = (listOf(entry) + _logs.value).take(100)
    }

    fun setEnabled(pluginId: String, enabled: Boolean) {
        _plugins.value = _plugins.value.map {
            if (it.plugin.id == pluginId) it.copy(enabled = enabled) else it
        }
    }

    fun runRequestHooks(context: PluginMessageContext): PluginMessageContext {
        var current = context
        val newLogs = mutableListOf<String>()
        _plugins.value = _plugins.value.map { state ->
            if (!state.enabled) return@map state
            val res: PluginHookResult? = try {
                state.plugin.onRequest(current)
            } catch (e: Exception) {
                newLogs.add("[${state.plugin.name}] error: ${e.message}")
                null
            }
            if (res != null) {
                current = current.copy(
                    headers = res.modifiedHeaders ?: current.headers,
                    body = res.modifiedBody ?: current.body
                )
                res.logMessage?.let { newLogs.add("[${state.plugin.name}] $it") }
            }
            state.copy(invocationCount = state.invocationCount + 1)
        }
        if (newLogs.isNotEmpty()) _logs.value = (newLogs + _logs.value).take(100)
        return current
    }

    fun runResponseHooks(context: PluginMessageContext): PluginMessageContext {
        var current = context
        val newLogs = mutableListOf<String>()
        _plugins.value = _plugins.value.map { state ->
            if (!state.enabled) return@map state
            val res: PluginHookResult? = try {
                state.plugin.onResponse(current)
            } catch (e: Exception) {
                newLogs.add("[${state.plugin.name}] error: ${e.message}")
                null
            }
            if (res != null) {
                current = current.copy(
                    headers = res.modifiedHeaders ?: current.headers,
                    body = res.modifiedBody ?: current.body
                )
                res.logMessage?.let { newLogs.add("[${state.plugin.name}] $it") }
            }
            state.copy(invocationCount = state.invocationCount + 1)
        }
        if (newLogs.isNotEmpty()) _logs.value = (newLogs + _logs.value).take(100)
        return current
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }
}

private class HeaderAuditLoggerPlugin : BurpDroidPlugin {
    override val id = "builtin.header_logger"
    override val name = "Header Audit Logger"
    override val version = "1.1"
    override val author = "BurpDroid Built-in"
    override val apiVersion = "1.0"
    override val declaredPermissions = listOf("READ_REQUEST_HEADERS", "READ_RESPONSE_HEADERS", "WRITE_PLUGIN_LOG")
    override val description = "Logs authorization presence (never secret values) and content-type metadata passing through hooks."

    override fun onRequest(context: PluginMessageContext): PluginHookResult {
        val hasAuth = context.headers.keys.any { it.equals("authorization", ignoreCase = true) }
        return PluginHookResult(logMessage = "REQ ${context.method} ${context.url} (auth=$hasAuth)")
    }

    override fun onResponse(context: PluginMessageContext): PluginHookResult {
        return PluginHookResult(logMessage = "RESP ${context.statusCode} ${context.url} (${context.body.length}B)")
    }
}

private class RequestTaggingPlugin : BurpDroidPlugin {
    override val id = "builtin.qa_tagger"
    override val name = "QA Trace Header"
    override val version = "1.1"
    override val author = "BurpDroid Built-in"
    override val apiVersion = "1.0"
    override val declaredPermissions = listOf("MODIFY_REQUEST_HEADERS", "WRITE_PLUGIN_LOG")
    override val description = "Adds 'X-BurpDroid-Trace: qa' header to outgoing proxied requests."

    override fun onRequest(context: PluginMessageContext): PluginHookResult {
        val updated = context.headers.toMutableMap()
        updated["X-BurpDroid-Trace"] = "qa"
        return PluginHookResult(modifiedHeaders = updated, logMessage = "Tagged ${context.url}")
    }
}
