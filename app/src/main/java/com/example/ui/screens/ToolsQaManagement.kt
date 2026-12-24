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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.common.MatchReplaceTarget
import com.example.data.CookieEntryEntity
import com.example.data.MatchReplaceRuleEntity
import com.example.ui.MainViewModel
import com.example.ui.components.CodePanel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PillTag
import com.example.ui.components.SeverityBadge
import com.example.ui.components.ShareHelper
import com.example.ui.components.SyntaxLanguage
import com.example.ui.i18n.LocalAppStrings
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
    val s = LocalAppStrings.current
    val findings by vm.findings.collectAsStateWithLifecycle()
    var severityFilter by remember { mutableStateOf("ALL") }

    val filtered = remember(findings, severityFilter) {
        if (severityFilter == "ALL") findings else findings.filter { it.severity == severityFilter }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(
            title = s.toolFindingsTitle,
            subtitle = s.toolFindingsSub,
            onBack = onBack,
            trailing = {
                IconButton(onClick = { vm.runPassiveScanAll() }, modifier = Modifier.testTag("findings_rescan_btn")) {
                    Icon(Icons.Outlined.Refresh, contentDescription = s.findingsScanAll, tint = BurpOrange)
                }
            }
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("ALL", "HIGH", "MEDIUM", "LOW", "INFO").forEach { sev ->
                        val label = when {
                            sev == "ALL" -> s.all
                            s.isRtl && sev == "HIGH" -> "عالٍ"
                            s.isRtl && sev == "MEDIUM" -> "متوسط"
                            s.isRtl && sev == "LOW" -> "منخفض"
                            s.isRtl && sev == "INFO" -> "معلومة"
                            else -> sev
                        }
                        FilterChip(
                            selected = severityFilter == sev,
                            onClick = { severityFilter = sev },
                            label = { Text(label, maxLines = 1) }
                        )
                    }
                }
            }
            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.Security,
                        title = s.findingsEmptyTitle,
                        subtitle = s.findingsEmptySubtitle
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
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SeverityBadge(f.severity)
                                PillTag(f.category, CyberCyan)
                                PillTag("Conf: ${f.confidence}", AmberWarn)
                                if (f.cweId.isNotBlank()) PillTag(f.cweId, BurpOrange)
                                if (f.owaspCategory.isNotBlank()) PillTag(f.owaspCategory, EmeraldOk)
                            }
                            Text(f.title, style = MaterialTheme.typography.titleSmall)
                            if (f.explanation.isNotBlank()) {
                                Text(f.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    f.url,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            CodePanel(text = f.evidence, wrapLines = true)
                            Text(
                                "${if (s.isRtl) "التوصية" else "Fix"}: ${f.recommendation}",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldOk
                            )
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
    val s = LocalAppStrings.current
    val rules by vm.matchReplaceRules.collectAsStateWithLifecycle()
    val events by vm.matchReplaceEvents.collectAsStateWithLifecycle()
    val hitCounts by vm.matchReplaceHitCounts.collectAsStateWithLifecycle()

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
            title = s.toolMatchReplaceTitle,
            subtitle = s.toolMatchReplaceSub,
            onBack = onBack,
            trailing = {
                IconButton(onClick = {
                    scope.launch {
                        ShareHelper.shareTextFile(context, "match_replace_rules.json", vm.exportRulesJson(), "application/json")
                    }
                }) {
                    Icon(Icons.Outlined.Share, contentDescription = s.exportRulesBtn, tint = CyberCyan)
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
                        Text(s.matchReplaceTitle, style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(s.matchReplaceName) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MatchReplaceTarget.entries.forEach { t ->
                                FilterChip(selected = target == t, onClick = { target = t }, label = { Text(t.label, maxLines = 1) })
                            }
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(value = pattern, onValueChange = { pattern = it }, label = { Text(s.matchReplacePattern) }, textStyle = MonoCodeStyle, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = replacement, onValueChange = { replacement = it }, label = { Text(s.matchReplaceReplacement) }, textStyle = MonoCodeStyle, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = urlFilter, onValueChange = { urlFilter = it }, label = { Text(s.urlFilterRegex) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(s.matchReplaceRegex, style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = isRegex, onCheckedChange = { isRegex = it })
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(value = previewSample, onValueChange = { previewSample = it }, label = { Text(s.matchReplacePreview) }, textStyle = MonoCodeStyle, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Text("${s.matchReplacePreview} → $previewOut", fontFamily = MonoFontFamily, fontSize = 11.sp, color = EmeraldOk)
                        }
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
                        ) { Text(s.addRule, fontWeight = FontWeight.Bold) }
                    }
                }
            }
            if (rules.isEmpty()) {
                item { EmptyStateCard(Icons.Outlined.FindReplace, s.matchReplaceEmpty, s.toolMatchReplaceSub) }
            } else {
                items(rules, key = { it.id }) { rule ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(rule.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (rule.isRegex) PillTag("REGEX", AmberWarn)
                                    val hits = hitCounts[rule.id] ?: 0
                                    if (hits > 0) PillTag("×$hits", EmeraldOk)
                                }
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text("${rule.pattern} → ${rule.replacement}", fontFamily = MonoFontFamily, fontSize = 11.sp, color = CyberCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            IconButton(onClick = { vm.moveMatchReplaceRule(rule, -1) }) {
                                Icon(Icons.Outlined.ArrowUpward, contentDescription = if (s.isRtl) "لأعلى" else "Move up", modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { vm.moveMatchReplaceRule(rule, 1) }) {
                                Icon(Icons.Outlined.ArrowDownward, contentDescription = if (s.isRtl) "لأسفل" else "Move down", modifier = Modifier.size(16.dp))
                            }
                            Switch(checked = rule.enabled, onCheckedChange = { vm.toggleMatchReplaceRule(rule) })
                            IconButton(onClick = { vm.deleteMatchReplaceRule(rule.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = s.delete, tint = CoralRed, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
            if (events.isNotEmpty()) {
                item { Text("${if (s.isRtl) "التنفيذات الأخيرة" else "Recent Rule Hits"} (${events.size})", style = MaterialTheme.typography.titleSmall, color = AmberWarn) }
                items(events.take(8)) { e ->
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text("• [${e.target.label}] ${e.ruleName} on ${e.url}", fontFamily = MonoFontFamily, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun CookieEditorToolScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val s = LocalAppStrings.current
    val cookies by vm.cookies.collectAsStateWithLifecycle()
    var domain by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var secure by remember { mutableStateOf(true) }
    var httpOnly by remember { mutableStateOf(true) }
    var sameSite by remember { mutableStateOf("Lax") }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(title = s.toolCookiesTitle, subtitle = s.toolCookiesSub, onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large, border = BorderStroke(1.dp, BorderSubtle)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(value = domain, onValueChange = { domain = it }, label = { Text(s.cookieDomainLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(s.cookieNameLabel) }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text(s.cookieValueLabel) }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(selected = secure, onClick = { secure = !secure }, label = { Text("Secure", maxLines = 1) })
                            FilterChip(selected = httpOnly, onClick = { httpOnly = !httpOnly }, label = { Text("HttpOnly", maxLines = 1) })
                            FilterChip(selected = sameSite == "Strict", onClick = { sameSite = if (sameSite == "Strict") "Lax" else "Strict" }, label = { Text(sameSite, maxLines = 1) })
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
                        ) { Text(s.save, fontWeight = FontWeight.Bold) }
                    }
                }
            }
            if (cookies.isEmpty()) {
                item { EmptyStateCard(Icons.Outlined.Cookie, s.cookieEmpty, s.toolCookiesSub) }
            } else {
                items(cookies, key = { it.id }) { c ->
                    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, BorderSubtle), modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text("${c.domain} — ${c.name}", style = MaterialTheme.typography.titleSmall)
                                    Text(c.value, fontFamily = MonoFontFamily, fontSize = 11.sp, color = CyberCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        PillTag("Secure", if (c.secure) EmeraldOk else CoralRed)
                                        PillTag("HttpOnly", if (c.httpOnly) EmeraldOk else AmberWarn)
                                        PillTag("SameSite=${c.sameSite}", CyberCyan)
                                    }
                                }
                            }
                            IconButton(onClick = { vm.deleteCookie(c.id) }) { Icon(Icons.Outlined.Delete, contentDescription = s.delete, tint = CoralRed) }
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
    val s = LocalAppStrings.current
    val sessions by vm.sessionPresets.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf("") }
    var headers by remember { mutableStateOf("Authorization: Bearer ") }
    var cookies by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(title = s.toolSessionsTitle, subtitle = s.toolSessionsSub, onBack = onBack)
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large, border = BorderStroke(1.dp, BorderSubtle)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(s.sessionNameLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(value = headers, onValueChange = { headers = it }, label = { Text(s.headersLabel) }, textStyle = MonoCodeStyle, minLines = 2, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = cookies, onValueChange = { cookies = it }, label = { Text("Cookie") }, textStyle = MonoCodeStyle, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                        Button(
                            onClick = {
                                vm.addSessionPreset(name, headers, cookies)
                                name = ""; cookies = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BurpOrange, contentColor = Color(0xFF1A0900)),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text(s.save, fontWeight = FontWeight.Bold) }
                    }
                }
            }
            if (sessions.isEmpty()) {
                item { EmptyStateCard(Icons.Outlined.Key, s.sessionEmpty, s.toolSessionsSub) }
            } else {
                items(sessions, key = { it.id }) { preset ->
                    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, BorderSubtle), modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(preset.name, style = MaterialTheme.typography.titleSmall)
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(preset.headersText.ifBlank { preset.cookiesText }, fontFamily = MonoFontFamily, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = CyberCyan)
                                }
                            }
                            OutlinedButton(onClick = { vm.applySessionToActiveTab(preset) }) { Text(s.apply, maxLines = 1) }
                            IconButton(onClick = { vm.deleteSessionPreset(preset.id) }) { Icon(Icons.Outlined.Delete, contentDescription = s.delete, tint = CoralRed) }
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
    val s = LocalAppStrings.current
    val findings by vm.findings.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val report by vm.generatedReport.collectAsStateWithLifecycle()
    val reportFormat by vm.generatedReportFormat.collectAsStateWithLifecycle()
    var selectedFormat by remember { mutableStateOf("MD") }
    var selectedHistory by remember { mutableStateOf(setOf<Long>()) }

    val shareCurrentReport = {
        val (ext, mime) = when (reportFormat) {
            "HTML" -> "html" to "text/html"
            "JSON" -> "json" to "application/json"
            "CSV" -> "csv" to "text/csv"
            else -> "md" to "text/markdown"
        }
        ShareHelper.shareTextFile(context, "burpdroid_report.$ext", report, mime)
    }

    val exportPdf: () -> Unit = {
        val text = report.ifBlank {
            vm.generateReport("MD", emptySet(), selectedHistory)
            vm.generatedReport.value
        }
        try {
            val doc = android.graphics.pdf.PdfDocument()
            val paint = android.graphics.Paint().apply {
                textSize = 9f
                typeface = android.graphics.Typeface.MONOSPACE
                color = android.graphics.Color.BLACK
            }
            val lines = text.lines().flatMap { if (it.length <= 92) listOf(it) else it.chunked(92) }
            val perPage = 62
            val pageChunks = lines.chunked(perPage).ifEmpty { listOf(listOf("BurpDroid Report (empty)")) }
            pageChunks.forEachIndexed { idx, chunk ->
                val info = android.graphics.pdf.PdfDocument.PageInfo.Builder(595, 842, idx + 1).create()
                val page = doc.startPage(info)
                var y = 38f
                chunk.forEach { ln ->
                    page.canvas.drawText(ln, 28f, y, paint)
                    y += 12.5f
                }
                doc.finishPage(page)
            }
            val outBytes = java.io.ByteArrayOutputStream()
            doc.writeTo(outBytes)
            doc.close()
            ShareHelper.shareBinaryFile(context, "burpdroid_report.pdf", outBytes.toByteArray(), "application/pdf")
        } catch (e: Exception) {
            vm.showToast(e.message ?: "PDF export failed")
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(
            title = s.toolReportsTitle,
            subtitle = s.toolReportsSub,
            onBack = onBack,
            trailing = {
                if (report.isNotBlank()) {
                    IconButton(onClick = shareCurrentReport) {
                        Icon(Icons.Outlined.Share, contentDescription = s.share, tint = CyberCyan)
                    }
                }
            }
        )
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("MD", "HTML", "JSON", "CSV").forEach { fmt ->
                        FilterChip(selected = selectedFormat == fmt, onClick = { selectedFormat = fmt }, label = { Text(fmt, maxLines = 1) })
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { vm.generateReport(selectedFormat, emptySet(), selectedHistory) },
                        colors = ButtonDefaults.buttonColors(containerColor = BurpOrange, contentColor = Color(0xFF1A0900)),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Outlined.Description, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Generate $selectedFormat (${findings.size}/${selectedHistory.size})", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    OutlinedButton(onClick = exportPdf, modifier = Modifier.height(48.dp)) {
                        Text("Export PDF", maxLines = 1)
                    }
                }
            }
            if (history.isNotEmpty()) {
                item { Text(s.reportIncludeHistory, style = MaterialTheme.typography.titleSmall) }
                items(history.take(15), key = { it.id }) { h ->
                    val checked = h.id in selectedHistory
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Checkbox(checked = checked, onCheckedChange = { c ->
                            selectedHistory = if (c) selectedHistory + h.id else selectedHistory - h.id
                        })
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text("${h.method} ${h.url} (${h.statusCode})", fontFamily = MonoFontFamily, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            if (report.isNotBlank()) {
                item { CodePanel(text = report, wrapLines = true, showToolbar = true, copyLabel = s.toolReportsTitle) }
            } else {
                item { Text(s.reportEmpty, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

@Composable
fun ExportImportToolScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = LocalAppStrings.current
    val exported by vm.lastExportResult.collectAsStateWithLifecycle()
    var importJson by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(title = s.toolExportTitle, subtitle = s.toolExportSub, onBack = onBack)
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            scope.launch {
                                val data = vm.exportProjectJson()
                                ShareHelper.shareTextFile(context, "burpdroid_project.json", data, "application/json")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BurpOrange, contentColor = Color(0xFF1A0900)),
                        modifier = Modifier.height(48.dp)
                    ) { Text(s.exportProjectBtn, fontWeight = FontWeight.Bold, maxLines = 1) }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val data = vm.exportRulesJson()
                                ShareHelper.shareTextFile(context, "burpdroid_rules.json", data, "application/json")
                            }
                        },
                        modifier = Modifier.height(48.dp)
                    ) { Text(s.exportRulesBtn, maxLines = 1) }
                }
            }
            item {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = importJson,
                        onValueChange = { importJson = it },
                        label = { Text(s.importJsonLabel) },
                        textStyle = MonoCodeStyle,
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(onClick = { vm.importProjectJson(importJson); importJson = "" }, modifier = Modifier.height(48.dp)) {
                        Text(s.importProjectBtn, maxLines = 1)
                    }
                    OutlinedButton(onClick = { vm.importRulesJson(importJson); importJson = "" }, modifier = Modifier.height(48.dp)) {
                        Text(s.importRulesBtn, maxLines = 1)
                    }
                }
            }
            if (exported.isNotBlank()) {
                item {
                    Text(if (s.isRtl) "معاينة آخر تصدير" else "Last Export Preview", style = MaterialTheme.typography.titleSmall)
                    CodePanel(text = exported.take(4000), language = SyntaxLanguage.JSON, showToolbar = true, copyLabel = "JSON")
                }
            }
        }
    }
}

@Composable
fun PluginsToolScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val s = LocalAppStrings.current
    val plugins by vm.plugins.collectAsStateWithLifecycle()
    val logs by vm.pluginLogs.collectAsStateWithLifecycle()
    var showImportDialog by remember { mutableStateOf(false) }
    var manifestInput by remember {
        mutableStateOf(
            """{
  "id": "user.custom_tagger",
  "name": "Custom Header Logger",
  "version": "1.0",
  "hooks": ["onRequest"],
  "permissions": ["READ_REQUEST_HEADERS", "WRITE_PLUGIN_LOG"]
}"""
        )
    }
    var scriptInput by remember {
        mutableStateOf(
            """function onRequest(ctx) {
  brp.log("Seen " + ctx.method + " " + ctx.url);
  return { log: "ok" };
}"""
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(
            title = s.toolPluginsTitle,
            subtitle = s.toolPluginsSub,
            onBack = onBack,
            trailing = {
                if (logs.isNotEmpty()) {
                    OutlinedButton(onClick = { vm.clearPluginLogs() }) { Text(s.clear, maxLines = 1) }
                }
            }
        )
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text(s.pluginsSandboxNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                Button(
                    onClick = { showImportDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = BurpOrange, contentColor = Color(0xFF1A0900)),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("plugins_import_js_btn")
                ) {
                    Icon(Icons.Outlined.Extension, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.pluginsImportJsBtn, fontWeight = FontWeight.Bold)
                }
            }
            items(plugins, key = { it.plugin.id }) { state ->
                val isJs = state.plugin is com.example.engine.JsSandboxedPlugin
                Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, BorderSubtle), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.Extension, contentDescription = null, tint = if (isJs) BurpOrange else CyberCyan)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${state.plugin.name} v${state.plugin.version}", style = MaterialTheme.typography.titleSmall)
                            Text(state.plugin.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PillTag(if (isJs) "JS SANDBOX" else "KOTLIN", if (isJs) BurpOrange else CyberCyan)
                                PillTag("API v${state.plugin.apiVersion}", CyberCyan)
                                PillTag(state.plugin.author, EmeraldOk)
                                PillTag("Calls: ${state.invocationCount}", BurpOrange)
                            }
                            if (state.plugin.declaredPermissions.isNotEmpty()) {
                                Text(
                                    "Permissions: ${state.plugin.declaredPermissions.joinToString(", ")}",
                                    fontFamily = MonoFontFamily, fontSize = 10.sp, color = AmberWarn
                                )
                            }
                            if (state.plugin is com.example.engine.JsSandboxedPlugin) {
                                if (state.plugin.loadWarnings.isNotEmpty()) {
                                    Text(
                                        "Warnings: ${state.plugin.loadWarnings.joinToString("; ")}",
                                        fontFamily = MonoFontFamily, fontSize = 10.sp, color = CoralRed
                                    )
                                }
                            }
                        }
                        Switch(checked = state.enabled, onCheckedChange = { vm.togglePlugin(state.plugin.id, it) })
                    }
                }
            }
            item {
                CodePanel(
                    text = "// WebView JS Sandbox API (500ms timeout, no file/content/network access)\nfunction onRequest(ctx) {\n  brp.log('seen ' + ctx.method + ' ' + ctx.url);\n  return { headers: ctx.headers, log: 'ok' };\n}\nfunction onResponse(ctx) { return { log: 'status=' + ctx.statusCode }; }",
                    language = SyntaxLanguage.PLAIN,
                    wrapLines = true
                )
            }
            if (logs.isNotEmpty()) {
                item { Text(s.pluginsLogsTitle, style = MaterialTheme.typography.titleSmall) }
                item { CodePanel(text = logs.joinToString("\n"), showToolbar = true) }
            } else {
                item { Text(s.pluginsNoLogs, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }

    if (showImportDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text(s.pluginsImportJsBtn) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = manifestInput,
                            onValueChange = { manifestInput = it },
                            label = { Text("manifest.json") },
                            textStyle = MonoCodeStyle,
                            minLines = 4,
                            maxLines = 7,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = scriptInput,
                            onValueChange = { scriptInput = it },
                            label = { Text("plugin.js") },
                            textStyle = MonoCodeStyle,
                            minLines = 4,
                            maxLines = 7,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.importJsPlugin(manifestInput, scriptInput)
                    showImportDialog = false
                }) { Text(s.importAction) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showImportDialog = false }) { Text(s.cancel) }
            }
        )
    }
}
