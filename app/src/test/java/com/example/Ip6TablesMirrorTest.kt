package com.example

import com.example.engine.CertificateAuthority
import com.example.engine.MagiskRootManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.util.zip.ZipInputStream

class Ip6TablesMirrorTest {

    @Test
    fun ipv4AndIpv6ChainInitMirrorIsolatedChains() {
        val v4 = MagiskRootManager.buildChainInitScript(ownUid = 10234)
        val v6 = MagiskRootManager.buildIp6ChainInitScript(ownUid = 10234)

        assertTrue(v4.contains("iptables -t nat -N ${MagiskRootManager.NAT_CHAIN}"))
        assertTrue(v4.contains("iptables -t filter -N ${MagiskRootManager.FILTER_CHAIN}"))
        assertTrue(v6.contains("ip6tables -t nat -N ${MagiskRootManager.NAT_CHAIN}"))
        assertTrue(v6.contains("ip6tables -t filter -N ${MagiskRootManager.FILTER_CHAIN}"))

        // Idempotency: combining two identical init strings using a line-set model yields zero duplicates
        val combined = MagiskRootManager.buildTransparentNatScript(proxyPort = 8080, dnsPort = 5353, selfUid = 10234)
        val linesOnce = combined.lines().filter { it.isNotBlank() }
        val linesTwice = (linesOnce + linesOnce).distinct()
        assertEquals(linesOnce.size, linesTwice.size)
    }

    @Test
    fun quicDropDnsRedirectAndCleanupCoverBothFamilies() {
        val q4 = MagiskRootManager.buildQuicDropScript(uid = 10234)
        val q6 = MagiskRootManager.buildIp6QuicDropScript(uid = 10234)
        assertTrue(q4.contains("udp dport 443"))
        assertTrue(q4.contains("iptables -t filter"))
        assertTrue(q6.contains("udp dport 443"))
        assertTrue(q6.contains("ip6tables -t filter"))

        val dns4 = MagiskRootManager.buildDnsRedirectScript(5353)
        val dns6 = MagiskRootManager.buildIp6DnsRedirectScript(5353)
        assertTrue(dns4.contains("iptables -t nat") && dns4.contains("--dport 53"))
        assertTrue(dns6.contains("ip6tables -t nat") && dns6.contains("--dport 53"))

        val cleanup = MagiskRootManager.buildCleanupChainScript(emptyList())
        assertTrue(cleanup.contains("iptables -t nat -D OUTPUT -j ${MagiskRootManager.NAT_CHAIN}"))
        assertTrue(cleanup.contains("ip6tables -t nat -D OUTPUT -j ${MagiskRootManager.NAT_CHAIN}"))
        assertTrue(cleanup.contains("iptables -t filter -X ${MagiskRootManager.FILTER_CHAIN}"))
        assertTrue(cleanup.contains("ip6tables -t filter -X ${MagiskRootManager.FILTER_CHAIN}"))
        assertFalse(cleanup.contains("iptables -F OUTPUT"))
        assertFalse(cleanup.contains("ip6tables -F OUTPUT"))
    }

    @Test
    fun magiskBootZipContainsBothIptablesAndIp6tablesCleanupBlocks() {
        val dir = Files.createTempDirectory("magisk_v6_test").toFile()
        try {
            val ca = CertificateAuthority(dir)
            ca.ensureInitialized()
            val hash = MagiskRootManager.computeOpenSslSubjectHashFileName(ca.caCertificate!!)
            val zipBytes = MagiskRootManager.buildMagiskModuleZip(ca.exportCaPem(), hash)
            var serviceSh = ""
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (entry.name == "service.sh") {
                        serviceSh = zis.readBytes().toString(Charsets.UTF_8)
                    }
                }
            }
            assertTrue("service.sh must contain iptables block", serviceSh.contains("iptables -t nat -D OUTPUT -j ${MagiskRootManager.NAT_CHAIN}"))
            assertTrue("service.sh must contain ip6tables block", serviceSh.contains("ip6tables -t nat -D OUTPUT -j ${MagiskRootManager.NAT_CHAIN}"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
