package com.example.engine

/**
 * Pure-Kotlin TLS ClientHello SNI (Server Name Indication, extension 0x0000) parser.
 *
 * Used by transparent-mode HTTPS handling in ProxyServer to identify the target
 * hostname from the initial TLS handshake record without terminating TLS first.
 * Strictly bounds-checked against malformed or truncated input.
 */
object SniExtractor {
    private const val TLS_HANDSHAKE_RECORD = 0x16
    private const val TLS_CLIENT_HELLO = 0x01
    private const val EXT_SERVER_NAME = 0x0000
    private const val NAME_TYPE_HOST_NAME = 0x00

    /**
     * Extracts the SNI host string from raw TLS ClientHello bytes, or returns null
     * if the buffer is not a TLS ClientHello, is malformed/truncated, or carries no SNI.
     */
    fun extract(buffer: ByteArray, length: Int = buffer.size): String? {
        val end = length.coerceAtMost(buffer.size)
        if (end < 5) return null
        // TLS Record Layer: ContentType (1) + Version (2) + Length (2)
        if ((buffer[0].toInt() and 0xFF) != TLS_HANDSHAKE_RECORD) return null
        val major = buffer[1].toInt() and 0xFF
        if (major != 0x03) return null
        val recordLen = readU16(buffer, 3)
        val recordEnd = (5 + recordLen).coerceAtMost(end)
        var pos = 5
        if (pos + 4 > recordEnd) return null

        // Handshake Header: HandshakeType (1) + Length (3)
        if ((buffer[pos].toInt() and 0xFF) != TLS_CLIENT_HELLO) return null
        val hsLen = readU24(buffer, pos + 1)
        pos += 4
        val hsEnd = (pos + hsLen).coerceAtMost(recordEnd)

        // ClientHello: Version (2) + Random (32)
        if (pos + 34 > hsEnd) return null
        pos += 34

        // Session ID
        if (pos + 1 > hsEnd) return null
        val sessionIdLen = buffer[pos].toInt() and 0xFF
        pos += 1 + sessionIdLen
        if (pos + 2 > hsEnd) return null

        // Cipher Suites
        val cipherSuitesLen = readU16(buffer, pos)
        pos += 2 + cipherSuitesLen
        if (pos + 1 > hsEnd) return null

        // Compression Methods
        val compMethodsLen = buffer[pos].toInt() and 0xFF
        pos += 1 + compMethodsLen
        if (pos + 2 > hsEnd) return null

        // Extensions List
        val extsLen = readU16(buffer, pos)
        pos += 2
        val extsEnd = (pos + extsLen).coerceAtMost(hsEnd)

        while (pos + 4 <= extsEnd) {
            val extType = readU16(buffer, pos)
            val extLen = readU16(buffer, pos + 2)
            pos += 4
            if (pos + extLen > extsEnd) return null

            if (extType == EXT_SERVER_NAME) {
                if (extLen < 2) return null
                val listLen = readU16(buffer, pos)
                var sniPos = pos + 2
                val sniEnd = (sniPos + listLen).coerceAtMost(pos + extLen)
                while (sniPos + 3 <= sniEnd) {
                    val nameType = buffer[sniPos].toInt() and 0xFF
                    val nameLen = readU16(buffer, sniPos + 1)
                    sniPos += 3
                    if (sniPos + nameLen > sniEnd) return null
                    if (nameType == NAME_TYPE_HOST_NAME && nameLen > 0) {
                        val host = String(buffer, sniPos, nameLen, Charsets.US_ASCII).trim()
                        return if (isPlausibleHost(host)) host else null
                    }
                    sniPos += nameLen
                }
                return null
            }
            pos += extLen
        }
        return null
    }

    private fun isPlausibleHost(host: String): Boolean {
        if (host.isEmpty() || host.length > 253) return false
        return host.all { ch ->
            ch.isLetterOrDigit() || ch == '.' || ch == '-' || ch == '_' || ch == ':'
        }
    }

    private fun readU16(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0xFF) shl 8) or (buf[offset + 1].toInt() and 0xFF)

    private fun readU24(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0xFF) shl 16) or
            ((buf[offset + 1].toInt() and 0xFF) shl 8) or
            (buf[offset + 2].toInt() and 0xFF)
}
