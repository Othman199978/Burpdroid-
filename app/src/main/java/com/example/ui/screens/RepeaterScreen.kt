package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.common.BodyViewMode
import com.example.common.HttpFormatters
import com.example.common.ScopeEngine
import com.example.ui.MainNavDestination
import com.example.ui.MainViewModel
import com.example.ui.components.CodePanel
import com.example.ui.components.MethodBadge
import com.example.ui.components.PillTag
import com.example.ui.components.ScopeBadge
import com.example.ui.components.ShareHelper
import com.example.ui.components.StatusBadge
import com.example.ui.components.SyntaxCodeEditor
import com.example.ui.components.SyntaxLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BurpOrange
import com.example.ui.theme.CoralDark
import com.example.ui.theme.CoralRed
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.MonoFontFamily

internal fun formatProtocolBadge(raw: String): String {
    val norm = raw.trim().lowercase()
    return when {
        norm.contains("h2") || norm == "http_2" || norm == "http/2" -> "HTTP/2"
        norm.contains("quic") || norm == "h3" || norm == "http_3" -> "QUIC"
        norm.contains("1_1") || norm.contains("1.1") -> "HTTP/1.1"
        norm.contains("1_0") || norm.contains("1.0") -> "HTTP/1.0"
        norm.isNotBlank() -> raw.uppercase()
        else -> ""
    }
}

