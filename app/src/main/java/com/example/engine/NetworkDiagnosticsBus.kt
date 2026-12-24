package com.example.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

enum class TunnelState(val labelEn: String, val labelAr: String) {
    IDLE("IDLE", "خامل"),
    STARTING("STARTING", "جارٍ التشغيل"),
    ACTIVE("ACTIVE", "نشط"),
    STOPPING("STOPPING", "جارٍ الإيقاف"),
    FAILED("FAILED", "فشل")
}

enum class AppInterceptStatus(val labelEn: String, val labelAr: String) {
    CAPTURED("CAPTURED", "مُلتقط"),
    NOT_SELECTED("NOT_SELECTED", "غير محدد"),
    BLOCKED("BLOCKED", "محجوب"),
    PINNING_RISK("PINNING_RISK", "خطر تثبيت الشهادة"),
    DETECTED_VPN("DETECTED_VPN", "رفض VPN محتمل")
}

data class DiagnosticEvent(
    val id: String = UUID.randomUUID().toString(),
    val category: String, // QUIC_DROP, DNS, TLS_OK, TLS_FAIL, VPN, ERROR
    val appPackage: String = "",
    val host: String = "",
    val detail: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class PerAppDiagnosticStats(
    val packageName: String = "",
    val capturedRequests: Int = 0,
    val droppedQuicPackets: Int = 0,
    val dnsQueries: Int = 0,
    val tlsSuccess: Int = 0,
    val tlsFailures: Int = 0,
    val lastTlsReason: String = "",
    val lastError: String = ""
)

data class NetworkDiagnosticsSnapshot(
    val tunnelState: TunnelState = TunnelState.IDLE,
    val routeSummary: String = "None",
    val dnsResolver: String = "1.1.1.1",
    val vpnConflictDetected: Boolean = false,
    val vpnConflictDetail: String = "",
    val captureAllMode: Boolean = false,
    val privateDnsWarning: Boolean = false,
    val activePackageCount: Int = 0,
    val boundAddresses: List<String> = emptyList(),
    val droppedQuicCount: Long = 0,
    val interceptedDnsCount: Long = 0,
    val tlsSuccessCount: Long = 0,
    val tlsFailureCount: Long = 0,
    val capturedLastMinute: Int = 0,
    val lastError: String = "",
    val recentEvents: List<DiagnosticEvent> = emptyList(),
    val perAppStats: Map<String, PerAppDiagnosticStats> = emptyMap()
) {
    fun exportText(): String = buildString {
        appendLine("BurpDroid Network Diagnostics Report")
        appendLine("====================================")
        appendLine("Tunnel State: ${tunnelState.name}")
        if (boundAddresses.isNotEmpty()) appendLine("Bound Addresses: ${boundAddresses.joinToString(", ")}")
        appendLine("Capture-All Mode: $captureAllMode")
        appendLine("Active Packages: $activePackageCount")
        appendLine("Route Summary: $routeSummary")
        appendLine("DNS Resolver: $dnsResolver")
        appendLine("VPN Conflict: $vpnConflictDetected ${vpnConflictDetail.ifBlank { "" }}".trim())
        appendLine("Private DNS Active Warning: $privateDnsWarning")
        appendLine("Captured Requests (last 60s): $capturedLastMinute")
        appendLine("Dropped QUIC Packets (UDP/443): $droppedQuicCount")
        appendLine("Intercepted DNS Queries (UDP/53): $interceptedDnsCount")
        appendLine("TLS Handshakes: $tlsSuccessCount OK / $tlsFailureCount FAILED")
        if (lastError.isNotBlank()) appendLine("Last Error: $lastError")
        if (perAppStats.isNotEmpty()) {
            appendLine()
            appendLine("Per-App Stats:")
            perAppStats.values.sortedBy { it.packageName }.forEach { st ->
                appendLine(
                    "- ${st.packageName}: req=${st.capturedRequests}, quicDrop=${st.droppedQuicPackets}, " +
                        "dns=${st.dnsQueries}, tls=${st.tlsSuccess}/${st.tlsFailures}" +
                        (if (st.lastTlsReason.isNotBlank()) " (${st.lastTlsReason})" else "")
                )
            }
        }
        if (recentEvents.isNotEmpty()) {
            appendLine()
            appendLine("Recent Events (${recentEvents.size}):")
            recentEvents.take(100).forEach { ev ->
                appendLine("[${ev.category}] ${ev.appPackage.ifBlank { "tunnel" }} ${ev.host} — ${ev.detail}")
            }
        }
    }
}

/**
 * Shared diagnostic event bus for VPN lifecycle, QUIC drops, DNS forwarding,
 * TLS handshake results, and per-app counters (Sections 5.14 & 10).
 */
class NetworkDiagnosticsBus(
    private val maxEvents: Int = 250
) {
    private val events = CopyOnWriteArrayList<DiagnosticEvent>()
    private val capturedTimestamps = CopyOnWriteArrayList<Long>()
    private val appStats = ConcurrentHashMap<String, PerAppDiagnosticStats>()

    private val _snapshot = MutableStateFlow(NetworkDiagnosticsSnapshot())
    val snapshot: StateFlow<NetworkDiagnosticsSnapshot> = _snapshot.asStateFlow()

    fun setTunnelState(
        state: TunnelState,
        routeSummary: String? = null,
        activePackageCount: Int? = null,
        captureAllMode: Boolean? = null,
        dnsResolver: String? = null,
        lastError: String? = null
    ) {
        val cur = _snapshot.value
        _snapshot.value = cur.copy(
            tunnelState = state,
            routeSummary = routeSummary ?: cur.routeSummary,
            activePackageCount = activePackageCount ?: cur.activePackageCount,
            captureAllMode = captureAllMode ?: cur.captureAllMode,
            dnsResolver = dnsResolver ?: cur.dnsResolver,
            lastError = lastError ?: if (state == TunnelState.ACTIVE) "" else cur.lastError,
            capturedLastMinute = countLastMinute(),
            recentEvents = events.take(60),
            perAppStats = appStats.toMap()
        )
        pushEvent("VPN", "", "", "Tunnel → ${state.name}" + if (!lastError.isNullOrBlank()) ": $lastError" else "")
    }

    fun setVpnConflict(detected: Boolean, detail: String = "") {
        _snapshot.value = _snapshot.value.copy(
            vpnConflictDetected = detected,
            vpnConflictDetail = detail,
            lastError = if (detected) detail else _snapshot.value.lastError
        )
        if (detected) {
            pushEvent("VPN", "", "", "Conflict: $detail")
        }
    }

    fun setPrivateDnsWarning(active: Boolean) {
        _snapshot.value = _snapshot.value.copy(privateDnsWarning = active)
    }

    fun setBoundAddresses(addresses: List<String>) {
        _snapshot.value = _snapshot.value.copy(boundAddresses = addresses)
    }

    fun recordQuicDrop(dstHost: String, dstPort: Int = 443, appPackage: String = "") {
        val pkg = appPackage.ifBlank { "vpn" }
        appStats.compute(pkg) { _, prev ->
            (prev ?: PerAppDiagnosticStats(packageName = pkg)).let {
                it.copy(droppedQuicPackets = it.droppedQuicPackets + 1)
            }
        }
        pushEvent("QUIC_DROP", appPackage, dstHost, "Dropped UDP/$dstPort packet to encourage TCP fallback")
        _snapshot.value = _snapshot.value.copy(
            droppedQuicCount = _snapshot.value.droppedQuicCount + 1,
            recentEvents = events.take(60),
            perAppStats = appStats.toMap(),
            capturedLastMinute = countLastMinute()
        )
    }

    fun recordDnsQuery(domain: String, resolver: String, appPackage: String = "") {
        val pkg = appPackage.ifBlank { "vpn" }
        appStats.compute(pkg) { _, prev ->
            (prev ?: PerAppDiagnosticStats(packageName = pkg)).let {
                it.copy(dnsQueries = it.dnsQueries + 1)
            }
        }
        pushEvent("DNS", appPackage, domain, "Forwarded UDP/53 query → $resolver")
        _snapshot.value = _snapshot.value.copy(
            interceptedDnsCount = _snapshot.value.interceptedDnsCount + 1,
            dnsResolver = resolver,
            recentEvents = events.take(60),
            perAppStats = appStats.toMap(),
            capturedLastMinute = countLastMinute()
        )
    }

    fun recordTlsResult(host: String, success: Boolean, reason: String = "", appPackage: String = "") {
        val pkg = appPackage.ifBlank { "proxy" }
        appStats.compute(pkg) { _, prev ->
            val base = prev ?: PerAppDiagnosticStats(packageName = pkg)
            if (success) base.copy(tlsSuccess = base.tlsSuccess + 1)
            else base.copy(tlsFailures = base.tlsFailures + 1, lastTlsReason = reason, lastError = reason)
        }
        pushEvent(
            if (success) "TLS_OK" else "TLS_FAIL",
            appPackage,
            host,
            if (success) "TLS handshake succeeded" else "TLS failed: ${reason.ifBlank { "client rejected CA / pinning" }}"
        )
        _snapshot.value = _snapshot.value.copy(
            tlsSuccessCount = _snapshot.value.tlsSuccessCount + if (success) 1 else 0,
            tlsFailureCount = _snapshot.value.tlsFailureCount + if (success) 0 else 1,
            lastError = if (!success && reason.isNotBlank()) "$host: $reason" else _snapshot.value.lastError,
            recentEvents = events.take(60),
            perAppStats = appStats.toMap(),
            capturedLastMinute = countLastMinute()
        )
    }

    fun recordCapturedRequest(appPackage: String = "") {
        val now = System.currentTimeMillis()
        capturedTimestamps.add(now)
        trimOldTimestamps(now)
        val pkg = appPackage.ifBlank { "proxy" }
        appStats.compute(pkg) { _, prev ->
            (prev ?: PerAppDiagnosticStats(packageName = pkg)).let {
                it.copy(capturedRequests = it.capturedRequests + 1)
            }
        }
        _snapshot.value = _snapshot.value.copy(
            capturedLastMinute = capturedTimestamps.size,
            perAppStats = appStats.toMap()
        )
    }

    fun recordError(message: String, appPackage: String = "") {
        if (appPackage.isNotBlank()) {
            appStats.compute(appPackage) { _, prev ->
                (prev ?: PerAppDiagnosticStats(packageName = appPackage)).copy(lastError = message)
            }
        }
        pushEvent("ERROR", appPackage, "", message)
        _snapshot.value = _snapshot.value.copy(
            lastError = message,
            recentEvents = events.take(60),
            perAppStats = appStats.toMap()
        )
    }

    fun clear() {
        events.clear()
        capturedTimestamps.clear()
        appStats.clear()
        val cur = _snapshot.value
        _snapshot.value = NetworkDiagnosticsSnapshot(
            tunnelState = cur.tunnelState,
            routeSummary = cur.routeSummary,
            dnsResolver = cur.dnsResolver,
            vpnConflictDetected = cur.vpnConflictDetected,
            vpnConflictDetail = cur.vpnConflictDetail,
            captureAllMode = cur.captureAllMode,
            privateDnsWarning = cur.privateDnsWarning,
            activePackageCount = cur.activePackageCount,
            boundAddresses = cur.boundAddresses
        )
    }

    private fun pushEvent(category: String, appPackage: String, host: String, detail: String) {
        events.add(0, DiagnosticEvent(category = category, appPackage = appPackage, host = host, detail = detail))
        while (events.size > maxEvents) {
            events.removeAt(events.lastIndex)
        }
    }

    private fun countLastMinute(): Int {
        val now = System.currentTimeMillis()
        trimOldTimestamps(now)
        return capturedTimestamps.size
    }

    private fun trimOldTimestamps(now: Long) {
        val cutoff = now - 60_000L
        while (capturedTimestamps.isNotEmpty() && capturedTimestamps.firstOrNull()?.let { it < cutoff } == true) {
            capturedTimestamps.removeAt(0)
        }
    }
}
