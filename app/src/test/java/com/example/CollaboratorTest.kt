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

    @Test
    fun listener_capturesCallbacks_separatesTokensAndUnknownPaths_andReleasesPort() {
        val server = LocalCollaboratorServer()
        try {
            assertTrue(server.start(port = 0, listenOnLan = false))
            val port = server.boundPort.value
            assertTrue(port > 0)
            assertTrue(server.isRunning.value)

            server.generateToken("test-token")
            server.generateToken("other-token")

            val status1 = httpGet("http://127.0.0.1:$port/c/test-token/?ping=1")
            val status2 = httpGet("http://127.0.0.1:$port/c/other-token/")
            val unknownStatus = httpGet("http://127.0.0.1:$port/random/unknown")

            assertEquals(200, status1)
            assertEquals(200, status2)
            assertEquals(404, unknownStatus)

            // Allow short async handoff on IO dispatcher
            val deadline = System.currentTimeMillis() + 2000L
            while (System.currentTimeMillis() < deadline &&
                (server.interactions.value.size < 2 || server.unknownPathLogs.value.isEmpty())
            ) {
                Thread.sleep(25)
            }

            val token1Hits = server.interactionsForToken("test-token")
            val token2Hits = server.interactionsForToken("other-token")
            assertEquals(1, token1Hits.size)
            assertEquals(1, token2Hits.size)
            assertEquals("127.0.0.1", token1Hits.first().sourceIp)
            assertEquals("GET", token1Hits.first().method)
            assertTrue(token1Hits.first().path.startsWith("/c/test-token/"))
            assertTrue(token1Hits.first().isKnownToken)

            assertEquals(1, server.unknownPathLogs.value.size)
            assertEquals("/random/unknown", server.unknownPathLogs.value.first().path)
            assertFalse(server.unknownPathLogs.value.first().isKnownToken)

            val json = server.exportJson()
            assertTrue(json.contains("test-token"))
            assertTrue(json.contains("other-token"))
            assertTrue(json.contains("/random/unknown"))

            server.stop()
            assertFalse(server.isRunning.value)
            assertEquals(0, server.boundPort.value)

            // Verify port is actually released
            var stillOpen = false
            try {
                Socket().use { s ->
                    s.connect(InetSocketAddress("127.0.0.1", port), 300)
                    stillOpen = true
                }
            } catch (_: Exception) {
                stillOpen = false
            }
            assertFalse("Expected port $port to be released after stop()", stillOpen)
        } finally {
            server.stop()
        }
    }
}
