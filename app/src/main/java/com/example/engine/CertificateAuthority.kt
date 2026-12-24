package com.example.engine

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.asn1.x509.ExtendedKeyUsage
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.asn1.x509.KeyPurposeId
import org.bouncycastle.asn1.x509.KeyUsage
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.openssl.PEMKeyPair
import org.bouncycastle.openssl.PEMParser
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter
import org.bouncycastle.openssl.jcajce.JcaPEMWriter
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.io.FileReader
import java.io.StringWriter
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

data class CaHealthReport(
    val initialized: Boolean,
    val subjectDn: String,
    val serialHex: String,
    val fingerprintSha256: String,
    val fingerprintSha1: String,
    val validFrom: String,
    val validUntil: String,
    val isCurrentlyValid: Boolean,
    val isCaBasicConstraint: Boolean,
    val cachedLeafHostsCount: Int,
    val keyAlgorithm: String,
    val trustNotes: String
)

data class LeafVerificationResult(
    val host: String,
    val signedByRootCa: Boolean,
    val validDates: Boolean,
    val matchesSan: Boolean,
    val sanEntries: List<String>,
    val serialHex: String,
    val detail: String
)

/**
 * Dynamic local Root CA and per-host leaf certificate generator backed by BouncyCastle 1.78.1.
 * Used exclusively for local loopback HTTPS debugging on user-owned test systems.
 */
class CertificateAuthority(private val certsDir: File) {

    private val bcProvider = BouncyCastleProvider()
    private val leafCache = ConcurrentHashMap<String, SSLContext>()
    private val leafCertCache = ConcurrentHashMap<String, X509Certificate>()
    private val secureRandom = SecureRandom()

    @Volatile
    var caCertificate: X509Certificate? = null
        private set

    @Volatile
    private var caPrivateKey: PrivateKey? = null

    val caCertFile: File get() = File(certsDir, "burpdroid_ca.pem")
    private val caKeyFile: File get() = File(certsDir, "burpdroid_ca.key")

    val fingerprintSha256: String
        get() = digestHex("SHA-256")

    val fingerprintSha1: String
        get() = digestHex("SHA-1")

    private fun digestHex(algorithm: String): String =
        caCertificate?.encoded?.let { bytes ->
            val digest = MessageDigest.getInstance(algorithm).digest(bytes)
            digest.joinToString(":") { "%02X".format(it) }
        } ?: "Not generated"

    val subjectDn: String
        get() = caCertificate?.subjectX500Principal?.name ?: "Not initialized"

    val validUntil: String
        get() = caCertificate?.notAfter?.toString() ?: "—"

    fun inspectHealth(): CaHealthReport {
        val cert = caCertificate
        if (cert == null) {
            return CaHealthReport(
                initialized = false,
                subjectDn = "Not initialized",
                serialHex = "—",
                fingerprintSha256 = "Not generated",
                fingerprintSha1 = "Not generated",
                validFrom = "—",
                validUntil = "—",
                isCurrentlyValid = false,
                isCaBasicConstraint = false,
                cachedLeafHostsCount = 0,
                keyAlgorithm = "—",
                trustNotes = "CA not yet initialized."
            )
        }
        val validNow = try {
            cert.checkValidity()
            true
        } catch (_: Exception) {
            false
        }
        return CaHealthReport(
            initialized = true,
            subjectDn = cert.subjectX500Principal.name,
            serialHex = cert.serialNumber.toString(16).uppercase(),
            fingerprintSha256 = fingerprintSha256,
            fingerprintSha1 = fingerprintSha1,
            validFrom = cert.notBefore.toString(),
            validUntil = cert.notAfter.toString(),
            isCurrentlyValid = validNow,
            isCaBasicConstraint = cert.basicConstraints >= 0,
            cachedLeafHostsCount = leafCache.size,
            keyAlgorithm = "${cert.publicKey.algorithm} / ${cert.sigAlgName}",
            trustNotes = "Android 7+ apps ignore user CAs by default unless configured via network_security_config or installed to the system store (e.g. Magisk module). Apps using Certificate Pinning will still reject proxy leaf certificates."
        )
    }

