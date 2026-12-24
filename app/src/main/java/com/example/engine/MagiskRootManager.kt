package com.example.engine

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import com.example.data.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class RootState {
    UNKNOWN,
    NOT_ROOTED,
    AVAILABLE_NOT_GRANTED,
    GRANTED,
    DENIED
}

data class RootStatus(
    val state: RootState = RootState.UNKNOWN,
    val suPath: String = "",
    val magiskVersion: String = "",
    val uidLine: String = "",
    val systemProxyValue: String = "",
    val appliedByBurpDroid: Boolean = false,
    val tempCaInstalled: Boolean = false,
    val tempCaHashFile: String = "",
    val detailMessage: String = ""
)

data class InstalledAppEntry(
    val packageName: String,
    val label: String,
    val uid: Int,
    val icon: Drawable? = null,
    val isBrowserLike: Boolean = false,
    val isSystemApp: Boolean = false
)

data class RedirectedAppRule(
    val uid: Int,
    val packageName: String,
    val label: String,
    val port: Int
)

data class NetworkRestoreReport(
    val success: Boolean,
    val chainCleaned: Boolean,
    val proxyRestored: Boolean,
    val caUnmounted: Boolean,
    val details: List<String>,
    val errors: List<String>
) {
    fun summary(): String {
        val parts = mutableListOf<String>()
        if (details.isNotEmpty()) parts.addAll(details)
        if (errors.isNotEmpty()) parts.addAll(errors.map { "ERROR: $it" })
        return parts.joinToString(" | ").ifBlank { "No active modifications found." }
    }
}

data class RootCommandLog(
    val id: Long = System.nanoTime(),
    val timestampMs: Long = System.currentTimeMillis(),
    val command: String,
    val exitCode: Int,
    val stdout: String,
    val stderr: String
)

data class ShellResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String
)

/**
 * Real Magisk & root privilege integration for authorized testing devices.
 *
 * Security & network-safety invariants:
 * - Never executes unvalidated user input in a shell (strict host/IP/port/UID/path checks).
 * - Never fakes root status or silently swallows restoration errors.
 * - Uses an isolated iptables NAT chain (`BURPDROID_NAT`) so cleanup ONLY removes BurpDroid's
 *   own jump and rules and never flushes unrelated firewall/VPN rules.
 * - Backs up the previous `settings get global http_proxy` value before changing it and
 *   restores/deletes it cleanly on stop, crash recovery, or Emergency Network Restoration.
 * - Persists all active system modification markers in [AppPreferences] so state survives
 *   process death and force-stop.
 */
