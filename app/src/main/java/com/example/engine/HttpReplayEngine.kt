package com.example.engine

import com.example.common.HttpFormatters
import com.example.common.ProxyConfig
import com.example.common.ScopeEngine
import com.example.common.UpstreamProxyType
import com.example.data.BurpDroidRepository
import com.example.data.HttpHistoryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.brotli.BrotliInterceptor
import java.net.Authenticator
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.net.URI
import java.util.concurrent.TimeUnit

data class ReplayResult(
    val success: Boolean,
    val scopeBlocked: Boolean = false,
    val statusCode: Int = 0,
    val reasonPhrase: String = "",
    val headersText: String = "",
    val bodyText: String = "",
    val durationMs: Long = 0,
    val sizeBytes: Int = 0,
    val protocol: String = "",
    val errorMessage: String? = null
)

/**
 * Active HTTP/HTTPS request sender built on OkHttp 4.12.0 + okhttp-brotli.
 * SAFETY GUARANTEE: Always verifies Target Scope before sending any network request.
 */
class HttpReplayEngine(
    private val repository: BurpDroidRepository
) {
    private fun buildClient(config: ProxyConfig, followRedirects: Boolean = false): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(config.connectTimeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(config.readTimeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .followRedirects(followRedirects)
            .followSslRedirects(followRedirects)
            .addInterceptor(BrotliInterceptor)

        if (config.upstreamType != UpstreamProxyType.NONE && config.upstreamHost.isNotBlank()) {
            val proxyType = if (config.upstreamType == UpstreamProxyType.SOCKS5) Proxy.Type.SOCKS else Proxy.Type.HTTP
            builder.proxy(Proxy(proxyType, InetSocketAddress(config.upstreamHost, config.upstreamPort)))
            if (config.upstreamUser.isNotBlank()) {
                if (config.upstreamType == UpstreamProxyType.HTTP) {
                    val credential = Credentials.basic(config.upstreamUser, config.upstreamPass)
                    builder.proxyAuthenticator { _, response ->
                        response.request.newBuilder()
                            .header("Proxy-Authorization", credential)
                            .build()
                    }
                } else {
                    Authenticator.setDefault(object : Authenticator() {
                        override fun getPasswordAuthentication(): PasswordAuthentication {
                            return PasswordAuthentication(config.upstreamUser, config.upstreamPass.toCharArray())
                        }
                    })
                }
            }
        }
        return builder.build()
    }

    suspend fun send(
        method: String,
        rawUrl: String,
        headersText: String,
        bodyText: String,
        source: String = "REPEATER",
        recordHistory: Boolean = true,
        followRedirects: Boolean = false
    ): ReplayResult = withContext(Dispatchers.IO) {
        val trimmedUrl = rawUrl.trim()
        val scopeRules = repository.currentScopeModels()
        val eval = ScopeEngine.evaluate(trimmedUrl, scopeRules)

        // MANDATORY SCOPE ENFORCEMENT
        if (!eval.isInScope) {
            repository.logAudit(
                level = "BLOCKED",
                category = "SCOPE",
                message = "[$source] Refused out-of-scope request: ${eval.reason}",
                url = trimmedUrl
            )
            return@withContext ReplayResult(
                success = false,
                scopeBlocked = true,
                errorMessage = "OUT OF SCOPE — ${eval.reason}"
            )
        }

        val parsedHeaders = HttpFormatters.parseHeadersText(headersText)
        val contentType = parsedHeaders.firstOrNull { it.name.equals("Content-Type", ignoreCase = true) }?.value
            ?: "text/plain; charset=utf-8"

        val upperMethod = method.trim().uppercase()
        val methodsWithBody = setOf("POST", "PUT", "PATCH", "DELETE")
        val reqBody = when {
            upperMethod in methodsWithBody && bodyText.isNotEmpty() ->
                bodyText.toRequestBody(contentType.toMediaTypeOrNull())
            upperMethod in setOf("POST", "PUT", "PATCH") ->
                "".toRequestBody(contentType.toMediaTypeOrNull())
            else -> null
        }

        val reqBuilder = try {
            Request.Builder().url(trimmedUrl).method(upperMethod, reqBody)
        } catch (e: Exception) {
            return@withContext ReplayResult(
                success = false,
                errorMessage = "Invalid request: ${e.message}"
            )
        }

        parsedHeaders.forEach { h ->
            if (!h.name.equals("Content-Length", ignoreCase = true) &&
                !h.name.equals("Host", ignoreCase = true)
            ) {
                try {
                    reqBuilder.header(h.name, h.value)
                } catch (_: Exception) {
                    // skip invalid header chars
                }
            }
        }

        val client = buildClient(repository.proxyConfig.value, followRedirects = followRedirects)
        val startNs = System.nanoTime()
        return@withContext try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                val rawBytes = resp.body?.bytes() ?: ByteArray(0)
                val bodyStr = String(rawBytes, Charsets.UTF_8)
                val respHeadersText = resp.headers.joinToString("\n") { "${it.first}: ${it.second}" }

                if (recordHistory) {
                    val uri = try { URI(trimmedUrl) } catch (_: Exception) { null }
                    val entity = HttpHistoryEntity(
                        method = upperMethod,
                        scheme = uri?.scheme ?: "http",
                        host = uri?.host ?: eval.host,
                        port = if ((uri?.port ?: -1) > 0) uri!!.port else if (uri?.scheme == "https") 443 else 80,
                        path = uri?.rawPath?.ifBlank { "/" } ?: "/",
                        query = uri?.rawQuery.orEmpty(),
                        url = trimmedUrl,
                        isHttps = uri?.scheme.equals("https", ignoreCase = true),
                        requestHeaders = headersText,
                        requestBody = bodyText,
                        statusCode = resp.code,
                        reasonPhrase = resp.message,
                        responseHeaders = respHeadersText,
                        responseBody = bodyStr,
                        contentType = resp.header("Content-Type").orEmpty(),
                        contentLength = rawBytes.size,
                        durationMs = elapsedMs,
                        inScope = true,
                        source = source,
                        resourceCategory = com.example.common.ResourceClassifier.classify(trimmedUrl, uri?.rawPath.orEmpty(), resp.header("Content-Type").orEmpty(), headersText).name,
                        mimeType = com.example.common.ResourceClassifier.shortMime(resp.header("Content-Type").orEmpty()),
                        sourceApp = "BurpDroid",
                        captureClass = com.example.common.CaptureClass.MEANINGFUL.name,
                        captureReason = "Active tool source ($source)"
                    )
                    val id = repository.addHistory(entity)
                    if (repository.autoAnalyze.value) {
                        val findings = PassiveAnalyzer.analyze(entity.copy(id = id))
                        repository.replaceFindingsForHistory(id, findings)
                    }
                }

                ReplayResult(
                    success = true,
                    statusCode = resp.code,
                    reasonPhrase = resp.message,
                    headersText = respHeadersText,
                    bodyText = bodyStr,
                    durationMs = elapsedMs,
                    sizeBytes = rawBytes.size,
                    protocol = resp.protocol.name.lowercase()
                )
            }
        } catch (e: Exception) {
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            ReplayResult(
                success = false,
                durationMs = elapsedMs,
                errorMessage = "${e.javaClass.simpleName}: ${e.message ?: "Request failed"}"
            )
        }
    }
}
