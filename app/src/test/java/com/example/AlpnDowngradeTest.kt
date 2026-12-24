package com.example

import com.example.engine.CertificateAuthority
import com.example.engine.ProxyServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import javax.net.ssl.SSLSocket

class AlpnDowngradeTest {

    @Test
    fun serverSslSocketAdvertisesOnlyHttp11WhenForceHttp11Enabled() {
        val dir = Files.createTempDirectory("alpn_test").toFile()
        try {
            val ca = CertificateAuthority(dir)
            ca.ensureInitialized()
            val ctx = ca.getSslContextForHost("example.com")
            val socket = ctx.socketFactory.createSocket() as SSLSocket
            try {
                socket.useClientMode = false
                ProxyServer.configureServerAlpn(socket, forceHttp11 = true)
                val protocols = ProxyServer.advertisedAlpnProtocols(socket)
                assertEquals(listOf("http/1.1"), protocols)
                assertFalse("Server must NOT advertise h2 when forceHttp11 is enabled", protocols.contains("h2"))

                // Experimental opt-out advertises h2 + http/1.1
                ProxyServer.configureServerAlpn(socket, forceHttp11 = false)
                val optOut = ProxyServer.advertisedAlpnProtocols(socket)
                assertTrue(optOut.contains("h2"))
                assertTrue(optOut.contains("http/1.1"))
            } finally {
                socket.close()
            }
        } finally {
            dir.deleteRecursively()
        }
    }
}