    fun verifyLeafForHost(host: String): LeafVerificationResult {
        ensureInitialized()
        val normalized = host.lowercase().trim()
        val rootCert = caCertificate ?: return LeafVerificationResult(
            host = normalized,
            signedByRootCa = false,
            validDates = false,
            matchesSan = false,
            sanEntries = emptyList(),
            serialHex = "—",
            detail = "Root CA not initialized"
        )
        val leaf = leafCertCache[normalized] ?: run {
            createHostSslContext(normalized)
            leafCertCache[normalized]
        } ?: return LeafVerificationResult(
            host = normalized,
            signedByRootCa = false,
            validDates = false,
            matchesSan = false,
            sanEntries = emptyList(),
            serialHex = "—",
            detail = "Leaf certificate generation failed"
        )

        val signed = try {
            leaf.verify(rootCert.publicKey)
            true
        } catch (_: Exception) {
            false
        }
        val validDates = try {
            leaf.checkValidity()
            true
        } catch (_: Exception) {
            false
        }
        val sanValues = leaf.subjectAlternativeNames?.mapNotNull { entry ->
            entry.getOrNull(1)?.toString()
        }.orEmpty()
        val matchesSan = sanValues.any { it.equals(normalized, ignoreCase = true) }
        val ok = signed && validDates && matchesSan
        return LeafVerificationResult(
            host = normalized,
            signedByRootCa = signed,
            validDates = validDates,
            matchesSan = matchesSan,
            sanEntries = sanValues,
            serialHex = leaf.serialNumber.toString(16).uppercase(),
            detail = if (ok) "Verified: signed by local Root CA, dates valid, SAN matches '$normalized'."
            else "Check failed: signed=$signed validDates=$validDates sanMatch=$matchesSan"
        )
    }

    @Synchronized
    fun ensureInitialized() {
        if (caCertificate != null && caPrivateKey != null) return
        if (!certsDir.exists()) certsDir.mkdirs()

        if (caCertFile.exists() && caKeyFile.exists()) {
            try {
                loadFromDisk()
                return
            } catch (_: Exception) {
                // Regenerate if corrupted
            }
        }
        generateNewCa()
    }

    @Synchronized
    fun regenerateCa() {
        if (!certsDir.exists()) certsDir.mkdirs()
        leafCache.clear()
        leafCertCache.clear()
        generateNewCa()
    }

    fun exportCaPem(): String {
        ensureInitialized()
        val cert = caCertificate ?: return ""
        return StringWriter().use { sw ->
            JcaPEMWriter(sw).use { pw -> pw.writeObject(cert) }
            sw.toString()
        }
    }

    private fun generateNewCa() {
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048, secureRandom)
        val kp: KeyPair = kpg.generateKeyPair()

        val now = System.currentTimeMillis()
        val notBefore = Date(now - 86_400_000L)
        val notAfter = Date(now + 10L * 365L * 86_400_000L)
        val issuer = X500Name("CN=BurpDroid Local CA, O=BurpDroid QA, OU=Authorized Testing")
        val serial = BigInteger(128, secureRandom).abs()

        val builder = JcaX509v3CertificateBuilder(issuer, serial, notBefore, notAfter, issuer, kp.public)
        builder.addExtension(Extension.basicConstraints, true, BasicConstraints(true))
        builder.addExtension(
            Extension.keyUsage, true,
            KeyUsage(KeyUsage.keyCertSign or KeyUsage.cRLSign or KeyUsage.digitalSignature)
        )

        val signer = JcaContentSignerBuilder("SHA256WithRSA").setProvider(bcProvider).build(kp.private)
        val cert = JcaX509CertificateConverter().setProvider(bcProvider).getCertificate(builder.build(signer))

