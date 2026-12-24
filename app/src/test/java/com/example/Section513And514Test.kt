package com.example

import com.example.common.CaptureClass
import com.example.common.CaptureFilterConfig
import com.example.common.CaptureFilterEngine
import com.example.common.HttpDirection
import com.example.common.InterceptFilter
import com.example.data.BurpDroidDatabase
import com.example.engine.AppInterceptStatus
import com.example.engine.AppSecurityInspector
import com.example.engine.InterceptManager
import com.example.engine.MagiskRootManager
import com.example.engine.NetworkDiagnosticsBus
import com.example.engine.TunnelState
import com.example.engine.VpnBuilderSink
import com.example.engine.VpnPacketAction
import com.example.engine.VpnPacketParser
import com.example.engine.VpnRoutingPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Section513And514Test {

    // --- Section 5.13: Smart Capture Filtering & Noise Classification ---

    @Test
    fun classifyStaticAssetsAndNoiseEndpointsAsNoiseWithReason() {
        val noiseUrls = listOf(
            "https://app.example.test/static/bundle.js",
            "https://app.example.test/assets/styles.css",
            "https://app.example.test/img/logo.png",
            "https://app.example.test/fonts/inter.woff2",
            "https://app.example.test/favicon.ico",
            "https://app.example.test/api/v1/analytics",
            "https://app.example.test/beacon?e=view",
            "https://app.example.test/heartbeat"
        )
        noiseUrls.forEach { url ->
            val res = CaptureFilterEngine.classify(method = "GET", url = url)
            assertEquals("Expected NOISE for $url", CaptureClass.NOISE, res.captureClass)
            assertTrue("Expected explainable reason for $url", res.reason.isNotBlank())
        }

        val optionsRes = CaptureFilterEngine.classify(
            method = "OPTIONS",
            url = "https://app.example.test/api/users",
            requestBody = ""
        )
        assertEquals(CaptureClass.NOISE, optionsRes.captureClass)
        assertTrue(optionsRes.reason.contains("OPTIONS", ignoreCase = true))
    }

    @Test
    fun classifyMeaningfulTrafficAndOverrides() {
        val html = CaptureFilterEngine.classify(
            method = "GET",
            url = "https://app.example.test/dashboard",
            contentType = "text/html; charset=utf-8"
        )
        assertEquals(CaptureClass.MEANINGFUL, html.captureClass)

        val json = CaptureFilterEngine.classify(
            method = "GET",
            url = "https://app.example.test/v1/profile",
            contentType = "application/json"
        )
        assertEquals(CaptureClass.MEANINGFUL, json.captureClass)

        val post = CaptureFilterEngine.classify(
            method = "POST",
            url = "https://app.example.test/submit",
            requestBody = "{\"ok\":true}"
        )
        assertEquals(CaptureClass.MEANINGFUL, post.captureClass)

        val repeater = CaptureFilterEngine.classify(
            method = "GET",
            url = "https://app.example.test/static/app.js",
            source = "REPEATER"
        )
        assertEquals(CaptureClass.MEANINGFUL, repeater.captureClass)

        val starred = CaptureFilterEngine.classify(
            method = "GET",
            url = "https://app.example.test/favicon.ico",
            starred = true
        )
        assertEquals(CaptureClass.MEANINGFUL, starred.captureClass)

        val watched = CaptureFilterEngine.classify(
            method = "GET",
            url = "https://app.example.test/static/secret.js",
            config = CaptureFilterConfig.defaults().copy(watchListSubstrings = listOf("secret.js"))
        )
        assertEquals(CaptureClass.MEANINGFUL, watched.captureClass)
    }

    @Test
    fun disablingFilterRuleOrGlobalToggleRevealsAsset() {
        val cfgNoJs = CaptureFilterConfig.defaults().copy(
            excludedExtensions = CaptureFilterConfig.defaultExtensionRules().map {
                if (it.pattern == ".js") it.copy(enabled = false) else it
            }
        )
        val resNoJs = CaptureFilterEngine.classify(
            method = "GET",
            url = "https://app.example.test/static/app.js",
            config = cfgNoJs
        )
        assertTrue(resNoJs.captureClass != CaptureClass.NOISE)

        val resDisabled = CaptureFilterEngine.classify(
            method = "GET",
            url = "https://app.example.test/favicon.ico",
            config = CaptureFilterConfig.defaults().copy(enabled = false)
        )
        assertEquals(CaptureClass.MEANINGFUL, resDisabled.captureClass)
    }

    @Test
    fun explicitInterceptRuleTakesPrecedenceOverNoiseClassification() {
        val mgr = InterceptManager(initialEnabled = true)
        assertFalse(mgr.hasExplicitFilterMatch())
        mgr.updateFilter(InterceptFilter(urlRegex = ".*\\.js$"))
        assertTrue(mgr.hasExplicitFilterMatch())
        assertTrue(
            mgr.shouldIntercept(
                direction = HttpDirection.REQUEST,
                url = "https://app.example.test/static/app.js",
                method = "GET",
                contentType = "application/javascript",
                inScope = true
            )
        )
    }

    @Test
    fun captureFilterConfigRoundTripsJson() {
        val original = CaptureFilterConfig.defaults().copy(
            filterOptionsPreflightWithoutBody = false,
            watchListSubstrings = listOf("token", "auth")
        )
        val decoded = CaptureFilterConfig.fromJson(CaptureFilterConfig.toJson(original))
        assertEquals(original, decoded)
    }

    @Test
    fun classifyMimeWildcardsWatchListPrecedenceAndUnknownFallback() {
        val imageMime = CaptureFilterEngine.classify(
            method = "GET",
            url = "https://app.example.test/avatar?id=42",
            contentType = "image/webp"
        )
        assertEquals(CaptureClass.NOISE, imageMime.captureClass)
        assertTrue(imageMime.reason.contains("MIME", ignoreCase = true))

        val fontMime = CaptureFilterEngine.classify(
            method = "GET",
            url = "https://app.example.test/asset?f=1",
            contentType = "font/woff2"
        )
        assertEquals(CaptureClass.NOISE, fontMime.captureClass)

        val unknown = CaptureFilterEngine.classify(
            method = "GET",
            url = "https://app.example.test/custom/endpoint",
            contentType = "application/octet-stream"
        )
        assertEquals(CaptureClass.UNKNOWN, unknown.captureClass)

        val watchOverride = CaptureFilterEngine.classify(
            method = "GET",
            url = "https://app.example.test/analytics/auth-check.js",
            contentType = "image/png",
            config = CaptureFilterConfig.defaults().copy(watchListSubstrings = listOf("auth-check"))
        )
        assertEquals(CaptureClass.MEANINGFUL, watchOverride.captureClass)
        assertTrue(watchOverride.reason.contains("watch list", ignoreCase = true))
    }

    @Test
    fun roomMigration3To4MetadataIsValid() {
        assertEquals(3, BurpDroidDatabase.MIGRATION_3_4.startVersion)
        assertEquals(4, BurpDroidDatabase.MIGRATION_3_4.endVersion)
    }

    // --- Section 5.14: Per-App VPN Routing, Packet Parser, Diagnostics & Magisk ---

    private class RecordingVpnSink : VpnBuilderSink {
        val allowed = mutableListOf<String>()
        val disallowed = mutableListOf<String>()
        override fun addAllowedApplication(packageName: String) {
            allowed.add(packageName)
        }
        override fun addDisallowedApplication(packageName: String) {
            disallowed.add(packageName)
        }
    }

    @Test
    fun vpnRoutingPolicyIsolatesSelectedPackagesAndExcludesMissingAndSelf() {
        val sink = RecordingVpnSink()
        val result = VpnRoutingPolicy.apply(
            sink = sink,
            selectedPackages = setOf("com.browser.one", "com.missing.app", "com.example"),
            captureAll = false,
            ownPackageName = "com.example",
            installedPackages = setOf("com.browser.one", "com.other.app", "com.example")
        )
        assertFalse(result.captureAllMode)
        assertEquals(listOf("com.browser.one"), result.appliedPackages)
        assertEquals(listOf("com.missing.app"), result.missingPackages)
        assertEquals(listOf("com.browser.one"), sink.allowed)
        assertTrue(sink.disallowed.isEmpty())

        // Rebuild with updated selection
        val rebuildSink = RecordingVpnSink()
        val rebuilt = VpnRoutingPolicy.apply(
            sink = rebuildSink,
            selectedPackages = setOf("com.other.app"),
            captureAll = false,
            ownPackageName = "com.example",
            installedPackages = setOf("com.browser.one", "com.other.app", "com.example")
        )
        assertEquals(listOf("com.other.app"), rebuilt.appliedPackages)
        assertEquals(listOf("com.other.app"), rebuildSink.allowed)

        // Capture-All fallback excludes BurpDroid itself
        val allSink = RecordingVpnSink()
        val allResult = VpnRoutingPolicy.apply(
            sink = allSink,
            selectedPackages = setOf("com.browser.one"),
            captureAll = true,
            ownPackageName = "com.example",
            installedPackages = setOf("com.browser.one", "com.example")
        )
        assertTrue(allResult.captureAllMode)
        assertTrue(allSink.allowed.isEmpty())
        assertEquals(listOf("com.example"), allSink.disallowed)
    }

    @Test
    fun vpnPacketParserDropsIpv4AndIpv6QuicAndForwardsDns() {
        val ipv4Quic = buildIpv4UdpPacket(
            srcIp = byteArrayOf(10, 77, 0, 1),
            dstIp = byteArrayOf(1, 1, 1, 1),
            srcPort = 54321,
            dstPort = 443,
            payload = byteArrayOf(0xC0.toByte(), 0x00, 0x00, 0x01)
        )
        val q4 = VpnPacketParser.inspect(ipv4Quic)
        assertTrue(q4 is VpnPacketAction.DropQuic)
        q4 as VpnPacketAction.DropQuic
        assertEquals("1.1.1.1", q4.dstIp)
        assertEquals(443, q4.dstPort)
        assertFalse(q4.isIpv6)

        val ipv6Quic = buildIpv6UdpPacket(
            srcPort = 54322,
            dstPort = 443,
            payload = byteArrayOf(0xC0.toByte(), 0x00, 0x00, 0x01)
        )
        val q6 = VpnPacketParser.inspect(ipv6Quic)
        assertTrue(q6 is VpnPacketAction.DropQuic)
        assertTrue((q6 as VpnPacketAction.DropQuic).isIpv6)

        // Minimal DNS query for "example.test"
        val dnsPayload = byteArrayOf(
            0x12, 0x34, 0x01, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
            7, 'e'.code.toByte(), 'x'.code.toByte(), 'a'.code.toByte(), 'm'.code.toByte(), 'p'.code.toByte(), 'l'.code.toByte(), 'e'.code.toByte(),
            4, 't'.code.toByte(), 'e'.code.toByte(), 's'.code.toByte(), 't'.code.toByte(),
            0
        )
        val ipv4Dns = buildIpv4UdpPacket(
            srcIp = byteArrayOf(10, 77, 0, 1),
            dstIp = byteArrayOf(10, 77, 0, 2),
            srcPort = 51234,
            dstPort = 53,
            payload = dnsPayload
        )
        val dnsAction = VpnPacketParser.inspect(ipv4Dns)
        assertTrue(dnsAction is VpnPacketAction.ForwardDns)
        dnsAction as VpnPacketAction.ForwardDns
        assertEquals("example.test", dnsAction.queryDomain)

        val reply = VpnPacketParser.buildIpv4DnsResponsePacket(dnsAction, dnsPayload)
        // Version 4, IHL 5, proto UDP (17), src IP = old dst (10.77.0.2), dst IP = old src (10.77.0.1)
        assertEquals(0x45.toByte(), reply[0])
        assertEquals(17.toByte(), reply[9])
        assertEquals(10, reply[12].toInt() and 0xFF)
        assertEquals(77, reply[13].toInt() and 0xFF)
        assertEquals(0, reply[14].toInt() and 0xFF)
        assertEquals(2, reply[15].toInt() and 0xFF)
        assertEquals(10, reply[16].toInt() and 0xFF)
        assertEquals(77, reply[17].toInt() and 0xFF)
        assertEquals(0, reply[18].toInt() and 0xFF)
        assertEquals(1, reply[19].toInt() and 0xFF)
        // Swapped ports: src=53, dst=51234
        val replySrcPort = ((reply[20].toInt() and 0xFF) shl 8) or (reply[21].toInt() and 0xFF)
        val replyDstPort = ((reply[22].toInt() and 0xFF) shl 8) or (reply[23].toInt() and 0xFF)
        assertEquals(53, replySrcPort)
        assertEquals(51234, replyDstPort)
    }

    @Test
    fun appSecurityInspectorResolvesStatusBadgesCorrectly() {
        assertEquals(
            AppInterceptStatus.BLOCKED,
            AppSecurityInspector.resolveBadge(
                isSelected = true, isRouted = true, hasVpnConflict = true,
                pinningRisk = false, detectedVpnBehavior = false
            )
        )
        assertEquals(
            AppInterceptStatus.DETECTED_VPN,
            AppSecurityInspector.resolveBadge(
                isSelected = true, isRouted = true, hasVpnConflict = false,
                pinningRisk = false, detectedVpnBehavior = true
            )
        )
        assertEquals(
            AppInterceptStatus.PINNING_RISK,
            AppSecurityInspector.resolveBadge(
                isSelected = true, isRouted = true, hasVpnConflict = false,
                pinningRisk = true, detectedVpnBehavior = false
            )
        )
        assertEquals(
            AppInterceptStatus.CAPTURED,
            AppSecurityInspector.resolveBadge(
                isSelected = true, isRouted = true, hasVpnConflict = false,
                pinningRisk = false, detectedVpnBehavior = false
            )
        )
        assertEquals(
            AppInterceptStatus.NOT_SELECTED,
            AppSecurityInspector.resolveBadge(
                isSelected = false, isRouted = false, hasVpnConflict = false,
                pinningRisk = false, detectedVpnBehavior = false
            )
        )
    }

    @Test
    fun networkDiagnosticsBusTracksCountersAndExportsReport() {
        val bus = NetworkDiagnosticsBus()
        bus.setTunnelState(
            state = TunnelState.ACTIVE,
            routeSummary = "HTTP Proxy 127.0.0.1:8080 + DNS 10.77.0.2/32",
            activePackageCount = 1,
            captureAllMode = false,
            dnsResolver = "1.1.1.1"
        )
        bus.recordQuicDrop("api.example.test", 443, "com.browser.one")
        bus.recordDnsQuery("api.example.test", "1.1.1.1", "com.browser.one")
        bus.recordTlsResult("api.example.test", success = false, reason = "certificate_unknown", appPackage = "com.browser.one")
        bus.recordCapturedRequest("com.browser.one")

        val snap = bus.snapshot.value
        assertEquals(TunnelState.ACTIVE, snap.tunnelState)
        assertEquals(1L, snap.droppedQuicCount)
        assertEquals(1L, snap.interceptedDnsCount)
        assertEquals(1L, snap.tlsFailureCount)
        assertEquals(1, snap.capturedLastMinute)
        val appStat = snap.perAppStats["com.browser.one"]!!
        assertEquals(1, appStat.droppedQuicPackets)
        assertEquals(1, appStat.dnsQueries)
        assertEquals(1, appStat.tlsFailures)
        assertEquals(1, appStat.capturedRequests)

        val exported = snap.exportText()
        assertTrue(exported.contains("BurpDroid Network Diagnostics Report"))
        assertTrue(exported.contains("com.browser.one"))
        assertTrue(exported.contains("certificate_unknown"))
    }

    @Test
    fun magiskCleanupScriptCleansIsolatedChainsOnly() {
        val script = MagiskRootManager.buildCleanupChainScript(emptyList())
        assertTrue(script.contains(MagiskRootManager.NAT_CHAIN))
        assertTrue(script.contains(MagiskRootManager.FILTER_CHAIN))
        assertFalse("Must never flush global OUTPUT chain", script.contains("iptables -F OUTPUT"))
        assertFalse("Must never flush global nat OUTPUT chain", script.contains("iptables -t nat -F OUTPUT"))
    }

    private fun buildIpv4UdpPacket(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val udpLen = 8 + payload.size
        val totalLen = 20 + udpLen
        val out = ByteArray(totalLen)
        out[0] = 0x45.toByte()
        out[2] = ((totalLen ushr 8) and 0xFF).toByte()
        out[3] = (totalLen and 0xFF).toByte()
        out[9] = 17.toByte() // UDP
        System.arraycopy(srcIp, 0, out, 12, 4)
        System.arraycopy(dstIp, 0, out, 16, 4)
        out[20] = ((srcPort ushr 8) and 0xFF).toByte()
        out[21] = (srcPort and 0xFF).toByte()
        out[22] = ((dstPort ushr 8) and 0xFF).toByte()
        out[23] = (dstPort and 0xFF).toByte()
        out[24] = ((udpLen ushr 8) and 0xFF).toByte()
        out[25] = (udpLen and 0xFF).toByte()
        System.arraycopy(payload, 0, out, 28, payload.size)
        return out
    }

    private fun buildIpv6UdpPacket(
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val udpLen = 8 + payload.size
        val out = ByteArray(40 + udpLen)
        out[0] = 0x60.toByte() // IPv6
        out[4] = ((udpLen ushr 8) and 0xFF).toByte()
        out[5] = (udpLen and 0xFF).toByte()
        out[6] = 17.toByte() // Next header = UDP
        // src = ::1, dst = 2606:4700:4700::1111
        out[23] = 1
        out[24] = 0x26.toByte(); out[25] = 0x06
        out[26] = 0x47; out[27] = 0x00
        out[28] = 0x47; out[29] = 0x00
        out[38] = 0x11; out[39] = 0x11
        out[40] = ((srcPort ushr 8) and 0xFF).toByte()
        out[41] = (srcPort and 0xFF).toByte()
        out[42] = ((dstPort ushr 8) and 0xFF).toByte()
        out[43] = (dstPort and 0xFF).toByte()
        out[44] = ((udpLen ushr 8) and 0xFF).toByte()
        out[45] = (udpLen and 0xFF).toByte()
        System.arraycopy(payload, 0, out, 48, payload.size)
        return out
    }
}
