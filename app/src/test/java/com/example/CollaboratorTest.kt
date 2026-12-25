package com.example

import com.example.engine.LocalCollaboratorServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL

class CollaboratorTest {

    private fun httpGet(url: String): Int {
        val conn = (URL(url).openConnection() as HttpURLConnection)
        conn.requestMethod = "GET"
        conn.connectTimeout = 3000
        conn.readTimeout = 3000
        return try {
            conn.responseCode
        } finally {
            conn.disconnect()
        }
    }

    private fun awaitUntil(timeoutMs: Long = 2000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            Thread.sleep(10L)
        }
        if (!predicate()) {
            throw AssertionError("Condition not met within ${timeoutMs}ms")
        }
    }

    @Test
    fun listener_capturesCallbacks() {
        val server = LocalCollaboratorServer()
        try {
            assertTrue(server.start(port = 0, listenOnLan = false))
            val port = server.boundPort.value
            assertTrue(port > 0)
            assertTrue(server.isRunning.value)

            server.generateToken("test-token")
            val status = httpGet("http://127.0.0.1:$port/c/test-token/?ping=1")
            assertEquals(200, status)

            awaitUntil { server.interactions.value.isNotEmpty() }

            val hits = server.interactionsForToken("test-token")
            assertEquals(1, hits.size)
            assertEquals("127.0.0.1", hits.first().sourceIp)
            assertEquals("GET", hits.first().method)
            assertTrue(hits.first().path.startsWith("/c/test-token/"))
            assertTrue(hits.first().isKnownToken)

            val json = server.exportJson()
            assertTrue(json.contains("test-token"))
        } finally {
            server.stop()
        }
    }

    @Test
    fun listener_separatesTokens() {
        val server = LocalCollaboratorServer()
        try {
            assertTrue(server.start(port = 0, listenOnLan = false))
            val port = server.boundPort.value
            assertTrue(port > 0)

            server.generateToken("test-token")
            server.generateToken("other-token")

            assertEquals(200, httpGet("http://127.0.0.1:$port/c/test-token/?ping=1"))
            assertEquals(200, httpGet("http://127.0.0.1:$port/c/other-token/"))

            awaitUntil { server.interactions.value.size >= 2 }

            val token1Hits = server.interactionsForToken("test-token")
            val token2Hits = server.interactionsForToken("other-token")
            assertEquals(1, token1Hits.size)
            assertEquals(1, token2Hits.size)
            assertTrue(token1Hits.first().path.startsWith("/c/test-token/"))
            assertTrue(token2Hits.first().path.startsWith("/c/other-token/"))

            val json = server.exportJson()
            assertTrue(json.contains("test-token"))
            assertTrue(json.contains("other-token"))
        } finally {
            server.stop()
        }
    }

    @Test
    fun listener_logsUnknownPathsSeparately() {
        val server = LocalCollaboratorServer()
        try {
            assertTrue(server.start(port = 0, listenOnLan = false))
            val port = server.boundPort.value
            assertTrue(port > 0)

            server.generateToken("test-token")
            assertEquals(404, httpGet("http://127.0.0.1:$port/random/unknown"))

            awaitUntil { server.unknownPathLogs.value.isNotEmpty() }

            assertEquals(0, server.interactions.value.size)
            assertEquals(1, server.unknownPathLogs.value.size)
            assertEquals("/random/unknown", server.unknownPathLogs.value.first().path)
            assertFalse(server.unknownPathLogs.value.first().isKnownToken)

            val json = server.exportJson()
            assertTrue(json.contains("/random/unknown"))
        } finally {
            server.stop()
        }
    }

    @Test
    fun listener_releasesPort() {
        val server = LocalCollaboratorServer()
        try {
            assertTrue(server.start(port = 0, listenOnLan = false))
            val port = server.boundPort.value
            assertTrue(port > 0)
            assertTrue(server.isRunning.value)

            server.stop()
            assertFalse(server.isRunning.value)
            assertEquals(0, server.boundPort.value)

            // Verify port is actually released (bounded wait for OS socket teardown)
            var stillOpen = true
            val deadline = System.currentTimeMillis() + 2000L
            while (System.currentTimeMillis() < deadline) {
                stillOpen = try {
                    Socket().use { s ->
                        s.connect(InetSocketAddress("127.0.0.1", port), 200)
                        true
                    }
                } catch (_: Exception) {
                    false
                }
                if (!stillOpen) break
                Thread.sleep(10L)
            }
            assertFalse("Expected port $port to be released after stop()", stillOpen)
        } finally {
            server.stop()
        }
    }
}
