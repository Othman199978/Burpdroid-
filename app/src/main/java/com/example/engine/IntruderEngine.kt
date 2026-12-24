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

import com.example.common.CodecMode
import com.example.common.DecoderEngine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.util.UUID

data class PayloadProcessingRule(
    val prefix: String = "",
    val suffix: String = "",
    val urlEncode: Boolean = false,
    val base64Encode: Boolean = false,
    val findText: String = "",
    val replaceText: String = ""
) {
    fun apply(input: String): String {
        var cur = input
        if (findText.isNotEmpty()) cur = cur.replace(findText, replaceText)
        if (prefix.isNotEmpty()) cur = "$prefix$cur"
        if (suffix.isNotEmpty()) cur = "$cur$suffix"
        if (urlEncode) cur = DecoderEngine.encode(cur, CodecMode.URL)
        if (base64Encode) cur = DecoderEngine.encode(cur, CodecMode.BASE64)
        return cur
    }
}

object PayloadGenerators {
    fun numbers(start: Int, end: Int, step: Int = 1): List<String> {
        if (step <= 0 || end < start) return emptyList()
        val out = mutableListOf<String>()
        var cur = start
        while (cur <= end && out.size < 500) {
            out.add(cur.toString())
            cur += step
        }
        return out
    }

    fun dates(startIso: String, days: Int): List<String> {
        val base = try { LocalDate.parse(startIso.trim()) } catch (_: Exception) { return emptyList() }
        val count = days.coerceIn(1, 365)
        return (0 until count).map { base.plusDays(it.toLong()).toString() }
    }

    fun runtimeTokens(count: Int, prefix: String = "qa-"): List<String> {
        return (1..count.coerceIn(1, 200)).map { "$prefix${UUID.randomUUID().toString().take(8)}" }
    }
}

