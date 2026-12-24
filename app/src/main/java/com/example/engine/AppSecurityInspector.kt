package com.example.engine

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import java.util.zip.ZipFile

data class AppTrustAssessment(
    val packageName: String,
    val targetSdkVersion: Int,
    val isSystemApp: Boolean,
    val hasNetworkSecurityConfig: Boolean,
    val mentionsPinSet: Boolean,
    val mentionsUserCerts: Boolean,
    val likelyRejectsUserCa: Boolean,
    val likelyPinningRisk: Boolean,
    val note: String
)

/**
 * Best-effort non-root inspector for installed apps' TLS/CA trust posture (Section 5.14.D/G).
 *
 * Never disables TLS validation. Reads ApplicationInfo flags and inspects APK
 * `res/xml/network_security_config.xml` bytes (when readable) to warn analysts
 * about apps that will likely reject user CAs or enforce certificate pinning.
 */
object AppSecurityInspector {

    private val PIN_SET_BYTES = "pin-set".toByteArray(Charsets.UTF_8)
    private val PIN_SET_UTF16 = "pin-set".toByteArray(Charsets.UTF_16LE)
    private val USER_CERT_BYTES = "user".toByteArray(Charsets.UTF_8)
    private val USER_CERT_UTF16 = "user".toByteArray(Charsets.UTF_16LE)

    fun assess(context: Context, packageName: String): AppTrustAssessment {
        val pm = context.packageManager
        val info = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
        } catch (_: Exception) {
            return AppTrustAssessment(
                packageName = packageName,
                targetSdkVersion = 0,
                isSystemApp = false,
                hasNetworkSecurityConfig = false,
                mentionsPinSet = false,
                mentionsUserCerts = false,
                likelyRejectsUserCa = true,
                likelyPinningRisk = false,
                note = "Package unavailable"
            )
        }
        return assessApplicationInfo(info)
    }

    fun assessApplicationInfo(info: ApplicationInfo): AppTrustAssessment {
        val isSys = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        val targetSdk = info.targetSdkVersion
        var hasNsc = false
        var hasPinSet = false
        var mentionsUser = false

        val srcDir = info.sourceDir
        if (!srcDir.isNullOrBlank()) {
            runCatching {
                ZipFile(srcDir).use { zip ->
                    val entry = zip.entries().asSequence().firstOrNull { e ->
                        val n = e.name.lowercase()
                        n.startsWith("res/") && n.contains("network_security_config") && n.endsWith(".xml")
                    }
                    if (entry != null) {
                        hasNsc = true
                        val bytes = zip.getInputStream(entry).use { it.readBytes().take(65_536).toByteArray() }
                        hasPinSet = containsSeq(bytes, PIN_SET_BYTES) || containsSeq(bytes, PIN_SET_UTF16)
                        mentionsUser = containsSeq(bytes, USER_CERT_BYTES) || containsSeq(bytes, USER_CERT_UTF16)
                    }
                }
            }
        }

        // Android 7+ (targetSdk >= 24) ignores user-installed CAs by default unless NSC explicitly permits them
        val rejectsUserCa = (targetSdk >= 24 && !mentionsUser) || hasPinSet
        val note = when {
            hasPinSet -> "Pinning detected in network_security_config; HTTPS will likely fail without root tooling."
            hasNsc && mentionsUser -> "Custom network_security_config appears to reference user CAs."
            targetSdk >= 24 -> "targetSdk $targetSdk ignores user CAs by default; install Magisk system CA or use own debug build."
            else -> "targetSdk $targetSdk permits user CAs by default."
        }

        return AppTrustAssessment(
            packageName = info.packageName,
            targetSdkVersion = targetSdk,
            isSystemApp = isSys,
            hasNetworkSecurityConfig = hasNsc,
            mentionsPinSet = hasPinSet,
            mentionsUserCerts = mentionsUser,
            likelyRejectsUserCa = rejectsUserCa,
            likelyPinningRisk = hasPinSet,
            note = note
        )
    }

    private fun containsSeq(haystack: ByteArray, needle: ByteArray): Boolean {
        if (needle.isEmpty() || haystack.size < needle.size) return false
        outer@ for (i in 0..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return true
        }
        return false
    }

    /**
     * Pure status badge resolver for unit testing Section 5.14.G.
     */
    fun resolveBadge(
        isSelected: Boolean,
        isRouted: Boolean,
        hasVpnConflict: Boolean,
        pinningRisk: Boolean,
        detectedVpnBehavior: Boolean
    ): AppInterceptStatus = when {
        hasVpnConflict && isSelected -> AppInterceptStatus.BLOCKED
        detectedVpnBehavior && isSelected -> AppInterceptStatus.DETECTED_VPN
        pinningRisk && isSelected -> AppInterceptStatus.PINNING_RISK
        isRouted -> AppInterceptStatus.CAPTURED
        !isSelected -> AppInterceptStatus.NOT_SELECTED
        else -> AppInterceptStatus.NOT_SELECTED
    }
}
