package com.example.engine

import com.example.common.CaptureClass
import com.example.common.CaptureFilterEngine
import com.example.common.HttpDirection
import com.example.common.HttpFormatters
import com.example.common.InterceptAction
import com.example.common.InterceptedMessage
import com.example.common.PluginMessageContext
import com.example.common.ProxyConfig
import com.example.common.ResourceClassifier
import com.example.common.ScopeEngine
import com.example.common.UpstreamProxyType
import com.example.common.WsFrameRecord
import com.example.data.BurpDroidRepository
import com.example.data.HttpHistoryEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.brotli.dec.BrotliInputStream
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Base64
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Local HTTP/1.1 & HTTPS CONNECT debugging proxy server.
 * Features:
 * - Dynamic local CA & per-host leaf cert TLS termination (BouncyCastle)
 * - Keep-Alive handling on loopback HTTP/1.1
 * - Chunked, GZIP, Deflate, and Brotli decoding for inspection (preserves raw forwarding semantics)
 * - Optional upstream HTTP or SOCKS5 proxy chaining
 * - Intercept pause/edit/forward/drop integration
 * - Match & Replace and in-process Plugin hook execution
 * - WebSocket 101 upgrade tunnel frame logger (opcode + direction + payload preview)
 */
class ProxyServer(
    private val certificateAuthority: CertificateAuthority,
    private val repository: BurpDroidRepository,
    private val interceptManager: InterceptManager,
    private val matchReplaceEngine: MatchReplaceEngine,
    private val pluginManager: PluginManager,
    private val sourceAppResolver: (Int) -> String = { "" },
    private val diagnosticsBus: NetworkDiagnosticsBus? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverJob: Job? = null
    private val boundSockets = java.util.concurrent.CopyOnWriteArrayList<ServerSocket>()
    private var boundPortValue: Int = 0

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _statusText = MutableStateFlow("Stopped")
    val statusText: StateFlow<String> = _statusText.asStateFlow()

    private val _activeConnections = MutableStateFlow(0)
    val activeConnections: StateFlow<Int> = _activeConnections.asStateFlow()

    private val _acceptedConnections = MutableStateFlow(0L)
    val acceptedConnections: StateFlow<Long> = _acceptedConnections.asStateFlow()

    private val _wsFrames = MutableStateFlow<List<WsFrameRecord>>(emptyList())
    val wsFrames: StateFlow<List<WsFrameRecord>> = _wsFrames.asStateFlow()

    private val _extensionIngestCount = MutableStateFlow(0)
    val extensionIngestCount: StateFlow<Int> = _extensionIngestCount.asStateFlow()

    fun boundAddresses(): List<InetAddress> = boundSockets.mapNotNull { it.inetAddress }

    fun boundPort(): Int = boundPortValue

    private val bridgeJson = Json { ignoreUnknownKeys = true }

    private val trustAllSslFactory: SSLSocketFactory by lazy {
        val tm = arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>?, authType: String?) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        })
        SSLContext.getInstance("TLS").apply { init(null, tm, SecureRandom()) }.socketFactory
    }

    @Synchronized
    fun start(config: ProxyConfig = repository.proxyConfig.value) {
        if (_isRunning.value) return
        serverJob = scope.launch {
            try {
                certificateAuthority.ensureInitialized()
                val rawHost = config.bindHost.trim().ifBlank { "127.0.0.1" }
                val primaryAddr = InetAddress.getByName(rawHost)
                val primarySocket = ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(primaryAddr, config.port))
                }
                boundSockets.clear()
                boundSockets.add(primarySocket)
                val actualPort = primarySocket.localPort
                boundPortValue = actualPort

                // Attempt companion IPv6 bind on the exact same port (graceful IPv4-only fallback)
                val secondaryHost: String? = when {
                    rawHost == "127.0.0.1" || rawHost.equals("localhost", ignoreCase = true) -> "::1"
                    rawHost == "0.0.0.0" -> "::"
                    else -> null
                }
                if (secondaryHost != null) {
                    try {
                        val v6Addr = InetAddress.getByName(secondaryHost)
                        val v6Socket = ServerSocket().apply {
                            reuseAddress = true
                            bind(InetSocketAddress(v6Addr, actualPort))
                        }
                        boundSockets.add(v6Socket)
                    } catch (e: Exception) {
                        diagnosticsBus?.recordError("IPv6 bind unavailable on [$secondaryHost]:$actualPort (${e.message}); continuing IPv4-only")
                        repository.logAudit("WARN", "PROXY", "IPv6 bind skipped on [$secondaryHost]:$actualPort — ${e.message}")
                    }
                }

                val addrStrings = boundSockets.mapNotNull { s ->
                    s.inetAddress?.hostAddress?.let { h -> if (h.contains(':')) "[$h]:$actualPort" else "$h:$actualPort" }
                }
                diagnosticsBus?.setBoundAddresses(addrStrings)
                _isRunning.value = true
                _statusText.value = "Listening on ${addrStrings.joinToString(", ")}"
                repository.logAudit("INFO", "PROXY", "Proxy started on ${addrStrings.joinToString(", ")}")

                val acceptJobs = boundSockets.map { ss ->
                    launch {
                        acceptLoop(ss, config)
                    }
                }
                acceptJobs.forEach { it.join() }
            } catch (e: Exception) {
                _statusText.value = "Error: ${e.message}"
                repository.logAudit("WARN", "PROXY", "Proxy error: ${e.message}")
            } finally {
                boundSockets.forEach { s -> try { s.close() } catch (_: Exception) {} }
                boundSockets.clear()
                boundPortValue = 0
                diagnosticsBus?.setBoundAddresses(emptyList())
                _isRunning.value = false
                if (!_statusText.value.startsWith("Error:")) {
                    _statusText.value = "Stopped"
                }
            }
        }
    }

    private suspend fun acceptLoop(ss: ServerSocket, config: ProxyConfig) {
        while (kotlinx.coroutines.currentCoroutineContext().let { true } && !ss.isClosed) {
            val client = try { ss.accept() } catch (_: Exception) { break }
            _acceptedConnections.value = _acceptedConnections.value + 1
            scope.launch {
                _activeConnections.value = _activeConnections.value + 1
                try {
                    handleClient(client, config)
                } catch (_: Exception) {
                    // connection closed / reset
                } finally {
                    try { client.close() } catch (_: Exception) {}
                    _activeConnections.value = (_activeConnections.value - 1).coerceAtLeast(0)
                }
            }
        }
    }

    @Synchronized
    fun stop() {
        boundSockets.forEach { s -> try { s.close() } catch (_: Exception) {} }
        boundSockets.clear()
        boundPortValue = 0
        diagnosticsBus?.setBoundAddresses(emptyList())
        serverJob?.cancel()
        serverJob = null
        _isRunning.value = false
        _statusText.value = "Stopped"
        scope.launch {
            repository.logAudit("INFO", "PROXY", "Proxy stopped")
        }
    }

    fun clearWsFrames() {
        _wsFrames.value = emptyList()
    }

    private suspend fun handleClient(client: Socket, config: ProxyConfig) {
        client.soTimeout = config.readTimeoutMs
        val clientIn = BufferedInputStream(client.getInputStream(), 8192)
        val clientOut = client.getOutputStream()

        // Peek first byte to detect transparent TLS ClientHello (0x16) with no HTTP CONNECT
        clientIn.mark(4096)
        val firstByte = clientIn.read()
        if (firstByte == -1) return
        if (firstByte == 0x16) {
            val peekBuf = ByteArray(4096)
            peekBuf[0] = 0x16
            var total = 1
            // Wait briefly for the ClientHello payload (available() avoids blocking past record end)
            val n = try {
                clientIn.read(peekBuf, 1, peekBuf.size - 1)
            } catch (_: Exception) { -1 }
            if (n > 0) total += n

            val sniHost = SniExtractor.extract(peekBuf, total)
            if (!sniHost.isNullOrBlank()) {
                val clientPort = client.port
                val resolvedApp = runCatching { sourceAppResolver(clientPort) }.getOrDefault("")
                try {
                    val sslCtx = certificateAuthority.getSslContextForHost(sniHost)
                    val replaySocket = object : Socket() {
                        private val combinedIn = java.io.SequenceInputStream(
                            ByteArrayInputStream(peekBuf, 0, total),
                            clientIn
                        )
                        override fun getInputStream(): InputStream = combinedIn
                        override fun getOutputStream(): OutputStream = client.getOutputStream()
                        override fun getInetAddress(): InetAddress? = client.inetAddress
                        override fun getLocalAddress(): InetAddress? = client.localAddress
                        override fun getPort(): Int = client.port
                        override fun getLocalPort(): Int = client.localPort
                        override fun isConnected(): Boolean = client.isConnected
                        override fun isClosed(): Boolean = client.isClosed
                        override fun close() = client.close()
                    }
                    val tlsSocket = sslCtx.socketFactory.createSocket(replaySocket, sniHost, 443, true) as SSLSocket
                    tlsSocket.useClientMode = false
                    configureServerAlpn(tlsSocket, config.forceHttp11ClientSide)
                    tlsSocket.startHandshake()
                    diagnosticsBus?.recordTlsResult(host = sniHost, success = true, appPackage = resolvedApp)
                    handleHttpConversation(
                        clientIn = BufferedInputStream(tlsSocket.getInputStream()),
                        clientOut = tlsSocket.getOutputStream(),
                        isHttps = true,
                        defaultHost = sniHost,
                        defaultPort = 443,
                        config = config,
                        preReadFirstLine = null,
                        isLoopbackClient = client.inetAddress?.isLoopbackAddress == true,
                        sourceApp = resolvedApp
                    )
                    tlsSocket.close()
                } catch (e: Exception) {
                    diagnosticsBus?.recordTlsResult(
                        host = sniHost,
                        success = false,
                        reason = e.message ?: e.javaClass.simpleName,
                        appPackage = resolvedApp
                    )
                    throw e
                }
            }
            return
        }
        clientIn.reset()

        val firstLine = readLineAscii(clientIn) ?: return
        val parts = firstLine.split(" ")
        if (parts.size < 2) return
        val method = parts[0].uppercase()
        val target = parts[1]

        if (method == "CONNECT") {
            // Drain CONNECT request headers
            while (true) {
                val h = readLineAscii(clientIn) ?: break
                if (h.isEmpty()) break
            }
            val hostPort = target.split(":")
            val host = hostPort[0]
            val port = hostPort.getOrNull(1)?.toIntOrNull() ?: 443

            clientOut.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray(Charsets.US_ASCII))
            clientOut.flush()

            val clientPort = client.port
            val resolvedApp = runCatching { sourceAppResolver(clientPort) }.getOrDefault("")
            // Dynamically terminate TLS with per-host BouncyCastle leaf certificate
            try {
                val sslCtx = certificateAuthority.getSslContextForHost(host)
                val tlsSocket = sslCtx.socketFactory.createSocket(client, host, port, true) as SSLSocket
                tlsSocket.useClientMode = false
                configureServerAlpn(tlsSocket, config.forceHttp11ClientSide)
                tlsSocket.startHandshake()
                diagnosticsBus?.recordTlsResult(host = host, success = true, appPackage = resolvedApp)
                handleHttpConversation(
                    clientIn = BufferedInputStream(tlsSocket.getInputStream()),
                    clientOut = tlsSocket.getOutputStream(),
                    isHttps = true,
                    defaultHost = host,
                    defaultPort = port,
                    config = config,
                    preReadFirstLine = null,
                    isLoopbackClient = client.inetAddress?.isLoopbackAddress == true,
                    sourceApp = resolvedApp
                )
                tlsSocket.close()
            } catch (e: Exception) {
                diagnosticsBus?.recordTlsResult(
                    host = host,
                    success = false,
                    reason = e.message ?: e.javaClass.simpleName,
                    appPackage = resolvedApp
                )
                throw e
            }
        } else {
            val clientPort = client.port
            val resolvedApp = runCatching { sourceAppResolver(clientPort) }.getOrDefault("")
            handleHttpConversation(
                clientIn = clientIn,
                clientOut = clientOut,
                isHttps = false,
                defaultHost = "",
                defaultPort = 80,
                config = config,
                preReadFirstLine = firstLine,
                isLoopbackClient = client.inetAddress?.isLoopbackAddress == true,
                sourceApp = resolvedApp
            )
        }
    }

    private suspend fun handleHttpConversation(
        clientIn: BufferedInputStream,
        clientOut: OutputStream,
        isHttps: Boolean,
        defaultHost: String,
        defaultPort: Int,
        config: ProxyConfig,
        preReadFirstLine: String?,
        isLoopbackClient: Boolean = false,
        sourceApp: String = ""
    ) {
        var first = preReadFirstLine
        while (true) {
            val reqLine = first ?: readLineAscii(clientIn) ?: break
            first = null
            if (reqLine.isBlank()) continue
            val parts = reqLine.split(" ")
            if (parts.size < 3) break
            var method = parts[0].uppercase()
            val rawTarget = parts[1]
            val version = parts[2]

            val reqHeaders = readHeaders(clientIn)
            val hostHeader = reqHeaders.firstOrNull { it.first.equals("Host", true) }?.second ?: defaultHost
            val parsedUri = try { URI(rawTarget) } catch (_: Exception) { null }
            var scheme = if (isHttps) "https" else (parsedUri?.scheme ?: "http")
            var host = (parsedUri?.host ?: hostHeader.substringBefore(':')).ifBlank { defaultHost }
            var port = when {
                (parsedUri?.port ?: -1) > 0 -> parsedUri!!.port
                hostHeader.contains(':') -> hostHeader.substringAfter(':').toIntOrNull() ?: defaultPort
                isHttps -> 443
                else -> 80
            }
            var path = if (rawTarget.startsWith("http://") || rawTarget.startsWith("https://")) {
                val p = parsedUri?.rawPath?.ifBlank { "/" } ?: "/"
                val q = parsedUri?.rawQuery
                if (!q.isNullOrEmpty()) "$p?$q" else p
            } else {
                rawTarget
            }
            var fullUrl = buildString {
                append("$scheme://$host")
                if (!((scheme == "http" && port == 80) || (scheme == "https" && port == 443))) {
                    append(":$port")
                }
                append(path)
            }
            var effectiveIsHttps = isHttps

            var reqBodyBytes = readBodyBytes(clientIn, reqHeaders)
            var reqHeadersText = reqHeaders.joinToString("\n") { "${it.first}: ${it.second}" }
            var reqBodyText = String(reqBodyBytes, StandardCharsets.UTF_8)

            // Loopback-only companion API for Quetta Browser Extension (never forwards externally)
            val cleanBridgePath = path.substringBefore('?')
            if (cleanBridgePath.startsWith("/__burpdroid/")) {
                handleBridgeRequest(
                    clientOut = clientOut,
                    method = method,
                    bridgePath = cleanBridgePath,
                    bodyText = reqBodyText,
                    config = config,
                    isLoopbackClient = isLoopbackClient
                )
                break
            }

            val reqContentType = reqHeaders.firstOrNull { it.first.equals("Content-Type", true) }?.second.orEmpty()
            val isWebSocketUpgrade = reqHeaders.any {
                it.first.equals("Upgrade", true) && it.second.contains("websocket", true)
            }

            val inScope = ScopeEngine.evaluate(fullUrl, repository.currentScopeModels()).isInScope

            // Apply Match & Replace (Request)
            val mrRules = repository.currentMatchReplaceModels()
            val mrReq = matchReplaceEngine.apply(mrRules, true, fullUrl, method, reqContentType, reqHeadersText, reqBodyText)
            if (mrReq.appliedEvents.isNotEmpty()) {
                if (mrReq.urlText.isNotBlank()) fullUrl = mrReq.urlText
                reqHeadersText = mrReq.headersText
                reqBodyText = mrReq.bodyText
                reqBodyBytes = reqBodyText.toByteArray(StandardCharsets.UTF_8)
            }

            // Apply in-process Plugin hooks (Request)
            val pluginReq = pluginManager.runRequestHooks(
                PluginMessageContext(fullUrl, method, HttpFormatters.parseHeadersMap(reqHeadersText), reqBodyText)
            )
            reqHeadersText = HttpFormatters.headersMapToText(pluginReq.headers)
            if (pluginReq.body != reqBodyText) {
                reqBodyText = pluginReq.body
                reqBodyBytes = reqBodyText.toByteArray(StandardCharsets.UTF_8)
            }

            // Intercept Pause (Request)
            var reqEditedByIntercept = false
            val reqCategory = ResourceClassifier.classify(fullUrl, path, reqContentType, reqHeadersText)
            val reqCapture = CaptureFilterEngine.classify(
                method = method,
                url = fullUrl,
                path = path,
                contentType = reqContentType,
                requestBody = reqBodyText,
                source = "PROXY",
                config = repository.captureFilterConfig.value
            )
            if (interceptManager.shouldIntercept(HttpDirection.REQUEST, fullUrl, method, reqContentType, inScope)) {
                val decision = interceptManager.pauseForReview(
                    InterceptedMessage(
                        direction = HttpDirection.REQUEST,
                        method = method,
                        url = fullUrl,
                        headersText = reqHeadersText,
                        bodyText = reqBodyText,
                        sourceApp = sourceApp.ifBlank { "Proxy" },
                        resourceCategory = reqCategory,
                        captureClass = reqCapture.captureClass,
                        captureReason = reqCapture.reason,
                        matchedExplicitRule = interceptManager.hasExplicitFilterMatch()
                    )
                )
                if (decision.action == InterceptAction.DROP) {
                    val droppedResp = "HTTP/1.1 502 Dropped by BurpDroid\r\nContent-Length: 18\r\nConnection: close\r\n\r\nDropped by user.\r\n"
                    clientOut.write(droppedResp.toByteArray(Charsets.US_ASCII))
                    clientOut.flush()
                    break
                }
                val newMethod = decision.editedMethod?.trim()?.uppercase()
                if (!newMethod.isNullOrEmpty() && newMethod != method) {
                    method = newMethod
                    reqEditedByIntercept = true
                }
                val newUrl = decision.editedUrl?.trim()
                if (!newUrl.isNullOrEmpty() && newUrl != fullUrl) {
                    val editedUri = try { URI(newUrl) } catch (_: Exception) { null }
                    if (editedUri != null && !editedUri.host.isNullOrBlank()) {
                        scheme = (editedUri.scheme ?: scheme).lowercase()
                        effectiveIsHttps = scheme == "https"
                        host = editedUri.host
                        port = if (editedUri.port > 0) editedUri.port else if (effectiveIsHttps) 443 else 80
                        val ep = editedUri.rawPath?.ifBlank { "/" } ?: "/"
                        val eq = editedUri.rawQuery
                        path = if (!eq.isNullOrEmpty()) "$ep?$eq" else ep
                        fullUrl = newUrl
                        reqEditedByIntercept = true
                    }
                }
                if (decision.editedHeadersText != reqHeadersText || decision.editedBodyText != reqBodyText) {
                    reqEditedByIntercept = true
                }
                reqHeadersText = decision.editedHeadersText
                reqBodyText = decision.editedBodyText
                reqBodyBytes = reqBodyText.toByteArray(StandardCharsets.UTF_8)
            }

            // Open upstream socket (direct or chained HTTP/SOCKS5 proxy)
            val startNs = System.nanoTime()
            val upstream = try {
                openUpstreamSocket(host, port, effectiveIsHttps, config)
            } catch (e: Exception) {
                val errBody = "BurpDroid Upstream Error: ${e.message}".toByteArray(StandardCharsets.UTF_8)
                val errResp = "HTTP/1.1 502 Bad Gateway\r\nContent-Type: text/plain\r\nContent-Length: ${errBody.size}\r\nConnection: close\r\n\r\n"
                clientOut.write(errResp.toByteArray(Charsets.US_ASCII))
                clientOut.write(errBody)
                clientOut.flush()
                break
            }

            upstream.use { upSock ->
                upSock.soTimeout = config.readTimeoutMs
                val upIn = BufferedInputStream(upSock.getInputStream())
                val upOut = upSock.getOutputStream()

                val forwardHeaders = HttpFormatters.parseHeadersText(reqHeadersText)
                    .filterNot { it.name.equals("Proxy-Connection", true) || it.name.equals("Proxy-Authorization", true) }
                    .toMutableList()
                val reqModified = reqEditedByIntercept || mrReq.appliedEvents.isNotEmpty() || pluginReq.body != String(reqBodyBytes, StandardCharsets.UTF_8)
                if (reqEditedByIntercept) {
                    val hostVal = if ((effectiveIsHttps && port == 443) || (!effectiveIsHttps && port == 80)) host else "$host:$port"
                    forwardHeaders.removeAll { it.name.equals("Host", true) }
                    forwardHeaders.add(0, com.example.common.ParsedHeader("Host", hostVal))
                }
                if (reqModified && reqBodyBytes.isNotEmpty()) {
                    forwardHeaders.removeAll { it.name.equals("Content-Length", true) || it.name.equals("Transfer-Encoding", true) }
                    forwardHeaders.add(com.example.common.ParsedHeader("Content-Length", reqBodyBytes.size.toString()))
                }
                if (!config.keepAlive) {
                    forwardHeaders.removeAll { it.name.equals("Connection", true) }
                    forwardHeaders.add(com.example.common.ParsedHeader("Connection", "close"))
                }

                val sendTarget = if (!effectiveIsHttps && config.upstreamType == UpstreamProxyType.HTTP) fullUrl else path
                val reqOutBuf = ByteArrayOutputStream()
                reqOutBuf.write("$method $sendTarget $version\r\n".toByteArray(Charsets.US_ASCII))
                forwardHeaders.forEach { h ->
                    reqOutBuf.write("${h.name}: ${h.value}\r\n".toByteArray(Charsets.US_ASCII))
                }
                reqOutBuf.write("\r\n".toByteArray(Charsets.US_ASCII))
                reqOutBuf.write(reqBodyBytes)
                upOut.write(reqOutBuf.toByteArray())
                upOut.flush()

                // Read response
                val statusLine = readLineAscii(upIn) ?: break
                val statusParts = statusLine.split(" ", limit = 3)
                val statusCode = statusParts.getOrNull(1)?.toIntOrNull() ?: 0
                val reason = statusParts.getOrNull(2).orEmpty()
                val respHeaders = readHeaders(upIn)
                val durationMs = (System.nanoTime() - startNs) / 1_000_000L

                // Handle WebSocket 101 tunnel with live frame logging
                if (isWebSocketUpgrade && statusCode == 101) {
                    val wsResp = StringBuilder("$statusLine\r\n")
                    respHeaders.forEach { wsResp.append("${it.first}: ${it.second}\r\n") }
                    wsResp.append("\r\n")
                    clientOut.write(wsResp.toString().toByteArray(Charsets.US_ASCII))
                    clientOut.flush()
                    relayWebSocket(fullUrl, clientIn, clientOut, upIn, upOut)
                    break
                }

                val isNoBody = statusCode in setOf(204, 304) || method == "HEAD"
                val rawRespBodyBytes = if (isNoBody) ByteArray(0) else readBodyBytes(upIn, respHeaders)
                val transferEncoding = respHeaders.firstOrNull { it.first.equals("Transfer-Encoding", true) }?.second.orEmpty()
                val contentEncoding = respHeaders.firstOrNull { it.first.equals("Content-Encoding", true) }?.second.orEmpty()
                val respContentType = respHeaders.firstOrNull { it.first.equals("Content-Type", true) }?.second.orEmpty()

                val dechunkedBytes = if (transferEncoding.contains("chunked", true)) {
                    HttpFormatters.decodeChunked(rawRespBodyBytes)
                } else rawRespBodyBytes
                val decodedBytes = decodeContentWithBrotli(dechunkedBytes, contentEncoding)

                var respHeadersText = respHeaders.joinToString("\n") { "${it.first}: ${it.second}" }
                var respBodyTextForLog = String(decodedBytes, StandardCharsets.UTF_8)

                // Match & Replace (Response)
                val mrResp = matchReplaceEngine.apply(mrRules, false, fullUrl, method, respContentType, respHeadersText, respBodyTextForLog)
                val pluginResp = pluginManager.runResponseHooks(
                    PluginMessageContext(fullUrl, method, HttpFormatters.parseHeadersMap(mrResp.headersText), mrResp.bodyText, statusCode)
                )
                var bodyModified = mrResp.appliedEvents.isNotEmpty() || pluginResp.body != respBodyTextForLog
                respHeadersText = HttpFormatters.headersMapToText(pluginResp.headers)
                respBodyTextForLog = pluginResp.body

                // Intercept Pause (Response)
                val finalCategory = ResourceClassifier.classify(fullUrl, path, respContentType, reqHeadersText)
                val finalCapture = CaptureFilterEngine.classify(
                    method = method,
                    url = fullUrl,
                    path = path.substringBefore('?'),
                    query = path.substringAfter('?', ""),
                    contentType = respContentType,
                    requestBody = reqBodyText,
                    source = "PROXY",
                    config = repository.captureFilterConfig.value
                )
                if (interceptManager.shouldIntercept(HttpDirection.RESPONSE, fullUrl, method, respContentType, inScope)) {
                    val decision = interceptManager.pauseForReview(
                        InterceptedMessage(
                            direction = HttpDirection.RESPONSE,
                            method = method,
                            url = fullUrl,
                            statusCode = statusCode,
                            reasonPhrase = reason,
                            headersText = respHeadersText,
                            bodyText = respBodyTextForLog,
                            sourceApp = sourceApp.ifBlank { "Proxy" },
                            resourceCategory = finalCategory,
                            captureClass = finalCapture.captureClass,
                            captureReason = finalCapture.reason,
                            matchedExplicitRule = interceptManager.hasExplicitFilterMatch()
                        )
                    )
                    if (decision.action == InterceptAction.DROP) break
                    if (decision.editedBodyText != respBodyTextForLog || decision.editedHeadersText != respHeadersText) {
                        bodyModified = true
                        respHeadersText = decision.editedHeadersText
                        respBodyTextForLog = decision.editedBodyText
                    }
                }

                // Forward response preserving original wire bytes unless edited
                if (!bodyModified) {
                    val outBuf = ByteArrayOutputStream()
                    outBuf.write("$statusLine\r\n".toByteArray(Charsets.US_ASCII))
                    respHeaders.forEach { outBuf.write("${it.first}: ${it.second}\r\n".toByteArray(Charsets.US_ASCII)) }
                    outBuf.write("\r\n".toByteArray(Charsets.US_ASCII))
                    outBuf.write(rawRespBodyBytes)
                    clientOut.write(outBuf.toByteArray())
                } else {
                    val modBytes = respBodyTextForLog.toByteArray(StandardCharsets.UTF_8)
                    val outHeaders = HttpFormatters.parseHeadersText(respHeadersText)
                        .filterNot {
                            it.name.equals("Content-Length", true) ||
                                it.name.equals("Transfer-Encoding", true) ||
                                it.name.equals("Content-Encoding", true)
                        }
                    val outBuf = ByteArrayOutputStream()
                    outBuf.write("$statusLine\r\n".toByteArray(Charsets.US_ASCII))
                    outHeaders.forEach { outBuf.write("${it.name}: ${it.value}\r\n".toByteArray(Charsets.US_ASCII)) }
                    outBuf.write("Content-Length: ${modBytes.size}\r\n\r\n".toByteArray(Charsets.US_ASCII))
                    outBuf.write(modBytes)
                    clientOut.write(outBuf.toByteArray())
                }
                clientOut.flush()

                // Persist to unified Room History + Passive Analysis
                val finalMime = ResourceClassifier.shortMime(respContentType)
                val finalSourceApp = sourceApp.ifBlank { "Proxy" }
                val finalInScope = ScopeEngine.evaluate(fullUrl, repository.currentScopeModels()).isInScope
                val entity = HttpHistoryEntity(
                    method = method,
                    scheme = scheme,
                    host = host,
                    port = port,
                    path = path.substringBefore('?'),
                    query = path.substringAfter('?', ""),
                    url = fullUrl,
                    isHttps = effectiveIsHttps,
                    requestHeaders = reqHeadersText,
                    requestBody = reqBodyText.take(64_000),
                    statusCode = statusCode,
                    reasonPhrase = reason,
                    responseHeaders = respHeadersText,
                    responseBody = respBodyTextForLog.take(128_000),
                    contentType = respContentType,
                    contentLength = decodedBytes.size,
                    durationMs = durationMs,
                    inScope = finalInScope,
                    source = "PROXY",
                    resourceCategory = finalCategory.name,
                    mimeType = finalMime,
                    sourceApp = finalSourceApp,
                    captureClass = finalCapture.captureClass.name,
                    captureReason = finalCapture.reason
                )
                repository.recordHistorySignature(method, fullUrl, statusCode)
                val histId = repository.addHistory(entity)
                diagnosticsBus?.recordCapturedRequest(finalSourceApp)
                if (repository.autoAnalyze.value) {
                    val findings = PassiveAnalyzer.analyze(entity.copy(id = histId))
                    repository.replaceFindingsForHistory(histId, findings)
                }

                val connHdr = reqHeaders.firstOrNull { it.first.equals("Connection", true) }?.second.orEmpty()
                if (!config.keepAlive || connHdr.equals("close", true)) break
            }
        }
    }

    private suspend fun handleBridgeRequest(
        clientOut: OutputStream,
        method: String,
        bridgePath: String,
        bodyText: String,
        config: ProxyConfig,
        isLoopbackClient: Boolean
    ) {
        if (!isLoopbackClient) {
            writeBridgeJsonResponse(clientOut, 403, "Forbidden", """{"error":"Loopback access only"}""")
            return
        }
        if (method == "OPTIONS") {
            val resp = buildString {
                append("HTTP/1.1 204 No Content\r\n")
                append("Access-Control-Allow-Origin: *\r\n")
                append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
                append("Access-Control-Allow-Headers: Content-Type\r\n")
                append("Content-Length: 0\r\n")
                append("Connection: close\r\n\r\n")
            }
            clientOut.write(resp.toByteArray(StandardCharsets.US_ASCII))
            clientOut.flush()
            return
        }

        when {
            method == "GET" && bridgePath == "/__burpdroid/status" -> {
                val payload = buildJsonObject {
                    put("ok", true)
                    put("running", _isRunning.value)
                    put("interceptEnabled", interceptManager.isEnabled.value)
                    put("extensionIngestCount", _extensionIngestCount.value)
                    put("host", config.bindHost)
                    put("port", config.port)
                }.toString()
                writeBridgeJsonResponse(clientOut, 200, "OK", payload)
            }

            method == "POST" && bridgePath == "/__burpdroid/intercept/toggle" -> {
                val nextEnabled = try {
                    val obj = bridgeJson.parseToJsonElement(bodyText.ifBlank { "{}" }).jsonObject
                    obj["enabled"]?.jsonPrimitive?.booleanOrNull ?: !interceptManager.isEnabled.value
                } catch (_: Exception) {
                    !interceptManager.isEnabled.value
                }
                interceptManager.setEnabled(nextEnabled)
                repository.logAudit("INFO", "EXT", "Quetta extension set intercept=${if (nextEnabled) "ON" else "OFF"}")
                val payload = buildJsonObject {
                    put("ok", true)
                    put("interceptEnabled", interceptManager.isEnabled.value)
                }.toString()
                writeBridgeJsonResponse(clientOut, 200, "OK", payload)
            }

            method == "POST" && bridgePath == "/__burpdroid/ingest" -> {
                try {
                    val obj = bridgeJson.parseToJsonElement(bodyText).jsonObject
                    val rawUrl = obj["url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    if (rawUrl.isEmpty() || (!rawUrl.startsWith("http://") && !rawUrl.startsWith("https://"))) {
                        writeBridgeJsonResponse(clientOut, 400, "Bad Request", """{"error":"Valid http/https url required"}""")
                        return
                    }
                    val parsed = try { URI(rawUrl) } catch (_: Exception) { null }
                    val scheme = parsed?.scheme?.lowercase() ?: if (rawUrl.startsWith("https://")) "https" else "http"
                    val host = parsed?.host ?: ScopeEngine.extractHost(rawUrl)
                    val port = if ((parsed?.port ?: -1) > 0) parsed!!.port else if (scheme == "https") 443 else 80
                    val path = parsed?.rawPath?.ifBlank { "/" } ?: "/"
                    val query = parsed?.rawQuery.orEmpty()
                    val reqMethod = (obj["method"]?.jsonPrimitive?.contentOrNull ?: "GET").uppercase().take(16)
                    val reqHeaders = obj["requestHeaders"]?.jsonPrimitive?.contentOrNull.orEmpty().take(32_000)
                    val reqBody = obj["requestBody"]?.jsonPrimitive?.contentOrNull.orEmpty().take(64_000)
                    val statusCode = obj["statusCode"]?.jsonPrimitive?.intOrNull ?: 0
                    val reason = obj["reasonPhrase"]?.jsonPrimitive?.contentOrNull.orEmpty().take(120)
                    val respHeaders = obj["responseHeaders"]?.jsonPrimitive?.contentOrNull.orEmpty().take(32_000)
                    val respBody = obj["responseBody"]?.jsonPrimitive?.contentOrNull.orEmpty().take(128_000)
                    val contentType = obj["contentType"]?.jsonPrimitive?.contentOrNull.orEmpty().take(160)
                    val durationMs = (obj["durationMs"]?.jsonPrimitive?.longOrNull ?: 0L).coerceAtLeast(0L)
                    val source = (obj["source"]?.jsonPrimitive?.contentOrNull ?: "QUETTA_EXT").take(24)

                    val inScope = ScopeEngine.evaluate(rawUrl, repository.currentScopeModels()).isInScope
                    val extCategory = ResourceClassifier.classify(rawUrl, path, contentType, reqHeaders)
                    val extMime = ResourceClassifier.shortMime(contentType)
                    val extCapture = CaptureFilterEngine.classify(
                        method = reqMethod,
                        url = rawUrl,
                        path = path,
                        query = query,
                        contentType = contentType,
                        requestBody = reqBody,
                        source = source,
                        config = repository.captureFilterConfig.value
                    )
                    val entity = HttpHistoryEntity(
                        method = reqMethod,
                        scheme = scheme,
                        host = host,
                        port = port,
                        path = path,
                        query = query,
                        url = rawUrl,
                        isHttps = scheme == "https",
                        requestHeaders = reqHeaders,
                        requestBody = reqBody,
                        statusCode = statusCode,
                        reasonPhrase = reason,
                        responseHeaders = respHeaders,
                        responseBody = respBody,
                        contentType = contentType,
                        contentLength = respBody.toByteArray(StandardCharsets.UTF_8).size,
                        durationMs = durationMs,
                        inScope = inScope,
                        source = source,
                        resourceCategory = extCategory.name,
                        mimeType = extMime,
                        sourceApp = if (source == "QUETTA_EXT") "Quetta Ext" else source,
                        captureClass = extCapture.captureClass.name,
                        captureReason = extCapture.reason
                    )
                    val histId = repository.addHistoryIfNotDuplicate(entity)
                    if (histId > 0) diagnosticsBus?.recordCapturedRequest(entity.sourceApp)
                    if (histId > 0 && repository.autoAnalyze.value) {
                        val findings = PassiveAnalyzer.analyze(entity.copy(id = histId))
                        repository.replaceFindingsForHistory(histId, findings)
                    }
                    if (histId > 0) {
                        _extensionIngestCount.value = _extensionIngestCount.value + 1
                    }
                    val respJson = buildJsonObject {
                        put("ok", true)
                        put("historyId", histId)
                        put("deduplicated", histId < 0)
                        put("inScope", inScope)
                        put("extensionIngestCount", _extensionIngestCount.value)
                    }.toString()
                    writeBridgeJsonResponse(clientOut, 200, "OK", respJson)
                } catch (e: Exception) {
                    val err = buildJsonObject {
                        put("ok", false)
                        put("error", e.message ?: "Invalid ingest payload")
                    }.toString()
                    writeBridgeJsonResponse(clientOut, 400, "Bad Request", err)
                }
            }

            else -> {
                writeBridgeJsonResponse(clientOut, 404, "Not Found", """{"error":"Unknown bridge endpoint"}""")
            }
        }
    }

    private fun writeBridgeJsonResponse(clientOut: OutputStream, status: Int, reason: String, jsonBody: String) {
        val bytes = jsonBody.toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $status $reason\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Content-Type\r\n")
            append("Cache-Control: no-store\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Connection: close\r\n\r\n")
        }
        clientOut.write(headers.toByteArray(StandardCharsets.US_ASCII))
        clientOut.write(bytes)
        clientOut.flush()
    }

    private fun decodeContentWithBrotli(bytes: ByteArray, contentEncoding: String): ByteArray {
        return try {
            when {
                contentEncoding.contains("br", ignoreCase = true) -> {
                    BrotliInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
                }
                else -> HttpFormatters.decodeBodyBytes(bytes, contentEncoding)
            }
        } catch (_: Exception) {
            bytes
        }
    }

    private fun openUpstreamSocket(host: String, port: Int, isHttps: Boolean, config: ProxyConfig): Socket {
        val rawSocket = when {
            config.upstreamType == UpstreamProxyType.SOCKS5 && config.upstreamHost.isNotBlank() -> {
                val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress(config.upstreamHost, config.upstreamPort))
                Socket(proxy).apply { connect(InetSocketAddress(host, port), config.connectTimeoutMs) }
            }
            config.upstreamType == UpstreamProxyType.HTTP && config.upstreamHost.isNotBlank() -> {
                val s = Socket()
                s.connect(InetSocketAddress(config.upstreamHost, config.upstreamPort), config.connectTimeoutMs)
                if (isHttps) {
                    val authLine = if (config.upstreamUser.isNotBlank()) {
                        val b64 = Base64.getEncoder().encodeToString("${config.upstreamUser}:${config.upstreamPass}".toByteArray())
                        "Proxy-Authorization: Basic $b64\r\n"
                    } else ""
                    s.getOutputStream().write("CONNECT $host:$port HTTP/1.1\r\nHost: $host:$port\r\n$authLine\r\n".toByteArray(Charsets.US_ASCII))
                    s.getOutputStream().flush()
                    val status = readLineAscii(BufferedInputStream(s.getInputStream())).orEmpty()
                    if (!status.contains("200")) throw IllegalStateException("Upstream proxy refused CONNECT: $status")
                }
                s
            }
            else -> Socket().apply { connect(InetSocketAddress(host, port), config.connectTimeoutMs) }
        }
        return if (isHttps) {
            val ssl = trustAllSslFactory.createSocket(rawSocket, host, port, true) as SSLSocket
            ssl.startHandshake()
            ssl
        } else rawSocket
    }

    private fun relayWebSocket(
        url: String,
        clientIn: InputStream,
        clientOut: OutputStream,
        upIn: InputStream,
        upOut: OutputStream
    ) {
        val t1 = Thread { pipeWs(url, "CLIENT→SERVER", clientIn, upOut) }
        val t2 = Thread { pipeWs(url, "SERVER→CLIENT", upIn, clientOut) }
        t1.start(); t2.start()
        t1.join(); t2.join()
    }

    private fun pipeWs(url: String, direction: String, input: InputStream, output: OutputStream) {
        try {
            val buf = ByteArray(8192)
            while (true) {
                val b0 = input.read()
                if (b0 == -1) break
                val b1 = input.read()
                if (b1 == -1) break
                val opcode = b0 and 0x0F
                val masked = (b1 and 0x80) != 0
                var len = b1 and 0x7F
                val headerBytes = ByteArrayOutputStream()
                headerBytes.write(b0)
                headerBytes.write(b1)
                if (len == 126) {
                    val hi = input.read(); val lo = input.read()
                    headerBytes.write(hi); headerBytes.write(lo)
                    len = (hi shl 8) or lo
                } else if (len == 127) {
                    val ext = ByteArray(8)
                    input.read(ext)
                    headerBytes.write(ext)
                    len = ext.last().toInt() and 0xFF
                }
                val mask = if (masked) ByteArray(4).also { input.read(it); headerBytes.write(it) } else null
                val payload = ByteArray(len.coerceAtMost(65_536))
                var readTotal = 0
                while (readTotal < payload.size) {
                    val r = input.read(payload, readTotal, payload.size - readTotal)
                    if (r == -1) break
                    readTotal += r
                }
                output.write(headerBytes.toByteArray())
                output.write(payload, 0, readTotal)
                output.flush()

                val unmasked = if (mask != null) {
                    ByteArray(readTotal) { i -> (payload[i].toInt() xor mask[i % 4].toInt()).toByte() }
                } else payload.copyOf(readTotal)
                val opName = when (opcode) {
                    0x0 -> "CONT"
                    0x1 -> "TEXT"
                    0x2 -> "BIN"
                    0x8 -> "CLOSE"
                    0x9 -> "PING"
                    0xA -> "PONG"
                    else -> "OP_$opcode"
                }
                val preview = if (opcode == 0x1) String(unmasked, StandardCharsets.UTF_8).take(240)
                else unmasked.take(24).joinToString(" ") { "%02X".format(it) }
                _wsFrames.value = (listOf(
                    WsFrameRecord(
                        url = url,
                        direction = direction,
                        opcode = opcode,
                        opcodeName = opName,
                        payloadPreview = preview,
                        lengthBytes = readTotal
                    )
                ) + _wsFrames.value).take(200)
                if (opcode == 0x8) break
            }
        } catch (_: Exception) {
            // ignore closed socket
        }
    }

    private fun readLineAscii(input: BufferedInputStream): String? {
        val out = ByteArrayOutputStream()
        var sawAny = false
        while (true) {
            val b = input.read()
            if (b == -1) return if (sawAny) out.toString("US-ASCII") else null
            sawAny = true
            if (b == '\n'.code) break
            if (b != '\r'.code) out.write(b)
        }
        return out.toString("US-ASCII")
    }

    private fun readHeaders(input: BufferedInputStream): List<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        while (true) {
            val line = readLineAscii(input) ?: break
            if (line.isEmpty()) break
            val idx = line.indexOf(':')
            if (idx > 0) list.add(line.substring(0, idx).trim() to line.substring(idx + 1).trim())
        }
        return list
    }

    private fun readBodyBytes(input: BufferedInputStream, headers: List<Pair<String, String>>): ByteArray {
        val te = headers.firstOrNull { it.first.equals("Transfer-Encoding", true) }?.second.orEmpty()
        if (te.contains("chunked", ignoreCase = true)) {
            val raw = ByteArrayOutputStream()
            while (true) {
                val sizeLine = readLineAscii(input) ?: break
                raw.write("$sizeLine\r\n".toByteArray(Charsets.US_ASCII))
                val size = sizeLine.substringBefore(';').trim().toIntOrNull(16) ?: break
                if (size == 0) {
                    val tail = readLineAscii(input).orEmpty()
                    raw.write("$tail\r\n".toByteArray(Charsets.US_ASCII))
                    break
                }
                val chunk = ByteArray(size)
                var read = 0
                while (read < size) {
                    val n = input.read(chunk, read, size - read)
                    if (n == -1) break
                    read += n
                }
                raw.write(chunk, 0, read)
                readLineAscii(input) // CRLF
                raw.write("\r\n".toByteArray(Charsets.US_ASCII))
            }
            return raw.toByteArray()
        }
        val cl = headers.firstOrNull { it.first.equals("Content-Length", true) }?.second?.toIntOrNull() ?: 0
        if (cl <= 0) return ByteArray(0)
        val out = ByteArray(cl.coerceAtMost(2_000_000))
        var total = 0
        while (total < out.size) {
            val n = input.read(out, total, out.size - total)
            if (n == -1) break
            total += n
        }
        return out.copyOf(total)
    }

    companion object {
        /**
         * Configures server-side ALPN on [sslSocket] for client->proxy TLS termination.
         * When [forceHttp11] is true (default), advertises only `["http/1.1"]` so HTTP/2-capable
         * clients fall back cleanly to HTTP/1.1 for reliable interception.
         * Upstream proxy->server requests continue using OkHttp HTTP/2 negotiation.
         */
        fun configureServerAlpn(sslSocket: SSLSocket, forceHttp11: Boolean = true) {
            val protos = if (forceHttp11) arrayOf("http/1.1") else arrayOf("h2", "http/1.1")
            val params = sslSocket.sslParameters
            params.applicationProtocols = protos
            sslSocket.sslParameters = params
            // Conscrypt compatibility (Android API 24-28 and Robolectric Conscrypt provider)
            try {
                val setter = sslSocket.javaClass.getMethod("setApplicationProtocols", Array<String>::class.java)
                setter.invoke(sslSocket, protos)
            } catch (_: Exception) {
                // Standard JSSE socket handles SSLParameters.applicationProtocols directly.
            }
        }

        fun advertisedAlpnProtocols(sslSocket: SSLSocket): List<String> {
            val fromParams = sslSocket.sslParameters.applicationProtocols?.toList().orEmpty()
            if (fromParams.isNotEmpty()) return fromParams
            return try {
                val getter = sslSocket.javaClass.getMethod("getApplicationProtocols")
                @Suppress("UNCHECKED_CAST")
                (getter.invoke(sslSocket) as? Array<String>)?.toList().orEmpty()
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
