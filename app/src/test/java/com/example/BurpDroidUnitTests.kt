package com.example

import com.example.common.CodecMode
import com.example.common.ComparerEngine
import com.example.common.DecoderEngine
import com.example.common.DiffType
import com.example.common.HttpFormatters
import com.example.common.JwtInspector
import com.example.common.MatchReplaceRuleModel
import com.example.common.MatchReplaceTarget
import com.example.common.OpenApiParser
import com.example.common.ReportFindingItem
import com.example.common.ReportGenerator
import com.example.common.ScopeEngine
import com.example.common.ScopeRuleModel
import com.example.common.SequencerEngine
import com.example.data.HttpHistoryEntity
import com.example.engine.CertificateAuthority
import com.example.engine.MatchReplaceEngine
import com.example.engine.PassiveAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.Base64
import java.util.zip.GZIPOutputStream

class BurpDroidUnitTests {

    @Test
    fun `scope engine denies by default when empty`() {
        val eval = ScopeEngine.evaluate("https://example.com/api", emptyList())
        assertFalse(eval.isInScope)
    }

    @Test
    fun `scope engine enforces wildcard include and exclude override`() {
        val rules = listOf(
            ScopeRuleModel(pattern = "*.lab.local", isInclude = true, enabled = true),
            ScopeRuleModel(pattern = "admin.lab.local", isInclude = false, enabled = true)
        )
        assertTrue(ScopeEngine.evaluate("https://api.lab.local/v1", rules).isInScope)
        assertFalse(ScopeEngine.evaluate("https://admin.lab.local/login", rules).isInScope)
        assertFalse(ScopeEngine.evaluate("https://other.org/", rules).isInScope)
    }

    @Test
    fun `decoder engine round trips supported codecs`() {
        val sample = "hello <world> & 100%!"
        assertEquals(sample, DecoderEngine.decode(DecoderEngine.encode(sample, CodecMode.URL), CodecMode.URL))
        assertEquals(sample, DecoderEngine.decode(DecoderEngine.encode(sample, CodecMode.BASE64), CodecMode.BASE64))
        assertEquals(sample, DecoderEngine.decode(DecoderEngine.encode(sample, CodecMode.BASE64_URL), CodecMode.BASE64_URL))
        assertEquals(sample, DecoderEngine.decode(DecoderEngine.encode(sample, CodecMode.HEX), CodecMode.HEX))
        assertEquals(sample, DecoderEngine.decode(DecoderEngine.encode(sample, CodecMode.HTML), CodecMode.HTML))
        assertEquals(sample, DecoderEngine.decode(DecoderEngine.encode(sample, CodecMode.UNICODE), CodecMode.UNICODE))
    }

