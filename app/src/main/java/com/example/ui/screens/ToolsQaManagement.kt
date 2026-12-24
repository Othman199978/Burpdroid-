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
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.common.MatchReplaceTarget
import com.example.data.CookieEntryEntity
import com.example.data.MatchReplaceRuleEntity
import com.example.ui.MainViewModel
import com.example.ui.components.CodePanel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PillTag
import com.example.ui.components.SeverityBadge
import com.example.ui.components.ShareHelper
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BurpOrange
import com.example.ui.theme.CoralRed
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch

@Composable
fun FindingsToolScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val findings by vm.findings.collectAsStateWithLifecycle()
    var severityFilter by remember { mutableStateOf("ALL") }

    val filtered = remember(findings, severityFilter) {
        if (severityFilter == "ALL") findings else findings.filter { it.severity == severityFilter }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(
            title = "Passive Findings",
            subtitle = "Informational checks on recorded responses only",
            onBack = onBack,
            trailing = {
                IconButton(onClick = { vm.runPassiveScanAll() }, modifier = Modifier.testTag("findings_rescan_btn")) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Re-scan history", tint = BurpOrange)
                }
            }
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ALL", "HIGH", "MEDIUM", "LOW", "INFO").forEach { sev ->
                        FilterChip(selected = severityFilter == sev, onClick = { severityFilter = sev }, label = { Text(sev) })
                    }
                }
            }
            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.Security,
                        title = "No Passive Findings",
                        subtitle = "Capture HTTP traffic or tap refresh to passively analyze recorded responses."
                    )
                }
            } else {
                items(filtered, key = { it.id }) { f ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SeverityBadge(f.severity)
                                PillTag(f.category, CyberCyan)
                            }
                            Text(f.title, style = MaterialTheme.typography.titleSmall)
                            Text(f.url, fontFamily = MonoFontFamily, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            CodePanel(text = f.evidence, wrapLines = true)
                            Text("Fix: ${f.recommendation}", style = MaterialTheme.typography.bodySmall, color = EmeraldOk)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MatchReplaceToolScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rules by vm.matchReplaceRules.collectAsStateWithLifecycle()
    val events by vm.matchReplaceEvents.collectAsStateWithLifecycle()

    var name by remember { mutableStateOf("") }
    var target by remember { mutableStateOf(MatchReplaceTarget.REQUEST_HEADER) }
    var pattern by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    var isRegex by remember { mutableStateOf(false) }
    var urlFilter by remember { mutableStateOf("") }
    var previewSample by remember { mutableStateOf("User-Agent: Mozilla/5.0") }

    val previewOut = remember(pattern, replacement, isRegex, previewSample) {
        vm.previewMatchReplace(pattern, replacement, isRegex, previewSample)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(
            title = "Match & Replace",
            subtitle = "Ordered literal/regex rules with live preview",
            onBack = onBack,
            trailing = {
                IconButton(onClick = {
                    scope.launch {
                        ShareHelper.shareTextFile(context, "match_replace_rules.json", vm.exportRulesJson(), "application/json")
                    }
                }) {
                    Icon(Icons.Outlined.Share, contentDescription = "Export rules JSON", tint = CyberCyan)
                }
            }
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Rule Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MatchReplaceTarget.entries.forEach { t ->
                                FilterChip(selected = target == t, onClick = { target = t }, label = { Text(t.label) })
                            }
                        }
                        OutlinedTextField(value = pattern, onValueChange = { pattern = it }, label = { Text("Match Pattern") }, textStyle = MonoCodeStyle, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = replacement, onValueChange = { replacement = it }, label = { Text("Replacement") }, textStyle = MonoCodeStyle, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = urlFilter, onValueChange = { urlFilter = it }, label = { Text("URL Regex Condition (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Use Regex", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = isRegex, onCheckedChange = { isRegex = it })
                        }
                        OutlinedTextField(value = previewSample, onValueChange = { previewSample = it }, label = { Text("Preview Sample") }, textStyle = MonoCodeStyle, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Text("Preview → $previewOut", fontFamily = MonoFontFamily, fontSize = 11.sp, color = EmeraldOk)
                        Button(
                            onClick = {
                                if (pattern.isNotBlank()) {
                                    vm.addMatchReplaceRule(
                                        MatchReplaceRuleEntity(
                                            name = name.ifBlank { "Rule ${rules.size + 1}" },
                                            target = target.name,
                                            pattern = pattern,
                                            replacement = replacement,
                                            isRegex = isRegex,
                                            priority = rules.size,
                                            urlFilterRegex = urlFilter
                                        )
                                    )
                                    name = ""; pattern = ""; replacement = ""; urlFilter = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BurpOrange, contentColor = Color(0xFF1A0900)),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text("Add Rule", fontWeight = FontWeight.Bold) }
                    }
                }
            }
            if (rules.isEmpty()) {
                item { EmptyStateCard(Icons.Outlined.FindReplace, "No Rules Configured", "Rules execute in order on proxied traffic.") }
            } else {
                items(rules, key = { it.id }) { rule ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(rule.name, style = MaterialTheme.typography.titleSmall)
                                    if (rule.isRegex) PillTag("REGEX", AmberWarn)
                                }
                                Text("${rule.pattern} → ${rule.replacement}", fontFamily = MonoFontFamily, fontSize = 11.sp, color = CyberCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { vm.moveMatchReplaceRule(rule, -1) }) { Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp)) }
                            IconButton(onClick = { vm.moveMatchReplaceRule(rule, 1) }) { Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp)) }
                            Switch(checked = rule.enabled, onCheckedChange = { vm.toggleMatchReplaceRule(rule) })
                            IconButton(onClick = { vm.deleteMatchReplaceRule(rule.id) }) { Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = CoralRed, modifier = Modifier.size(18.dp)) }
                        }
                    }
                }
            }
            if (events.isNotEmpty()) {
                item { Text("Recent Rule Hits (${events.size})", style = MaterialTheme.typography.titleSmall, color = AmberWarn) }
                items(events.take(8)) { e ->
                    Text("• [${e.target.label}] ${e.ruleName} on ${e.url}", fontFamily = MonoFontFamily, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
fun CookieEditorToolScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val cookies by vm.cookies.collectAsStateWithLifecycle()
    var domain by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var secure by remember { mutableStateOf(true) }
    var httpOnly by remember { mutableStateOf(true) }
    var sameSite by remember { mutableStateOf("Lax") }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(title = "Cookie Editor", subtitle = "Per-domain cookies with security flags", onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large, border = BorderStroke(1.dp, BorderSubtle)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = domain, onValueChange = { domain = it }, label = { Text("Domain (e.g. lab.local)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text("Value") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = secure, onClick = { secure = !secure }, label = { Text("Secure") })
                            FilterChip(selected = httpOnly, onClick = { httpOnly = !httpOnly }, label = { Text("HttpOnly") })
                            FilterChip(selected = sameSite == "Strict", onClick = { sameSite = if (sameSite == "Strict") "Lax" else "Strict" }, label = { Text(sameSite) })
                        }
                        Button(
                            onClick = {
                                if (domain.isNotBlank() && name.isNotBlank()) {
                                    vm.upsertCookie(CookieEntryEntity(domain = domain.trim(), name = name.trim(), value = value, secure = secure, httpOnly = httpOnly, sameSite = sameSite))
                                    name = ""; value = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BurpOrange, contentColor = Color(0xFF1A0900)),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text("Save Cookie", fontWeight = FontWeight.Bold) }
                    }
                }
            }
            if (cookies.isEmpty()) {
                item { EmptyStateCard(Icons.Outlined.Cookie, "No Stored Cookies", "Add cookies per domain to inspect flags or copy into sessions.") }
            } else {
                items(cookies, key = { it.id }) { c ->
                    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, BorderSubtle), modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${c.domain} — ${c.name}", style = MaterialTheme.typography.titleSmall)
                                Text(c.value, fontFamily = MonoFontFamily, fontSize = 11.sp, color = CyberCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    PillTag("Secure", if (c.secure) EmeraldOk else CoralRed)
                                    PillTag("HttpOnly", if (c.httpOnly) EmeraldOk else AmberWarn)
                                    PillTag("SameSite=${c.sameSite}", CyberCyan)
                                }
                            }
                            IconButton(onClick = { vm.deleteCookie(c.id) }) { Icon(Icons.Outlined.Delete, contentDescription = "Delete cookie", tint = CoralRed) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SessionManagerToolScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val sessions by vm.sessionPresets.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf("") }
    var headers by remember { mutableStateOf("Authorization: Bearer ") }
    var cookies by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(title = "Session Manager", subtitle = "Named cookie & header presets for Repeater", onBack = onBack)
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large, border = BorderStroke(1.dp, BorderSubtle)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Preset Name (e.g. QA User A)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = headers, onValueChange = { headers = it }, label = { Text("Headers") }, textStyle = MonoCodeStyle, minLines = 2, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = cookies, onValueChange = { cookies = it }, label = { Text("Cookie Header Value") }, textStyle = MonoCodeStyle, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = {
                                vm.addSessionPreset(name, headers, cookies)
                                name = ""; cookies = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BurpOrange, contentColor = Color(0xFF1A0900)),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text("Save Session Preset", fontWeight = FontWeight.Bold) }
                    }
                }
            }
            if (sessions.isEmpty()) {
                item { EmptyStateCard(Icons.Outlined.Key, "No Session Presets", "Save named headers/cookies and apply them in Repeater.") }
            } else {
                items(sessions, key = { it.id }) { s ->
                    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, BorderSubtle), modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(s.name, style = MaterialTheme.typography.titleSmall)
                                Text(s.headersText.ifBlank { s.cookiesText }, fontFamily = MonoFontFamily, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = CyberCyan)
                            }
                            OutlinedButton(onClick = { vm.applySessionToActiveTab(s) }) { Text("Apply") }
                            IconButton(onClick = { vm.deleteSessionPreset(s.id) }) { Icon(Icons.Outlined.Delete, contentDescription = "Delete preset", tint = CoralRed) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReportGeneratorToolScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val findings by vm.findings.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val report by vm.generatedReport.collectAsStateWithLifecycle()
    var selectedHistory by remember { mutableStateOf(setOf<Long>()) }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(
            title = "Report Generator",
            subtitle = "Markdown report from findings & history",
            onBack = onBack,
            trailing = {
                if (report.isNotBlank()) {
                    IconButton(onClick = { ShareHelper.shareTextFile(context, "burpdroid_report.md", report, "text/markdown") }) {
                        Icon(Icons.Outlined.Share, contentDescription = "Share Markdown", tint = CyberCyan)
                    }
                }
            }
        )
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Button(
                    onClick = { vm.generateMarkdownReport(emptySet(), selectedHistory) },
                    colors = ButtonDefaults.buttonColors(containerColor = BurpOrange, contentColor = Color(0xFF1A0900)),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Outlined.Description, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Generate Markdown (${findings.size} findings, ${selectedHistory.size} history)", fontWeight = FontWeight.Bold)
                }
            }
            if (history.isNotEmpty()) {
                item { Text("Include History Entries (optional)", style = MaterialTheme.typography.titleSmall) }
                items(history.take(15), key = { it.id }) { h ->
                    val checked = h.id in selectedHistory
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Checkbox(checked = checked, onCheckedChange = { c ->
                            selectedHistory = if (c) selectedHistory + h.id else selectedHistory - h.id
                        })
                        Text("${h.method} ${h.url} (${h.statusCode})", fontFamily = MonoFontFamily, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (report.isNotBlank()) {
                item { CodePanel(text = report, wrapLines = true) }
            }
        }
    }
}

