package com.example.common

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

enum class JwtSignatureStatus(val label: String) {
    UNVERIFIED("Not Verified"),
    VALID("Signature VALID"),
    INVALID("Signature INVALID"),
    UNSUPPORTED("Unsupported Algorithm"),
    ERROR("Verification Error")
}

data class JwtVerificationResult(
    val status: JwtSignatureStatus,
    val algorithm: String,
    val detail: String
)

data class JwtClaim(
    val key: String,
    val value: String,
    val description: String
)

data class JwtInspectionResult(
    val validFormat: Boolean,
    val rawToken: String,
    val headerJson: String = "",
    val payloadJson: String = "",
    val signature: String = "",
    val algorithm: String = "unknown",
    val tokenType: String = "",
    val expiryStatus: String = "Unknown",
    val isExpired: Boolean = false,
    val claims: List<JwtClaim> = emptyList(),
    val warnings: List<String> = emptyList(),
    val error: String? = null
)

object JwtInspector {

    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    private val knownClaimDocs = mapOf(
        "iss" to "Issuer",
        "sub" to "Subject",
        "aud" to "Audience",
        "exp" to "Expiration Time (UTC)",
        "nbf" to "Not Before (UTC)",
        "iat" to "Issued At (UTC)",
        "jti" to "JWT ID",
        "scope" to "OAuth Scopes",
        "role" to "Role",
        "roles" to "Roles",
        "email" to "Email Address",
        "name" to "Display Name"
    )

    fun inspect(tokenInput: String, nowEpochSeconds: Long = System.currentTimeMillis() / 1000L): JwtInspectionResult {
        val cleaned = tokenInput.trim().removePrefix("Bearer ").removePrefix("bearer ").trim()
        val parts = cleaned.split(".")
        if (parts.size != 3) {
            return JwtInspectionResult(
                validFormat = false,
                rawToken = cleaned,
                error = "Expected 3 dot-separated segments (header.payload.signature), got ${parts.size}."
            )
        }

        val headerStr = DecoderEngine.decode(parts[0], CodecMode.BASE64_URL)
        val payloadStr = DecoderEngine.decode(parts[1], CodecMode.BASE64_URL)
        if (headerStr.startsWith("Decode error:") || payloadStr.startsWith("Decode error:")) {
            return JwtInspectionResult(
                validFormat = false,
                rawToken = cleaned,
                error = "Base64URL decoding failed on JWT header or payload."
            )
        }

        val warnings = mutableListOf<String>()
        var alg = "unknown"
        var typ = ""
        val claims = mutableListOf<JwtClaim>()
        var expiryStatus = "No exp claim"
        var isExpired = false

        val headerPretty = try {
            val el = json.parseToJsonElement(headerStr)
            if (el is JsonObject) {
                alg = el["alg"]?.jsonPrimitive?.content ?: "unknown"
                typ = el["typ"]?.jsonPrimitive?.content ?: ""
                if (alg.equals("none", ignoreCase = true)) {
                    warnings.add("HIGH: Algorithm is 'none' (unsigned token).")
                } else if (alg.startsWith("HS", ignoreCase = true)) {
                    warnings.add("INFO: Symmetric HMAC ($alg). Ensure strong secret key entropy.")
                }
            }
            json.encodeToString(JsonElement.serializer(), el)
        } catch (_: Exception) {
            warnings.add("Header is not valid JSON.")
            headerStr
        }

        val payloadPretty = try {
            val el = json.parseToJsonElement(payloadStr)
            if (el is JsonObject) {
                el.forEach { (k, v) ->
                    val rawVal = v.toString().trim('"')
                    val displayVal = if (k in setOf("exp", "iat", "nbf")) {
                        val epoch = v.jsonPrimitive.longOrNull
                        if (epoch != null) "$epoch (${formatUtc(epoch)})" else rawVal
                    } else rawVal
                    claims.add(JwtClaim(k, displayVal, knownClaimDocs[k] ?: "Custom claim"))
                }

                val exp = el["exp"]?.jsonPrimitive?.longOrNull
                val nbf = el["nbf"]?.jsonPrimitive?.longOrNull
                if (exp != null) {
                    if (exp <= nowEpochSeconds) {
                        isExpired = true
                        val ago = nowEpochSeconds - exp
                        expiryStatus = "EXPIRED (${formatDuration(ago)} ago)"
                        warnings.add("INFO: Token expired on ${formatUtc(exp)}.")
                    } else {
                        val rem = exp - nowEpochSeconds
                        expiryStatus = "VALID (expires in ${formatDuration(rem)})"
                    }
                } else {
                    warnings.add("MEDIUM: Missing 'exp' claim — token may never expire.")
                }
                if (nbf != null && nbf > nowEpochSeconds) {
                    expiryStatus = "NOT YET VALID (starts ${formatUtc(nbf)})"
                }
            }
            json.encodeToString(JsonElement.serializer(), el)
        } catch (_: Exception) {
            warnings.add("Payload is not valid JSON.")
            payloadStr
        }

        if (parts[2].isBlank()) {
            warnings.add("HIGH: Signature segment is empty.")
        }

        return JwtInspectionResult(
            validFormat = true,
            rawToken = cleaned,
            headerJson = headerPretty,
            payloadJson = payloadPretty,
            signature = parts[2],
            algorithm = alg,
            tokenType = typ,
            expiryStatus = expiryStatus,
            isExpired = isExpired,
            claims = claims,
            warnings = warnings
        )
    }

