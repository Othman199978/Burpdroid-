package com.example

import com.example.common.ScopeRuleModel
import com.example.engine.ConformanceCheckType
import com.example.engine.ConformanceEngine
import com.example.engine.ConformanceRunOptions
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class ConformanceEngineTest {

    private data class MiniHttpServer(
        val port: Int,
        val requestCount: AtomicInteger,
        val closeFn: () -> Unit
    ) {
        fun close() = closeFn()
    }

    private fun startMiniServer(
        handler: (method: String, path: String, headers: Map<String, String>) -> Triple<Int, Map<String, String>, String>
    ): MiniHttpServer {
        val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        val running = AtomicBoolean(true)
        val count = AtomicInteger(0)
        val pool = Executors.newCachedThreadPool()
        pool.submit {
            while (running.get()) {
                val sock = try {
                    server.accept()
                } catch (_: Exception) {
                    break
                }
                pool.submit {
                    try {
                        sock.use { s ->
                            val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.US_ASCII))
                            val startLine = reader.readLine() ?: return@use
                            val parts = startLine.split(' ')
                            val method = parts.getOrElse(0) { "GET" }
                            val path = parts.getOrElse(1) { "/" }
                            val headers = linkedMapOf<String, String>()
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                                val idx = line.indexOf(':')
                                if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                            }
                            count.incrementAndGet()
                            val (status, respHeaders, body) = handler(method, path, headers)
                            val bodyBytes = body.toByteArray(Charsets.UTF_8)
                            val sb = StringBuilder()
                            val reason = when (status) {
                                200 -> "OK"
                                302 -> "Found"
                                429 -> "Too Many Requests"
                                else -> "Status"
                            }
                            sb.append("HTTP/1.1 $status $reason\r\n")
                            respHeaders.forEach { (k, v) -> sb.append("$k: $v\r\n") }
                            sb.append("Content-Length: ${bodyBytes.size}\r\n")
                            sb.append("Connection: close\r\n\r\n")
                            val out = s.getOutputStream()
                            out.write(sb.toString().toByteArray(Charsets.US_ASCII))
                            out.write(bodyBytes)
                            out.flush()
                        }
                    } catch (_: Exception) {
                        // ignore test disconnect
                    }
                }
            }
        }
        return MiniHttpServer(server.localPort, count) {
            running.set(false)
            try { server.close() } catch (_: Exception) {}
            pool.shutdownNow()
        }
    }

    private fun localScope() = listOf(ScopeRuleModel(pattern = "127.0.0.1", isInclude = true, enabled = true))

    @Test
    fun outOfScopeTarget_isRefusedWithoutSendingRequests() = runBlocking {
        val engine = ConformanceEngine(delayFn = {})
        val res = engine.run(
            rawUrl = "http://unauthorized.example.invalid/test",
            scopeRules = localScope(),
            options = ConformanceRunOptions(userConfirmed = true)
        )
        assertTrue(res.refused)
        assertTrue(res.scopeBlocked)
        assertEquals(0, res.requestsSent)
    }

    @Test
    fun unconfirmedActiveChecks_areRefusedWithoutSendingRequests() = runBlocking {
        val engine = ConformanceEngine(delayFn = {})
        val res = engine.run(
            rawUrl = "http://127.0.0.1:9999/",
            scopeRules = localScope(),
            options = ConformanceRunOptions(userConfirmed = false)
        )
        assertTrue(res.refused)
        assertFalse(res.scopeBlocked)
        assertEquals(0, res.requestsSent)
    }

    @Test
    fun passiveHardenedResponse_producesZeroObservations() {
        val engine = ConformanceEngine()
        val obs = engine.analyzePassive(
            url = "https://127.0.0.1/ok",
            method = "GET",
            requestHeaders = mapOf("User-Agent" to "Test"),
            responseStatus = 200,
            responseHeaders = mapOf(
                "Content-Security-Policy" to listOf("default-src 'self'"),
                "X-Content-Type-Options" to listOf("nosniff"),
                "Strict-Transport-Security" to listOf("max-age=31536000"),
                "X-Frame-Options" to listOf("DENY"),
                "Referrer-Policy" to listOf("no-referrer")
            ),
            responseBody = "<html>static</html>"
        )
        assertEquals(0, obs.size)
    }

    @Test
    fun passiveMissingHeaders_producesObservation() {
        val engine = ConformanceEngine()
        val obs = engine.analyzePassive(
            url = "http://127.0.0.1/plain",
            method = "GET",
            requestHeaders = emptyMap(),
            responseStatus = 200,
            responseHeaders = mapOf("Content-Type" to listOf("text/html")),
            responseBody = "hello"
        )
        assertEquals(1, obs.size)
        assertTrue(obs.first().checkName.contains("Security Headers"))
        assertTrue(obs.first().evidenceResponse.contains("Content-Security-Policy"))
    }

    @Test
    fun echoedCanary_redirect_cors_and_rateLimitCap() = runBlocking {
        val srv = startMiniServer { method, path, headers ->
            when {
                path.contains("bd_canary=") -> {
                    val value = path.substringAfter("bd_canary=").substringBefore('&')
                    Triple(200, mapOf("Content-Type" to "text/plain"), "echo:$value")
                }
                path.contains("next=") -> {
                    Triple(302, mapOf("Location" to "https://example.com/"), "redirect")
                }
                headers["origin"] == "https://burpdroid-canary.invalid" -> {
                    Triple(200, mapOf("Access-Control-Allow-Origin" to "https://burpdroid-canary.invalid"), "cors")
                }
                method == "OPTIONS" -> {
                    Triple(200, mapOf("Allow" to "GET, HEAD, OPTIONS, TRACE"), "")
                }
                else -> Triple(200, mapOf("Content-Type" to "text/plain"), "ok")
            }
        }
        try {
            var fakeNow = 100_000L
            val engine = ConformanceEngine(clockMs = { fakeNow }, delayFn = { fakeNow += it })

            val canaryRes = engine.run(
                rawUrl = "http://127.0.0.1:${srv.port}/search",
                scopeRules = localScope(),
                options = ConformanceRunOptions(
                    userConfirmed = true,
                    enabledChecks = setOf(ConformanceCheckType.REFLECTED_CANARY),
                    cooldownMs = 0L
                )
            )
            assertEquals(1, canaryRes.observations.size)
            assertTrue(canaryRes.observations.first().checkName.contains("Reflected Canary"))

            val redirRes = engine.run(
                rawUrl = "http://127.0.0.1:${srv.port}/go",
                scopeRules = localScope(),
                options = ConformanceRunOptions(
                    userConfirmed = true,
                    enabledChecks = setOf(ConformanceCheckType.REDIRECT_TARGET_VALIDATION),
                    cooldownMs = 0L
                )
            )
            assertEquals(1, redirRes.observations.size)
            assertTrue(redirRes.observations.first().checkName.contains("Redirect Target"))

            val corsRes = engine.run(
                rawUrl = "http://127.0.0.1:${srv.port}/api",
                scopeRules = localScope(),
                options = ConformanceRunOptions(
                    userConfirmed = true,
                    enabledChecks = setOf(ConformanceCheckType.CORS_ORIGIN_REFLECTION),
                    cooldownMs = 0L
                )
            )
            assertEquals(1, corsRes.observations.size)
            assertTrue(corsRes.observations.first().checkName.contains("CORS Origin Reflection"))

            val beforeRate = srv.requestCount.get()
            val rateRes = engine.run(
                rawUrl = "http://127.0.0.1:${srv.port}/rate",
                scopeRules = localScope(),
                options = ConformanceRunOptions(
                    userConfirmed = true,
                    enabledChecks = emptySet(),
                    includeRateLimitCheck = true,
                    cooldownMs = 0L
                )
            )
            val sentForRate = srv.requestCount.get() - beforeRate
            assertEquals(3, sentForRate)
            assertEquals(1, rateRes.observations.size)

            val json = ConformanceEngine.exportJson(canaryRes.observations + redirRes.observations)
            assertTrue(json.contains("Reflected Canary"))
            assertTrue(json.contains("Redirect Target"))
        } finally {
            srv.close()
        }
    }

    @Test
    fun cooldown_refusesSecondActiveRunWithin30Seconds() = runBlocking {
        var fakeNow = 50_000L
        val srv = startMiniServer { _, _, _ -> Triple(200, emptyMap(), "ok") }
        try {
            val engine = ConformanceEngine(clockMs = { fakeNow }, delayFn = { fakeNow += it })
            val first = engine.run(
                rawUrl = "http://127.0.0.1:${srv.port}/cd",
                scopeRules = localScope(),
                options = ConformanceRunOptions(
                    userConfirmed = true,
                    enabledChecks = setOf(ConformanceCheckType.HTTP_METHOD_ALLOW_LIST)
                )
            )
            assertFalse(first.refused)

            fakeNow += 5_000L
            val second = engine.run(
                rawUrl = "http://127.0.0.1:${srv.port}/cd",
                scopeRules = localScope(),
                options = ConformanceRunOptions(
                    userConfirmed = true,
                    enabledChecks = setOf(ConformanceCheckType.HTTP_METHOD_ALLOW_LIST)
                )
            )
            assertTrue(second.refused)
            assertTrue(second.refusalReason.orEmpty().contains("Cooldown"))
        } finally {
            srv.close()
        }
    }
}