@Composable
fun ExportImportToolScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exported by vm.lastExportResult.collectAsStateWithLifecycle()
    var importJson by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(title = "Export / Import JSON", subtitle = "History, findings, rules, scope & sessions", onBack = onBack)
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            scope.launch {
                                val data = vm.exportProjectJson()
                                ShareHelper.shareTextFile(context, "burpdroid_project.json", data, "application/json")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BurpOrange, contentColor = Color(0xFF1A0900)),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Export Project", fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val data = vm.exportRulesJson()
                                ShareHelper.shareTextFile(context, "burpdroid_rules.json", data, "application/json")
                            }
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Export Rules") }
                }
            }
            item {
                OutlinedTextField(
                    value = importJson,
                    onValueChange = { importJson = it },
                    label = { Text("Paste JSON to import") },
                    textStyle = MonoCodeStyle,
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.importProjectJson(importJson); importJson = "" }, modifier = Modifier.weight(1f)) {
                        Text("Import Project JSON")
                    }
                    OutlinedButton(onClick = { vm.importRulesJson(importJson); importJson = "" }, modifier = Modifier.weight(1f)) {
                        Text("Import Rules")
                    }
                }
            }
            if (exported.isNotBlank()) {
                item {
                    Text("Last Export Preview", style = MaterialTheme.typography.titleSmall)
                    CodePanel(text = exported.take(4000))
                }
            }
        }
    }
}

@Composable
fun PluginsToolScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val plugins by vm.plugins.collectAsStateWithLifecycle()
    val logs by vm.pluginLogs.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(
            title = "In-Process Plugins",
            subtitle = "BurpDroidPlugin hooks (no external .dex loading)",
            onBack = onBack,
            trailing = {
                if (logs.isNotEmpty()) {
                    OutlinedButton(onClick = { vm.clearPluginLogs() }) { Text("Clear Log") }
                }
            }
        )
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(plugins, key = { it.plugin.id }) { state ->
                Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, BorderSubtle), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.Extension, contentDescription = null, tint = CyberCyan)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${state.plugin.name} v${state.plugin.version}", style = MaterialTheme.typography.titleSmall)
                            Text(state.plugin.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            PillTag("${state.invocationCount} calls", BurpOrange)
                        }
                        Switch(checked = state.enabled, onCheckedChange = { vm.togglePlugin(state.plugin.id, it) })
                    }
                }
            }
            if (logs.isNotEmpty()) {
                item { Text("Hook Execution Log", style = MaterialTheme.typography.titleSmall) }
                item { CodePanel(text = logs.joinToString("\n")) }
            }
        }
    }
}
