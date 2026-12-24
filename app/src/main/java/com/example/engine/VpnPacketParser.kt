package com.example.engine

import java.net.InetAddress

sealed class VpnPacketAction {
    data class DropQuic(val dstIp: String, val dstPort: Int, val isIpv6: Boolean) : VpnPacketAction()
    data class ForwardDns(
        val version: Int,
        val srcIpBytes: ByteArray,
        val dstIpBytes: ByteArray,
        val srcPort: Int,
        val dstPort: Int,
        val dnsPayload: ByteArray,
        val queryDomain: String
    ) : VpnPacketAction()
    data class PassThrough(val protocol: Int, val dstPort: Int) : VpnPacketAction()
}

/**
 * Pure-Kotlin IPv4/IPv6 UDP packet inspector & DNS reply synthesizer (Section 5.14).
 *
 * Designed to be fully JVM unit-testable without an Android device:
 * - Drops UDP/443 (QUIC / HTTP/3) so browsers fall back cleanly to TCP.
 * - Extracts UDP/53 DNS queries so BurpDroidVpnService can forward them via a
 *   protected DatagramSocket to the configured resolver and write back a valid reply.
 */
object VpnPacketParser {

    const val PROTO_TCP = 6
    const val PROTO_UDP = 17
    const val PORT_DNS = 53
    const val PORT_QUIC = 443

    fun inspect(packet: ByteArray, length: Int = packet.size): VpnPacketAction {
        if (length < 20) return VpnPacketAction.PassThrough(-1, -1)
        val version = (packet[0].toInt() ushr 4) and 0x0F
        return when (version) {
            4 -> inspectIpv4(packet, length)
            6 -> inspectIpv6(packet, length)
            else -> VpnPacketAction.PassThrough(-1, -1)
        }
    }

    private fun inspectIpv4(packet: ByteArray, length: Int): VpnPacketAction {
        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (ihl < 20 || length < ihl + 8) return VpnPacketAction.PassThrough(-1, -1)
        val proto = packet[9].toInt() and 0xFF
        val srcPort = readU16(packet, ihl)
        val dstPort = readU16(packet, ihl + 2)
        if (proto != PROTO_UDP) return VpnPacketAction.PassThrough(proto, dstPort)

        val dstIp = formatIpv4(packet, 16)
        if (dstPort == PORT_QUIC) {
            return VpnPacketAction.DropQuic(dstIp, dstPort, isIpv6 = false)
        }
        if (dstPort == PORT_DNS) {
            val udpLen = readU16(packet, ihl + 4)
            val payloadStart = ihl + 8
            val payloadLen = (udpLen - 8).coerceAtMost(length - payloadStart)
            if (payloadLen > 0) {
                val payload = packet.copyOfRange(payloadStart, payloadStart + payloadLen)
                return VpnPacketAction.ForwardDns(
                    version = 4,
                    srcIpBytes = packet.copyOfRange(12, 16),
                    dstIpBytes = packet.copyOfRange(16, 20),
                    srcPort = srcPort,
                    dstPort = dstPort,
                    dnsPayload = payload,
                    queryDomain = parseDnsQueryName(payload)
                )
            }
        }
        return VpnPacketAction.PassThrough(proto, dstPort)
    }

    private fun inspectIpv6(packet: ByteArray, length: Int): VpnPacketAction {
        if (length < 48) return VpnPacketAction.PassThrough(-1, -1)
        val proto = packet[6].toInt() and 0xFF
        val offset = 40
        val srcPort = readU16(packet, offset)
        val dstPort = readU16(packet, offset + 2)
        if (proto != PROTO_UDP) return VpnPacketAction.PassThrough(proto, dstPort)

        val dstIp = runCatching {
            InetAddress.getByAddress(packet.copyOfRange(24, 40)).hostAddress ?: "ipv6"
        }.getOrDefault("ipv6")
        if (dstPort == PORT_QUIC) {
            return VpnPacketAction.DropQuic(dstIp, dstPort, isIpv6 = true)
        }
        if (dstPort == PORT_DNS) {
            val udpLen = readU16(packet, offset + 4)
            val payloadStart = offset + 8
            val payloadLen = (udpLen - 8).coerceAtMost(length - payloadStart)
            if (payloadLen > 0) {
                val payload = packet.copyOfRange(payloadStart, payloadStart + payloadLen)
                return VpnPacketAction.ForwardDns(
                    version = 6,
                    srcIpBytes = packet.copyOfRange(8, 24),
                    dstIpBytes = packet.copyOfRange(24, 40),
                    srcPort = srcPort,
                    dstPort = dstPort,
                    dnsPayload = payload,
                    queryDomain = parseDnsQueryName(payload)
                )
            }
        }
        return VpnPacketAction.PassThrough(proto, dstPort)
    }

