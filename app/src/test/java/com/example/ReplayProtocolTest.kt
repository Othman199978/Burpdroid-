package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppPreferences
import com.example.data.BurpDroidDatabase
import com.example.data.BurpDroidRepository
import com.example.engine.HttpReplayEngine
import com.example.ui.screens.formatProtocolBadge
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReplayProtocolTest {

    @Test
    fun replayEngine_populatesHttp11ProtocolFromLoopbackServer() = runBlocking {
        val server = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        val port = server.localPort
        val pool = Executors.newSingleThreadExecutor()
        pool.submit {
            server.accept().use { sock ->
                val inp = sock.getInputStream().bufferedReader(Charsets.US_ASCII)
                while (true) {
                    val line = inp.readLine() ?: break
                    if (line.isEmpty()) break
                }
                val body = "hello"
                val resp = "HTTP/1.1 200 OK\r\n" +
                    "Content-Type: text/plain\r\n" +
                    "Content-Length: ${body.length}\r\n" +
                    "Connection: close\r\n\r\n$body"
                sock.getOutputStream().write(resp.toByteArray(Charsets.US_ASCII))
                sock.getOutputStream().flush()
            }
        }

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = BurpDroidDatabase.getInstance(ctx)
        val prefs = AppPreferences(ctx)
        val repo = BurpDroidRepository(db, prefs)
        repo.ensureDefaultProject()
        repo.addScopeRule("127.0.0.1", true, "ReplayProtocolTest")

        try {
            val engine = HttpReplayEngine(repo)
            val result = engine.send(
                method = "GET",
                rawUrl = "http://127.0.0.1:$port/ping",
                headersText = "Accept: text/plain",
                bodyText = "",
                source = "REPEATER",
                recordHistory = false
            )
            assertTrue("Expected replay success, got: ${result.errorMessage}", result.success)
            assertEquals(200, result.statusCode)
            assertEquals("http_1_1", result.protocol)
            assertEquals("HTTP/1.1", formatProtocolBadge(result.protocol))
            assertFalse(result.headersText.contains("Protocol:", ignoreCase = true))
        } finally {
            server.close()
            pool.shutdownNow()
        }
    }

    @Test
    fun okHttpProtocolEnum_mapsHttp2AndHttp11BadgesCleanly() {
        val h2Client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_2)
                    .code(200)
                    .message("OK")
                    .body("ok".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
            .build()

        h2Client.newCall(Request.Builder().url("https://example.test/h2").build()).execute().use { resp ->
            val raw = resp.protocol.name.lowercase()
            assertEquals("http_2", raw)
            assertEquals("HTTP/2", formatProtocolBadge(raw))
        }

        assertEquals("HTTP/2", formatProtocolBadge("http_2"))
        assertEquals("HTTP/1.1", formatProtocolBadge("http_1_1"))
        assertEquals("QUIC", formatProtocolBadge("quic"))
    }
}