    @Test
    fun `jwt inspector flags alg none and expiry`() {
        val header = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"alg":"none","typ":"JWT"}""".toByteArray())
        val payload = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"sub":"qa-user","exp":1600000000}""".toByteArray())
        val info = JwtInspector.inspect("$header.$payload.", nowEpochSeconds = 1700000000L)
        assertTrue(info.validFormat)
        assertEquals("none", info.algorithm)
        assertTrue(info.isExpired)
        assertTrue(info.warnings.any { it.contains("none") })
    }

    @Test
    fun `passive analyzer reports missing headers cookies cors and error trace`() {
        val hist = HttpHistoryEntity(
            id = 42,
            method = "GET",
            scheme = "https",
            host = "app.lab.local",
            port = 443,
            path = "/profile",
            url = "https://app.lab.local/profile",
            isHttps = true,
            requestHeaders = "",
            requestBody = "",
            statusCode = 500,
            responseHeaders = "Content-Type: text/html\nServer: Apache/2.4.51\nSet-Cookie: sid=abc123\nAccess-Control-Allow-Origin: *\nAccess-Control-Allow-Credentials: true",
            responseBody = "<html>java.lang.NullPointerException: boom</html>"
        )
        val findings = PassiveAnalyzer.analyze(hist)
        assertTrue(findings.any { it.title.contains("HSTS") })
        assertTrue(findings.any { it.title.contains("CSP") })
        assertTrue(findings.any { it.title.contains("X-Content-Type-Options") })
        assertTrue(findings.any { it.category == "Cookie Flags" })
        assertTrue(findings.any { it.category == "Information Disclosure" })
        assertTrue(findings.any { it.severity == "HIGH" && it.category == "CORS" })
        assertTrue(findings.any { it.category == "Verbose Error" })
    }

    @Test
    fun `comparer computes line and character diff`() {
        val summary = ComparerEngine.diff("line1\nhello world\nline3", "line1\nhello android\nline3\nline4")
        assertEquals(2, summary.equalCount)
        assertEquals(1, summary.modifiedCount)
        assertEquals(1, summary.addedCount)
        val mod = summary.lines.first { it.type == DiffType.MODIFIED }
        assertTrue(mod.charDiffLeft.any { it.text == "worl" })
        assertTrue(mod.charDiffRight.any { it.text == "androi" })
    }

    @Test
    fun `sequencer detects duplicates and estimates entropy`() {
        val weak = SequencerEngine.analyze("abc123\nabc123\nabc123")
        assertTrue(weak.rating.contains("Weak"))
        val strong = SequencerEngine.analyze("K9#mP2!xQ7@vL4&nR8*wT1^zY6%bN3\nF5_jH2(cD9)eS4+uA7=gW1~pX8!mK6")
        assertTrue(strong.shannonEntropyPerChar > 4.0)
        assertEquals(2, strong.uniqueCount)
    }

    @Test
    fun `match replace engine respects conditions and order`() {
        val engine = MatchReplaceEngine()
        val rules = listOf(
            MatchReplaceRuleModel(name = "R1", target = MatchReplaceTarget.REQUEST_HEADER, pattern = "User-Agent: Old", replacement = "User-Agent: New", priority = 1, methodFilter = "GET"),
            MatchReplaceRuleModel(name = "R2", target = MatchReplaceTarget.REQUEST_HEADER, pattern = "New", replacement = "Final", priority = 2, urlFilterRegex = "api\\.lab\\.local")
        )
        val res = engine.apply(rules, true, "https://api.lab.local/v1", "GET", "", "User-Agent: Old", "")
        assertEquals("User-Agent: Final", res.headersText)
        assertEquals(2, res.appliedEvents.size)
    }

    @Test
    fun `http formatters decode chunked gzip and pretty json`() {
        val chunked = "5\r\nhello\r\n6\r\n world\r\n0\r\n\r\n".toByteArray()
        assertEquals("hello world", String(HttpFormatters.decodeChunked(chunked)))

        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { it.write("gzip-payload".toByteArray()) }
        assertEquals("gzip-payload", String(HttpFormatters.decodeBodyBytes(baos.toByteArray(), "gzip")))

        val pretty = HttpFormatters.prettyPrintBody("""{"a":1,"b":"ok"}""", "application/json")
        assertTrue(pretty.contains("\n"))
        assertTrue(HttpFormatters.toHexDump("AB").contains("41 42"))
    }

    @Test
    fun `openapi and postman parser extracts endpoints`() {
        val openapi = """{"openapi":"3.0.0","servers":[{"url":"https://api.lab.local"}],"paths":{"/users":{"get":{"summary":"List Users"},"post":{"summary":"Create User"}}}}"""
        val eps = OpenApiParser.parse(openapi)
        assertEquals(2, eps.size)
        assertEquals("https://api.lab.local/users", eps.first().url)

        val postman = """{"item":[{"name":"Ping","request":{"method":"GET","url":{"raw":"http://127.0.0.1:8080/ping"}}}]}"""
        val pEps = OpenApiParser.parse(postman)
        assertEquals(1, pEps.size)
        assertEquals("GET", pEps.first().method)
    }

    @Test
    fun `report generator produces markdown summary`() {
        val md = ReportGenerator.generateMarkdown(
            projectName = "Lab QA",
            scopePatterns = listOf("127.0.0.1"),
            findings = listOf(ReportFindingItem("MEDIUM", "Security Headers", "Missing CSP", "127.0.0.1", "http://127.0.0.1/", "No CSP", "Add CSP")),
            history = emptyList()
        )
        assertTrue(md.contains("# BurpDroid QA & Security Inspection Report"))
        assertTrue(md.contains("| MEDIUM | 1 |"))
    }

    @Test
    fun `certificate authority generates root ca and host leaf ssl context`() {
        val tempDir = Files.createTempDirectory("burpdroid_ca_test").toFile()
        try {
            val ca = CertificateAuthority(tempDir)
            ca.ensureInitialized()
            val pem = ca.exportCaPem()
            assertTrue(pem.contains("BEGIN CERTIFICATE"))
            assertTrue(ca.fingerprintSha256.length > 20)
            val sslCtx = ca.getSslContextForHost("api.lab.local")
            assertTrue(sslCtx.serverSocketFactory != null)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