    /**
     * Parses QNAME from a raw DNS query message safely (bounds-checked).
     */
    fun parseDnsQueryName(dns: ByteArray): String {
        if (dns.size < 13) return ""
        val sb = StringBuilder()
        var idx = 12
        var steps = 0
        while (idx < dns.size && steps < 64) {
            val labelLen = dns[idx].toInt() and 0xFF
            if (labelLen == 0) break
            if ((labelLen and 0xC0) != 0) break
            idx++
            if (idx + labelLen > dns.size) break
            if (sb.isNotEmpty()) sb.append('.')
            for (i in 0 until labelLen) {
                sb.append((dns[idx + i].toInt() and 0xFF).toChar())
            }
            idx += labelLen
            steps++
        }
        return sb.toString()
    }

    /**
     * Synthesizes a valid IPv4+UDP response packet swapping src/dst IP and ports
     * and recomputing the IPv4 header checksum (UDP checksum 0 = disabled per RFC 768).
     */
    fun buildIpv4DnsResponsePacket(request: VpnPacketAction.ForwardDns, dnsResponse: ByteArray): ByteArray {
        val ipHeaderLen = 20
        val udpLen = 8 + dnsResponse.size
        val totalLen = ipHeaderLen + udpLen
        val out = ByteArray(totalLen)

        // IPv4 header (swap dst -> src, src -> dst)
        out[0] = 0x45.toByte()
        out[1] = 0
        writeU16(out, 2, totalLen)
        writeU16(out, 4, 0)
        writeU16(out, 6, 0x4000) // DF
        out[8] = 64.toByte() // TTL
        out[9] = PROTO_UDP.toByte()
        writeU16(out, 10, 0) // checksum placeholder
        System.arraycopy(request.dstIpBytes, 0, out, 12, 4)
        System.arraycopy(request.srcIpBytes, 0, out, 16, 4)
        writeU16(out, 10, ipv4Checksum(out, 0, ipHeaderLen))

        // UDP header (swap ports)
        writeU16(out, ipHeaderLen, request.dstPort)
        writeU16(out, ipHeaderLen + 2, request.srcPort)
        writeU16(out, ipHeaderLen + 4, udpLen)
        writeU16(out, ipHeaderLen + 6, 0) // optional in IPv4

        System.arraycopy(dnsResponse, 0, out, ipHeaderLen + 8, dnsResponse.size)
        return out
    }

    private fun ipv4Checksum(buf: ByteArray, offset: Int, len: Int): Int {
        var sum = 0
        var i = offset
        while (i < offset + len) {
            val hi = buf[i].toInt() and 0xFF
            val lo = if (i + 1 < offset + len) buf[i + 1].toInt() and 0xFF else 0
            sum += (hi shl 8) or lo
            i += 2
        }
        while ((sum ushr 16) != 0) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return sum.inv() and 0xFFFF
    }

    private fun readU16(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0xFF) shl 8) or (buf[offset + 1].toInt() and 0xFF)

    private fun writeU16(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 1] = (value and 0xFF).toByte()
    }

    private fun formatIpv4(buf: ByteArray, offset: Int): String =
        "${buf[offset].toInt() and 0xFF}.${buf[offset + 1].toInt() and 0xFF}.${buf[offset + 2].toInt() and 0xFF}.${buf[offset + 3].toInt() and 0xFF}"
}

/**
 * Abstraction for per-app VPN package routing so unit tests can assert exact
 * addAllowedApplication / addDisallowedApplication behavior without Android framework.
 */
interface VpnBuilderSink {
    fun addAllowedApplication(packageName: String)
    fun addDisallowedApplication(packageName: String)
}

data class VpnRoutingResult(
    val appliedPackages: List<String>,
    val missingPackages: List<String>,
    val captureAllMode: Boolean
)

object VpnRoutingPolicy {
    const val MAX_BATCH_PACKAGES = 256

    fun apply(
        sink: VpnBuilderSink,
        selectedPackages: Set<String>,
        captureAll: Boolean,
        ownPackageName: String,
        installedPackages: Set<String>? = null
    ): VpnRoutingResult {
        if (captureAll || selectedPackages.isEmpty()) {
            runCatching { sink.addDisallowedApplication(ownPackageName) }
            return VpnRoutingResult(emptyList(), emptyList(), captureAllMode = true)
        }
        val applied = mutableListOf<String>()
        val missing = mutableListOf<String>()
        val candidates = selectedPackages
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != ownPackageName }
            .distinct()
            .take(MAX_BATCH_PACKAGES)

        for (pkg in candidates) {
            if (installedPackages != null && pkg !in installedPackages) {
                missing.add(pkg)
                continue
            }
            try {
                sink.addAllowedApplication(pkg)
                applied.add(pkg)
            } catch (_: Exception) {
                missing.add(pkg)
            }
        }
        if (applied.isEmpty()) {
            // Avoid accidentally routing zero apps silently; disallow self only and flag fallback
            runCatching { sink.addDisallowedApplication(ownPackageName) }
            return VpnRoutingResult(emptyList(), missing, captureAllMode = false)
        }
        return VpnRoutingResult(applied, missing, captureAllMode = false)
    }
}
