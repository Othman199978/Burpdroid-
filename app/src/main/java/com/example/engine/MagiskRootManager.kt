package com.example.engine

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
    val tempCaInstalled: Boolean = false,
    val tempCaHashFile: String = "",
    val detailMessage: String = ""
)

data class InstalledAppEntry(
    val packageName: String,
    val label: String,
    val uid: Int
)

data class RedirectedAppRule(
    val uid: Int,
    val packageName: String,
    val label: String,
    val port: Int
)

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
 * Security invariants:
 * - Never executes unvalidated user input in a shell (strict host/IP/port/UID/path checks).
 * - Never fakes root status or pretends commands succeeded.
 * - Tracks every system modification (global proxy, iptables nat rules, tmpfs CA mount)
 *   and offers deterministic one-tap restoration.
 */
class MagiskRootManager(private val filesDir: File? = null) {

    private val _status = MutableStateFlow(RootStatus())
    val status: StateFlow<RootStatus> = _status.asStateFlow()

    private val _redirectedApps = MutableStateFlow<List<RedirectedAppRule>>(emptyList())
    val redirectedApps: StateFlow<List<RedirectedAppRule>> = _redirectedApps.asStateFlow()

    private val _commandLogs = MutableStateFlow<List<RootCommandLog>>(emptyList())
    val commandLogs: StateFlow<List<RootCommandLog>> = _commandLogs.asStateFlow()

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
            detected.copy(
                state = RootState.GRANTED,
                uidLine = uidLine,
                magiskVersion = magiskVer,
                systemProxyValue = proxyVal,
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
        _status.value = _status.value.copy(systemProxyValue = value)
        value
    }

    private fun readSystemProxyInternal(suBinary: String): String {
        val res = runSuCommand("settings get global http_proxy", suBinary = suBinary)
        return res.stdout.trim().takeUnless { it == "null" }.orEmpty()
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
        val res = runSuCommand("settings put global http_proxy $cleanHost:$port", suBinary = activeSuBinary())
        if (res.exitCode == 0) {
            _status.value = _status.value.copy(systemProxyValue = "$cleanHost:$port")
        }
        res
    }

    suspend fun clearSystemProxy(): ShellResult = withContext(Dispatchers.IO) {
        if (_status.value.state != RootState.GRANTED) {
            return@withContext ShellResult(-1, "", "Root permission not granted.")
        }
        val res = runSuCommand(
            "settings delete global http_proxy; settings delete global global_http_proxy_host; settings delete global global_http_proxy_port",
            suBinary = activeSuBinary()
        )
        if (res.exitCode == 0) {
            _status.value = _status.value.copy(systemProxyValue = "")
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
            val uid = try {
                pm.getApplicationInfo(pkg, 0).uid
            } catch (_: Exception) {
                return@mapNotNull null
            }
            val label = try {
                info.loadLabel(pm).toString()
            } catch (_: Exception) {
                pkg
            }
            InstalledAppEntry(packageName = pkg, label = label, uid = uid)
        }.sortedBy { it.label.lowercase() }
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
        val cmd = buildString {
            append("iptables -t nat -A OUTPUT -p tcp -m owner --uid-owner $uid ! -d 127.0.0.1 --dport 80 -j REDIRECT --to-ports $proxyPort && ")
            append("iptables -t nat -A OUTPUT -p tcp -m owner --uid-owner $uid ! -d 127.0.0.1 --dport 443 -j REDIRECT --to-ports $proxyPort")
        }
        val res = runSuCommand(cmd, suBinary = activeSuBinary())
        if (res.exitCode == 0) {
            _redirectedApps.value = _redirectedApps.value.filterNot { it.uid == uid } +
                RedirectedAppRule(uid = uid, packageName = packageName, label = label, port = proxyPort)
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
        val cmd = buildString {
            append("iptables -t nat -D OUTPUT -p tcp -m owner --uid-owner $uid ! -d 127.0.0.1 --dport 80 -j REDIRECT --to-ports $port 2>/dev/null || true; ")
            append("iptables -t nat -D OUTPUT -p tcp -m owner --uid-owner $uid ! -d 127.0.0.1 --dport 443 -j REDIRECT --to-ports $port 2>/dev/null || true")
        }
        val res = runSuCommand(cmd, suBinary = activeSuBinary())
        _redirectedApps.value = _redirectedApps.value.filterNot { it.uid == uid }
        res
    }

    suspend fun clearAllAppRedirects(): ShellResult = withContext(Dispatchers.IO) {
        if (_status.value.state != RootState.GRANTED) {
            return@withContext ShellResult(-1, "", "Root permission not granted.")
        }
        val rules = _redirectedApps.value
        var last = ShellResult(0, "All tracked iptables rules removed.", "")
        for (rule in rules) {
            last = disableAppRedirect(rule.uid)
        }
        _redirectedApps.value = emptyList()
        last
    }

    /**
     * Installs BurpDroid Root CA temporarily into system trust store using tmpfs overlay.
     * Supports both legacy `/system/etc/security/cacerts` and Android 14+ Conscrypt APEX
     * (`/apex/com.android.conscrypt/cacerts`). Changes vanish on reboot or Unmount Temp CA.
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
        _status.value = _status.value.copy(tempCaInstalled = false, tempCaHashFile = "")
        res
    }

    suspend fun restoreAllSystemChanges(): ShellResult = withContext(Dispatchers.IO) {
        if (_status.value.state != RootState.GRANTED) {
            return@withContext ShellResult(-1, "", "Root permission not granted.")
        }
        clearAllAppRedirects()
        clearSystemProxy()
        removeSystemCaTemp()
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
        private val KNOWN_SU_PATHS = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/debug_ramdisk/su",
            "/data/adb/magisk/su"
        )

        private val HOST_REGEX = Regex(
            "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)(\\.(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)){3}|[a-zA-Z0-9]([a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?(\\.[a-zA-Z0-9]([a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?)*)$"
        )

        fun isValidHostOrIp(value: String): Boolean {
            val trimmed = value.trim()
            return trimmed.isNotEmpty() && trimmed.length <= 253 && HOST_REGEX.matches(trimmed)
        }

        fun isValidPort(port: Int): Boolean = port in 1024..65535

        fun isValidUid(uid: Int): Boolean = uid in 1000..99999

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
         * cleanly at boot (systemlessly, including Android 14+ Conscrypt APEX support).
         */
        fun buildMagiskModuleZip(caPem: String, hashFileName: String): ByteArray {
            require(hashFileName.matches(Regex("^[0-9a-f]{8}\\.0$"))) {
                "Invalid CA hash filename: $hashFileName"
            }
            val moduleProp = """
id=burpdroid-local-ca
name=BurpDroid Local CA
version=v1.0.0
versionCode=1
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
                putText("system/etc/security/cacerts/$hashFileName", caPem)
                putText("META-INF/com/google/android/update-binary", updateBinary)
                putText("META-INF/com/google/android/updater-script", "#MAGISK\n")
            }
            return baos.toByteArray()
        }
    }
}
