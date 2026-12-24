package com.example.engine

import com.example.common.MatchReplaceEvent
import com.example.common.MatchReplaceRuleModel
import com.example.common.MatchReplaceTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MatchReplaceApplyResult(
    val headersText: String,
    val bodyText: String,
    val appliedEvents: List<MatchReplaceEvent>,
    val urlText: String = ""
)

class MatchReplaceEngine {

    private val _recentEvents = MutableStateFlow<List<MatchReplaceEvent>>(emptyList())
    val recentEvents: StateFlow<List<MatchReplaceEvent>> = _recentEvents.asStateFlow()

    private val _hitCounts = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val hitCounts: StateFlow<Map<Long, Int>> = _hitCounts.asStateFlow()

    fun apply(
        rules: List<MatchReplaceRuleModel>,
        isRequest: Boolean,
        url: String,
        method: String,
        contentType: String,
        headersText: String,
        bodyText: String
    ): MatchReplaceApplyResult {
        var currentUrl = url
        var currentHeaders = headersText
        var currentBody = bodyText
        val events = mutableListOf<MatchReplaceEvent>()

        val relevantTargets = if (isRequest) {
            setOf(MatchReplaceTarget.URL, MatchReplaceTarget.REQUEST_HEADER, MatchReplaceTarget.REQUEST_BODY)
        } else {
            setOf(MatchReplaceTarget.RESPONSE_HEADER, MatchReplaceTarget.RESPONSE_BODY)
        }

        val ordered = rules
            .filter { it.enabled && it.pattern.isNotEmpty() && it.target in relevantTargets }
            .sortedBy { it.priority }

        val updatedCounts = _hitCounts.value.toMutableMap()
        for (rule in ordered) {
            if (!matchesConditions(rule, currentUrl, method, contentType)) continue
            val source = when (rule.target) {
                MatchReplaceTarget.URL -> currentUrl
                MatchReplaceTarget.REQUEST_HEADER, MatchReplaceTarget.RESPONSE_HEADER -> currentHeaders
                MatchReplaceTarget.REQUEST_BODY, MatchReplaceTarget.RESPONSE_BODY -> currentBody
            }
            val replaced = replaceText(source, rule.pattern, rule.replacement, rule.isRegex)
            if (replaced != source) {
                when (rule.target) {
                    MatchReplaceTarget.URL -> currentUrl = replaced
                    MatchReplaceTarget.REQUEST_HEADER, MatchReplaceTarget.RESPONSE_HEADER -> currentHeaders = replaced
                    MatchReplaceTarget.REQUEST_BODY, MatchReplaceTarget.RESPONSE_BODY -> currentBody = replaced
                }
                events.add(MatchReplaceEvent(ruleName = rule.name, target = rule.target, url = currentUrl))
                if (rule.id != 0L) updatedCounts[rule.id] = (updatedCounts[rule.id] ?: 0) + 1
            }
        }

        if (events.isNotEmpty()) {
            _recentEvents.value = (events + _recentEvents.value).take(200)
            _hitCounts.value = updatedCounts
        }

        return MatchReplaceApplyResult(currentHeaders, currentBody, events, currentUrl)
    }

    fun previewSingle(rule: MatchReplaceRuleModel, sampleText: String): String {
        if (rule.pattern.isEmpty()) return sampleText
        return replaceText(sampleText, rule.pattern, rule.replacement, rule.isRegex)
    }

    private fun matchesConditions(
        rule: MatchReplaceRuleModel,
        url: String,
        method: String,
        contentType: String
    ): Boolean {
        if (rule.methodFilter.isNotBlank()) {
            val allowed = rule.methodFilter.split(",").map { it.trim().uppercase() }.filter { it.isNotEmpty() }
            if (allowed.isNotEmpty() && method.uppercase() !in allowed) return false
        }
        if (rule.contentTypeFilter.isNotBlank() &&
            !contentType.contains(rule.contentTypeFilter.trim(), ignoreCase = true)
        ) {
            return false
        }
        if (rule.urlFilterRegex.isNotBlank()) {
            val matched = try {
                Regex(rule.urlFilterRegex, RegexOption.IGNORE_CASE).containsMatchIn(url)
            } catch (_: Exception) {
                url.contains(rule.urlFilterRegex, ignoreCase = true)
            }
            if (!matched) return false
        }
        return true
    }

    private fun replaceText(source: String, pattern: String, replacement: String, isRegex: Boolean): String {
        return try {
            if (isRegex) Regex(pattern).replace(source, replacement)
            else source.replace(pattern, replacement)
        } catch (_: Exception) {
            source
        }
    }

    fun clearEvents() {
        _recentEvents.value = emptyList()
        _hitCounts.value = emptyMap()
    }
}
