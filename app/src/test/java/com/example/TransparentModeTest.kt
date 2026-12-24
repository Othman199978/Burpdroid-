package com.example

import com.example.engine.MagiskRootManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransparentModeTest {

    @Test
    fun transparentNatScriptContainsRedirectsQuicDropDnsAndSelfExclusionForBothFamilies() {
        val script = MagiskRootManager.buildTransparentNatScript(proxyPort = 8080, dnsPort = 5353, selfUid = 10456)
        assertTrue(script.contains("REDIRECT --to-ports 8080"))
        assertTrue(script.contains("REDIRECT --to-ports 5353"))
        assertTrue(script.contains("iptables -t nat -A ${MagiskRootManager.NAT_CHAIN} -p udp --dport 443 -j DROP"))
        assertTrue(script.contains("ip6tables -t nat -A ${MagiskRootManager.NAT_CHAIN} -p udp --dport 443 -j DROP"))
        assertTrue(script.contains("iptables -t nat -A ${MagiskRootManager.NAT_CHAIN} -p udp --dport 53 -j REDIRECT --to-ports 5353"))
        assertTrue(script.contains("ip6tables -t nat -A ${MagiskRootManager.NAT_CHAIN} -p udp --dport 53 -j REDIRECT --to-ports 5353"))
        assertTrue(script.contains("iptables -t nat -A ${MagiskRootManager.NAT_CHAIN} -p tcp -m owner --uid-owner 10456 -j RETURN"))
        assertTrue(script.contains("ip6tables -t nat -A ${MagiskRootManager.NAT_CHAIN} -p tcp -m owner --uid-owner 10456 -j RETURN"))
        assertTrue(script.contains("-d 127.0.0.1 -j RETURN"))
        assertTrue(script.contains("-d 10.77.0.0/24 -j RETURN"))
        assertTrue(script.contains("-d ::1 -j RETURN"))
    }

    @Test
    fun cleanupScriptNeverFlushesOutputAndDeletesChainsInBothFamilies() {
        val cleanup = MagiskRootManager.buildTransparentCleanupScript()
        assertFalse(cleanup.contains("flush OUTPUT", ignoreCase = true))
        assertFalse(cleanup.contains("iptables -F OUTPUT"))
        assertFalse(cleanup.contains("ip6tables -F OUTPUT"))
        assertTrue(cleanup.contains("iptables -t nat -X ${MagiskRootManager.NAT_CHAIN}"))
        assertTrue(cleanup.contains("ip6tables -t nat -X ${MagiskRootManager.NAT_CHAIN}"))
        assertTrue(cleanup.contains("iptables -t filter -X ${MagiskRootManager.FILTER_CHAIN}"))
        assertTrue(cleanup.contains("ip6tables -t filter -X ${MagiskRootManager.FILTER_CHAIN}"))
    }

    @Test
    fun bootScriptUsesIdempotentOutputHooks() {
        val boot = MagiskRootManager.buildMagiskTransparentBootScript(proxyPort = 8080, dnsPort = 5353, selfUid = 10456)
        assertTrue(boot.startsWith("#!/system/bin/sh"))
        assertEquals(1, Regex("iptables -t nat -C OUTPUT -j ${MagiskRootManager.NAT_CHAIN}").findAll(boot).count())
        assertEquals(1, Regex("ip6tables -t nat -C OUTPUT -j ${MagiskRootManager.NAT_CHAIN}").findAll(boot).count())
    }
}