@Composable
fun RepeaterScreen(vm: MainViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val tabs by vm.repeaterTabs.collectAsStateWithLifecycle()
    val activeIdx by vm.activeRepeaterIndex.collectAsStateWithLifecycle()
    val scopeRules by vm.scopeRuleModels.collectAsStateWithLifecycle()
    val sessions by vm.sessionPresets.collectAsStateWithLifecycle()
    val syntaxLight by vm.syntaxLightTheme.collectAsStateWithLifecycle()

    val tab = tabs.getOrElse(activeIdx) { tabs.first() }
    val scopeEval = remember(tab.url, scopeRules) { ScopeEngine.evaluate(tab.url, scopeRules) }

    var editorSection by remember { mutableIntStateOf(0) } // 0=Headers, 1=Params, 2=Body
    var respViewMode by remember { mutableStateOf(BodyViewMode.PRETTY) }
    var methodMenuOpen by remember { mutableStateOf(false) }
    var sessionMenuOpen by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var openApiInput by remember { mutableStateOf("") }

    Column(modifier = modifier.fillMaxSize()) {
        // Scrollable tab strip
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tabs.forEachIndexed { idx, t ->
                    val selected = idx == activeIdx
                    Surface(
                        color = if (selected) BurpOrange.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (selected) BurpOrange else BorderSubtle),
                        modifier = Modifier
                            .clickable { vm.selectRepeaterTab(idx) }
                            .testTag("repeater_tab_$idx")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 10.dp, end = if (tabs.size > 1) 2.dp else 10.dp, top = 4.dp, bottom = 4.dp)
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = t.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) BurpOrange else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (tabs.size > 1) {
                                IconButton(
                                    onClick = { vm.closeRepeaterTab(idx) },
                                    modifier = Modifier.testTag("repeater_close_tab_$idx")
                                ) {
                                    Icon(Icons.Outlined.Close, contentDescription = s.close, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }
                IconButton(onClick = { vm.addRepeaterTab() }, modifier = Modifier.testTag("repeater_add_tab")) {
                    Icon(Icons.Outlined.Add, contentDescription = s.newTab, tint = BurpOrange)
                }
                IconButton(onClick = { vm.duplicateRepeaterTab(activeIdx) }, modifier = Modifier.testTag("repeater_duplicate_tab")) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = s.duplicateTab, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { showImportDialog = true }, modifier = Modifier.testTag("repeater_import_openapi")) {
                    Icon(Icons.Outlined.FileUpload, contentDescription = s.importOpenApi, tint = CyberCyan)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Scrollable status & session row
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    ScopeBadge(inScope = scopeEval.isInScope)
                    if (!scopeEval.isInScope) {
                        TextButton(
                            onClick = { vm.navigateTo(MainNavDestination.SCOPE) },
                            modifier = Modifier.testTag("repeater_open_scope_btn")
                        ) {
                            Text(s.addToScope, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                    Box {
                        OutlinedButton(
                            onClick = { sessionMenuOpen = true },
                            enabled = sessions.isNotEmpty(),
                            modifier = Modifier.testTag("repeater_apply_session")
                        ) {
                            Icon(Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(s.sessionLabel, maxLines = 1)
                        }
                        DropdownMenu(expanded = sessionMenuOpen, onDismissRequest = { sessionMenuOpen = false }) {
                            sessions.forEach { preset ->
                                DropdownMenuItem(
                                    text = { Text(preset.name) },
                                    onClick = {
                                        sessionMenuOpen = false
                                        vm.applySessionToActiveTab(preset)
                                    }
                                )
                            }
                        }
                    }
                    FilterChip(
                        selected = tab.followRedirects,
                        onClick = { vm.toggleRepeaterFollowRedirects() },
                        label = { Text(s.followRedirects, maxLines = 1) },
                        modifier = Modifier.testTag("repeater_redirects_chip")
                    )
                    OutlinedButton(
                        onClick = { vm.sendRawToIntruder(tab.method, tab.url, tab.headersText, tab.bodyText) },
                        modifier = Modifier.testTag("repeater_send_intruder_btn")
                    ) {
                        Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(s.sendToIntruder, maxLines = 1)
                    }
                    if (tab.bodyText.isNotEmpty()) {
                        val len = tab.bodyText.toByteArray(Charsets.UTF_8).size
                        Text(
                            text = "Content-Length: $len B",
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (tab.requestHistory.isNotEmpty()) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = "${s.requestHistoryLabel}:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        tab.requestHistory.take(8).forEachIndexed { hIdx, h ->
                            FilterChip(
                                selected = false,
                                onClick = { vm.restoreRepeaterHistoryEntry(h) },
                                label = {
                                    Text(
                                        text = "#${tab.requestHistory.size - hIdx} ${h.method} ${h.statusCode ?: "ERR"} (${h.durationMs}ms)",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 10.sp,
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // Method + URL + Send
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier
                                .height(56.dp)
                                .clickable { methodMenuOpen = true }
                                .padding(horizontal = 12.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) { MethodBadge(tab.method) }
                        }
                        DropdownMenu(expanded = methodMenuOpen, onDismissRequest = { methodMenuOpen = false }) {
                            listOf("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS").forEach { m ->
                                DropdownMenuItem(
                                    text = { Text(m, fontFamily = MonoFontFamily) },
                                    onClick = {
                                        methodMenuOpen = false
                                        vm.updateActiveRepeaterTab { it.copy(method = m) }
                                    }
                                )
                            }
                        }
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = tab.url,
                            onValueChange = { u -> vm.updateActiveRepeaterTab { it.copy(url = u) } },
                            label = { Text(s.targetUrl) },
                            singleLine = true,
                            textStyle = MonoCodeStyle,
                            modifier = Modifier.weight(1f).testTag("repeater_url_input")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { vm.sendActiveRepeaterRequest() },
                    enabled = !tab.isSending,
                    colors = ButtonDefaults.buttonColors(containerColor = BurpOrange, contentColor = Color(0xFF1A0900)),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("repeater_send_button")
                ) {
                    if (tab.isSending) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF1A0900))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(s.sending, maxLines = 1)
                    } else {
                        Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(s.sendRequest, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }

            // Request section selector
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    listOf(s.headersLabel, s.paramsLabel, s.bodyLabel).forEachIndexed { idx, label ->
                        FilterChip(
                            selected = editorSection == idx,
                            onClick = { editorSection = idx },
                            label = { Text(label, maxLines = 1) }
                        )
                    }
                }
            }

            item {
                when (editorSection) {
                    0 -> SyntaxCodeEditor(
                        value = tab.headersText,
                        onValueChange = { h -> vm.updateActiveRepeaterTab { it.copy(headersText = h) } },
                        label = s.headersLabel,
                        language = SyntaxLanguage.HTTP,
                        lightTheme = syntaxLight,
                        testTag = "repeater_headers_input"
                    )
                    1 -> QueryParamsEditor(
                        url = tab.url,
                        onUrlChange = { u -> vm.updateActiveRepeaterTab { it.copy(url = u) } }
                    )
                    2 -> SyntaxCodeEditor(
                        value = tab.bodyText,
                        onValueChange = { b -> vm.updateActiveRepeaterTab { it.copy(bodyText = b) } },
                        label = s.bodyLabel,
                        language = SyntaxLanguage.AUTO,
                        lightTheme = syntaxLight,
                        testTag = "repeater_body_input"
                    )
                }
            }

            if (tab.errorMessage != null) {
                item {
                    Surface(
                        color = if (tab.scopeBlocked) CoralDark else MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, CoralRed.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth().testTag("repeater_error_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Block, contentDescription = null, tint = CoralRed)
                            Text(text = tab.errorMessage, style = MaterialTheme.typography.bodySmall, color = CoralRed)
                        }
                    }
                }
            }

            // Response Section with syntax highlighting
            if (tab.responseStatus != null) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        StatusBadge(tab.responseStatus)
                        if (tab.responseProtocol.isNotBlank()) {
                            val protoLabel = formatProtocolBadge(tab.responseProtocol)
                            val protoColor = if (protoLabel == "HTTP/2" || protoLabel == "QUIC") CyberCyan else BurpOrange
                            PillTag(protoLabel, protoColor)
                        }
                        Text(
                            text = "${tab.responseTimeMs} ms · ${tab.responseSizeBytes} B",
                            fontFamily = MonoFontFamily,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(onClick = { ShareHelper.copyToClipboard(context, s.responseTitle, tab.responseBodyText) }) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = s.copy, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { vm.sendToComparer(tab.responseBodyText, toRight = true) }) {
                            Icon(Icons.AutoMirrored.Outlined.CompareArrows, contentDescription = s.diffRight, modifier = Modifier.size(18.dp))
                        }
                        BodyViewMode.entries.forEach { mode ->
                            FilterChip(
                                selected = respViewMode == mode,
                                onClick = { respViewMode = mode },
                                label = { Text(mode.label, maxLines = 1) }
                            )
                        }
                    }
                    if (tab.responseProtocol.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = "Protocol: ${formatProtocolBadge(tab.responseProtocol)}",
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                color = CyberCyan,
                                modifier = Modifier.testTag("repeater_protocol_label")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val display = remember(tab.responseBodyText, tab.responseHeadersText, respViewMode) {
                        when (respViewMode) {
                            BodyViewMode.RAW -> HttpFormatters.formatRawResponse(
                                tab.responseStatus, tab.responseReason, tab.responseHeadersText, tab.responseBodyText
                            )
                            BodyViewMode.PRETTY -> HttpFormatters.formatRawResponse(
                                tab.responseStatus, tab.responseReason, tab.responseHeadersText,
                                HttpFormatters.prettyPrintBody(tab.responseBodyText)
                            )
                            BodyViewMode.HEX -> HttpFormatters.toHexDump(tab.responseBodyText)
                        }
                    }
                    CodePanel(
                        text = display,
                        language = if (respViewMode == BodyViewMode.HEX) SyntaxLanguage.PLAIN else SyntaxLanguage.HTTP,
                        showToolbar = true,
                        showLineNumbers = true,
                        defaultLightTheme = syntaxLight,
                        copyLabel = s.responseTitle
                    )
                }
            } else {
                item {
                    Text(
                        text = s.responseWaiting,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
        }
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text(s.importOpenApi) },
            text = {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = openApiInput,
                        onValueChange = { openApiInput = it },
                        placeholder = { Text(s.openApiHint) },
                        textStyle = MonoCodeStyle,
                        minLines = 6,
                        maxLines = 12,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val count = vm.importOpenApiSpec(openApiInput)
                    if (count == 0) vm.showToast(s.emptyLabel)
                    openApiInput = ""
                    showImportDialog = false
                }) { Text(s.importAction) }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text(s.cancel) }
            }
        )
    }
}

