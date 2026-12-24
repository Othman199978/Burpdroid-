package com.example

import com.example.common.CodecMode
import com.example.common.ComparerEngine
import com.example.common.DecoderEngine
import com.example.common.JwtInspector
import com.example.common.JwtSignatureStatus
import com.example.common.MatchReplaceRuleModel
import com.example.common.MatchReplaceTarget
import com.example.common.ReportFindingItem
import com.example.common.ReportGenerator
import com.example.common.ReportHistoryItem
import com.example.common.SequencerEngine
import com.example.data.BurpDroidDatabase
import com.example.data.HttpHistoryEntity
import com.example.engine.CertificateAuthority
import com.example.engine.MatchReplaceEngine
import com.example.engine.PassiveAnalyzer
import com.example.engine.PayloadGenerators
import com.example.engine.PayloadProcessingRule
import com.example.ui.components.SyntaxHighlighter
import com.example.ui.components.SyntaxLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class MasterSpecTest {

    @Test
    fun syntaxHighlighterDetectsAndHighlightsUrlEncoded() {
        val sample = "user=alice%40example.com&role=qa%20tester&page=1"
        assertEquals(SyntaxLanguage.URL_ENCODED, SyntaxHighlighter.detectLanguage(sample))
        val annotated = SyntaxHighlighter.highlight(sample, SyntaxLanguage.AUTO, lightTheme = false)
        assertTrue(annotated.text == sample)
        assertTrue(annotated.spanStyles.isNotEmpty())
    }

    @Test
    fun certificateAuthorityHealthAndLeafVerification() {
        val tempDir = Files.createTempDirectory("burpdroid-ca-test").toFile()
        try {
            val ca = CertificateAuthority(tempDir)
            ca.ensureInitialized()
            val health = ca.inspectHealth()
            assertTrue(health.initialized)
            assertTrue(health.isCurrentlyValid)
            assertTrue(health.isCaBasicConstraint)
            assertTrue(health.fingerprintSha1.contains(":"))
            assertTrue(health.trustNotes.contains("Pinning", ignoreCase = true))

            val leaf = ca.verifyLeafForHost("lab.local")
            assertTrue(leaf.signedByRootCa)
            assertTrue(leaf.validDates)
            assertTrue(leaf.matchesSan)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun decoderSupportsBinaryJsonEscapeGzipDeflateAndChains() {
        val text = "Hello \"BurpDroid\"\nLine2"
        val bin = DecoderEngine.encode(text, CodecMode.BINARY)
        assertEquals(text, DecoderEngine.decode(bin, CodecMode.BINARY))

        val esc = DecoderEngine.encode(text, CodecMode.JSON_ESCAPE)
        assertTrue(esc.contains("\\n"))
        assertEquals(text, DecoderEngine.decode(esc, CodecMode.JSON_ESCAPE))

        val gz = DecoderEngine.encode(text, CodecMode.GZIP)
        assertEquals(text, DecoderEngine.decode(gz, CodecMode.GZIP))

        val df = DecoderEngine.encode(text, CodecMode.DEFLATE)
        assertEquals(text, DecoderEngine.decode(df, CodecMode.DEFLATE))

        val chained = DecoderEngine.applyChain(
            "qa test",
            listOf(CodecMode.URL to true, CodecMode.BASE64 to true, CodecMode.BASE64 to false, CodecMode.URL to false)
        )
        assertEquals("qa test", chained)
    }

    @Test
    fun jwtVerifySignatureValidInvalidAndNone() {
        val b64 = Base64.getUrlEncoder().withoutPadding()
        val header = b64.encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray(Charsets.UTF_8))
        val payload = b64.encodeToString("""{"sub":"qa-user","role":"tester"}""".toByteArray(Charsets.UTF_8))
        val secret = "unit-test-hmac-secret-key"
        val mac = Mac.getInstance("HmacSHA256").apply {
            init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        }
        val sig = b64.encodeToString(mac.doFinal("$header.$payload".toByteArray(Charsets.UTF_8)))
        val token = "$header.$payload.$sig"

        val valid = JwtInspector.verifySignature(token, secret)
        assertEquals(JwtSignatureStatus.VALID, valid.status)

        val invalid = JwtInspector.verifySignature(token, "wrong-secret")
        assertEquals(JwtSignatureStatus.INVALID, invalid.status)

        val noneHeader = b64.encodeToString("""{"alg":"none","typ":"JWT"}""".toByteArray(Charsets.UTF_8))
        val noneToken = "$noneHeader.$payload."
        val noneRes = JwtInspector.verifySignature(noneToken, secret)
        assertEquals(JwtSignatureStatus.INVALID, noneRes.status)
    }

    @Test
    fun passiveAnalyzerDefensiveRulesIncludeOwaspCweAndMaskSecrets() {
        val redirectEntity = HttpHistoryEntity(
            method = "GET",
            scheme = "https",
            host = "lab.local",
            port = 443,
            path = "/redirect",
            url = "https://lab.local/redirect",
            statusCode = 302,
            contentType = "text/html",
            isHttps = true,
            requestHeaders = "Host: lab.local",
            requestBody = "",
            responseHeaders = "Content-Type: text/html\nLocation: http://lab.local/login\nSet-Cookie: session=supersecretvalue1234567890",
            responseBody = """<script src="http://cdn.lab.local/app.js"></script>"""
        )
        val redirectFindings = PassiveAnalyzer.analyze(redirectEntity)
        assertTrue(redirectFindings.any { it.category == "Transport Security" && it.cweId.isNotBlank() })
        assertTrue(redirectFindings.any { it.title.contains("mixed content", ignoreCase = true) })
        assertTrue(redirectFindings.none { it.evidence.contains("supersecretvalue1234567890") })

        val apiEntity = HttpHistoryEntity(
            method = "GET",
            scheme = "https",
            host = "lab.local",
            port = 443,
            path = "/api/profile",
            url = "https://lab.local/api/profile",
            statusCode = 200,
            contentType = "application/json",
            isHttps = true,
            requestHeaders = "Host: lab.local\nAuthorization: Bearer dummy",
            requestBody = "",
            responseHeaders = "Content-Type: application/json\nCache-Control: public, max-age=600",
            responseBody = """{"debug":true,"api_key":"abcdef1234567890xyz"}"""
        )
        val apiFindings = PassiveAnalyzer.analyze(apiEntity)
        assertTrue(apiFindings.any { it.category == "Caching" && it.owaspCategory.isNotBlank() })
        assertTrue(apiFindings.any { it.category == "Debug Exposure" })
        assertTrue(apiFindings.none { it.evidence.contains("abcdef1234567890xyz") })
    }

    @Test
    fun payloadProcessingAndBenignGeneratorsWork() {
        val rule = PayloadProcessingRule(prefix = "qa_", suffix = "!", urlEncode = true)
        assertEquals("qa_a+b%21", rule.apply("a b"))
        assertEquals(listOf("1", "3", "5"), PayloadGenerators.numbers(1, 5, 2))
        assertEquals(3, PayloadGenerators.dates("2026-01-01", 3).size)
        val tokens = PayloadGenerators.runtimeTokens(4)
        assertEquals(4, tokens.size)
        assertTrue(tokens.all { it.startsWith("qa-") })
    }

    @Test
    fun matchReplaceUrlTargetTracksHitCounts() {
        val engine = MatchReplaceEngine()
        val rule = MatchReplaceRuleModel(
            id = 42L,
            name = "Rewrite stage",
            target = MatchReplaceTarget.URL,
            pattern = "v1",
            replacement = "v2"
        )
        val res = engine.apply(
            rules = listOf(rule),
            isRequest = true,
            url = "https://lab.local/api/v1/items",
            method = "GET",
            contentType = "",
            headersText = "Host: lab.local",
            bodyText = ""
        )
        assertEquals("https://lab.local/api/v2/items", res.urlText)
        assertEquals(1, engine.hitCounts.value[42L])
    }

    @Test
    fun comparerHttpSummaryAndSequencerExtractorsWork() {
        val left = "HTTP/1.1 200 OK\nContent-Type: text/plain\nX-Mode: A\n\nhello"
        val right = "HTTP/1.1 404 Not Found\nContent-Type: text/plain\nX-Mode: B\n\nnot found here"
        val summary = ComparerEngine.summarizeHttpComparison(left, right)
        assertTrue(summary.statusChanged)
        assertTrue(summary.lengthDelta > 0)
        assertTrue("x-mode" in summary.changedHeaders)

        val cookieTokens = SequencerEngine.extractFromCookieHeader(
            listOf("Set-Cookie: JSESSIONID=abc123; HttpOnly"),
            "JSESSIONID"
        )
        assertEquals(listOf("abc123"), cookieTokens)
        assertTrue(SequencerEngine.sampleSizeDisclaimer(cookieTokens.size).contains("Low sample size"))
    }

    @Test
    fun reportGeneratorProducesHtmlJsonAndCsv() {
        val findings = listOf(
            ReportFindingItem(
                severity = "MEDIUM",
                category = "Headers",
                title = "Missing CSP",
                host = "lab.local",
                url = "https://lab.local/",
                evidence = "Content-Security-Policy missing",
                recommendation = "Add CSP header",
                confidence = "HIGH",
                owaspCategory = "A05:2021",
                cweId = "CWE-693"
            )
        )
        val history = listOf(ReportHistoryItem("GET", "https://lab.local/", 200, 42, "", ""))
        val md = ReportGenerator.generateMarkdown("Lab", listOf("lab.local"), findings, history)
        val html = ReportGenerator.generateHtml("Lab", listOf("lab.local"), findings, history)
        val json = ReportGenerator.generateJson("Lab", listOf("lab.local"), findings, history)
        val csv = ReportGenerator.generateCsv(findings)

        assertTrue(md.contains("Methodology & Limitations"))
        assertTrue(html.contains("<!DOCTYPE html>") && html.contains("CWE-693"))
        assertTrue(json.contains("\"owaspCategory\"") && json.contains("A05:2021"))
        assertTrue(csv.startsWith("severity,confidence,category,owasp,cwe"))
        assertFalse(BurpDroidDatabase.MIGRATION_2_3.startVersion == BurpDroidDatabase.MIGRATION_2_3.endVersion)
        assertEquals(2, BurpDroidDatabase.MIGRATION_2_3.startVersion)
        assertEquals(3, BurpDroidDatabase.MIGRATION_2_3.endVersion)
    }
}
