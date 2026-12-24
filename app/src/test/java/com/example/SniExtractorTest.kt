package com.example

import com.example.engine.SniExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream

class SniExtractorTest {

    @Test
    fun extractsHostFromValidClientHelloBytes() {
        val bytes = buildClientHello("example.com")
        assertEquals("example.com", SniExtractor.extract(bytes))
    }

    @Test
    fun returnsNullForMalformedNoSniAndNonTls() {
        assertNull(SniExtractor.extract(ByteArray(0)))
        assertNull(SniExtractor.extract(byteArrayOf(0x16, 0x03, 0x01, 0x00, 0x02)))
        assertNull(SniExtractor.extract("GET / HTTP/1.1\r\nHost: example.com\r\n\r\n".toByteArray()))
        assertNull(SniExtractor.extract(buildClientHello(null)))
        val truncated = buildClientHello("example.com").copyOf(30)
        assertNull(SniExtractor.extract(truncated))
    }

    private fun buildClientHello(sniHost: String?): ByteArray {
        val exts = ByteArrayOutputStream()
        if (sniHost != null) {
            val hostBytes = sniHost.toByteArray(Charsets.US_ASCII)
            val sniListLen = 3 + hostBytes.size
            val extLen = 2 + sniListLen
            // Extension type = server_name (0x0000)
            exts.write(byteArrayOf(0x00, 0x00))
            exts.write(u16(extLen))
            exts.write(u16(sniListLen))
            exts.write(0x00) // host_name
            exts.write(u16(hostBytes.size))
            exts.write(hostBytes)
        } else {
            // Non-SNI dummy extension (ec_point_formats 0x000b)
            exts.write(byteArrayOf(0x00, 0x0b, 0x00, 0x02, 0x01, 0x00))
        }
        val extBytes = exts.toByteArray()

        val body = ByteArrayOutputStream()
        body.write(byteArrayOf(0x03, 0x03)) // TLS 1.2 legacy version
        body.write(ByteArray(32) { 0x01 }) // Random
        body.write(0x00) // Session ID length = 0
        body.write(u16(2)); body.write(byteArrayOf(0x13, 0x01)) // Cipher suite
        body.write(0x01); body.write(0x00) // Compression null
        body.write(u16(extBytes.size))
        body.write(extBytes)
        val bodyBytes = body.toByteArray()

        val hs = ByteArrayOutputStream()
        hs.write(0x01) // ClientHello
        hs.write(byteArrayOf(((bodyBytes.size ushr 16) and 0xFF).toByte(), ((bodyBytes.size ushr 8) and 0xFF).toByte(), (bodyBytes.size and 0xFF).toByte()))
        hs.write(bodyBytes)
        val hsBytes = hs.toByteArray()

        val rec = ByteArrayOutputStream()
        rec.write(0x16) // Handshake
        rec.write(byteArrayOf(0x03, 0x01)) // TLS 1.0 record layer
        rec.write(u16(hsBytes.size))
        rec.write(hsBytes)
        return rec.toByteArray()
    }

    private fun u16(v: Int): ByteArray = byteArrayOf(((v ushr 8) and 0xFF).toByte(), (v and 0xFF).toByte())
}
