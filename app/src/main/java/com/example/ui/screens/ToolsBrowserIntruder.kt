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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.common.IntruderMode
import com.example.common.ScopeEngine
import com.example.ui.MainViewModel
import com.example.ui.components.PillTag
import com.example.ui.components.ScopeBadge
import com.example.ui.components.ShareHelper
import com.example.ui.components.StatusBadge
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

    var mode by remember { mutableStateOf(IntruderMode.SINGLE_POSITION) }
    var wordlist1 by remember { mutableStateOf("item1\nitem2\nitem3") }
    var wordlist2 by remember { mutableStateOf("valA\nvalB") }
    var concurrencyStr by remember { mutableStateOf("3") }
    var delayMsStr by remember { mutableStateOf("100") }
    var statusFilter by remember { mutableStateOf("") }

    val eval = remember(url, scopeRules) {
        ScopeEngine.evaluate(url.replace(Regex("§([^§]*)§"), "$1"), scopeRules)
    }
    val filteredResults = remember(results, statusFilter) {
        if (statusFilter.isBlank()) results
        else results.filter { it.statusCode.toString().contains(statusFilter) || it.payloadDisplay.contains(statusFilter, true) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(
            title = "Intruder (Wordlist Replay)",
            subtitle = "Substitutes §markers§ with user-supplied payload list",
            onBack = onBack,
            trailing = {
                if (results.isNotEmpty()) {
                    IconButton(onClick = {
                        ShareHelper.shareTextFile(context, "intruder_results.csv", vm.exportIntruderCsv(), "text/csv")
                    }) {
                        Icon(Icons.Outlined.Share, contentDescription = "Export CSV", tint = CyberCyan)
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
                        text = if (eval.isInScope) "Target authorized in scope" else "Refuses to run until host is in Scope",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (eval.isInScope) EmeraldOk else CoralRed
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = url,
                    onValueChange = { vm.updateIntruderTemplate(method, it, headers, body) },
                    label = { Text("URL Template (use §marker§)") },
                    textStyle = MonoCodeStyle,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("intruder_url_input")
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = method,
                        onValueChange = { vm.updateIntruderTemplate(it.uppercase(), url, headers, body) },
                        label = { Text("Method") },
                        singleLine = true,
                        modifier = Modifier.weight(0.5f)
                    )
                    OutlinedTextField(
                        value = concurrencyStr,
                        onValueChange = { concurrencyStr = it },
                        label = { Text("Threads") },
                        singleLine = true,
                        modifier = Modifier.weight(0.5f)
                    )
                    OutlinedTextField(
                        value = delayMsStr,
                        onValueChange = { delayMsStr = it },
                        label = { Text("Delay ms") },
                        singleLine = true,
                        modifier = Modifier.weight(0.6f)
                    )
                }
            }

            item {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IntruderMode.entries.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = { mode = m },
                            label = { Text(m.title) }
                        )
                    }
                }
                Text(mode.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            item {
                OutlinedTextField(
                    value = body,
                    onValueChange = { vm.updateIntruderTemplate(method, url, headers, it) },
                    label = { Text("Body Template (optional, supports §marker§)") },
                    textStyle = MonoCodeStyle,
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                OutlinedTextField(
                    value = wordlist1,
                    onValueChange = { wordlist1 = it },
                    label = { Text("Payload Wordlist 1 (one per line)") },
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
                        label = { Text("Payload Wordlist 2 (for 2nd §marker§)") },
                        textStyle = MonoCodeStyle,
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                    rateDelayMs = delayMsStr.toLongOrNull() ?: 100L
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRunning) CoralRed else BurpOrange,
                            contentColor = if (isRunning) Color(0xFF2B0000) else Color(0xFF1A0900)
                        ),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("intruder_start_stop_button")
                    ) {
                        Icon(if (isRunning) Icons.Outlined.Stop else Icons.Outlined.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isRunning) "Stop" else "Start Replay", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = { vm.clearIntruder() }, modifier = Modifier.height(48.dp)) {
                        Text("Clear")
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

            if (results.isNotEmpty()) {
                item {
                    OutlinedTextField(
                        value = statusFilter,
                        onValueChange = { statusFilter = it },
                        label = { Text("Filter results by status or payload ($total total)") },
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
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("#${row.index}", fontFamily = MonoFontFamily, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            StatusBadge(row.statusCode)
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