        caCertificate = cert
        caPrivateKey = kp.private
        saveToDisk(cert, kp)
    }

    private fun saveToDisk(cert: X509Certificate, kp: KeyPair) {
        caCertFile.writer().use { w -> JcaPEMWriter(w).use { it.writeObject(cert) } }
        caKeyFile.writer().use { w -> JcaPEMWriter(w).use { it.writeObject(kp) } }
    }

    private fun loadFromDisk() {
        val certObj = FileReader(caCertFile).use { fr -> PEMParser(fr).use { it.readObject() } }
        val keyObj = FileReader(caKeyFile).use { fr -> PEMParser(fr).use { it.readObject() } }

        val cert = when (certObj) {
            is org.bouncycastle.cert.X509CertificateHolder ->
                JcaX509CertificateConverter().setProvider(bcProvider).getCertificate(certObj)
            else -> throw IllegalStateException("Invalid CA cert PEM")
        }
        val privKey = when (keyObj) {
            is PEMKeyPair -> JcaPEMKeyConverter().setProvider(bcProvider).getKeyPair(keyObj).private
            is org.bouncycastle.asn1.pkcs.PrivateKeyInfo ->
                JcaPEMKeyConverter().setProvider(bcProvider).getPrivateKey(keyObj)
            else -> throw IllegalStateException("Invalid CA key PEM")
        }
        caCertificate = cert
        caPrivateKey = privKey
    }

    fun getSslContextForHost(host: String): SSLContext {
        ensureInitialized()
        val normalizedHost = host.lowercase().trim()
        return leafCache.getOrPut(normalizedHost) {
            createHostSslContext(normalizedHost)
        }
    }

    private fun createHostSslContext(host: String): SSLContext {
        val rootCert = caCertificate ?: error("CA certificate missing")
        val rootKey = caPrivateKey ?: error("CA private key missing")

        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048, secureRandom)
        val kp = kpg.generateKeyPair()

        val now = System.currentTimeMillis()
        val notBefore = Date(now - 86_400_000L)
        val notAfter = Date(now + 365L * 86_400_000L)
        val issuer = org.bouncycastle.cert.jcajce.JcaX509CertificateHolder(rootCert).subject
        val subject = X500Name("CN=$host, O=BurpDroid Dynamic Cert")
        val serial = BigInteger(128, secureRandom).abs()

        val builder = JcaX509v3CertificateBuilder(issuer, serial, notBefore, notAfter, subject, kp.public)
        builder.addExtension(Extension.basicConstraints, false, BasicConstraints(false))
        builder.addExtension(
            Extension.keyUsage, true,
            KeyUsage(KeyUsage.digitalSignature or KeyUsage.keyEncipherment)
        )
        builder.addExtension(
            Extension.extendedKeyUsage, false,
            ExtendedKeyUsage(KeyPurposeId.id_kp_serverAuth)
        )

        val isIp = host.matches(Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")) || host.contains(':')
        val gn = if (isIp) GeneralName(GeneralName.iPAddress, host)
        else GeneralName(GeneralName.dNSName, host)
        builder.addExtension(Extension.subjectAlternativeName, false, GeneralNames(gn))

        val signer = JcaContentSignerBuilder("SHA256WithRSA").setProvider(bcProvider).build(rootKey)
        val leafCert = JcaX509CertificateConverter().setProvider(bcProvider).getCertificate(builder.build(signer))
        leafCertCache[host] = leafCert

        val ks = KeyStore.getInstance(KeyStore.getDefaultType())
        ks.load(null, null)
        val pass = "burpdroid".toCharArray()
        ks.setKeyEntry("server", kp.private, pass, arrayOf(leafCert, rootCert))

        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        kmf.init(ks, pass)

        return SSLContext.getInstance("TLS").apply {
            init(kmf.keyManagers, null, secureRandom)
        }
    }
}
