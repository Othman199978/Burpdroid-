package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.net.ProxyInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.example.BurpDroidApplication
import com.example.MainActivity
import com.example.R
import com.example.engine.TunnelState
import com.example.engine.VpnBuilderSink
import com.example.engine.VpnPacketAction
import com.example.engine.VpnPacketParser
import com.example.engine.VpnRoutingPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/**
 * Per-app Android VpnService routing controller (Section 5.14).
 *
 * Implements:
 * - Conflict detection when another VPN owns TRANSPORT_VPN.
 * - Atomic tunnel rebuild on selection change (`Apply` button).
 * - Per-app `addAllowedApplication(pkg)` routing with Capture-All fallback (excluding self).
 * - API 29+ `setHttpProxy(127.0.0.1:<port>)` so browsers send HTTP/HTTPS straight to
 *   BurpDroid's unified ProxyServer WITHOUT blackholing raw TCP sockets (fixes 1DM hangs).
 * - Dedicated DNS tunnel route (`10.77.0.2/32`) intercepting UDP/53 and forwarding via a
 *   protected DatagramSocket to the user-configured DNS resolver.
 * - UDP/443 QUIC packet dropping & diagnostic logging whenever packets enter the TUN.
 * - Safe, idempotent shutdown that immediately restores normal connectivity.
 */