    /**
     * Performs real cryptographic verification using a user-supplied secret (HS256/384/512)
     * or X.509 PEM public key (RS256/384/512). Never logs the secret or fabricates validity.
     */
    fun verifySignature(tokenInput: String, secretOrPublicKeyPem: String): JwtVerificationResult {
        val cleaned = tokenInput.trim().removePrefix("Bearer ").removePrefix("bearer ").trim()
        val parts = cleaned.split(".")
        if (parts.size != 3) {
            return JwtVerificationResult(JwtSignatureStatus.ERROR, "unknown", "Token must contain 3 segments.")
        }
        val info = inspect(cleaned)
        if (!info.validFormat) {
            return JwtVerificationResult(JwtSignatureStatus.ERROR, "unknown", info.error ?: "Invalid JWT format.")
        }
        val alg = info.algorithm.uppercase(Locale.US)
        if (alg == "NONE") {
            return JwtVerificationResult(JwtSignatureStatus.INVALID, alg, "Algorithm 'none' has no cryptographic signature.")
        }
        if (secretOrPublicKeyPem.isBlank()) {
            return JwtVerificationResult(JwtSignatureStatus.UNVERIFIED, alg, "Provide a secret (HMAC) or PEM public key (RSA) to verify.")
        }

        val signingInput = "${parts[0]}.${parts[1]}".toByteArray(Charsets.US_ASCII)
        val sigBytes = try {
            val s = parts[2].trim()
            val padded = when (s.length % 4) { 2 -> "$s=="; 3 -> "$s="; else -> s }
            Base64.getUrlDecoder().decode(padded)
        } catch (_: Exception) {
            return JwtVerificationResult(JwtSignatureStatus.ERROR, alg, "Invalid Base64URL signature segment.")
        }

        return try {
            when (alg) {
                "HS256", "HS384", "HS512" -> {
                    val jcaAlg = when (alg) {
                        "HS256" -> "HmacSHA256"
                        "HS384" -> "HmacSHA384"
                        else -> "HmacSHA512"
                    }
                    val mac = Mac.getInstance(jcaAlg)
                    mac.init(SecretKeySpec(secretOrPublicKeyPem.toByteArray(Charsets.UTF_8), jcaAlg))
                    val expected = mac.doFinal(signingInput)
                    val ok = MessageDigest.isEqual(expected, sigBytes)
                    JwtVerificationResult(
                        status = if (ok) JwtSignatureStatus.VALID else JwtSignatureStatus.INVALID,
                        algorithm = alg,
                        detail = if (ok) "HMAC signature verified with supplied secret." else "HMAC signature mismatch."
                    )
                }
                "RS256", "RS384", "RS512" -> {
                    val jcaAlg = when (alg) {
                        "RS256" -> "SHA256withRSA"
                        "RS384" -> "SHA384withRSA"
                        else -> "SHA512withRSA"
                    }
                    val pemBody = secretOrPublicKeyPem
                        .replace("-----BEGIN PUBLIC KEY-----", "")
                        .replace("-----END PUBLIC KEY-----", "")
                        .replace(Regex("\\s+"), "")
                    val keyBytes = Base64.getDecoder().decode(pemBody)
                    val pubKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(keyBytes))
                    val verifier = Signature.getInstance(jcaAlg)
                    verifier.initVerify(pubKey)
                    verifier.update(signingInput)
                    val ok = verifier.verify(sigBytes)
                    JwtVerificationResult(
                        status = if (ok) JwtSignatureStatus.VALID else JwtSignatureStatus.INVALID,
                        algorithm = alg,
                        detail = if (ok) "RSA signature verified with supplied public key." else "RSA signature mismatch."
                    )
                }
                else -> JwtVerificationResult(
                    status = JwtSignatureStatus.UNSUPPORTED,
                    algorithm = alg,
                    detail = "Local verification currently supports HS256/HS384/HS512 and RS256/RS384/RS512."
                )
            }
        } catch (e: Exception) {
            JwtVerificationResult(
                status = JwtSignatureStatus.ERROR,
                algorithm = alg,
                detail = "Verification failed: ${e.javaClass.simpleName}"
            )
        }
    }

    private fun formatUtc(epochSeconds: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(epochSeconds * 1000L))
    }

    private fun formatDuration(seconds: Long): String {
        val abs = kotlin.math.abs(seconds)
        return when {
            abs >= 86400 -> "${abs / 86400}d ${(abs % 86400) / 3600}h"
            abs >= 3600 -> "${abs / 3600}h ${(abs % 3600) / 60}m"
            abs >= 60 -> "${abs / 60}m ${abs % 60}s"
            else -> "${abs}s"
        }
    }
}