/**
 * Parameter & Wordlist Substitution Replay Tool (Intruder-style QA engine).
 * Substitutes §placeholder§ markers using user-provided payload lists across 4 modes.
 * STRICT SCOPE CHECK: Refuses to start if target URL is out of scope.
 * Contains NO bundled attack or exploit wordlists.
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

    private val _canResume = MutableStateFlow(false)
    val canResume: StateFlow<Boolean> = _canResume.asStateFlow()

    private var lastMethod: String = "GET"
    private var lastUrlTemplate: String = ""
    private var lastHeadersTemplate: String = ""
    private var lastBodyTemplate: String = ""
    private var lastCombinations: List<List<String>> = emptyList()
    private var lastConcurrency: Int = 3
    private var lastRateLimitMs: Long = 100L
    private var lastProcessing: PayloadProcessingRule = PayloadProcessingRule()
    private var lastCompletedIndex: Int = 0

    companion object {
        const val MAX_RESULTS_MEMORY = 1000
    }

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
        rateLimitDelayMs: Long,
        processingRule: PayloadProcessingRule = PayloadProcessingRule()
    ) {
        stop()
        _scopeBlocked.value = false
        _statusMessage.value = null
        _results.value = emptyList()
        _progress.value = 0f
        _canResume.value = false
        lastCompletedIndex = 0
        lastMethod = method
        lastUrlTemplate = urlTemplate
        lastHeadersTemplate = headersTemplate
        lastBodyTemplate = bodyTemplate
        lastConcurrency = concurrency
        lastRateLimitMs = rateLimitDelayMs
        lastProcessing = processingRule

        activeJob = scope.launch {
            val checkUrl = urlTemplate.replace(Regex("§([^§]*)§"), "$1").trim()
            val eval = ScopeEngine.evaluate(checkUrl, repository.currentScopeModels())
            if (!eval.isInScope) {
                repository.logAudit(
                    level = "BLOCKED",
                    category = "SCOPE",
                    message = "[INTRUDER] Refused out-of-scope parameter replay: ${eval.reason}",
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

            val processedLists = payloadLists.map { list -> list.map { processingRule.apply(it) } }
            val combinations = buildCombinations(mode, markers, processedLists).take(MAX_RESULTS_MEMORY)
            if (combinations.isEmpty()) {
                _statusMessage.value = "Please provide at least one payload line."
                return@launch
            }

            lastCombinations = combinations
            executeCombinations(combined, combinations, startIndex = 0)
        }
    }

    fun resumeLastRun() {
        if (_isRunning.value || !_canResume.value || lastCombinations.isEmpty()) return
        val startFrom = lastCompletedIndex.coerceIn(0, lastCombinations.size)
        if (startFrom >= lastCombinations.size) {
            _canResume.value = false
            return
        }
        val combined = "$lastUrlTemplate\n---H---\n$lastHeadersTemplate\n---B---\n$lastBodyTemplate"
        activeJob = scope.launch {
            executeCombinations(combined, lastCombinations, startIndex = startFrom)
        }
    }

    private suspend fun executeCombinations(
        combined: String,
        combinations: List<List<String>>,
        startIndex: Int
    ) {
        _isRunning.value = true
        _canResume.value = false
        _totalRequests.value = combinations.size
        _statusMessage.value = "Running ${combinations.size - startIndex} / ${combinations.size} requests (concurrency=$lastConcurrency)..."

        val semaphore = Semaphore(lastConcurrency.coerceIn(1, 10))
        val completed = AtomicInteger(startIndex)
        val remaining = combinations.drop(startIndex)
        try {
            val jobs = remaining.mapIndexed { offset, payloads ->
                val index = startIndex + offset
                scope.launch {
                    semaphore.withPermit {
                        if (lastRateLimitMs > 0) delay(lastRateLimitMs)
                        val substituted = applySubstitution(combined, payloads)
                        val partsH = substituted.split("\n---H---\n", limit = 2)
                        val u = partsH.getOrElse(0) { lastUrlTemplate }.trim()
                        val rest = partsH.getOrElse(1) { "" }.split("\n---B---\n", limit = 2)
                        val h = rest.getOrElse(0) { "" }
                        val b = rest.getOrElse(1) { "" }

                        val res = replayEngine.send(
                            method = lastMethod,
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
                            protocol = res.protocol,
                            responsePreview = res.bodyText.take(240),
                            error = if (res.success) null else res.errorMessage
                        )
                        synchronized(_results) {
                            _results.value = (_results.value + row)
                                .sortedBy { it.index }
                                .take(MAX_RESULTS_MEMORY)
                        }
                        val done = completed.incrementAndGet()
                        lastCompletedIndex = done
                        _progress.value = done.toFloat() / combinations.size
                    }
                }
            }
            jobs.forEach { it.join() }
            _isRunning.value = false
            _canResume.value = false
            _statusMessage.value = "Completed ${completed.get()} / ${combinations.size} requests."
        } catch (_: kotlinx.coroutines.CancellationException) {
            _isRunning.value = false
            _canResume.value = lastCompletedIndex < combinations.size
            _statusMessage.value = "Paused at $lastCompletedIndex / ${combinations.size}."
        }
    }

    fun stop() {
        activeJob?.cancel()
        activeJob = null
        val wasRunning = _isRunning.value
        _isRunning.value = false
        if (wasRunning && lastCompletedIndex < lastCombinations.size) {
            _canResume.value = true
        }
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

    fun exportJson(): String {
        val json = Json { prettyPrint = true }
        val arr = buildJsonArray {
            _results.value.forEach { r ->
                add(buildJsonObject {
                    put("index", r.index)
                    put("payload", r.payloadDisplay)
                    put("statusCode", r.statusCode)
                    put("lengthBytes", r.lengthBytes)
                    put("timeMs", r.timeMs)
                    put("url", r.url)
                    put("responsePreview", r.responsePreview)
                    if (r.error != null) put("error", r.error)
                })
            }
        }
        return json.encodeToString(kotlinx.serialization.json.JsonArray.serializer(), arr)
    }

    fun clearResults() {
        _results.value = emptyList()
        _progress.value = 0f
        _totalRequests.value = 0
        _statusMessage.value = null
        _canResume.value = false
        lastCompletedIndex = 0
    }
}