class BurpDroidVpnService : VpnService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tunnelFd: ParcelFileDescriptor? = null
    private var readerJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as BurpDroidApplication
        val bus = app.container.diagnosticsBus
        when (intent?.action) {
            ACTION_STOP -> {
                bus.setTunnelState(TunnelState.STOPPING, routeSummary = "Stopping...")
                stopTunnel()
                bus.setTunnelState(TunnelState.IDLE, routeSummary = "Stopped", activePackageCount = 0)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_REBUILD, ACTION_START, null -> {
                val notification = buildNotification("Establishing tunnel...")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                establishOrRebuildTunnel()
            }
        }
        return START_NOT_STICKY
    }

    override fun onRevoke() {
        val bus = (application as BurpDroidApplication).container.diagnosticsBus
        stopTunnel()
        bus.setTunnelState(
            TunnelState.IDLE,
            routeSummary = "Revoked by system",
            activePackageCount = 0,
            lastError = "VPN permission revoked or replaced by another VPN app."
        )
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopTunnel()
        serviceScope.cancel()
        super.onDestroy()
    }

    @Synchronized
    private fun establishOrRebuildTunnel() {
        val container = (application as BurpDroidApplication).container
        val prefs = container.preferences
        val bus = container.diagnosticsBus

        bus.setTunnelState(TunnelState.STARTING)

        // Ensure proxy is running on loopback
        val proxyCfg = prefs.proxyConfig.value
        if (!container.proxyServer.isRunning.value) {
            container.proxyServer.start(proxyCfg)
        }

        // Detect conflicting third-party VPN if tunnelFd is not currently owned by us
        if (tunnelFd == null) {
            val conflict = detectExternalVpnConflict(this)
            if (conflict != null) {
                bus.setVpnConflict(true, conflict)
                bus.setTunnelState(TunnelState.FAILED, lastError = conflict)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return
            } else {
                bus.setVpnConflict(false, "")
            }
        }

        // Detect Android Private DNS active state (warn honestly — Private DNS uses DoT TCP/853)
        bus.setPrivateDnsWarning(isPrivateDnsActive(this))

        val selected = prefs.selectedInterceptPackages.value
        val captureAll = prefs.vpnCaptureAllApps.value
        val dnsResolver = prefs.vpnDnsResolver.value.ifBlank { "1.1.1.1" }
        val strictQuicRoute = prefs.vpnStrictQuicDropRoute.value

        val installed = runCatching {
            val flags = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getInstalledPackages(PackageManager.PackageInfoFlags.of(flags.toLong()))
                    .map { it.packageName }.toSet()
            } else {
                @Suppress("DEPRECATION")
                packageManager.getInstalledPackages(flags).map { it.packageName }.toSet()
            }
        }.getOrNull()

        val builder = Builder()
            .setSession("BurpDroid Per-App Intercept")
            .setMtu(1500)
            .addAddress(TUN_CLIENT_IP, 32)
            .addDnsServer(TUN_DNS_IP)
            .addRoute(TUN_DNS_IP, 32)

        if (strictQuicRoute) {
            // Optional route for QUIC inspection: warns users that raw non-HTTP TCP sockets need root NAT
            builder.addRoute("0.0.0.0", 0)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setHttpProxy(ProxyInfo.buildDirectProxy("127.0.0.1", proxyCfg.port))
            builder.setMetered(false)
        }

        val sink = object : VpnBuilderSink {
            override fun addAllowedApplication(packageName: String) {
                builder.addAllowedApplication(packageName)
            }

            override fun addDisallowedApplication(packageName: String) {
                builder.addDisallowedApplication(packageName)
            }
        }

        val routing = VpnRoutingPolicy.apply(
            sink = sink,
            selectedPackages = selected,
            captureAll = captureAll,
            ownPackageName = packageName,
            installedPackages = installed
        )

        if (routing.missingPackages.isNotEmpty()) {
            bus.recordError("Skipped unavailable packages: ${routing.missingPackages.joinToString(", ")}")
        }

        val newFd = try {
            builder.establish()
        } catch (e: Exception) {
            bus.setTunnelState(TunnelState.FAILED, lastError = e.message ?: "VpnService establish() failed")
            return
        }

        if (newFd == null) {
            val msg = "VpnService.establish() returned null (VPN permission missing or another VPN active)."
            bus.setVpnConflict(true, msg)
            bus.setTunnelState(TunnelState.FAILED, lastError = msg)
            return
        }

        // Atomic swap: replace old FD after new tunnel is live
        val oldFd = tunnelFd
        val oldReader = readerJob
        tunnelFd = newFd
        oldReader?.cancel()
        runCatching { oldFd?.close() }

        val summary = buildString {
            append(if (routing.captureAllMode) "Capture-All (excl. self)" else "${routing.appliedPackages.size} apps")
            append(" · HTTP proxy 127.0.0.1:${proxyCfg.port}")
            append(" · DNS $TUN_DNS_IP→$dnsResolver")
            if (strictQuicRoute) append(" · Full route (QUIC drop)")
        }
        bus.setTunnelState(
            state = TunnelState.ACTIVE,
            routeSummary = summary,
            activePackageCount = if (routing.captureAllMode) -1 else routing.appliedPackages.size,
            captureAllMode = routing.captureAllMode,
            dnsResolver = dnsResolver
        )
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(summary))

        readerJob = serviceScope.launch {
            runPacketLoop(newFd, dnsResolver, bus)
        }
    }

    private fun runPacketLoop(
        fd: ParcelFileDescriptor,
        dnsResolver: String,
        bus: com.example.engine.NetworkDiagnosticsBus
    ) {
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val buffer = ByteArray(32767)
        val resolverAddr = runCatching { InetAddress.getByName(dnsResolver) }
            .getOrElse { InetAddress.getByName("1.1.1.1") }

        while (serviceScope.isActive && tunnelFd === fd) {
            val read = try {
                input.read(buffer)
            } catch (_: Exception) {
                break
            }
            if (read <= 0) continue

            when (val action = VpnPacketParser.inspect(buffer, read)) {
                is VpnPacketAction.DropQuic -> {
                    bus.recordQuicDrop(action.dstIp, action.dstPort)
                    // Intentionally drop UDP/443 so QUIC/HTTP3 falls back to TCP
                }
                is VpnPacketAction.ForwardDns -> {
                    bus.recordDnsQuery(action.queryDomain.ifBlank { "(query)" }, dnsResolver)
                    serviceScope.launch {
                        forwardDnsPacket(action, resolverAddr, output, bus)
                    }
                }
                is VpnPacketAction.PassThrough -> {
                    // No raw TCP user-space stack in pure Kotlin; HTTP/HTTPS arrives via setHttpProxy or Magisk NAT.
                }
            }
        }
    }

    private fun forwardDnsPacket(
        req: VpnPacketAction.ForwardDns,
        resolverAddr: InetAddress,
        tunOut: FileOutputStream,
        bus: com.example.engine.NetworkDiagnosticsBus
    ) {
        try {
            DatagramSocket().use { sock ->
                protect(sock)
                sock.soTimeout = 4_000
                val outPkt = DatagramPacket(req.dnsPayload, req.dnsPayload.size, resolverAddr, 53)
                sock.send(outPkt)
                val respBuf = ByteArray(4096)
                val inPkt = DatagramPacket(respBuf, respBuf.size)
                sock.receive(inPkt)
                val dnsResp = respBuf.copyOf(inPkt.length)
                if (req.version == 4) {
                    val replyPacket = VpnPacketParser.buildIpv4DnsResponsePacket(req, dnsResp)
                    synchronized(tunOut) {
                        tunOut.write(replyPacket)
                    }
                }
            }
        } catch (e: Exception) {
            bus.recordError("DNS forward failed (${req.queryDomain}): ${e.message}")
        }
    }

    @Synchronized
    private fun stopTunnel() {
        readerJob?.cancel()
        readerJob = null
        runCatching { tunnelFd?.close() }
        tunnelFd = null
    }

    private fun buildNotification(summary: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, BurpDroidVpnService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle("BurpDroid Per-App VPN")
            .setContentText(summary)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.proxy_service_stop), stopIntent)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "BurpDroid Per-App VPN",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(ch)
        }
    }

    companion object {
        const val CHANNEL_ID = "burpdroid_vpn_channel"
        const val NOTIFICATION_ID = 1002
        const val TUN_CLIENT_IP = "10.77.0.1"
        const val TUN_DNS_IP = "10.77.0.2"

        const val ACTION_START = "com.example.action.VPN_START"
        const val ACTION_REBUILD = "com.example.action.VPN_REBUILD"
        const val ACTION_STOP = "com.example.action.VPN_STOP"

        fun detectExternalVpnConflict(context: Context): String? {
            return runCatching {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    ?: return null
                @Suppress("DEPRECATION")
                val nets = cm.allNetworks
                for (net in nets) {
                    val caps = cm.getNetworkCapabilities(net)
                    if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                        return "Another VPN is currently active on this device. Disable it in Android VPN settings before starting BurpDroid's per-app tunnel."
                    }
                }
                null
            }.getOrNull()
        }

        fun isPrivateDnsActive(context: Context): Boolean {
            return runCatching {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    ?: return false
                val active = cm.activeNetwork ?: return false
                val lp: LinkProperties = cm.getLinkProperties(active) ?: return false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    lp.isPrivateDnsActive
                } else false
            }.getOrDefault(false)
        }

        fun startOrRebuild(context: Context) {
            val intent = Intent(context, BurpDroidVpnService::class.java).apply {
                action = ACTION_REBUILD
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, BurpDroidVpnService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
