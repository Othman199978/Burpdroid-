package com.example

import com.example.engine.CertificateAuthority
import com.example.engine.MagiskRootManager
import com.example.engine.QuettaExtensionGenerator
import com.example.ui.i18n.AppStrings
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.zip.ZipInputStream

class Phase2FeaturesTest {

    @get:Rule
    val tempDir = TemporaryFolder()

    @Test
    fun appStrings_arabicAndEnglish_flagsAndCompleteness() {
        assertFalse(AppStrings.EN.isRtl)
        assertTrue(AppStrings.AR.isRtl)
        assertEquals("en", AppStrings.forCode("en-US").languageCode)
        assertEquals("ar", AppStrings.forCode("ar-EG").languageCode)
        assertEquals("ar", AppStrings.forCode("AR").languageCode)
        assertEquals("en", AppStrings.forCode("fr-FR").languageCode)

        // Ensure key translated strings are non-empty and actually localized
        assertTrue(AppStrings.AR.navDashboard.isNotBlank())
        assertTrue(AppStrings.AR.browserSslTitle.isNotBlank())
        assertTrue(AppStrings.AR.quettaGenerateCrx.isNotBlank())
        assertTrue(AppStrings.AR.rootTitle.isNotBlank())
        assertTrue(AppStrings.AR.navDashboard != AppStrings.EN.navDashboard)
        assertTrue(AppStrings.AR.browserSslWarning != AppStrings.EN.browserSslWarning)
    }

    @Test
    fun quettaExtensionGenerator_producesValidSignedCrx3AndMv3Zip() {
        val outDir = tempDir.newFolder("ext_out")
        val artifact = QuettaExtensionGenerator.generate(outDir, host = "127.0.0.1", port = 8080)

        assertTrue(artifact.crxFile.exists())
        assertTrue(artifact.zipFile.exists())
        assertTrue(artifact.extensionId.matches(Regex("^[a-p]{32}$")))

        val crx = artifact.crxBytes
        // Check CRX3 magic "Cr24"
        assertEquals("Cr24", String(crx, 0, 4, StandardCharsets.US_ASCII))
        val bb = ByteBuffer.wrap(crx).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(3, bb.getInt(4)) // CRX version 3
        val headerLen = bb.getInt(8)
        assertTrue(headerLen > 0)

        val headerBytes = crx.copyOfRange(12, 12 + headerLen)
        val zipBytes = crx.copyOfRange(12 + headerLen, crx.size)
        assertArrayEquals(artifact.zipBytes, zipBytes)

        // Parse Protobuf2 CrxFileHeader minimally to verify RSA-2048 signature
        var pubKeyDer: ByteArray? = null
        var signatureBytes: ByteArray? = null
        var signedHeaderData: ByteArray? = null

        var pos = 0
        fun readVarint(arr: ByteArray): Pair<Int, Int> {
            var result = 0
            var shift = 0
            var p = pos
            while (true) {
                val b = arr[p++].toInt() and 0xFF
                result = result or ((b and 0x7F) shl shift)
                if ((b and 0x80) == 0) break
                shift += 7
            }
            return result to p
        }

        while (pos < headerBytes.size) {
            val (tag, p1) = readVarint(headerBytes); pos = p1
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07
            assertEquals("Expected length-delimited protobuf field", 2, wireType)
            val (len, p2) = readVarint(headerBytes); pos = p2
            val value = headerBytes.copyOfRange(pos, pos + len)
            pos += len
            if (fieldNum == 2) {
                // AsymmetricKeyProof { public_key = 1, signature = 2 }
                var ip = 0
                while (ip < value.size) {
                    val saved = pos; pos = ip
                    val (itTag, ip1) = readVarint(value); pos = ip1
                    val (itLen, ip2) = readVarint(value); pos = ip2
                    val iVal = value.copyOfRange(ip2, ip2 + itLen)
                    ip = ip2 + itLen
                    pos = saved
                    when (itTag ushr 3) {
                        1 -> pubKeyDer = iVal
                        2 -> signatureBytes = iVal
                    }
                }
            } else if (fieldNum == 10000) {
                signedHeaderData = value
            }
        }

        assertNotNull("CRX3 public key missing", pubKeyDer)
        assertNotNull("CRX3 signature missing", signatureBytes)
        assertNotNull("CRX3 signed_header_data missing", signedHeaderData)

        val pubKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(pubKeyDer))
        val verifier = Signature.getInstance("SHA256withRSA")
        verifier.initVerify(pubKey)
        verifier.update("CRX3 SignedData\u0000".toByteArray(StandardCharsets.US_ASCII))
        verifier.update(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(signedHeaderData!!.size).array())
        verifier.update(signedHeaderData)
        verifier.update(zipBytes)
        assertTrue("CRX3 RSA signature must verify cleanly", verifier.verify(signatureBytes))

