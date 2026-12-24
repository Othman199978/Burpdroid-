package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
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
import com.example.common.IntruderMode
import com.example.common.ScopeEngine
import com.example.engine.PayloadGenerators
import com.example.engine.PayloadProcessingRule
import com.example.ui.MainViewModel
import com.example.ui.components.PillTag
import com.example.ui.components.ScopeBadge
import com.example.ui.components.ShareHelper
import com.example.ui.components.StatusBadge
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BurpOrange
import com.example.ui.theme.CoralDark
import com.example.ui.theme.CoralRed
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.MonoFontFamily

@Composable
fun IntruderToolScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val url by vm.intruderUrl.collectAsStateWithLifecycle()
    val method by vm.intruderMethod.collectAsStateWithLifecycle()
    val headers by vm.intruderHeaders.collectAsStateWithLifecycle()
    val body by vm.intruderBody.collectAsStateWithLifecycle()
    val scopeRules by vm.scopeRuleModels.collectAsStateWithLifecycle()

    val isRunning by vm.intruderRunning.collectAsStateWithLifecycle()
    val progress by vm.intruderProgress.collectAsStateWithLifecycle()
    val total by vm.intruderTotal.collectAsStateWithLifecycle()
    val results by vm.intruderResults.collectAsStateWithLifecycle()
    val statusMsg by vm.intruderStatus.collectAsStateWithLifecycle()
    val scopeBlocked by vm.intruderScopeBlocked.collectAsStateWithLifecycle()
    val canResume by vm.intruderCanResume.collectAsStateWithLifecycle()

    var mode by remember { mutableStateOf(IntruderMode.SINGLE_POSITION) }
    var wordlist1 by remember { mutableStateOf("item1\nitem2\nitem3") }
    var wordlist2 by remember { mutableStateOf("valA\nvalB") }
    var concurrencyStr by remember { mutableStateOf("3") }
    var delayMsStr by remember { mutableStateOf("100") }
    var statusFilter by remember { mutableStateOf("") }
    var prefixRule by remember { mutableStateOf("") }
    var suffixRule by remember { mutableStateOf("") }
    var urlEncodeRule by remember { mutableStateOf(false) }
    var b64EncodeRule by remember { mutableStateOf(false) }

    val eval = remember(url, scopeRules) {
        ScopeEngine.evaluate(url.replace(Regex("§([^§]*)§"), "$1"), scopeRules)
    }
    val filteredResults = remember(results, statusFilter) {
        if (statusFilter.isBlank()) results
        else results.filter { it.statusCode.toString().contains(statusFilter) || it.payloadDisplay.contains(statusFilter, true) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(
            title = s.toolIntruderTitle,
            subtitle = s.toolIntruderSub,
            onBack = onBack,
            trailing = {
                if (results.isNotEmpty()) {
                    IconButton(onClick = {
                        ShareHelper.shareTextFile(context, "intruder_results.csv", vm.exportIntruderCsv(), "text/csv")
                    }) {
                        Icon(Icons.Outlined.Share, contentDescription = s.intruderExportCsv, tint = CyberCyan)
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScopeBadge(eval.isInScope)
                    Text(
                        text = if (eval.isInScope) {
                            if (s.isRtl) "الهدف مصرّح به ضمن النطاق" else "Target authorized in scope"
                        } else {
                            if (s.isRtl) "لن يبدأ التشغيل حتى يُضاف النطاق" else "Refuses to run until host is in Scope"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (eval.isInScope) EmeraldOk else CoralRed
                    )
                }
            }

            item {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { vm.updateIntruderTemplate(method, it, headers, body) },
                        label = { Text(s.intruderTemplateTitle) },
                        textStyle = MonoCodeStyle,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("intruder_url_input")
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(onClick = { vm.updateIntruderTemplate(method, "${url}§val§", headers, body) }) {
                            Text("+ §val§", maxLines = 1)
                        }
                        OutlinedButton(onClick = { wordlist1 = PayloadGenerators.numbers(1, 20).joinToString("\n") }) {
                            Text("Gen 1..20", maxLines = 1)
                        }
                        OutlinedButton(onClick = { wordlist1 = PayloadGenerators.dates("2026-01-01", 7).joinToString("\n") }) {
                            Text("Gen Dates", maxLines = 1)
                        }
                        OutlinedButton(onClick = { wordlist1 = PayloadGenerators.runtimeTokens(5).joinToString("\n") }) {
                            Text("Gen UUIDs", maxLines = 1)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = method,
                            onValueChange = { vm.updateIntruderTemplate(it.uppercase(), url, headers, body) },
                            label = { Text(s.methodLabel) },
                            singleLine = true,
                            modifier = Modifier.weight(0.5f)
                        )
                        OutlinedTextField(
                            value = concurrencyStr,
                            onValueChange = { concurrencyStr = it },
                            label = { Text(s.intruderConcurrency) },
                            singleLine = true,
                            modifier = Modifier.weight(0.5f)
                        )
                        OutlinedTextField(
                            value = delayMsStr,
                            onValueChange = { delayMsStr = it },
                            label = { Text(s.intruderDelayMs) },
                            singleLine = true,
                            modifier = Modifier.weight(0.6f)
                        )
                    }
                }
            }

            item {
                Text(s.intruderModeTitle, style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IntruderMode.entries.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = { mode = m },
                            label = { Text(m.title, maxLines = 1) }
                        )
                    }
                }
                Text(mode.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            item {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = body,
                        onValueChange = { vm.updateIntruderTemplate(method, url, headers, it) },
                        label = { Text(s.bodyLabel) },
                        textStyle = MonoCodeStyle,
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = wordlist1,
                        onValueChange = { wordlist1 = it },
                        label = { Text(s.intruderPayloadsLabel) },
                        textStyle = MonoCodeStyle,
                        minLines = 3,
                        maxLines = 7,
                        modifier = Modifier.fillMaxWidth().testTag("intruder_wordlist_input")
                    )
                    if (mode == IntruderMode.PARALLEL_LISTS || mode == IntruderMode.CARTESIAN) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = wordlist2,
                            onValueChange = { wordlist2 = it },
                            label = { Text(s.intruderPayloads2Label) },
                            textStyle = MonoCodeStyle,
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(value = prefixRule, onValueChange = { prefixRule = it }, label = { Text("Prefix") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = suffixRule, onValueChange = { suffixRule = it }, label = { Text("Suffix") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(selected = urlEncodeRule, onClick = { urlEncodeRule = !urlEncodeRule }, label = { Text("URL Encode", maxLines = 1) })
                    FilterChip(selected = b64EncodeRule, onClick = { b64EncodeRule = !b64EncodeRule }, label = { Text("Base64 Encode", maxLines = 1) })
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (isRunning) vm.stopIntruder()
                            else {
                                val lists = listOf(
                                    wordlist1.lines().map { it.trim() }.filter { it.isNotEmpty() },
                                    wordlist2.lines().map { it.trim() }.filter { it.isNotEmpty() }
                                )
                                vm.startIntruder(
                                    mode = mode,
                                    payloadLists = lists,
                                    concurrency = concurrencyStr.toIntOrNull() ?: 3,
                                    rateDelayMs = delayMsStr.toLongOrNull() ?: 100L,
                                    processingRule = PayloadProcessingRule(
                                        prefix = prefixRule,
                                        suffix = suffixRule,
                                        urlEncode = urlEncodeRule,
                                        base64Encode = b64EncodeRule
                                    )
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRunning) CoralRed else BurpOrange,
                            contentColor = if (isRunning) Color(0xFF2B0000) else Color(0xFF1A0900)
                        ),
                        modifier = Modifier.height(48.dp).testTag("intruder_start_stop_button")
                    ) {
                        Icon(if (isRunning) Icons.Outlined.Stop else Icons.Outlined.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isRunning) s.intruderStopBtn else s.intruderStartBtn, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    if (canResume && !isRunning) {
                        OutlinedButton(onClick = { vm.resumeIntruder() }, modifier = Modifier.height(48.dp)) {
                            Text("Resume", maxLines = 1)
                        }
                    }
                    OutlinedButton(onClick = { vm.clearIntruder() }, modifier = Modifier.height(48.dp)) {
                        Text(s.clear, maxLines = 1)
                    }
                    if (results.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { ShareHelper.shareTextFile(context, "intruder_results.csv", vm.exportIntruderCsv(), "text/csv") },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(s.intruderExportCsv, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { ShareHelper.shareTextFile(context, "intruder_results.json", vm.exportIntruderJson(), "application/json") },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("JSON", maxLines = 1)
                        }
                    }
                }
                if (isRunning || progress > 0f) {
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = BurpOrange)
                }
                if (statusMsg != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        color = if (scopeBlocked) CoralDark else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (scopeBlocked) CoralRed else BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (scopeBlocked) Icon(Icons.Outlined.Block, contentDescription = null, tint = CoralRed, modifier = Modifier.size(18.dp))
                            Text(statusMsg!!, style = MaterialTheme.typography.bodySmall, color = if (scopeBlocked) CoralRed else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }

            if (results.isEmpty()) {
                item {
                    Text(s.intruderNoResults, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                item {
                    OutlinedTextField(
                        value = statusFilter,
                        onValueChange = { statusFilter = it },
                        label = { Text("${s.statusFilterLabel} ($total)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                items(filteredResults, key = { it.index }) { row ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("#${row.index}", fontFamily = MonoFontFamily, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                StatusBadge(row.statusCode)
                                if (row.protocol.isNotBlank()) {
                                    PillTag(
                                        text = formatProtocolBadge(row.protocol),
                                        color = if (row.protocol.contains("2") || row.protocol.contains("quic")) CyberCyan else BurpOrange
                                    )
                                }
                                Text(
                                    text = row.payloadDisplay,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 12.sp,
                                    color = CyberCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                PillTag("${row.lengthBytes}B", BurpOrange)
                                Text("${row.timeMs}ms", fontFamily = MonoFontFamily, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