@Composable
private fun QueryParamsEditor(url: String, onUrlChange: (String) -> Unit) {
    val s = LocalAppStrings.current
    val base = url.substringBefore('?')
    val query = url.substringAfter('?', "")
    val pairs = remember(query) {
        if (query.isBlank()) emptyList()
        else query.split("&").map {
            val k = it.substringBefore('=')
            val v = if (it.contains('=')) it.substringAfter('=') else ""
            k to v
        }
    }
    var newKey by remember { mutableStateOf("") }
    var newVal by remember { mutableStateOf("") }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(s.queryParamsTitle, style = MaterialTheme.typography.titleSmall, color = CyberCyan)
            if (pairs.isEmpty()) {
                Text(s.noQueryParams, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            pairs.filter { it.first.isNotBlank() }.forEachIndexed { idx, (k, v) ->
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(k, fontFamily = MonoFontFamily, fontSize = 12.sp, color = BurpOrange, modifier = Modifier.weight(1f))
                        Text("=", fontFamily = MonoFontFamily, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(v, fontFamily = MonoFontFamily, fontSize = 12.sp, modifier = Modifier.weight(1.2f))
                        IconButton(onClick = {
                            val updated = pairs.filterIndexed { i, _ -> i != idx }.filter { it.first.isNotBlank() }
                            val q = updated.joinToString("&") { "${it.first}=${it.second}" }
                            onUrlChange(if (q.isBlank()) base else "$base?$q")
                        }) {
                            Icon(Icons.Outlined.Close, contentDescription = s.delete, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = newKey, onValueChange = { newKey = it }, label = { Text("key") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = newVal, onValueChange = { newVal = it }, label = { Text("value") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = {
                        if (newKey.isNotBlank()) {
                            val updated = pairs.filter { it.first.isNotBlank() } + (newKey.trim() to newVal.trim())
                            onUrlChange("$base?${updated.joinToString("&") { "${it.first}=${it.second}" }}")
                            newKey = ""; newVal = ""
                        }
                    }) { Text(s.add, maxLines = 1) }
                }
            }
        }
    }
}
