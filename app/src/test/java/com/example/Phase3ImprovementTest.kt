package com.example

import android.content.Context
import androidx.compose.ui.text.AnnotatedString
import androidx.test.core.app.ApplicationProvider
import com.example.common.HttpDirection
import com.example.common.InterceptAction
import com.example.common.InterceptedMessage
import com.example.common.ResourceCategory
import com.example.common.ResourceClassifier
import com.example.data.AppPreferences
import com.example.data.HttpHistoryEntity
import com.example.engine.InterceptManager
import com.example.engine.MagiskRootManager
import com.example.engine.RedirectedAppRule
import com.example.ui.components.SyntaxHighlightVisualTransformation
import com.example.ui.components.SyntaxHighlighter
import com.example.ui.components.SyntaxLanguage
import com.example.ui.i18n.AppStrings
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.lang.reflect.Modifier
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Phase3ImprovementTest {

    @Test
    fun `app strings EN and AR are completely populated with zero blanks`() {
        val stringGetters = AppStrings::class.java.declaredMethods.filter {
            it.parameterCount == 0 && it.name.startsWith("get") && it.returnType == String::class.java
        }
        assertTrue("Expected many localized string properties", stringGetters.size >= 180)
        stringGetters.forEach { getter ->
            val enVal = getter.invoke(AppStrings.EN) as String
            val arVal = getter.invoke(AppStrings.AR) as String
            assertTrue("EN string '${getter.name}' is blank", enVal.isNotBlank())
            assertTrue("AR string '${getter.name}' is blank", arVal.isNotBlank())
        }
        assertFalse(AppStrings.EN.isRtl)
        assertTrue(AppStrings.AR.isRtl)
        assertEquals("en", AppStrings.EN.languageCode)
        assertEquals("ar", AppStrings.AR.languageCode)
    }

    @Test
    fun `resource classifier accurately categorizes browser traffic`() {
        assertEquals(
            ResourceCategory.DOCUMENT,
            ResourceClassifier.classify("https://lab.local/index.html", "/index.html", "text/html; charset=UTF-8")
        )
        assertEquals(
            ResourceCategory.API_XHR,
            ResourceClassifier.classify("https://lab.local/status?var=callBack", "/status", "application/json")
        )
        assertEquals(
            ResourceCategory.FAVICON,
            ResourceClassifier.classify("https://lab.local/img/favicon.ico", "/img/favicon.ico", "")
        )
        assertEquals(
            ResourceCategory.SCRIPT,
            ResourceClassifier.classify("https://lab.local/js/templates.min.js", "/js/templates.min.js", "application/javascript")
        )
        assertEquals(
            ResourceCategory.STYLESHEET,
            ResourceClassifier.classify("https://lab.local/css/app.css", "/css/app.css", "text/css")
        )
        assertEquals(
            ResourceCategory.IMAGE,
            ResourceClassifier.classify("https://lab.local/img/logo.png", "/img/logo.png", "image/png")
        )
        assertEquals(
            ResourceCategory.FONT,
            ResourceClassifier.classify("https://lab.local/fonts/inter.woff2", "/fonts/inter.woff2", "font/woff2")
        )
        assertEquals(
            ResourceCategory.MEDIA,
            ResourceClassifier.classify("https://lab.local/video/demo.mp4", "/video/demo.mp4", "video/mp4")
        )
        assertTrue(ResourceCategory.SCRIPT.isStaticOrBackground)
        assertTrue(ResourceCategory.FAVICON.isStaticOrBackground)
        assertFalse(ResourceCategory.DOCUMENT.isStaticOrBackground)
        assertFalse(ResourceCategory.API_XHR.isStaticOrBackground)
        assertEquals("text/html", ResourceClassifier.shortMime("text/html; charset=UTF-8"))
    }

    @Test
    fun `syntax highlighter colors HTML XML JSON JS CSS and HTTP in dark and light themes`() {
        val samples = mapOf(
            SyntaxLanguage.HTML to "<!-- comment -->\n<div class=\"card\" data-id='42'><script>const x = 'hi';</script></div>",
            SyntaxLanguage.XML to "<?xml version=\"1.0\"?><note id='1'><to>QA</to></note>",
            SyntaxLanguage.JSON to "{\"ok\": true, \"count\": 12, \"msg\": \"hello\", \"empty\": null}",
            SyntaxLanguage.JAVASCRIPT to "// note\nfunction test() { const a = \"x\"; return 'y' + 42; }",
            SyntaxLanguage.CSS to "/* theme */\n.btn { color: #ff7a2f; padding: 12px; }",
            SyntaxLanguage.HTTP to "POST https://lab.local/api/login HTTP/1.1\nHost: lab.local\nContent-Type: application/json"
        )
        samples.forEach { (lang, code) ->
            val dark = SyntaxHighlighter.highlight(code, lang, lightTheme = false)
            val light = SyntaxHighlighter.highlight(code, lang, lightTheme = true)
            assertEquals("Length mismatch for $lang", code.length, dark.text.length)
            assertEquals("Light length mismatch for $lang", code.length, light.text.length)
            assertTrue("Expected colored spans for $lang", dark.spanStyles.isNotEmpty())
            val darkColors = dark.spanStyles.mapNotNull { it.item.color }.toSet()
            val lightColors = light.spanStyles.mapNotNull { it.item.color }.toSet()
            assertTrue("Expected multiple distinct colors for $lang", darkColors.size >= 2)
            assertNotEquals("Dark and light palettes should differ for $lang", darkColors, lightColors)

            val vt = SyntaxHighlightVisualTransformation(lang, "", lightTheme = false)
            val transformed = vt.filter(AnnotatedString(code))
            assertEquals(code.length, transformed.text.length)
            assertEquals(0, transformed.offsetMapping.originalToTransformed(0))
            assertEquals(code.length, transformed.offsetMapping.originalToTransformed(code.length))
        }
    }

    @Test
    fun `magisk root script builders use isolated BURPDROID_NAT chain and never flush OUTPUT`() {
        val enable = MagiskRootManager.buildEnableRedirectScript(uid = 10245, proxyPort = 8080, ownUid = 10199)
        assertTrue(enable.contains("BURPDROID_NAT"))
        assertTrue(enable.contains("--uid-owner 10245"))
        assertTrue(enable.contains("--uid-owner 10199 -j RETURN"))
        assertTrue(enable.contains("--to-ports 8080"))

        val disable = MagiskRootManager.buildDisableRedirectScript(uid = 10245, proxyPort = 8080)
        assertTrue(disable.contains("BURPDROID_NAT"))
        assertTrue(disable.contains("-D OUTPUT"))

        val cleanup = MagiskRootManager.buildCleanupChainScript(
            listOf(RedirectedAppRule(10245, "com.example.browser", "Browser", 8080))
        )
        assertTrue(cleanup.contains("iptables -t nat -F BURPDROID_NAT"))
        assertTrue(cleanup.contains("iptables -t nat -X BURPDROID_NAT"))
        assertFalse("Must NEVER flush global OUTPUT chain", cleanup.contains("-F OUTPUT"))

        assertEquals(
            "settings put global http_proxy 10.0.0.1:8888",
            MagiskRootManager.buildRestoreProxyScript("10.0.0.1:8888")
        )
        val clearScript = MagiskRootManager.buildRestoreProxyScript("")
        assertTrue(clearScript.contains("settings delete global http_proxy"))

        val rule = RedirectedAppRule(uid = 10300, packageName = "com.quetta.browser", label = "Quetta|Test", port = 8080)
        val parsed = MagiskRootManager.parseRedirectSpec(MagiskRootManager.formatRedirectSpec(rule))
        assertNotNull(parsed)
        assertEquals(10300, parsed!!.uid)
        assertEquals("com.quetta.browser", parsed.packageName)
        assertEquals(8080, parsed.port)
        assertNull(MagiskRootManager.parseRedirectSpec("invalid"))

        val moduleZip = MagiskRootManager.buildMagiskModuleZip("PEM", "deadbeef.0")
        val names = mutableSetOf<String>()
        ZipInputStream(ByteArrayInputStream(moduleZip)).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                names.add(e.name)
                e = zis.nextEntry
            }
        }
        assertTrue("Expected boot cleanup service.sh in Magisk module", "service.sh" in names)
        assertTrue("post-fs-data.sh" in names)
    }

    @Test(timeout = 10_000)
    fun `intercept manager supports edit method url headers body repeater copy and safe pass-through`() = runBlocking {
        withTimeout(8_000) {
            var enabledCallbackCount = 0
            val mgr = InterceptManager(initialEnabled = false) { enabledCallbackCount++ }
            mgr.setEnabled(true)
            assertEquals(1, enabledCallbackCount)

            val msg = InterceptedMessage(
                id = "req-1",
                direction = HttpDirection.REQUEST,
                method = "GET",
                url = "https://lab.local/api/items",
                headersText = "Host: lab.local",
                bodyText = "",
                sourceApp = "Quetta",
                resourceCategory = ResourceCategory.API_XHR
            )

            val decisionDeferred = async(start = CoroutineStart.UNDISPATCHED) { mgr.pauseForReview(msg) }
            mgr.queue.first { it.isNotEmpty() }

            val handoffDeferred = async(start = CoroutineStart.UNDISPATCHED) { mgr.repeaterHandoffs.first() }
            mgr.copyToRepeater(
                id = "req-1",
                editedHeaders = "Host: lab.local\nX-Test: 1",
                editedBody = "{\"a\":1}",
                editedMethod = "POST",
                editedUrl = "https://lab.local/api/items?edited=1"
            )
            val handoff = handoffDeferred.await()
            assertEquals("POST", handoff.method)
            assertEquals("https://lab.local/api/items?edited=1", handoff.url)
            assertEquals("Quetta", handoff.sourceApp)
            // Still paused in queue after copyToRepeater
            assertEquals(1, mgr.queue.value.size)

            mgr.resolve(
                id = "req-1",
                action = InterceptAction.FORWARD,
                editedHeaders = "Host: lab.local\nX-QA: yes",
                editedBody = "{\"ok\":true}",
                editedMethod = "PUT",
                editedUrl = "https://lab.local/api/items/2"
            )
            val decision = decisionDeferred.await()
            assertEquals(InterceptAction.FORWARD, decision.action)
            assertEquals("PUT", decision.editedMethod)
            assertEquals("https://lab.local/api/items/2", decision.editedUrl)
            assertTrue(mgr.queue.value.isEmpty())

            // Disabling Intercept auto-forwards pending messages
            val msg2 = msg.copy(id = "req-2")
            val d2 = async(start = CoroutineStart.UNDISPATCHED) { mgr.pauseForReview(msg2) }
            mgr.queue.first { it.any { item -> item.id == "req-2" } }
            mgr.setEnabled(false)
            assertEquals(InterceptAction.FORWARD, d2.await().action)
            assertTrue(mgr.queue.value.isEmpty())
        }
    }

    @Test
    fun `app preferences persists per-app selection syntax theme and network safety markers`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)

        prefs.setSelectedInterceptPackages(setOf("com.android.chrome", "net.quetta.browser"))
        assertEquals(
            setOf("com.android.chrome", "net.quetta.browser"),
            prefs.selectedInterceptPackages.value
        )
        prefs.toggleSelectedInterceptPackage("net.quetta.browser", false)
        assertEquals(setOf("com.android.chrome"), prefs.selectedInterceptPackages.value)

        prefs.setSyntaxLightTheme(true)
        assertTrue(prefs.syntaxLightTheme.value)
        prefs.setHistoryHideStatic(true)
        assertTrue(prefs.historyHideStatic.value)

        prefs.saveSystemProxyMarker(previousValue = "192.168.1.5:8888", appliedValue = "127.0.0.1:8080")
        assertTrue(prefs.hasAnyActiveSystemModification())
        assertTrue(prefs.hasRecordedPreviousSystemProxy())
        assertEquals("192.168.1.5:8888", prefs.getPreviousSystemProxy())
        assertEquals("127.0.0.1:8080", prefs.getAppliedSystemProxy())

        prefs.saveTempCaMarker(true, "deadbeef.0")
        assertTrue(prefs.isTempCaInstalled())
        assertEquals("deadbeef.0", prefs.getTempCaHashFile())

        prefs.clearSystemProxyMarker()
        prefs.saveTempCaMarker(false, "")
        prefs.saveActiveRedirectSpecs(emptySet())
        assertFalse(prefs.hasAnyActiveSystemModification())

        // Verify Room v2 entity defaults for new columns
        val entity = HttpHistoryEntity(
            projectId = 1L,
            method = "GET",
            url = "https://lab.local/",
            scheme = "https",
            host = "lab.local",
            port = 443,
            path = "/",
            isHttps = true,
            statusCode = 200,
            requestHeaders = "",
            requestBody = "",
            responseHeaders = "",
            responseBody = "",
            durationMs = 15L,
            contentLength = 100,
            contentType = "text/html",
            inScope = true,
            source = "PROXY"
        )
        assertEquals("OTHER", entity.resourceCategory)
        assertEquals("", entity.mimeType)
        assertEquals("", entity.sourceApp)
    }
}
