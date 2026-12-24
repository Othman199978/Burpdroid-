package com.example.engine

import com.example.common.IntruderMode
import com.example.common.IntruderResultRow
import com.example.common.ScopeEngine
import com.example.data.BurpDroidRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Wordlist Replay Tool (Intruder).
 * Substitutes §placeholder§ markers using user-provided payload lists across 4 attack modes.
 * STRICT SCOPE CHECK: Refuses to start if target URL is out of scope.
 */
class IntruderEngine(
    private val replayEngine: HttpReplayEngine,
    private val repository: BurpDroidRepository
) {
    private val scope = CoroutineScope(Dispatchers.IO)
    private var activeJob: Job? = null

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    private val _totalRequests = MutableStateFlow(0)
    val totalRequests: StateFlow<Int> = _totalRequests.asStateFlow()

    private val _results = MutableStateFlow<List<IntruderResultRow>>(emptyList())
    val results: StateFlow<List<IntruderResultRow>> = _results.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _scopeBlocked = MutableStateFlow(false)
    val scopeBlocked: StateFlow<Boolean> = _scopeBlocked.asStateFlow()

    fun findMarkerRanges(template: String): List<IntRange> {
        val regex = Regex("§([^§]*)§")
        return regex.findAll(template).map { it.range }.toList()
    }

    /**
     * Pure JVM-testable payload combination builder.
     */
    fun buildCombinations(
        mode: IntruderMode,
        markerCount: Int,
        payloadLists: List<List<String>>
    ): List<List<String>> {
        if (markerCount <= 0) return emptyList()
        val nonEmpty = payloadLists.map { list -> list.filter { it.isNotEmpty() } }
        val firstList = nonEmpty.firstOrNull().orEmpty()
        if (firstList.isEmpty()) return emptyList()

        return when (mode) {
            IntruderMode.SINGLE_POSITION -> {
                val out = mutableListOf<List<String>>()
                for (pos in 0 until markerCount) {
                    for (p in firstList) {
                        val row = MutableList(markerCount) { "" }
                        row[pos] = p
                        out.add(row)
                    }
                }
                out
            }
            IntruderMode.SAME_ALL -> {
                firstList.map { p -> List(markerCount) { p } }
            }
            IntruderMode.PARALLEL_LISTS -> {
                val lists = (0 until markerCount).map { idx -> nonEmpty.getOrNull(idx).orEmpty().ifEmpty { firstList } }
                val minSize = lists.minOfOrNull { it.size } ?: 0
                (0 until minSize).map { i -> lists.map { it[i] } }
            }
            IntruderMode.CARTESIAN -> {
                val lists = (0 until markerCount).map { idx -> nonEmpty.getOrNull(idx).orEmpty().ifEmpty { firstList } }
                var acc: List<List<String>> = listOf(emptyList())
                for (lst in lists) {
                    val next = mutableListOf<List<String>>()
                    for (prefix in acc) {
                        for (item in lst) {
                            next.add(prefix + item)
                            if (next.size >= 500) break
                        }
                        if (next.size >= 500) break
                    }
                    acc = next
                }
                acc
            }
        }
    }

    fun applySubstitution(template: String, values: List<String>): String {
        val regex = Regex("§([^§]*)§")
        var idx = 0
        return regex.replace(template) { m ->
            val defaultVal = m.groupValues[1]
            val chosen = values.getOrNull(idx++)
            if (chosen.isNullOrEmpty()) defaultVal else chosen
        }
    }

    fun start(
        method: String,
        urlTemplate: String,
        headersTemplate: String,
        bodyTemplate: String,
        mode: IntruderMode,
        payloadLists: List<List<String>>,
        concurrency: Int,
        rateLimitDelayMs: Long
    ) {
        stop()
        _scopeBlocked.value = false
        _statusMessage.value = null
        _results.value = emptyList()
        _progress.value = 0f

        activeJob = scope.launch {
            val checkUrl = urlTemplate.replace(Regex("§([^§]*)§"), "$1").trim()
            val eval = ScopeEngine.evaluate(checkUrl, repository.currentScopeModels())
            if (!eval.isInScope) {
                repository.logAudit(
                    level = "BLOCKED",
                    category = "SCOPE",
                    message = "[INTRUDER] Refused out-of-scope wordlist replay: ${eval.reason}",
                    url = checkUrl
                )
                _scopeBlocked.value = true
                _statusMessage.value = "OUT OF SCOPE — ${eval.reason}"
                return@launch
            }

            val combined = "$urlTemplate\n---H---\n$headersTemplate\n---B---\n$bodyTemplate"
            val markers = findMarkerRanges(combined).size
            if (markers == 0) {
                _statusMessage.value = "No §marker§ positions found in URL, headers, or body."
                return@launch
            }

            val combinations = buildCombinations(mode, markers, payloadLists)
            if (combinations.isEmpty()) {
                _statusMessage.value = "Please provide at least one payload line in your wordlist."
                return@launch
            }

            _isRunning.value = true
            _totalRequests.value = combinations.size
            _statusMessage.value = "Running ${combinations.size} requests (concurrency=$concurrency)..."

            val semaphore = Semaphore(concurrency.coerceIn(1, 10))
            val completed = AtomicInteger(0)
            val jobs = combinations.mapIndexed { index, payloads ->
                launch {
                    semaphore.withPermit {
                        if (rateLimitDelayMs > 0) delay(rateLimitDelayMs)
                        val substituted = applySubstitution(combined, payloads)
                        val partsH = substituted.split("\n---H---\n", limit = 2)
                        val u = partsH.getOrElse(0) { urlTemplate }.trim()
                        val rest = partsH.getOrElse(1) { "" }.split("\n---B---\n", limit = 2)
                        val h = rest.getOrElse(0) { "" }
                        val b = rest.getOrElse(1) { "" }

                        val res = replayEngine.send(
                            method = method,
                            rawUrl = u,
                            headersText = h,
                            bodyText = b,
                            source = "INTRUDER",
                            recordHistory = false
                        )
                        val row = IntruderResultRow(
                            index = index + 1,
                            payloads = payloads,
                            statusCode = res.statusCode,
                            lengthBytes = res.sizeBytes,
                            timeMs = res.durationMs,
                            url = u,
                            responsePreview = res.bodyText.take(240),
                            error = if (res.success) null else res.errorMessage
                        )
                        synchronized(_results) {
                            _results.value = (_results.value + row).sortedBy { it.index }
                        }
                        val done = completed.incrementAndGet()
                        _progress.value = done.toFloat() / combinations.size
                    }
                }
            }
            jobs.forEach { it.join() }
            _isRunning.value = false
            _statusMessage.value = "Completed ${completed.get()} / ${combinations.size} requests."
        }
    }

    fun stop() {
        activeJob?.cancel()
        activeJob = null
        _isRunning.value = false
    }

    fun exportCsv(): String {
        val sb = StringBuilder()
        sb.appendLine("index,payload,status,length_bytes,time_ms,url,error")
        _results.value.forEach { r ->
            val p = r.payloadDisplay.replace("\"", "\"\"")
            val err = (r.error ?: "").replace("\"", "\"\"")
            sb.appendLine("${r.index},\"$p\",${r.statusCode},${r.lengthBytes},${r.timeMs},\"${r.url}\",\"$err\"")
        }
        return sb.toString()
    }

    fun clearResults() {
        _results.value = emptyList()
        _progress.value = 0f
        _totalRequests.value = 0
        _statusMessage.value = null
    }
}