        // Verify ZIP entries
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            while (true) {
                val e = zis.nextEntry ?: break
                entries[e.name] = zis.readBytes()
                zis.closeEntry()
            }
        }
        val expected = listOf(
            "manifest.json",
            "background.js",
            "popup.html",
            "popup.css",
            "popup.js",
            "icons/icon16.png",
            "icons/icon48.png",
            "icons/icon128.png"
        )
        expected.forEach { assertTrue("Missing extension entry: $it", entries.containsKey(it)) }
        val manifest = String(entries.getValue("manifest.json"), StandardCharsets.UTF_8)
        assertTrue(manifest.contains("\"manifest_version\": 3"))
        assertTrue(manifest.contains("\"webRequest\""))
        val bg = String(entries.getValue("background.js"), StandardCharsets.UTF_8)
        assertTrue(bg.contains("/__burpdroid"))
        // Check PNG magic bytes
        val png128 = entries.getValue("icons/icon128.png")
        assertEquals(0x89.toByte(), png128[0])
        assertEquals('P'.code.toByte(), png128[1])
        assertEquals('N'.code.toByte(), png128[2])
        assertEquals('G'.code.toByte(), png128[3])
    }

    @Test
    fun magiskRootManager_validatesInputsAndBuildsModuleZip() {
        // Strict injection protection checks
        assertTrue(MagiskRootManager.isValidHostOrIp("127.0.0.1"))
        assertTrue(MagiskRootManager.isValidHostOrIp("localhost"))
        assertTrue(MagiskRootManager.isValidHostOrIp("proxy.lab.local"))
        assertFalse(MagiskRootManager.isValidHostOrIp("127.0.0.1; id"))
        assertFalse(MagiskRootManager.isValidHostOrIp("$(whoami)"))
        assertFalse(MagiskRootManager.isValidHostOrIp("127.0.0.1 && reboot"))
        assertFalse(MagiskRootManager.isValidHostOrIp(""))
        assertTrue(MagiskRootManager.isValidPort(8080))
        assertFalse(MagiskRootManager.isValidPort(80))
        assertFalse(MagiskRootManager.isValidPort(70000))
        assertTrue(MagiskRootManager.isValidUid(10234))
        assertFalse(MagiskRootManager.isValidUid(0))
        assertFalse(MagiskRootManager.isValidUid(-1))

        // OpenSSL subject hash & flashable Magisk module ZIP
        val ca = CertificateAuthority(tempDir.newFolder("ca_test"))
        ca.ensureInitialized()
        val cert = ca.caCertificate!!
        val hashFile = MagiskRootManager.computeOpenSslSubjectHashFileName(cert)
        assertTrue("Expected <8-hex>.0 format, got $hashFile", hashFile.matches(Regex("^[0-9a-f]{8}\\.0$")))

        val moduleZip = MagiskRootManager.buildMagiskModuleZip(ca.exportCaPem(), hashFile)
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(moduleZip)).use { zis ->
            while (true) {
                val e = zis.nextEntry ?: break
                entries[e.name] = String(zis.readBytes(), StandardCharsets.UTF_8)
                zis.closeEntry()
            }
        }
        assertTrue(entries.containsKey("module.prop"))
        assertTrue(entries.containsKey("post-fs-data.sh"))
        assertTrue(entries.containsKey("system/etc/security/cacerts/$hashFile"))
        assertTrue(entries.containsKey("META-INF/com/google/android/update-binary"))
        assertTrue(entries.containsKey("META-INF/com/google/android/updater-script"))
        assertTrue(entries.getValue("post-fs-data.sh").contains("/apex/com.android.conscrypt/cacerts"))
        assertTrue(entries.getValue("system/etc/security/cacerts/$hashFile").contains("BEGIN CERTIFICATE"))
    }
}
