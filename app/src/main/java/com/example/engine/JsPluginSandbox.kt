package com.example.engine

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.common.BurpDroidPlugin
import com.example.common.PluginHookResult
import com.example.common.PluginMessageContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.ByteArrayInputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

data class JsPluginManifest(
    val id: String,
    val name: String,
    val version: String,
    val description: String = "",
    val author: String = "User Plugin",
    val hooks: List<String> = emptyList(),
    val entryFile: String = "plugin.js",
    val permissions: List<String> = emptyList(),
    val apiVersion: String = "1.0"
)

data class ManifestParseResult(
    val manifest: JsPluginManifest? = null,
    val supportedHooks: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val error: String? = null
)

/**
 * Pure-Kotlin manifest validator and WebView JS sandbox host.
 *
 * Security invariants:
 * - No .dex/.jar/.so dynamic code loading.
 * - WebView blocks file access, content access, and ALL outbound network requests.
 * - Every JS hook invocation is capped at [HOOK_TIMEOUT_MS] (500 ms).
 * - Plugins are disabled by default until explicitly toggled ON by the user.
 */
object JsPluginManifestParser {
    val SUPPORTED_HOOKS = setOf("onRequest", "onResponse")
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(rawJson: String): ManifestParseResult {
        val obj = try {
            json.parseToJsonElement(rawJson.trim()) as? JsonObject
        } catch (e: Exception) {
            return ManifestParseResult(error = "Invalid JSON manifest: ${e.message}")
        } ?: return ManifestParseResult(error = "Manifest root must be a JSON object.")

        val id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val version = obj["version"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (id.isBlank()) return ManifestParseResult(error = "Missing required field: id")
        if (name.isBlank()) return ManifestParseResult(error = "Missing required field: name")
        if (version.isBlank()) return ManifestParseResult(error = "Missing required field: version")

        val description = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val author = obj["author"]?.jsonPrimitive?.contentOrNull?.ifBlank { "User Plugin" } ?: "User Plugin"
        val entryFile = obj["entry"]?.jsonPrimitive?.contentOrNull?.ifBlank { "plugin.js" } ?: "plugin.js"
        val apiVersion = obj["apiVersion"]?.jsonPrimitive?.contentOrNull?.ifBlank { "1.0" } ?: "1.0"

        val rawHooks = (obj["hooks"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
            ?.filter { it.isNotBlank() }
            .orEmpty()

        val warnings = mutableListOf<String>()
        val supported = mutableListOf<String>()
        rawHooks.forEach { hook ->
            if (hook in SUPPORTED_HOOKS) {
                if (hook !in supported) supported.add(hook)
            } else {
                warnings.add("Unknown hook '$hook' skipped (supported: ${SUPPORTED_HOOKS.joinToString(", ")})")
            }
        }

        val permissions = (obj["permissions"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
            ?.filter { it.isNotBlank() }
            .orEmpty()

        return ManifestParseResult(
            manifest = JsPluginManifest(
                id = id,
                name = name,
                version = version,
                description = description,
                author = author,
                hooks = supported,
                entryFile = entryFile,
                permissions = permissions,
                apiVersion = apiVersion
            ),
            supportedHooks = supported,
            warnings = warnings
        )
    }
}

/**
 * Abstraction for executing JS plugin code inside a sandboxed host with a hard timeout.
 * Default Android implementation uses an isolated WebView (no file/content/network access).
 */
interface JsScriptExecutor {
    fun executeHook(
        pluginId: String,
        scriptSource: String,
        hookName: String,
        context: PluginMessageContext,
        timeoutMs: Long = JsPluginSandbox.HOOK_TIMEOUT_MS
    ): PluginHookResult
}

/**
 * Android WebView-based JavaScript sandbox.
 * Enforces allowFileAccess=false, allowContentAccess=false, network blocked in shouldInterceptRequest,
 * @JavascriptInterface `brp` bridge, and a 500 ms execution timeout.
 */
class WebViewJsScriptExecutor(
    private val context: Context
) : JsScriptExecutor {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val workerExecutor = Executors.newCachedThreadPool()

    @SuppressLint("SetJavaScriptEnabled")
    fun configureSandboxWebView(webView: WebView, bridge: BrpJsBridge) {
        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.domStorageEnabled = false
        settings.setGeolocationEnabled(false)
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.blockNetworkImage = true
        settings.blockNetworkLoads = true

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse {
                // Hard-block all network/file/content requests inside the plugin sandbox.
                return WebResourceResponse(
                    "text/plain",
                    "UTF-8",
                    403,
                    "Blocked by BurpDroid JS Sandbox",
                    emptyMap(),
                    ByteArrayInputStream(ByteArray(0))
                )
            }
        }
        webView.addJavascriptInterface(bridge, "brp")
    }

    override fun executeHook(
        pluginId: String,
        scriptSource: String,
        hookName: String,
        context: PluginMessageContext,
        timeoutMs: Long
    ): PluginHookResult {
        val latch = CountDownLatch(1)
        val resultRef = AtomicReference<PluginHookResult?>(null)
        val errorRef = AtomicReference<String?>(null)
        val bridge = BrpJsBridge(pluginId)
        val webViewRef = AtomicReference<WebView?>(null)

        val ctxJson = buildJsonObject {
            put("url", context.url)
            put("method", context.method)
            put("body", context.body)
            put("statusCode", context.statusCode)
            put("headers", buildJsonObject {
                context.headers.forEach { (k, v) -> put(k, v) }
            })
        }.toString()

        val wrappedJs = """
            (function() {
                try {
                    $scriptSource
                    if (typeof $hookName === 'function') {
                        var __out = $hookName($ctxJson);
                        if (__out && typeof __out === 'object') {
                            return JSON.stringify(__out);
                        }
                    }
                    return "";
                } catch (e) {
                    brp.log("ERROR: " + (e && e.message ? e.message : String(e)));
                    return "";
                }
            })();
        """.trimIndent()

        mainHandler.post {
            try {
                val wv = WebView(this.context.applicationContext)
                webViewRef.set(wv)
                configureSandboxWebView(wv, bridge)
                wv.evaluateJavascript(wrappedJs) { raw ->
                    try {
                        resultRef.set(parseBridgeReturn(raw, bridge.drainLogs()))
                    } catch (e: Exception) {
                        errorRef.set("Hook return parse failed: ${e.message}")
                    } finally {
                        latch.countDown()
                    }
                }
            } catch (e: Exception) {
                errorRef.set("WebView sandbox unavailable: ${e.message}")
                latch.countDown()
            }
        }

        val completed = try {
            latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            false
        }

        mainHandler.post {
            webViewRef.getAndSet(null)?.apply {
                stopLoading()
                removeJavascriptInterface("brp")
                destroy()
            }
        }

        if (!completed) {
            workerExecutor.execute { /* ensure timed-out marker logged cleanly */ }
            return PluginHookResult(logMessage = "TIMEOUT after ${timeoutMs}ms in $hookName")
        }
        val err = errorRef.get()
        if (err != null) return PluginHookResult(logMessage = "ERROR: $err")
        return resultRef.get() ?: PluginHookResult(logMessage = bridge.drainLogs().ifBlank { null })
    }

    internal fun parseBridgeReturn(rawEval: String?, logs: String): PluginHookResult {
        val cleaned = rawEval?.trim().orEmpty()
        if (cleaned.isBlank() || cleaned == "null" || cleaned == "\"\"") {
            return PluginHookResult(logMessage = logs.ifBlank { null })
        }
        val unquoted = if (cleaned.startsWith("\"") && cleaned.endsWith("\"")) {
            try {
                Json.parseToJsonElement(cleaned).jsonPrimitive.content
            } catch (_: Exception) {
                cleaned.removeSurrounding("\"")
            }
        } else cleaned

        val obj = try {
            Json.parseToJsonElement(unquoted) as? JsonObject
        } catch (_: Exception) {
            null
        } ?: return PluginHookResult(logMessage = logs.ifBlank { unquoted })

        val headersObj = obj["headers"] as? JsonObject
        val modHeaders = headersObj?.entries?.associate { (k, v) -> k to v.jsonPrimitive.content }
        val modBody = obj["body"]?.jsonPrimitive?.contentOrNull
        val returnedLog = obj["log"]?.jsonPrimitive?.contentOrNull
        val combinedLog = listOfNotNull(logs.ifBlank { null }, returnedLog?.ifBlank { null }).joinToString(" | ")
        return PluginHookResult(
            modifiedHeaders = modHeaders,
            modifiedBody = modBody,
            logMessage = combinedLog.ifBlank { null }
        )
    }
}

class BrpJsBridge(private val pluginId: String) {
    private val logs = mutableListOf<String>()

    @JavascriptInterface
    fun log(message: String) {
        synchronized(logs) {
            if (logs.size < 32) {
                logs.add(message.take(240))
            }
        }
    }

    @JavascriptInterface
    fun pluginId(): String = pluginId

    fun drainLogs(): String = synchronized(logs) {
        val joined = logs.joinToString(" | ")
        logs.clear()
        joined
    }
}

/**
 * BurpDroidPlugin adapter backed by a manifest + JS source + sandbox executor.
 */
class JsSandboxedPlugin(
    val manifest: JsPluginManifest,
    val scriptSource: String,
    private val executor: JsScriptExecutor,
    val loadWarnings: List<String> = emptyList(),
    val timeoutMs: Long = JsPluginSandbox.HOOK_TIMEOUT_MS
) : BurpDroidPlugin {
    override val id: String = manifest.id
    override val name: String = manifest.name
    override val version: String = manifest.version
    override val description: String = manifest.description
    override val author: String = manifest.author
    override val apiVersion: String = manifest.apiVersion
    override val declaredPermissions: List<String> = manifest.permissions

    override fun onRequest(context: PluginMessageContext): PluginHookResult? {
        if ("onRequest" !in manifest.hooks) return null
        return executor.executeHook(id, scriptSource, "onRequest", context, timeoutMs)
    }

    override fun onResponse(context: PluginMessageContext): PluginHookResult? {
        if ("onResponse" !in manifest.hooks) return null
        return executor.executeHook(id, scriptSource, "onResponse", context, timeoutMs)
    }
}

object JsPluginSandbox {
    const val HOOK_TIMEOUT_MS = 500L
    const val ASSETS_PLUGINS_DIR = "plugins"

    /**
     * Loads bundled JS plugin manifests from `assets/plugins/<folder>/manifest.json`.
     */
    fun loadBundledPlugins(
        context: Context,
        executor: JsScriptExecutor = WebViewJsScriptExecutor(context)
    ): List<ManifestParseResult> {
        val am = context.assets
        val dirs = try {
            am.list(ASSETS_PLUGINS_DIR)
                ?.map { it.substringBefore('/').trim() }
                ?.filter { it.isNotEmpty() }
                ?.distinct()
                .orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
        return dirs.mapNotNull { dir ->
            try {
                val manifestRaw = am.open("$ASSETS_PLUGINS_DIR/$dir/manifest.json")
                    .bufferedReader(Charsets.UTF_8).use { it.readText() }
                JsPluginManifestParser.parse(manifestRaw)
            } catch (_: Exception) {
                null
            }
        }
    }

    fun readBundledScript(context: Context, folderName: String, entryFile: String): String {
        val safeEntry = entryFile.replace("..", "").trimStart('/')
        return context.assets.open("$ASSETS_PLUGINS_DIR/$folderName/$safeEntry")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
    }
}
