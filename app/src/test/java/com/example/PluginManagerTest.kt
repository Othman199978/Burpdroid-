package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.common.PluginHookResult
import com.example.common.PluginMessageContext
import com.example.engine.JsPluginManifestParser
import com.example.engine.JsScriptExecutor
import com.example.engine.PluginManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PluginManagerTest {

    @Test
    fun manifestParser_parsesValidManifest() {
        val raw = """
            {
              "id": "demo.plugin",
              "name": "Demo Plugin",
              "version": "1.2.3",
              "hooks": ["onRequest", "onResponse"],
              "permissions": ["READ_REQUEST_HEADERS"]
            }
        """.trimIndent()
        val res = JsPluginManifestParser.parse(raw)
        assertNull(res.error)
        assertNotNull(res.manifest)
        assertEquals("demo.plugin", res.manifest?.id)
        assertEquals(listOf("onRequest", "onResponse"), res.supportedHooks)
        assertTrue(res.warnings.isEmpty())
    }

    @Test
    fun manifestParser_rejectsInvalidOrIncompleteManifest() {
        val badJson = JsPluginManifestParser.parse("{not valid json")
        assertNotNull(badJson.error)

        val missingName = JsPluginManifestParser.parse("""{"id":"x","version":"1.0"}""")
        assertNotNull(missingName.error)
        assertTrue(missingName.error.orEmpty().contains("name"))
    }

    @Test
    fun unknownHook_warnsAndIsSkipped() {
        val manager = PluginManager()
        val manifest = """
            {
              "id": "demo.unknown_hook",
              "name": "Unknown Hook Test",
              "version": "1.0",
              "hooks": ["onRequest", "onMagicEvent"]
            }
        """.trimIndent()
        val executor = object : JsScriptExecutor {
            override fun executeHook(
                pluginId: String,
                scriptSource: String,
                hookName: String,
                context: PluginMessageContext,
                timeoutMs: Long
            ) = PluginHookResult(logMessage = "executed:$hookName")
        }
        val res = manager.registerJsPluginFromManifest(manifest, "function onRequest(c){}", executor, enabled = false)
        assertNull(res.error)
        assertEquals(listOf("onRequest"), res.supportedHooks)
        assertEquals(1, res.warnings.size)
        assertTrue(res.warnings.first().contains("onMagicEvent"))
        assertTrue(manager.logs.value.any { it.contains("WARN:") && it.contains("onMagicEvent") })
    }

    @Test
    fun disabledPlugin_isNeverExecuted() {
        var calls = 0
        val executor = object : JsScriptExecutor {
            override fun executeHook(
                pluginId: String,
                scriptSource: String,
                hookName: String,
                context: PluginMessageContext,
                timeoutMs: Long
            ): PluginHookResult {
                calls++
                return PluginHookResult(logMessage = "called")
            }
        }
        val manager = PluginManager()
        val manifest = """{"id":"demo.disabled","name":"Disabled","version":"1.0","hooks":["onRequest"]}"""
        manager.registerJsPluginFromManifest(manifest, "", executor, enabled = false)

        manager.runRequestHooks(PluginMessageContext("http://127.0.0.1/", "GET", emptyMap(), ""))
        assertEquals(0, calls)
    }

    @Test
    fun slowPlugin_hits500msTimeout() {
        val executor = object : JsScriptExecutor {
            override fun executeHook(
                pluginId: String,
                scriptSource: String,
                hookName: String,
                context: PluginMessageContext,
                timeoutMs: Long
            ): PluginHookResult {
                val pool = Executors.newSingleThreadExecutor()
                val future = pool.submit<String> {
                    while (!Thread.currentThread().isInterrupted) {
                        // simulates infinite loop inside JS hook
                    }
                    "done"
                }
                return try {
                    PluginHookResult(logMessage = future.get(timeoutMs, TimeUnit.MILLISECONDS))
                } catch (_: TimeoutException) {
                    future.cancel(true)
                    PluginHookResult(logMessage = "TIMEOUT after ${timeoutMs}ms in $hookName")
                } finally {
                    pool.shutdownNow()
                }
            }
        }
        val manager = PluginManager()
        val manifest = """{"id":"demo.loop","name":"Loop","version":"1.0","hooks":["onRequest"]}"""
        manager.registerJsPluginFromManifest(manifest, "while(true){}", executor, enabled = true, timeoutMs = 500L)

        val start = System.currentTimeMillis()
        manager.runRequestHooks(PluginMessageContext("http://127.0.0.1/", "GET", emptyMap(), ""))
        val elapsed = System.currentTimeMillis() - start

        assertTrue("Expected timeout <= 1500ms, got ${elapsed}ms", elapsed < 1500L)
        assertTrue(manager.logs.value.any { it.contains("TIMEOUT after 500ms") })
    }

    @Test
    fun bundledAssetManifest_loadsFromAssets() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val assetDirs = ctx.assets.list("plugins")?.toList().orEmpty()
        val manager = PluginManager()
        manager.loadBundledJsPlugins(ctx)
        assertTrue(
            "Expected js.header_logger in plugins. assetDirs=$assetDirs, plugins=${manager.plugins.value.map { it.plugin.id }}, logs=${manager.logs.value}",
            manager.plugins.value.any { it.plugin.id == "js.header_logger" && !it.enabled }
        )
    }
}