class MagiskRootManager(
    private val filesDir: File? = null,
    private val preferences: AppPreferences? = null,
    private val ownUidProvider: () -> Int = { -1 }
) {
    private val _status = MutableStateFlow(
        RootStatus(
            systemProxyValue = preferences?.getAppliedSystemProxy().orEmpty(),
            appliedByBurpDroid = preferences?.getAppliedSystemProxy()?.isNotBlank() == true,
            tempCaInstalled = preferences?.isTempCaInstalled() == true,
            tempCaHashFile = preferences?.getTempCaHashFile().orEmpty()
        )
    )
    val status: StateFlow<RootStatus> = _status.asStateFlow()

    private val _redirectedApps = MutableStateFlow(loadPersistedRedirectRules())
    val redirectedApps: StateFlow<List<RedirectedAppRule>> = _redirectedApps.asStateFlow()

    private val _commandLogs = MutableStateFlow<List<RootCommandLog>>(emptyList())
    val commandLogs: StateFlow<List<RootCommandLog>> = _commandLogs.asStateFlow()

    private val uidLabelCache = ConcurrentHashMap<Int, String>()

    private fun loadPersistedRedirectRules(): List<RedirectedAppRule> {
        val specs = preferences?.getActiveRedirectSpecs() ?: return emptyList()
        return specs.mapNotNull { parseRedirectSpec(it) }.sortedBy { it.label.lowercase() }
    }

    private fun persistRedirectRules(rules: List<RedirectedAppRule>) {
        preferences?.saveActiveRedirectSpecs(rules.map { formatRedirectSpec(it) }.toSet())
    }

    suspend fun detectRoot(): RootStatus = withContext(Dispatchers.IO) {
        val foundPath = KNOWN_SU_PATHS.firstOrNull { path ->
            val f = File(path)
            f.exists() && f.canExecute()
        } ?: run {
            val which = runProcess(listOf("sh", "-c", "command -v su 2>/dev/null || true"), timeoutSec = 4)
            which.stdout.trim().takeIf { it.isNotEmpty() && File(it).exists() }
        }.orEmpty()

        val magiskBinaryExists = File("/data/adb/magisk/magisk").exists() ||
            File("/system/bin/magisk").exists() ||
            File("/sbin/magisk").exists() ||
            File("/debug_ramdisk/magisk").exists()

        val newStatus = if (foundPath.isEmpty() && !magiskBinaryExists) {
            _status.value.copy(
                state = RootState.NOT_ROOTED,
                suPath = "",
                magiskVersion = "",
                detailMessage = "No su/Magisk binary found on device."
            )
        } else {
            val nextState = if (_status.value.state == RootState.GRANTED) RootState.GRANTED else RootState.AVAILABLE_NOT_GRANTED
            _status.value.copy(
                state = nextState,
                suPath = foundPath.ifEmpty { "magisk" },
                detailMessage = if (nextState == RootState.GRANTED) "Root granted" else "Root binary detected; tap Request Root to grant via Magisk."
            )
        }
        _status.value = newStatus
        newStatus
    }

    suspend fun requestRoot(): RootStatus = withContext(Dispatchers.IO) {
        val detected = detectRoot()
        if (detected.state == RootState.NOT_ROOTED) return@withContext detected

        val suCmd = if (detected.suPath.startsWith("/")) detected.suPath else "su"
        val res = runSuCommand("id; magisk -v 2>/dev/null || true", suBinary = suCmd, timeoutSec = 15)
        val granted = res.exitCode == 0 && res.stdout.contains("uid=0")
        val lines = res.stdout.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val uidLine = lines.firstOrNull { it.contains("uid=") }.orEmpty()
        val magiskVer = lines.firstOrNull { !it.contains("uid=") }.orEmpty()

        val updated = if (granted) {
            val proxyVal = readSystemProxyInternal(suCmd)
            val applied = preferences?.getAppliedSystemProxy().orEmpty()
            detected.copy(
                state = RootState.GRANTED,
                uidLine = uidLine,
                magiskVersion = magiskVer,
                systemProxyValue = proxyVal,
                appliedByBurpDroid = applied.isNotBlank() && proxyVal == applied,
                detailMessage = "Root granted via Magisk"
            )
        } else {
            detected.copy(
                state = RootState.DENIED,
                uidLine = uidLine,
                detailMessage = res.stderr.ifBlank { "Root permission denied (exit ${res.exitCode})." }
            )
        }
        _status.value = updated
        updated
    }

    suspend fun refreshSystemProxy(): String = withContext(Dispatchers.IO) {
        if (_status.value.state != RootState.GRANTED) return@withContext ""
        val value = readSystemProxyInternal(activeSuBinary())
        val applied = preferences?.getAppliedSystemProxy().orEmpty()
        _status.value = _status.value.copy(
            systemProxyValue = value,
            appliedByBurpDroid = applied.isNotBlank() && value == applied
        )
        value
    }

    private fun readSystemProxyInternal(suBinary: String): String {
        val res = runSuCommand("settings get global http_proxy", suBinary = suBinary)
        return res.stdout.trim().takeUnless { it == "null" || it == ":0" }.orEmpty()
    }

    suspend fun applySystemProxy(host: String, port: Int): ShellResult = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        if (!isValidHostOrIp(cleanHost)) {
            return@withContext ShellResult(-1, "", "Invalid proxy host/IP: $cleanHost")
        }
        if (!isValidPort(port)) {
            return@withContext ShellResult(-1, "", "Invalid proxy port: $port (must be 1024..65535)")
        }
        if (_status.value.state != RootState.GRANTED) {
            return@withContext ShellResult(-1, "", "Root permission not granted.")
        }
        val su = activeSuBinary()
        val previous = readSystemProxyInternal(su)
        val target = "$cleanHost:$port"
        // Persist backup BEFORE mutating global settings
        if (previous != target) {
            preferences?.saveSystemProxyMarker(previousValue = previous, appliedValue = target)
        } else if (preferences?.getAppliedSystemProxy().isNullOrBlank()) {
            preferences?.saveSystemProxyMarker(previousValue = "", appliedValue = target)
        }
        val res = runSuCommand("settings put global http_proxy $target", suBinary = su)
        if (res.exitCode == 0) {
            _status.value = _status.value.copy(
                systemProxyValue = target,
                appliedByBurpDroid = true
            )
        } else {
            // Roll back marker if command failed
            if (previous != target) preferences?.clearSystemProxyMarker()
        }
        res
    }

    suspend fun clearSystemProxy(): ShellResult = withContext(Dispatchers.IO) {
        if (_status.value.state != RootState.GRANTED) {
            return@withContext ShellResult(-1, "", "Root permission not granted.")
        }
        val previous = preferences?.getPreviousSystemProxy().orEmpty()
        val script = buildRestoreProxyScript(previous)
        val res = runSuCommand(script, suBinary = activeSuBinary())
        if (res.exitCode == 0) {
            preferences?.clearSystemProxyMarker()
            _status.value = _status.value.copy(
                systemProxyValue = if (isValidProxyValue(previous)) previous else "",
                appliedByBurpDroid = false
            )
        }
        res
    }

    fun listLaunchableApps(context: Context): List<InstalledAppEntry> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = try {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        } catch (_: Exception) {
            emptyList()
        }
        val seen = mutableSetOf<String>()
        return resolved.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            if (pkg == context.packageName || !seen.add(pkg)) return@mapNotNull null
            val appInfo = try {
                pm.getApplicationInfo(pkg, 0)
            } catch (_: Exception) {
                return@mapNotNull null
            }
            val uid = appInfo.uid
            val isSys = (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
            val label = try {
                info.loadLabel(pm).toString()
            } catch (_: Exception) {
                pkg
            }
            val icon = try {
                info.loadIcon(pm)
            } catch (_: Exception) {
                null
            }
            uidLabelCache[uid] = label
            val lowerPkg = pkg.lowercase()
            val lowerLabel = label.lowercase()
            val isBrowser = BROWSER_KEYWORDS.any { lowerPkg.contains(it) || lowerLabel.contains(it) }
            InstalledAppEntry(
                packageName = pkg,
                label = label,
                uid = uid,
                icon = icon,
                isBrowserLike = isBrowser,
                isSystemApp = isSys
            )
        }.sortedWith(compareByDescending<InstalledAppEntry> { it.isBrowserLike }.thenBy { it.label.lowercase() })
    }

    suspend fun enableAppRedirect(
        uid: Int,
        packageName: String,
        label: String,
        proxyPort: Int
    ): ShellResult = withContext(Dispatchers.IO) {
        if (!isValidUid(uid)) return@withContext ShellResult(-1, "", "Invalid app UID: $uid")
        if (!isValidPort(proxyPort)) return@withContext ShellResult(-1, "", "Invalid port: $proxyPort")
        if (_status.value.state != RootState.GRANTED) {
            return@withContext ShellResult(-1, "", "Root permission not granted.")
        }
        val ownUid = ownUidProvider()
        if (ownUid > 0 && uid == ownUid) {
            return@withContext ShellResult(-1, "", "Refusing to redirect BurpDroid's own UID to prevent proxy loops.")
        }
        val cmd = buildEnableRedirectScript(uid, proxyPort, ownUid)
        val res = runSuCommand(cmd, suBinary = activeSuBinary())
        if (res.exitCode == 0) {
            val updated = _redirectedApps.value.filterNot { it.uid == uid } +
                RedirectedAppRule(uid = uid, packageName = packageName, label = label, port = proxyPort)
            _redirectedApps.value = updated
            persistRedirectRules(updated)
            uidLabelCache[uid] = label
        }
        res
    }

    suspend fun disableAppRedirect(uid: Int): ShellResult = withContext(Dispatchers.IO) {
        if (!isValidUid(uid)) return@withContext ShellResult(-1, "", "Invalid app UID: $uid")
        if (_status.value.state != RootState.GRANTED) {
            return@withContext ShellResult(-1, "", "Root permission not granted.")
        }
        val existing = _redirectedApps.value.firstOrNull { it.uid == uid }
        val port = existing?.port ?: return@withContext ShellResult(0, "No tracked rule for UID $uid", "")
        val cmd = buildDisableRedirectScript(uid, port)
        val res = runSuCommand(cmd, suBinary = activeSuBinary())
        val updated = _redirectedApps.value.filterNot { it.uid == uid }
        _redirectedApps.value = updated
        persistRedirectRules(updated)
        if (updated.isEmpty()) {
            // Clean empty custom chain so no dangling jump remains
            runSuCommand(buildCleanupChainScript(emptyList()), suBinary = activeSuBinary())
        }
        res
    }

    suspend fun clearAllAppRedirects(): ShellResult = withContext(Dispatchers.IO) {
        if (_status.value.state != RootState.GRANTED) {
            return@withContext ShellResult(-1, "", "Root permission not granted.")
        }
        val rules = _redirectedApps.value
        val res = runSuCommand(buildCleanupChainScript(rules), suBinary = activeSuBinary())
        if (res.exitCode == 0) {
            _redirectedApps.value = emptyList()
            persistRedirectRules(emptyList())
        }
        res
    }

    /**
     * Reconciles the isolated `BURPDROID_NAT` chain so that ONLY the selected apps
     * are redirected to [proxyPort]. Returns a clear failure if root is not granted.
     */
    suspend fun applySelectedAppRedirects(
        apps: List<InstalledAppEntry>,
        selectedPackages: Set<String>,
        proxyPort: Int
    ): ShellResult = withContext(Dispatchers.IO) {
        if (!isValidPort(proxyPort)) return@withContext ShellResult(-1, "", "Invalid port: $proxyPort")
        if (_status.value.state != RootState.GRANTED) {
            return@withContext ShellResult(-1, "", "Root permission not granted.")
        }
        val ownUid = ownUidProvider()
        val chosen = apps.filter { it.packageName in selectedPackages && (ownUid <= 0 || it.uid != ownUid) }
        val cleanScript = buildCleanupChainScript(_redirectedApps.value)
        if (chosen.isEmpty()) {
            val res = runSuCommand(cleanScript, suBinary = activeSuBinary())
            if (res.exitCode == 0) {
                _redirectedApps.value = emptyList()
                persistRedirectRules(emptyList())
            }
            return@withContext res
        }
        val applyScript = buildString {
            append(cleanScript)
            append(" && ")
            append(buildChainInitScript(ownUid))
            append(" && ")
            append(buildIp6ChainInitScript(ownUid))
            chosen.forEach { app ->
                append(" && ")
                append(buildEnableRedirectScript(app.uid, proxyPort, ownUid))
                append(" && ")
                append(buildEnableIp6RedirectScript(app.uid, proxyPort, ownUid))
            }
            // Isolated filter chains to reject UDP/443 (QUIC / HTTP3) for selected UIDs in BOTH IPv4 & IPv6
            chosen.forEach { app ->
                append(" && ")
                append(buildQuicDropScript(app.uid))
                append(" && ")
                append(buildIp6QuicDropScript(app.uid))
            }
        }
        val res = runSuCommand(applyScript, suBinary = activeSuBinary(), timeoutSec = 20)
        if (res.exitCode == 0) {
            val rules = chosen.map {
                uidLabelCache[it.uid] = it.label
                RedirectedAppRule(uid = it.uid, packageName = it.packageName, label = it.label, port = proxyPort)
            }
            _redirectedApps.value = rules
            persistRedirectRules(rules)
        }
        res
    }

    /**
     * Installs BurpDroid Root CA temporarily into system trust store using tmpfs overlay.
     * Supports both legacy `/system/etc/security/cacerts` and Android 14+ Conscrypt APEX.
     */
    suspend fun installSystemCaTemp(caPem: String, certificate: X509Certificate): ShellResult = withContext(Dispatchers.IO) {
        if (_status.value.state != RootState.GRANTED) {
            return@withContext ShellResult(-1, "", "Root permission not granted.")
        }
        val hashFileName = computeOpenSslSubjectHashFileName(certificate)
        val stageDir = File(filesDir ?: return@withContext ShellResult(-1, "", "App filesDir unavailable"), "ca_stage")
        if (!stageDir.exists()) stageDir.mkdirs()
        val certStageFile = File(stageDir, hashFileName)
        certStageFile.writeText(caPem, StandardCharsets.UTF_8)

        val script = """
            set -e
            STAGE_CERT="${certStageFile.absolutePath}"
            TMP_CA="/data/local/tmp/burpdroid_cacerts"
            rm -rf "${'$'}TMP_CA"
            mkdir -p "${'$'}TMP_CA"
            if [ -d /apex/com.android.conscrypt/cacerts ]; then
              cp -f /apex/com.android.conscrypt/cacerts/* "${'$'}TMP_CA/"
              cp -f "${'$'}STAGE_CERT" "${'$'}TMP_CA/$hashFileName"
              chown -R root:root "${'$'}TMP_CA"
              chmod 644 "${'$'}TMP_CA/"*
              chcon u:object_r:system_file:s0 "${'$'}TMP_CA/"* 2>/dev/null || true
              mount -t tmpfs tmpfs /system/etc/security/cacerts
              cp -f "${'$'}TMP_CA/"* /system/etc/security/cacerts/
              chown root:root /system/etc/security/cacerts/*
              chmod 644 /system/etc/security/cacerts/*
              chcon u:object_r:system_file:s0 /system/etc/security/cacerts/* 2>/dev/null || true
              mount --bind /system/etc/security/cacerts /apex/com.android.conscrypt/cacerts
              nsenter --mount=/proc/1/ns/mnt -- sh -c 'mount --bind /system/etc/security/cacerts /apex/com.android.conscrypt/cacerts' 2>/dev/null || true
            else
              cp -f /system/etc/security/cacerts/* "${'$'}TMP_CA/"
              cp -f "${'$'}STAGE_CERT" "${'$'}TMP_CA/$hashFileName"
              mount -t tmpfs tmpfs /system/etc/security/cacerts
              cp -f "${'$'}TMP_CA/"* /system/etc/security/cacerts/
              chown root:root /system/etc/security/cacerts/*
              chmod 644 /system/etc/security/cacerts/*
              chcon u:object_r:system_file:s0 /system/etc/security/cacerts/* 2>/dev/null || true
            fi
            echo "INSTALLED:$hashFileName"
        """.trimIndent()

        val res = runSuCommand(script, suBinary = activeSuBinary(), timeoutSec = 20)
        if (res.exitCode == 0) {
            preferences?.saveTempCaMarker(true, hashFileName)
            _status.value = _status.value.copy(tempCaInstalled = true, tempCaHashFile = hashFileName)
        }
        res
    }

    suspend fun removeSystemCaTemp(): ShellResult = withContext(Dispatchers.IO) {
        if (_status.value.state != RootState.GRANTED) {
            return@withContext ShellResult(-1, "", "Root permission not granted.")
        }
        val script = """
            umount /apex/com.android.conscrypt/cacerts 2>/dev/null || true
            nsenter --mount=/proc/1/ns/mnt -- umount /apex/com.android.conscrypt/cacerts 2>/dev/null || true
            umount /system/etc/security/cacerts 2>/dev/null || true
            rm -rf /data/local/tmp/burpdroid_cacerts 2>/dev/null || true
            echo "CLEANED"
        """.trimIndent()
        val res = runSuCommand(script, suBinary = activeSuBinary(), timeoutSec = 15)
        if (res.exitCode == 0) {
            preferences?.saveTempCaMarker(false, "")
            _status.value = _status.value.copy(tempCaInstalled = false, tempCaHashFile = "")
        }
        res
    }

    /**
     * Emergency Network Restoration — safe, deterministic, transparent cleanup.
     * - Removes ONLY BurpDroid's `BURPDROID_NAT` iptables chain and tracked legacy rules
     *   (never flushes the device's full NAT/OUTPUT table).
     * - Restores the backed-up global `http_proxy` value (or clears it if none was set).
     * - Optionally unmounts temporary CA overlay.
     * - Reports every step and error explicitly; never claims success on partial failure.
     */
    suspend fun emergencyRestoreNetwork(includeTempCa: Boolean = true): NetworkRestoreReport = withContext(Dispatchers.IO) {
        val details = mutableListOf<String>()
        val errors = mutableListOf<String>()

        // Re-verify root lazily so Emergency Restore works right after relaunch without extra taps
        if (_status.value.state != RootState.GRANTED) {
            val check = requestRoot()
            if (check.state != RootState.GRANTED) {
                return@withContext NetworkRestoreReport(
                    success = false,
                    chainCleaned = false,
                    proxyRestored = false,
                    caUnmounted = false,
                    details = emptyList(),
                    errors = listOf("Root unavailable (${check.state.name}); cannot execute system proxy/iptables cleanup. If you set a Wi-Fi proxy manually, reset it in Android Wi-Fi settings.")
                )
            }
        }

        val su = activeSuBinary()

        // 1. Clean isolated BURPDROID_NAT chain + any persisted legacy rules
        val chainRes = runSuCommand(buildCleanupChainScript(_redirectedApps.value), suBinary = su, timeoutSec = 15)
        val chainOk = chainRes.exitCode == 0
        if (chainOk) {
            _redirectedApps.value = emptyList()
            persistRedirectRules(emptyList())
            details.add("iptables $NAT_CHAIN cleared")
        } else {
            errors.add("iptables cleanup failed: ${chainRes.stderr.ifBlank { "exit ${chainRes.exitCode}" }}")
        }

        // 2. Restore previous global http_proxy (or clear BurpDroid's value)
        val previous = preferences?.getPreviousSystemProxy().orEmpty()
        val proxyRes = runSuCommand(buildRestoreProxyScript(previous), suBinary = su, timeoutSec = 10)
        val proxyOk = proxyRes.exitCode == 0
        if (proxyOk) {
            preferences?.clearSystemProxyMarker()
            _status.value = _status.value.copy(
                systemProxyValue = if (isValidProxyValue(previous)) previous else "",
                appliedByBurpDroid = false
            )
            details.add(
                if (isValidProxyValue(previous)) "http_proxy restored to $previous"
                else "global http_proxy cleared"
            )
        } else {
            errors.add("http_proxy restore failed: ${proxyRes.stderr.ifBlank { "exit ${proxyRes.exitCode}" }}")
        }

        // 3. Optionally unmount temporary CA
        var caOk = true
        if (includeTempCa && (_status.value.tempCaInstalled || preferences?.isTempCaInstalled() == true)) {
            val caRes = removeSystemCaTemp()
            caOk = caRes.exitCode == 0
            if (caOk) {
                details.add("temp CA unmounted")
            } else {
                errors.add("temp CA unmount failed: ${caRes.stderr.ifBlank { "exit ${caRes.exitCode}" }}")
            }
        }

        NetworkRestoreReport(
            success = chainOk && proxyOk && caOk && errors.isEmpty(),
            chainCleaned = chainOk,
            proxyRestored = proxyOk,
            caUnmounted = caOk,
            details = details,
            errors = errors
        )
    }

    /**
     * Synchronous best-effort cleanup invoked from Service `onDestroy()` / `onTaskRemoved()`
     * ONLY when BurpDroid actually recorded active system modifications.
     */
    fun cleanupOnServiceStopBlocking() {
        val hasSysProxy = preferences?.getAppliedSystemProxy()?.isNotBlank() == true
        val hasRedirects = preferences?.getActiveRedirectSpecs()?.isNotEmpty() == true || _redirectedApps.value.isNotEmpty()
        if (!hasSysProxy && !hasRedirects) return
        if (_status.value.state != RootState.GRANTED) return

        val su = activeSuBinary()
        try {
            if (hasRedirects) {
                val res = runSuCommand(buildCleanupChainScript(_redirectedApps.value), suBinary = su, timeoutSec = 5)
                if (res.exitCode == 0) {
                    _redirectedApps.value = emptyList()
                    persistRedirectRules(emptyList())
                }
            }
            if (hasSysProxy) {
                val previous = preferences?.getPreviousSystemProxy().orEmpty()
                val res = runSuCommand(buildRestoreProxyScript(previous), suBinary = su, timeoutSec = 5)
                if (res.exitCode == 0) {
                    preferences?.clearSystemProxyMarker()
                    _status.value = _status.value.copy(
                        systemProxyValue = if (isValidProxyValue(previous)) previous else "",
                        appliedByBurpDroid = false
                    )
                }
            }
        } catch (_: Exception) {
            // Keep persisted markers so Emergency Restore or next launch can retry cleanly
        }
    }

    suspend fun restoreAllSystemChanges(): ShellResult {
        val report = emergencyRestoreNetwork(includeTempCa = true)
        return ShellResult(
            exitCode = if (report.success) 0 else 1,
            stdout = report.summary(),
            stderr = report.errors.joinToString("; ")
        )
    }

    /**
     * Attempts to resolve the source application name for a local client ephemeral port
     * by inspecting `/proc/net/tcp` and `/proc/net/tcp6` (works on rooted devices or for
     * our own app UID on Android; degrades gracefully without blocking).
     */
    fun resolveSourceAppForPort(context: Context?, clientPort: Int): String {
        if (clientPort <= 0) return ""
        val ownUid = ownUidProvider()
        val hexPort = "%04X".format(clientPort)
        val uid = lookupUidInProc("/proc/net/tcp", hexPort)
            ?: lookupUidInProc("/proc/net/tcp6", hexPort)
            ?: return ""
        if (ownUid > 0 && uid == ownUid) {
            return "BurpDroid"
        }
        uidLabelCache[uid]?.let { return it }
        val pm = context?.packageManager ?: return "UID:$uid"
        return try {
            val pkgs = pm.getPackagesForUid(uid)
            val pkg = pkgs?.firstOrNull() ?: return "UID:$uid"
            val label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            uidLabelCache[uid] = label
            label
        } catch (_: Exception) {
            "UID:$uid"
        }
    }

    private fun lookupUidInProc(path: String, hexLocalPort: String): Int? {
        return try {
            val f = File(path)
            if (!f.canRead()) return null
            f.useLines { lines ->
                lines.drop(1).forEach { line ->
                    val cols = line.trim().split(Regex("\\s+"))
                    if (cols.size >= 8) {
                        val localAddr = cols[1]
                        if (localAddr.endsWith(":$hexLocalPort", ignoreCase = true)) {
                            return cols[7].toIntOrNull()
                        }
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    fun clearLogs() {
        _commandLogs.value = emptyList()
    }

    private fun activeSuBinary(): String {
        val p = _status.value.suPath
        return if (p.startsWith("/")) p else "su"
    }

    private fun runSuCommand(command: String, suBinary: String = "su", timeoutSec: Long = 10): ShellResult {
        val res = runProcess(listOf(suBinary, "-c", command), timeoutSec)
        appendLog(command, res)
        return res
    }

    private fun runProcess(cmd: List<String>, timeoutSec: Long): ShellResult {
        return try {
            val proc = ProcessBuilder(cmd).start()
            val finished = proc.waitFor(timeoutSec, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                return ShellResult(-124, "", "Command timed out after ${timeoutSec}s")
            }
            val stdout = proc.inputStream.bufferedReader().use { it.readText() }.take(8192)
            val stderr = proc.errorStream.bufferedReader().use { it.readText() }.take(8192)
            ShellResult(proc.exitValue(), stdout.trim(), stderr.trim())
        } catch (e: Exception) {
            ShellResult(-1, "", e.message ?: "Process failed")
        }
    }

    private fun appendLog(command: String, result: ShellResult) {
        val entry = RootCommandLog(
            command = command.lines().firstOrNull().orEmpty().take(120),
            exitCode = result.exitCode,
            stdout = result.stdout.take(400),
            stderr = result.stderr.take(400)
        )
        _commandLogs.value = (listOf(entry) + _commandLogs.value).take(50)
    }

    companion object {
        const val NAT_CHAIN = "BURPDROID_NAT"
        const val FILTER_CHAIN = "BURPDROID_FILTER"

        private val KNOWN_SU_PATHS = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/debug_ramdisk/su",
            "/data/adb/magisk/su"
        )

        private val BROWSER_KEYWORDS = listOf(
            "chrome", "quetta", "firefox", "fennec", "opera", "brave", "edge",
            "duckduckgo", "samsung.android.app.sbrowser", "vivaldi", "kiwi",
            "bromite", "cromite", "browser", "1dm", "idm", "mark.via", "yandex", "soul"
        )

        private val HOST_REGEX = Regex(
            "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)(\\.(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)){3}|[a-zA-Z0-9]([a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?(\\.[a-zA-Z0-9]([a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?)*)$"
        )

        private val PROXY_VALUE_REGEX = Regex("^[a-zA-Z0-9.\\-]+:([1-9]\\d{0,4})$")

        fun isValidHostOrIp(value: String): Boolean {
            val trimmed = value.trim()
            return trimmed.isNotEmpty() && trimmed.length <= 253 && HOST_REGEX.matches(trimmed)
        }

        fun isValidPort(port: Int): Boolean = port in 1024..65535

        fun isValidUid(uid: Int): Boolean = uid in 1000..99999

        fun isValidProxyValue(value: String): Boolean {
            val trimmed = value.trim()
            if (!PROXY_VALUE_REGEX.matches(trimmed)) return false
            val host = trimmed.substringBefore(':')
            val port = trimmed.substringAfter(':').toIntOrNull() ?: return false
            return isValidHostOrIp(host) && port in 1..65535
        }

        fun formatRedirectSpec(rule: RedirectedAppRule): String =
            "${rule.uid}|${rule.port}|${rule.packageName}|${rule.label.replace("|", " ")}"

        fun parseRedirectSpec(spec: String): RedirectedAppRule? {
            val parts = spec.split("|", limit = 4)
            if (parts.size < 4) return null
            val uid = parts[0].toIntOrNull() ?: return null
            val port = parts[1].toIntOrNull() ?: return null
            if (!isValidUid(uid) || !isValidPort(port)) return null
            return RedirectedAppRule(uid = uid, port = port, packageName = parts[2], label = parts[3])
        }

        fun buildChainInitScript(ownUid: Int): String = buildString {
            append("(iptables -t nat -N $NAT_CHAIN 2>/dev/null || true)")
            append(" && ")
            append("(iptables -t nat -C OUTPUT -j $NAT_CHAIN 2>/dev/null || iptables -t nat -I OUTPUT 1 -j $NAT_CHAIN)")
            append(" && ")
            append("(iptables -t filter -N $FILTER_CHAIN 2>/dev/null || true)")
            append(" && ")
            append("(iptables -t filter -C OUTPUT -j $FILTER_CHAIN 2>/dev/null || iptables -t filter -I OUTPUT 1 -j $FILTER_CHAIN)")
            if (ownUid > 0 && isValidUid(ownUid)) {
                append(" && ")
                append("(iptables -t nat -C $NAT_CHAIN -m owner --uid-owner $ownUid -j RETURN 2>/dev/null || iptables -t nat -I $NAT_CHAIN 1 -m owner --uid-owner $ownUid -j RETURN)")
            }
        }

        fun buildIp6ChainInitScript(ownUid: Int): String = buildString {
            append("(ip6tables -t nat -N $NAT_CHAIN 2>/dev/null || true)")
            append(" && ")
            append("(ip6tables -t nat -C OUTPUT -j $NAT_CHAIN 2>/dev/null || ip6tables -t nat -I OUTPUT 1 -j $NAT_CHAIN 2>/dev/null || true)")
            append(" && ")
            append("(ip6tables -t filter -N $FILTER_CHAIN 2>/dev/null || true)")
            append(" && ")
            append("(ip6tables -t filter -C OUTPUT -j $FILTER_CHAIN 2>/dev/null || ip6tables -t filter -I OUTPUT 1 -j $FILTER_CHAIN 2>/dev/null || true)")
            if (ownUid > 0 && isValidUid(ownUid)) {
                append(" && ")
                append("(ip6tables -t nat -C $NAT_CHAIN -m owner --uid-owner $ownUid -j RETURN 2>/dev/null || ip6tables -t nat -I $NAT_CHAIN 1 -m owner --uid-owner $ownUid -j RETURN 2>/dev/null || true)")
            }
        }

        fun buildEnableRedirectScript(uid: Int, proxyPort: Int, ownUid: Int = -1): String {
            require(isValidUid(uid)) { "Invalid UID" }
            require(isValidPort(proxyPort)) { "Invalid port" }
            return buildString {
                append(buildChainInitScript(ownUid))
                append(" && ")
                append("(iptables -t nat -C $NAT_CHAIN -p tcp -m owner --uid-owner $uid ! -d 127.0.0.1 --dport 80 -j REDIRECT --to-ports $proxyPort 2>/dev/null || iptables -t nat -A $NAT_CHAIN -p tcp -m owner --uid-owner $uid ! -d 127.0.0.1 --dport 80 -j REDIRECT --to-ports $proxyPort)")
                append(" && ")
                append("(iptables -t nat -C $NAT_CHAIN -p tcp -m owner --uid-owner $uid ! -d 127.0.0.1 --dport 443 -j REDIRECT --to-ports $proxyPort 2>/dev/null || iptables -t nat -A $NAT_CHAIN -p tcp -m owner --uid-owner $uid ! -d 127.0.0.1 --dport 443 -j REDIRECT --to-ports $proxyPort)")
            }
        }

        fun buildEnableIp6RedirectScript(uid: Int, proxyPort: Int, ownUid: Int = -1): String {
            require(isValidUid(uid)) { "Invalid UID" }
            require(isValidPort(proxyPort)) { "Invalid port" }
            return buildString {
                append(buildIp6ChainInitScript(ownUid))
                append(" && ")
                append("(ip6tables -t nat -C $NAT_CHAIN -p tcp -m owner --uid-owner $uid ! -d ::1 --dport 80 -j REDIRECT --to-ports $proxyPort 2>/dev/null || ip6tables -t nat -A $NAT_CHAIN -p tcp -m owner --uid-owner $uid ! -d ::1 --dport 80 -j REDIRECT --to-ports $proxyPort 2>/dev/null || true)")
                append(" && ")
                append("(ip6tables -t nat -C $NAT_CHAIN -p tcp -m owner --uid-owner $uid ! -d ::1 --dport 443 -j REDIRECT --to-ports $proxyPort 2>/dev/null || ip6tables -t nat -A $NAT_CHAIN -p tcp -m owner --uid-owner $uid ! -d ::1 --dport 443 -j REDIRECT --to-ports $proxyPort 2>/dev/null || true)")
            }
        }

        fun buildDisableRedirectScript(uid: Int, proxyPort: Int): String {
            require(isValidUid(uid)) { "Invalid UID" }
            require(isValidPort(proxyPort)) { "Invalid port" }
            return buildString {
                append("iptables -t nat -D $NAT_CHAIN -p tcp -m owner --uid-owner $uid ! -d 127.0.0.1 --dport 80 -j REDIRECT --to-ports $proxyPort 2>/dev/null || true; ")
                append("iptables -t nat -D $NAT_CHAIN -p tcp -m owner --uid-owner $uid ! -d 127.0.0.1 --dport 443 -j REDIRECT --to-ports $proxyPort 2>/dev/null || true; ")
                append("ip6tables -t nat -D $NAT_CHAIN -p tcp -m owner --uid-owner $uid ! -d ::1 --dport 80 -j REDIRECT --to-ports $proxyPort 2>/dev/null || true; ")
                append("ip6tables -t nat -D $NAT_CHAIN -p tcp -m owner --uid-owner $uid ! -d ::1 --dport 443 -j REDIRECT --to-ports $proxyPort 2>/dev/null || true; ")
                // Also remove any legacy rules from earlier BurpDroid builds
                append("iptables -t nat -D OUTPUT -p tcp -m owner --uid-owner $uid ! -d 127.0.0.1 --dport 80 -j REDIRECT --to-ports $proxyPort 2>/dev/null || true; ")
                append("iptables -t nat -D OUTPUT -p tcp -m owner --uid-owner $uid ! -d 127.0.0.1 --dport 443 -j REDIRECT --to-ports $proxyPort 2>/dev/null || true")
            }
        }

        fun buildQuicDropScript(uid: Int? = null): String {
            val owner = if (uid != null && isValidUid(uid)) "-m owner --uid-owner $uid " else ""
            return "# udp dport 443 (IPv4 QUIC drop)\n" +
                "(iptables -t filter -N $FILTER_CHAIN 2>/dev/null || true) && " +
                "(iptables -t filter -C OUTPUT -j $FILTER_CHAIN 2>/dev/null || iptables -t filter -I OUTPUT 1 -j $FILTER_CHAIN) && " +
                "(iptables -t filter -C $FILTER_CHAIN -p udp $owner--dport 443 -j REJECT --reject-with icmp-port-unreachable 2>/dev/null || " +
                "iptables -t filter -A $FILTER_CHAIN -p udp $owner--dport 443 -j REJECT --reject-with icmp-port-unreachable)"
        }

        fun buildIp6QuicDropScript(uid: Int? = null): String {
            val owner = if (uid != null && isValidUid(uid)) "-m owner --uid-owner $uid " else ""
            return "# udp dport 443 (IPv6 QUIC drop)\n" +
                "(ip6tables -t filter -N $FILTER_CHAIN 2>/dev/null || true) && " +
                "(ip6tables -t filter -C OUTPUT -j $FILTER_CHAIN 2>/dev/null || ip6tables -t filter -I OUTPUT 1 -j $FILTER_CHAIN 2>/dev/null || true) && " +
                "(ip6tables -t filter -C $FILTER_CHAIN -p udp $owner--dport 443 -j REJECT --reject-with icmp6-port-unreachable 2>/dev/null || " +
                "ip6tables -t filter -A $FILTER_CHAIN -p udp $owner--dport 443 -j REJECT --reject-with icmp6-port-unreachable 2>/dev/null || true)"
        }

        fun buildDnsRedirectScript(dnsPort: Int): String {
            require(isValidPort(dnsPort)) { "Invalid DNS port" }
            return "(iptables -t nat -C $NAT_CHAIN -p udp --dport 53 -j REDIRECT --to-ports $dnsPort 2>/dev/null || " +
                "iptables -t nat -A $NAT_CHAIN -p udp --dport 53 -j REDIRECT --to-ports $dnsPort)"
        }

        fun buildIp6DnsRedirectScript(dnsPort: Int): String {
            require(isValidPort(dnsPort)) { "Invalid DNS port" }
            return "(ip6tables -t nat -C $NAT_CHAIN -p udp --dport 53 -j REDIRECT --to-ports $dnsPort 2>/dev/null || " +
                "ip6tables -t nat -A $NAT_CHAIN -p udp --dport 53 -j REDIRECT --to-ports $dnsPort 2>/dev/null || true)"
        }

        /**
         * Builds idempotent transparent-mode NAT redirection rules for BOTH IPv4 and IPv6
         * (Task 3): excludes self UID, loopback, and VPN tunnel subnet; redirects TCP 80/443
         * to [proxyPort], drops UDP/443 (QUIC), and redirects UDP/53 to [dnsPort].
         */
        fun buildTransparentNatScript(proxyPort: Int, dnsPort: Int = 5353, selfUid: Int = -1): String {
            require(isValidPort(proxyPort)) { "Invalid proxy port" }
            require(isValidPort(dnsPort)) { "Invalid DNS port" }
            val lines = mutableListOf<String>()
            // IPv4 chain init + idempotent OUTPUT hook
            lines.add("iptables -t nat -N $NAT_CHAIN 2>/dev/null || true")
            lines.add("iptables -t filter -N $FILTER_CHAIN 2>/dev/null || true")
            if (selfUid > 0 && isValidUid(selfUid)) {
                lines.add("iptables -t nat -C $NAT_CHAIN -p tcp -m owner --uid-owner $selfUid -j RETURN 2>/dev/null || iptables -t nat -A $NAT_CHAIN -p tcp -m owner --uid-owner $selfUid -j RETURN")
            }
            lines.add("iptables -t nat -C $NAT_CHAIN -p tcp -d 127.0.0.1 -j RETURN 2>/dev/null || iptables -t nat -A $NAT_CHAIN -p tcp -d 127.0.0.1 -j RETURN")
            lines.add("iptables -t nat -C $NAT_CHAIN -p tcp -d 10.77.0.0/24 -j RETURN 2>/dev/null || iptables -t nat -A $NAT_CHAIN -p tcp -d 10.77.0.0/24 -j RETURN")
            lines.add("iptables -t nat -C $NAT_CHAIN -p tcp --dport 80 -j REDIRECT --to-ports $proxyPort 2>/dev/null || iptables -t nat -A $NAT_CHAIN -p tcp --dport 80 -j REDIRECT --to-ports $proxyPort")
            lines.add("iptables -t nat -C $NAT_CHAIN -p tcp --dport 443 -j REDIRECT --to-ports $proxyPort 2>/dev/null || iptables -t nat -A $NAT_CHAIN -p tcp --dport 443 -j REDIRECT --to-ports $proxyPort")
            lines.add("# udp dport 443 (IPv4 QUIC drop)")
            lines.add("iptables -t nat -C $NAT_CHAIN -p udp --dport 443 -j DROP 2>/dev/null || iptables -t nat -A $NAT_CHAIN -p udp --dport 443 -j DROP")
            lines.add("iptables -t nat -C $NAT_CHAIN -p udp --dport 53 -j REDIRECT --to-ports $dnsPort 2>/dev/null || iptables -t nat -A $NAT_CHAIN -p udp --dport 53 -j REDIRECT --to-ports $dnsPort")
            lines.add("iptables -t nat -C OUTPUT -j $NAT_CHAIN 2>/dev/null || iptables -t nat -A OUTPUT -j $NAT_CHAIN")

            // IPv6 mirror
            lines.add("ip6tables -t nat -N $NAT_CHAIN 2>/dev/null || true")
            lines.add("ip6tables -t filter -N $FILTER_CHAIN 2>/dev/null || true")
            if (selfUid > 0 && isValidUid(selfUid)) {
                lines.add("ip6tables -t nat -C $NAT_CHAIN -p tcp -m owner --uid-owner $selfUid -j RETURN 2>/dev/null || ip6tables -t nat -A $NAT_CHAIN -p tcp -m owner --uid-owner $selfUid -j RETURN 2>/dev/null || true")
            }
            lines.add("ip6tables -t nat -C $NAT_CHAIN -p tcp -d ::1 -j RETURN 2>/dev/null || ip6tables -t nat -A $NAT_CHAIN -p tcp -d ::1 -j RETURN 2>/dev/null || true")
            lines.add("ip6tables -t nat -C $NAT_CHAIN -p tcp --dport 80 -j REDIRECT --to-ports $proxyPort 2>/dev/null || ip6tables -t nat -A $NAT_CHAIN -p tcp --dport 80 -j REDIRECT --to-ports $proxyPort 2>/dev/null || true")
            lines.add("ip6tables -t nat -C $NAT_CHAIN -p tcp --dport 443 -j REDIRECT --to-ports $proxyPort 2>/dev/null || ip6tables -t nat -A $NAT_CHAIN -p tcp --dport 443 -j REDIRECT --to-ports $proxyPort 2>/dev/null || true")
            lines.add("# udp dport 443 (IPv6 QUIC drop)")
            lines.add("ip6tables -t nat -C $NAT_CHAIN -p udp --dport 443 -j DROP 2>/dev/null || ip6tables -t nat -A $NAT_CHAIN -p udp --dport 443 -j DROP 2>/dev/null || true")
            lines.add("ip6tables -t nat -C $NAT_CHAIN -p udp --dport 53 -j REDIRECT --to-ports $dnsPort 2>/dev/null || ip6tables -t nat -A $NAT_CHAIN -p udp --dport 53 -j REDIRECT --to-ports $dnsPort 2>/dev/null || true")
            lines.add("ip6tables -t nat -C OUTPUT -j $NAT_CHAIN 2>/dev/null || ip6tables -t nat -A OUTPUT -j $NAT_CHAIN 2>/dev/null || true")
            return lines.joinToString("\n")
        }

        fun buildTransparentCleanupScript(): String = buildCleanupChainScript(emptyList())

        fun buildMagiskTransparentBootScript(proxyPort: Int, dnsPort: Int = 5353, selfUid: Int = -1): String = buildString {
            appendLine("#!/system/bin/sh")
            appendLine("# Idempotent BurpDroid transparent NAT setup (IPv4 + IPv6)")
            appendLine(buildTransparentNatScript(proxyPort, dnsPort, selfUid))
        }

        /**
         * Safely removes ONLY BurpDroid's isolated chains (`BURPDROID_NAT` & `BURPDROID_FILTER`)
         * for BOTH `iptables` and `ip6tables` — NEVER flushes global `OUTPUT` or other chains.
         */
        fun buildCleanupChainScript(legacyRules: List<RedirectedAppRule>): String = buildString {
            legacyRules.forEach { rule ->
                if (isValidUid(rule.uid) && isValidPort(rule.port)) {
                    append("iptables -t nat -D OUTPUT -p tcp -m owner --uid-owner ${rule.uid} ! -d 127.0.0.1 --dport 80 -j REDIRECT --to-ports ${rule.port} 2>/dev/null || true; ")
                    append("iptables -t nat -D OUTPUT -p tcp -m owner --uid-owner ${rule.uid} ! -d 127.0.0.1 --dport 443 -j REDIRECT --to-ports ${rule.port} 2>/dev/null || true; ")
                }
            }
            append("while iptables -t nat -D OUTPUT -j $NAT_CHAIN 2>/dev/null; do :; done; ")
            append("iptables -t nat -F $NAT_CHAIN 2>/dev/null || true; ")
            append("iptables -t nat -X $NAT_CHAIN 2>/dev/null || true; ")
            append("while iptables -t filter -D OUTPUT -j $FILTER_CHAIN 2>/dev/null; do :; done; ")
            append("iptables -t filter -F $FILTER_CHAIN 2>/dev/null || true; ")
            append("iptables -t filter -X $FILTER_CHAIN 2>/dev/null || true; ")
            append("while ip6tables -t nat -D OUTPUT -j $NAT_CHAIN 2>/dev/null; do :; done; ")
            append("ip6tables -t nat -F $NAT_CHAIN 2>/dev/null || true; ")
            append("ip6tables -t nat -X $NAT_CHAIN 2>/dev/null || true; ")
            append("while ip6tables -t filter -D OUTPUT -j $FILTER_CHAIN 2>/dev/null; do :; done; ")
            append("ip6tables -t filter -F $FILTER_CHAIN 2>/dev/null || true; ")
            append("ip6tables -t filter -X $FILTER_CHAIN 2>/dev/null || true; ")
            append("true")
        }

        fun buildRestoreProxyScript(previousValue: String): String {
            return if (isValidProxyValue(previousValue)) {
                "settings put global http_proxy ${previousValue.trim()}"
            } else {
                "settings delete global http_proxy; settings delete global global_http_proxy_host; settings delete global global_http_proxy_port; settings put global http_proxy :0 >/dev/null 2>&1 || true; settings delete global http_proxy"
            }
        }

        /**
         * Computes Android / OpenSSL legacy certificate subject hash filename (`<8-hex>.0`),
         * matching `openssl x509 -inform PEM -subject_hash_old -noout`.
         */
        fun computeOpenSslSubjectHashFileName(certificate: X509Certificate): String {
            val encodedSubject = certificate.subjectX500Principal.encoded
            val md5 = MessageDigest.getInstance("MD5").digest(encodedSubject)
            val hashInt = (md5[0].toInt() and 0xFF) or
                ((md5[1].toInt() and 0xFF) shl 8) or
                ((md5[2].toInt() and 0xFF) shl 16) or
                ((md5[3].toInt() and 0xFF) shl 24)
            return "%08x.0".format(hashInt)
        }

        /**
         * Builds a real flashable Magisk module ZIP that installs the BurpDroid Root CA
         * cleanly at boot (systemlessly, including Android 14+ Conscrypt APEX support)
         * and includes a safe boot-time guard notice.
         */
        fun buildMagiskModuleZip(caPem: String, hashFileName: String): ByteArray {
            require(hashFileName.matches(Regex("^[0-9a-f]{8}\\.0$"))) {
                "Invalid CA hash filename: $hashFileName"
            }
            val moduleProp = """
id=burpdroid-local-ca
name=BurpDroid Local CA
version=v1.1.0
versionCode=2
author=BurpDroid QA
description=Systemlessly installs BurpDroid Local CA ($hashFileName) for authorized local HTTPS testing (Android 8-14+ Conscrypt aware).
""".trimIndent() + "\n"

            val postFsData = """
#!/system/bin/sh
MODDIR=${'$'}{0%/*}
CERT_FILE="${'$'}MODDIR/system/etc/security/cacerts/$hashFileName"

if [ -d /apex/com.android.conscrypt/cacerts ] && [ -f "${'$'}CERT_FILE" ]; then
  TMP_CA="/data/local/tmp/burpdroid_magisk_cacerts"
  rm -rf "${'$'}TMP_CA"
  mkdir -p "${'$'}TMP_CA"
  cp -f /apex/com.android.conscrypt/cacerts/* "${'$'}TMP_CA/"
  cp -f "${'$'}CERT_FILE" "${'$'}TMP_CA/$hashFileName"
  chown -R root:root "${'$'}TMP_CA"
  chmod 644 "${'$'}TMP_CA/"*
  chcon u:object_r:system_file:s0 "${'$'}TMP_CA/"* 2>/dev/null || true
  mount -t tmpfs tmpfs /system/etc/security/cacerts
  cp -f "${'$'}TMP_CA/"* /system/etc/security/cacerts/
  chown root:root /system/etc/security/cacerts/*
  chmod 644 /system/etc/security/cacerts/*
  chcon u:object_r:system_file:s0 /system/etc/security/cacerts/* 2>/dev/null || true
  mount --bind /system/etc/security/cacerts /apex/com.android.conscrypt/cacerts
fi
""".trimIndent() + "\n"

            // Safe boot-time cleanup guard: clears dead BURPDROID_NAT & BURPDROID_FILTER chains in BOTH IPv4 & IPv6 on reboot
            val serviceSh = """
#!/system/bin/sh
# Clear any leftover BurpDroid NAT/filter redirection after reboot so internet is never blocked.
while iptables -t nat -D OUTPUT -j $NAT_CHAIN 2>/dev/null; do :; done
iptables -t nat -F $NAT_CHAIN 2>/dev/null || true
iptables -t nat -X $NAT_CHAIN 2>/dev/null || true
while iptables -t filter -D OUTPUT -j $FILTER_CHAIN 2>/dev/null; do :; done
iptables -t filter -F $FILTER_CHAIN 2>/dev/null || true
iptables -t filter -X $FILTER_CHAIN 2>/dev/null || true
while ip6tables -t nat -D OUTPUT -j $NAT_CHAIN 2>/dev/null; do :; done
ip6tables -t nat -F $NAT_CHAIN 2>/dev/null || true
ip6tables -t nat -X $NAT_CHAIN 2>/dev/null || true
while ip6tables -t filter -D OUTPUT -j $FILTER_CHAIN 2>/dev/null; do :; done
ip6tables -t filter -F $FILTER_CHAIN 2>/dev/null || true
ip6tables -t filter -X $FILTER_CHAIN 2>/dev/null || true
""".trimIndent() + "\n"

            val updateBinary = """
#!/sbin/sh
umask 022
ui_print() { echo "${'$'}1"; }
require_new_magisk() {
  ui_print "Please install Magisk v20.4+!"
  exit 1
}
OUTFD=${'$'}2
ZIPFILE=${'$'}3
mount /data 2>/dev/null
[ -f /data/adb/magisk/util_functions.sh ] || require_new_magisk
. /data/adb/magisk/util_functions.sh
[ ${'$'}MAGISK_VER_CODE -lt 20400 ] && require_new_magisk
install_module
exit 0
""".trimIndent() + "\n"

            val baos = ByteArrayOutputStream()
            ZipOutputStream(baos).use { zos ->
                fun putText(path: String, text: String) {
                    zos.putNextEntry(ZipEntry(path))
                    zos.write(text.toByteArray(StandardCharsets.UTF_8))
                    zos.closeEntry()
                }
                putText("module.prop", moduleProp)
                putText("post-fs-data.sh", postFsData)
                putText("service.sh", serviceSh)
                putText("system/etc/security/cacerts/$hashFileName", caPem)
                putText("META-INF/com/google/android/update-binary", updateBinary)
                putText("META-INF/com/google/android/updater-script", "#MAGISK\n")
            }
            return baos.toByteArray()
        }
    }
}
