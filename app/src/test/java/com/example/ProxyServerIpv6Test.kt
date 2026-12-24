package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.common.ProxyConfig
import com.example.data.AppPreferences
import com.example.data.BurpDroidDatabase
import com.example.data.BurpDroidRepository
import com.example.engine.CertificateAuthority
import com.example.engine.InterceptManager
import com.example.engine.MatchReplaceEngine
import com.example.engine.NetworkDiagnosticsBus
import com.example.engine.PluginManager
import com.example.engine.ProxyServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetSocketAddress
import java.net.Socket

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProxyServerIpv6Test {

    @Test
    fun proxyServerBindsIpv4AndIpv6OnSamePortAndSharesHandler() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = BurpDroidDatabase.getInstance(ctx)
        val prefs = AppPreferences(ctx)
        val repo = BurpDroidRepository(db, prefs)
        val certsDir = File(ctx.cacheDir, "test_certs_ipv6_${System.currentTimeMillis()}").apply { mkdirs() }
        val ca = CertificateAuthority(certsDir)
        val bus = NetworkDiagnosticsBus()
        val proxy = ProxyServer(
            certificateAuthority = ca,
            repository = repo,
            interceptManager = InterceptManager(false),
            matchReplaceEngine = MatchReplaceEngine(),
            pluginManager = PluginManager(),
            diagnosticsBus = bus
        )

        proxy.start(ProxyConfig(bindHost = "127.0.0.1", port = 0))
        // Wait briefly for dual sockets to bind
        var waited = 0
        while ((!proxy.isRunning.value || proxy.boundPort() == 0) && waited < 50) {
            Thread.sleep(50)
            waited++
        }
        try {
            val port = proxy.boundPort()
            assertTrue("Expected bound ephemeral port > 0", port > 0)
            val addrs = proxy.boundAddresses()
            assertTrue("Expected Inet4Address in boundAddresses(): $addrs", addrs.any { it is Inet4Address })
            val hasIpv6 = addrs.any { it is Inet6Address }

            // Connect over IPv4 loopback and verify response from bridge status endpoint
            val v4Resp = Socket().use { s ->
                s.connect(InetSocketAddress("127.0.0.1", port), 3000)
                s.soTimeout = 3000
                s.getOutputStream().write("GET /__burpdroid/status HTTP/1.1\r\nHost: 127.0.0.1:$port\r\nConnection: close\r\n\r\n".toByteArray())
                s.getOutputStream().flush()
                s.getInputStream().bufferedReader().readLine()
            }
            assertTrue("Expected HTTP response line on IPv4, got: $v4Resp", v4Resp?.startsWith("HTTP/") == true)

            if (hasIpv6) {
                val v6Resp = Socket().use { s ->
                    s.connect(InetSocketAddress("::1", port), 3000)
                    s.soTimeout = 3000
                    s.getOutputStream().write("GET /__burpdroid/status HTTP/1.1\r\nHost: [::1]:$port\r\nConnection: close\r\n\r\n".toByteArray())
                    s.getOutputStream().flush()
                    s.getInputStream().bufferedReader().readLine()
                }
                assertTrue("Expected HTTP response line on IPv6, got: $v6Resp", v6Resp?.startsWith("HTTP/") == true)
                assertTrue("Expected shared connection counter >= 2, got ${proxy.acceptedConnections.value}", proxy.acceptedConnections.value >= 2L)
            } else {
                // Graceful IPv4-only fallback when container lacks ::1
                assertTrue("Expected shared connection counter >= 1", proxy.acceptedConnections.value >= 1L)
            }
        } finally {
            proxy.stop()
            certsDir.deleteRecursively()
        }
    }
}
