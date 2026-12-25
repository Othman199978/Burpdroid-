package com.example.engine

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

data class CollaboratorToken(
    val token: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class CollaboratorInteraction(
    val id: String = UUID.randomUUID().toString(),
    val token: String,
    val isKnownToken: Boolean,
    val path: String,
    val method: String,
    val headers: Map<String, String>,
    val body: String,
    val sourceIp: String,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Local out-of-band (OOB) HTTP callback listener.
 *
 * Binds to `127.0.0.1:<port>` (or `0.0.0.0:<port>` when LAN listening is enabled)
 * and captures requests sent to `/c/<token>/...`. Requests to unknown paths are
 * logged separately with `isKnownToken = false`.
 *
 * Note: For targets outside this device/LAN, expose this port using your own
 * authorized tunnel (e.g. reverse SSH / VPN lab network). No public cloud tunnel
 * is bundled.
 */
class LocalCollaboratorServer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lifecycleLock = Any()
    private val runningFlag = AtomicBoolean(false)
    @Volatile
    private var serverSocket: ServerSocket? = null
    @Volatile
    private var acceptJob: Job? = null

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _boundPort = MutableStateFlow(0)
    val boundPort: StateFlow<Int> = _boundPort.asStateFlow()

    private val _bindHost = MutableStateFlow("127.0.0.1")
    val bindHost: StateFlow<String> = _bindHost.asStateFlow()

    private val _lanIp = MutableStateFlow<String?>(null)
    val lanIp: StateFlow<String?> = _lanIp.asStateFlow()

    private val _tokens = MutableStateFlow<List<CollaboratorToken>>(emptyList())
    val tokens: StateFlow<List<CollaboratorToken>> = _tokens.asStateFlow()

    private val _interactions = MutableStateFlow<List<CollaboratorInteraction>>(emptyList())
    val interactions: StateFlow<List<CollaboratorInteraction>> = _interactions.asStateFlow()

    private val _unknownPathLogs = MutableStateFlow<List<CollaboratorInteraction>>(emptyList())
    val unknownPathLogs: StateFlow<List<CollaboratorInteraction>> = _unknownPathLogs.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun generateToken(customToken: String? = null): CollaboratorToken {
        val value = customToken?.trim()?.takeIf { it.isNotBlank() }
            ?: UUID.randomUUID().toString().replace("-", "").take(16)
        val entry = CollaboratorToken(token = value)
        synchronized(_tokens) {
            if (_tokens.value.none { it.token == value }) {
                _tokens.value = listOf(entry) + _tokens.value
            }
        }
        return entry
    }

    fun callbackUrlFor(token: String, useLanIp: Boolean = false): String {
        val port = _boundPort.value
        val host = if (useLanIp && !_lanIp.value.isNullOrBlank()) _lanIp.value!! else "127.0.0.1"
        return "http://$host:$port/c/$token/"
    }

    fun start(port: Int = 0, listenOnLan: Boolean = false): Boolean {
        var createdSocket: ServerSocket? = null
        synchronized(lifecycleLock) {
            if (runningFlag.get()) return true
            _lastError.value = null
            val host = if (listenOnLan) "0.0.0.0" else "127.0.0.1"
            return try {
                val socket = ServerSocket()
                createdSocket = socket
                socket.reuseAddress = true
                socket.bind(InetSocketAddress(InetAddress.getByName(host), port), 50)
                serverSocket = socket
                _boundPort.value = socket.localPort
                _bindHost.value = host
                _lanIp.value = detectLanIpv4()
                runningFlag.set(true)
                _isRunning.value = true

                acceptJob = scope.launch {
                    acceptLoop(socket)
                }
                true
            } catch (e: Exception) {
                _lastError.value = "${e.javaClass.simpleName}: ${e.message}"
                runningFlag.set(false)
                _isRunning.value = false
                serverSocket = null
                acceptJob = null
                _boundPort.value = 0
                try {
                    createdSocket?.close()
                } catch (_: Exception) {
                    // ignore close error
                }
                false
            }
        }
    }

    fun stop() {
        val socketToClose: ServerSocket?
        val jobToAwait: Job?
        synchronized(lifecycleLock) {
            runningFlag.set(false)
            _isRunning.value = false
            socketToClose = serverSocket
            serverSocket = null
            jobToAwait = acceptJob
            acceptJob = null
            _boundPort.value = 0
        }
        try {
            socketToClose?.close()
        } catch (_: Exception) {
            // ignore close error
        }
        if (jobToAwait != null) {
            jobToAwait.cancel()
            try {
                runBlocking {
                    withTimeoutOrNull(STOP_TIMEOUT_MS) {
                        jobToAwait.join()
                    }
                }
            } catch (_: Exception) {
                // ignore interrupted shutdown wait
            }
        }
    }

    fun clearLogs() {
        _interactions.value = emptyList()
        _unknownPathLogs.value = emptyList()
    }

    fun interactionsForToken(token: String): List<CollaboratorInteraction> =
        _interactions.value.filter { it.token == token }

    fun exportJson(): String {
        val json = Json { prettyPrint = true }
        val arr = buildJsonArray {
            (_interactions.value + _unknownPathLogs.value).sortedByDescending { it.timestamp }.forEach { item ->
                add(buildJsonObject {
                    put("id", item.id)
                    put("token", item.token)
                    put("isKnownToken", item.isKnownToken)
                    put("path", item.path)
                    put("method", item.method)
                    put("sourceIp", item.sourceIp)
                    put("timestamp", item.timestamp)
                    put("body", item.body)
                    put("headers", buildJsonObject {
                        item.headers.forEach { (k, v) -> put(k, v) }
                    })
                })
            }
        }
        return json.encodeToString(JsonArray.serializer(), arr)
    }

    private fun acceptLoop(server: ServerSocket) {
        try {
            while (runningFlag.get() && !server.isClosed) {
                val client = try {
                    server.accept()
                } catch (_: Exception) {
                    break
                }
                scope.launch {
                    handleClient(client)
                }
            }
        } finally {
            try {
                server.close()
            } catch (_: Exception) {
                // ignore close error
            }
        }
    }

    private fun handleClient(client: Socket) {
        try {
            client.soTimeout = 5_000
            val sourceIp = client.inetAddress?.hostAddress ?: "unknown"
            val input = BufferedInputStream(client.getInputStream())
            val req = readHttpRequest(input) ?: return

            val pathOnly = req.path.substringBefore('?')
            val tokenMatch = CALLBACK_REGEX.find(pathOnly)
            val extractedToken = tokenMatch?.groupValues?.getOrNull(1).orEmpty()
            val isCallbackRoute = tokenMatch != null && extractedToken.isNotBlank()
            val isKnownToken = isCallbackRoute && (
                _tokens.value.isEmpty() || _tokens.value.any { it.token == extractedToken }
            )

            val record = CollaboratorInteraction(
                token = if (isCallbackRoute) extractedToken else "",
                isKnownToken = isKnownToken,
                path = req.path,
                method = req.method,
                headers = req.headers,
                body = req.body,
                sourceIp = sourceIp
            )

            if (isCallbackRoute) {
                synchronized(_interactions) {
                    _interactions.value = (listOf(record) + _interactions.value).take(500)
                }
            } else {
                synchronized(_unknownPathLogs) {
                    _unknownPathLogs.value = (listOf(record) + _unknownPathLogs.value).take(200)
                }
            }

            val responseBody = if (isCallbackRoute) "OK\n" else "NOT FOUND\n"
            val statusLine = if (isCallbackRoute) "HTTP/1.1 200 OK" else "HTTP/1.1 404 Not Found"
            val respBytes = responseBody.toByteArray(Charsets.UTF_8)
            val respHeaders = "$statusLine\r\n" +
                "Content-Type: text/plain; charset=utf-8\r\n" +
                "Content-Length: ${respBytes.size}\r\n" +
                "Connection: close\r\n\r\n"
            val out = client.getOutputStream()
            out.write(respHeaders.toByteArray(Charsets.US_ASCII))
            out.write(respBytes)
            out.flush()
        } catch (_: Exception) {
            // malformed or dropped connection
        } finally {
            try { client.close() } catch (_: Exception) {}
        }
    }

    private data class ParsedCallbackRequest(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
        val body: String
    )

    private fun readHttpRequest(input: BufferedInputStream): ParsedCallbackRequest? {
        val headerBytes = ByteArrayOutputStream()
        var state = 0
        while (headerBytes.size() < MAX_HEADER_BYTES) {
            val b = input.read()
            if (b == -1) return null
            headerBytes.write(b)
            state = when (state) {
                0 -> if (b == '\r'.code) 1 else 0
                1 -> if (b == '\n'.code) 2 else if (b == '\r'.code) 1 else 0
                2 -> if (b == '\r'.code) 3 else 0
                3 -> if (b == '\n'.code) break else if (b == '\r'.code) 1 else 0
                else -> 0
            }
        }
        val rawHeaders = headerBytes.toString(Charsets.US_ASCII.name())
        val lines = rawHeaders.split("\r\n").filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        val startParts = lines.first().split(' ')
        val method = startParts.getOrNull(0)?.uppercase() ?: "GET"
        val path = startParts.getOrNull(1) ?: "/"

        val headers = linkedMapOf<String, String>()
        var contentLength = 0
        lines.drop(1).forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0) {
                val name = line.substring(0, idx).trim()
                val value = line.substring(idx + 1).trim()
                headers[name] = value
                if (name.equals("Content-Length", ignoreCase = true)) {
                    contentLength = value.toIntOrNull()?.coerceIn(0, MAX_BODY_BYTES) ?: 0
                }
            }
        }

        val bodyBytes = if (contentLength > 0) {
            val buf = ByteArray(contentLength)
            var total = 0
            while (total < contentLength) {
                val read = input.read(buf, total, contentLength - total)
                if (read <= 0) break
                total += read
            }
            buf.copyOf(total)
        } else ByteArray(0)

        return ParsedCallbackRequest(
            method = method,
            path = path,
            headers = headers,
            body = String(bodyBytes, Charsets.UTF_8)
        )
    }

    companion object {
        private val CALLBACK_REGEX = Regex("^/c/([A-Za-z0-9._-]{1,128})(?:/.*)?$")
        private const val MAX_HEADER_BYTES = 16 * 1024
        private const val MAX_BODY_BYTES = 64 * 1024
        private const val STOP_TIMEOUT_MS = 2_000L

        fun detectLanIpv4(): String? {
            return try {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
                for (iface in interfaces) {
                    if (!iface.isUp || iface.isLoopback) continue
                    for (addr in iface.inetAddresses) {
                        if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                            return addr.hostAddress
                        }
                    }
                }
                null
            } catch (_: Exception) {
                null
            }
        }
    }
}
