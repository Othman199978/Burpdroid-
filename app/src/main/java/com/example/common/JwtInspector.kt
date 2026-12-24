package com.example.common

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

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
