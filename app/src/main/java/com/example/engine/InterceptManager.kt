package com.example.engine

import com.example.common.HttpDirection
import com.example.common.InterceptAction
import com.example.common.InterceptDecision
import com.example.common.InterceptFilter
import com.example.common.InterceptedMessage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

data class InterceptRepeaterHandoff(
    val method: String,
    val url: String,
    val headersText: String,
    val bodyText: String,
    val sourceApp: String
)

class InterceptManager(
    initialEnabled: Boolean = false,
    private val onEnabledChanged: ((Boolean) -> Unit)? = null
) {
    private val _isEnabled = MutableStateFlow(initialEnabled)
    val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

    private val _filter = MutableStateFlow(InterceptFilter())
    val filter: StateFlow<InterceptFilter> = _filter.asStateFlow()

    private val _queue = MutableStateFlow<List<InterceptedMessage>>(emptyList())
    val queue: StateFlow<List<InterceptedMessage>> = _queue.asStateFlow()

    private val _interceptedCount = MutableStateFlow(0)
    val interceptedCount: StateFlow<Int> = _interceptedCount.asStateFlow()

    private val _repeaterHandoffs = MutableSharedFlow<InterceptRepeaterHandoff>(extraBufferCapacity = 16)
    val repeaterHandoffs: SharedFlow<InterceptRepeaterHandoff> = _repeaterHandoffs.asSharedFlow()

    private val pending = ConcurrentHashMap<String, CompletableDeferred<InterceptDecision>>()

    fun setEnabled(enabled: Boolean) {
        _isEnabled.value = enabled
        onEnabledChanged?.invoke(enabled)
        if (!enabled) {
            forwardAll()
        }
    }

    fun updateFilter(filter: InterceptFilter) {
        _filter.value = filter
    }

    fun shouldIntercept(
        direction: HttpDirection,
        url: String,
        method: String,
        contentType: String,
        inScope: Boolean
    ): Boolean {
        if (!_isEnabled.value) return false
        val f = _filter.value
        if (direction == HttpDirection.REQUEST && !f.interceptRequests) return false
        if (direction == HttpDirection.RESPONSE && !f.interceptResponses) return false
        if (f.inScopeOnly && !inScope) return false
        if (f.methodFilter.isNotBlank()) {
            val allowed = f.methodFilter.split(",").map { it.trim().uppercase() }.filter { it.isNotEmpty() }
            if (allowed.isNotEmpty() && method.uppercase() !in allowed) return false
        }
        if (f.contentTypeFilter.isNotBlank() &&
            !contentType.contains(f.contentTypeFilter.trim(), ignoreCase = true)
        ) {
            return false
        }
        if (f.urlRegex.isNotBlank()) {
            val matched = try {
                Regex(f.urlRegex, RegexOption.IGNORE_CASE).containsMatchIn(url)
            } catch (_: Exception) {
                url.contains(f.urlRegex, ignoreCase = true)
            }
            if (!matched) return false
        }
        return true
    }

    /**
     * Returns true when the user configured an explicit URL regex, method, or content-type
     * intercept filter that matched this message (Section 5.13 rule #7: noise filtering
     * must never hide explicitly matched intercepted traffic).
     */
    fun hasExplicitFilterMatch(): Boolean {
        val f = _filter.value
        return f.urlRegex.isNotBlank() || f.methodFilter.isNotBlank() || f.contentTypeFilter.isNotBlank()
    }

    suspend fun pauseForReview(message: InterceptedMessage): InterceptDecision {
        val deferred = CompletableDeferred<InterceptDecision>()
        pending[message.id] = deferred
        _queue.value = _queue.value + message
        _interceptedCount.value = _interceptedCount.value + 1
        return try {
            deferred.await()
        } finally {
            pending.remove(message.id)
            _queue.value = _queue.value.filterNot { it.id == message.id }
        }
    }

    fun resolve(
        id: String,
        action: InterceptAction,
        editedHeaders: String,
        editedBody: String,
        editedMethod: String? = null,
        editedUrl: String? = null,
        sendToRepeater: Boolean = false
    ) {
        val msg = _queue.value.firstOrNull { it.id == id }
        if (sendToRepeater && msg != null) {
            _repeaterHandoffs.tryEmit(
                InterceptRepeaterHandoff(
                    method = editedMethod?.trim()?.uppercase()?.ifBlank { msg.method } ?: msg.method,
                    url = editedUrl?.trim()?.ifBlank { msg.url } ?: msg.url,
                    headersText = editedHeaders,
                    bodyText = editedBody,
                    sourceApp = msg.sourceApp
                )
            )
        }
        val deferred = pending[id] ?: return
        deferred.complete(
            InterceptDecision(
                action = action,
                editedHeadersText = editedHeaders,
                editedBodyText = editedBody,
                editedMethod = editedMethod?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
                editedUrl = editedUrl?.trim()?.takeIf { it.isNotEmpty() },
                sendToRepeater = sendToRepeater
            )
        )
    }

    fun copyToRepeater(
        id: String,
        editedHeaders: String,
        editedBody: String,
        editedMethod: String? = null,
        editedUrl: String? = null
    ) {
        val msg = _queue.value.firstOrNull { it.id == id } ?: return
        _repeaterHandoffs.tryEmit(
            InterceptRepeaterHandoff(
                method = editedMethod?.trim()?.uppercase()?.ifBlank { msg.method } ?: msg.method,
                url = editedUrl?.trim()?.ifBlank { msg.url } ?: msg.url,
                headersText = editedHeaders,
                bodyText = editedBody,
                sourceApp = msg.sourceApp
            )
        )
    }

    fun forwardAll() {
        _queue.value.forEach { msg ->
            pending[msg.id]?.complete(
                InterceptDecision(
                    action = InterceptAction.FORWARD,
                    editedHeadersText = msg.headersText,
                    editedBodyText = msg.bodyText,
                    editedMethod = msg.method,
                    editedUrl = msg.url
                )
            )
        }
    }

    fun dropAll() {
        _queue.value.forEach { msg ->
            pending[msg.id]?.complete(
                InterceptDecision(
                    action = InterceptAction.DROP,
                    editedHeadersText = msg.headersText,
                    editedBodyText = msg.bodyText,
                    editedMethod = msg.method,
                    editedUrl = msg.url
                )
            )
        }
    }
}
