package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.common.ScopeEngine
import com.example.data.HttpHistoryEntity
import com.example.ui.MainNavDestination
import com.example.ui.MainViewModel
import com.example.ui.components.CodePanel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MethodBadge
import com.example.ui.components.PillTag
import com.example.ui.components.ScopeBadge
import com.example.ui.components.ShareHelper
import com.example.ui.components.StatusBadge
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private data class UnifiedLogRow(
    val id: String,
    val source: String, // HTTP, WS, AUDIT
    val level: String,
    val title: String,
    val detail: String,
    val timestamp: Long,
    val method: String = "",
    val isNoise: Boolean = false,
    val noiseReason: String = ""
)

@Composable
fun LoggerToolScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val history by vm.history.collectAsStateWithLifecycle()
    val wsFrames by vm.wsFrames.collectAsStateWithLifecycle()
    val auditLogs by vm.auditLogs.collectAsStateWithLifecycle()
    val showAllCaptures by vm.showAllCaptures.collectAsStateWithLifecycle()

    var paused by remember { mutableStateOf(false) }
    var sourceFilter by remember { mutableStateOf("ALL") }
    var query by remember { mutableStateOf("") }
    var frozenSnapshot by remember { mutableStateOf<List<UnifiedLogRow>>(emptyList()) }

    val liveEvents = remember(history, wsFrames, auditLogs) {
        buildList {
            history.take(150).forEach { h ->
                add(
                    UnifiedLogRow(
                        id = "h_${h.id}",
                        source = "HTTP",
                        level = h.statusCode.toString(),
                        title = "${h.host}${h.path}",
                        detail = "${h.durationMs}ms · ${h.contentLength}B · ${h.sourceApp.ifBlank { h.source }}",
                        timestamp = h.timestamp,
                        method = h.method,
                        isNoise = !h.starred && h.captureClass == "NOISE",
                        noiseReason = h.captureReason
                    )
                )
            }
            wsFrames.take(100).forEach { w ->
                add(UnifiedLogRow("w_${w.id}", "WS", w.opcodeName, "${w.direction} ${w.url}", "${w.lengthBytes}B · ${w.payloadPreview.take(80)}", w.timestamp))
            }
            auditLogs.take(100).forEach { a ->
                add(UnifiedLogRow("a_${a.id}", "AUDIT", a.level, a.category, "${a.message} ${a.url}".trim(), a.timestamp))
            }
        }.sortedByDescending { it.timestamp }
    }

    val activeEvents = if (paused) frozenSnapshot else liveEvents
    val filtered = remember(activeEvents, sourceFilter, query, showAllCaptures) {
        activeEvents.filter { ev ->
            val capOk = showAllCaptures || !ev.isNoise
            val srcOk = sourceFilter == "ALL" || ev.source == sourceFilter
            val qOk = query.isBlank() || ev.title.contains(query, true) || ev.detail.contains(query, true) || ev.level.contains(query, true) || ev.method.contains(query, true)
            capOk && srcOk && qOk
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(
            title = s.toolLoggerTitle,
            subtitle = s.toolLoggerSub,
            onBack = onBack,
            trailing = {
                IconButton(onClick = {
                    val text = filtered.joinToString("\n") { "[${it.source}][${it.level}] ${it.title} — ${it.detail}" }
                    ShareHelper.shareTextFile(context, "burpdroid_logger.txt", text, "text/plain")
                }) {
                    Icon(Icons.Outlined.Share, contentDescription = s.export, tint = CyberCyan)
                }
            }
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(s.search) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("logger_search_input")
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = !showAllCaptures,
                        onClick = { vm.setShowAllCaptures(false) },
                        label = { Text("${s.tabMainCaptures} (${activeEvents.count { !it.isNoise }})", maxLines = 1) },
                        modifier = Modifier.testTag("logger_tab_main_captures")
                    )
                    FilterChip(
                        selected = showAllCaptures,
                        onClick = { vm.setShowAllCaptures(true) },
                        label = { Text("${s.tabAllCaptures} (${activeEvents.size})", maxLines = 1) },
                        modifier = Modifier.testTag("logger_tab_all_captures")
                    )
                    FilterChip(
                        selected = showAllCaptures,
                        onClick = { vm.setShowAllCaptures(!showAllCaptures) },
                        label = { Text(s.showAllCapturesToggle, maxLines = 1) }
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = paused,
                        onClick = {
                            if (!paused) frozenSnapshot = liveEvents
                            paused = !paused
                        },
                        label = { Text(if (paused) "Resume" else "Pause", maxLines = 1) }
                    )
                    listOf("ALL", "HTTP", "WS", "AUDIT").forEach { src ->
                        FilterChip(
                            selected = sourceFilter == src,
                            onClick = { sourceFilter = src },
                            label = { Text(if (src == "ALL") s.all else src, maxLines = 1) }
                        )
                    }
                    OutlinedButton(onClick = {
                        vm.clearAuditLogs()
                        vm.clearWsFrames()
                    }) { Text(s.clear, maxLines = 1) }
                }
            }
            if (filtered.isEmpty()) {
                item { Text(s.noAuditEvents, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items(filtered, key = { it.id }) { ev ->
                    val accent = when (ev.source) {
                        "HTTP" -> CyberCyan
                        "WS" -> BurpOrange
                        else -> if (ev.level == "BLOCKED") CoralRed else EmeraldOk
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                if (ev.method.isNotBlank()) MethodBadge(ev.method)
                                PillTag(ev.source, accent)
                                PillTag(ev.level, if (ev.level == "BLOCKED" || ev.level.startsWith("5")) CoralRed else AmberWarn)
                                if (ev.isNoise) PillTag(if (s.isRtl) "ضوضاء" else "NOISE", AmberWarn)
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(ev.title, fontFamily = MonoFontFamily, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(ev.detail, fontFamily = MonoFontFamily, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            if (ev.isNoise && ev.noiseReason.isNotBlank()) {
                                Text("${s.captureReasonPrefix} ${ev.noiseReason}", fontSize = 9.sp, color = AmberWarn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GlobalSearchToolScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val s = LocalAppStrings.current
    val history by vm.history.collectAsStateWithLifecycle()
    val findings by vm.findings.collectAsStateWithLifecycle()
    val repeaterTabs by vm.repeaterTabs.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    var methodFilter by remember { mutableStateOf("ALL") }
    var scopeFilter by remember { mutableStateOf("ALL") }

    val q = query.trim()
    val histHits = remember(history, q, methodFilter) {
        if (q.isEmpty()) emptyList()
        else history.filter { h ->
            (methodFilter == "ALL" || h.method.equals(methodFilter, true)) &&
                (h.url.contains(q, true) || h.requestHeaders.contains(q, true) || h.responseHeaders.contains(q, true) ||
                    h.requestBody.contains(q, true) || h.responseBody.contains(q, true) || h.statusCode.toString().contains(q))
        }.take(30)
    }
    val findingHits = remember(findings, q) {
        if (q.isEmpty()) emptyList()
        else findings.filter { it.title.contains(q, true) || it.url.contains(q, true) || it.evidence.contains(q, true) || it.cweId.contains(q, true) }.take(20)
    }
    val tabHits = remember(repeaterTabs, q) {
        if (q.isEmpty()) emptyList()
        else repeaterTabs.mapIndexedNotNull { idx, t ->
            if (t.title.contains(q, true) || t.url.contains(q, true) || t.bodyText.contains(q, true)) idx to t else null
        }
    }
    val noteHits = remember(notes, q) {
        if (q.isEmpty()) emptyList()
        else notes.filter { it.title.contains(q, true) || it.contentMarkdown.contains(q, true) || it.tags.contains(q, true) }.take(20)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(title = s.toolGlobalSearchTitle, subtitle = s.toolGlobalSearchSub, onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(s.searchPlaceholder) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = s.search) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("global_search_input")
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("ALL", "HISTORY", "FINDINGS", "REPEATER", "NOTES").forEach { src ->
                        FilterChip(selected = scopeFilter == src, onClick = { scopeFilter = src }, label = { Text(src, maxLines = 1) })
                    }
                    listOf("ALL", "GET", "POST", "PUT", "DELETE").forEach { m ->
                        FilterChip(selected = methodFilter == m, onClick = { methodFilter = m }, label = { Text(m, maxLines = 1) })
                    }
                }
            }
            if (q.isEmpty()) {
                item { Text("Enter a keyword, hostname, header, CWE, or note tag.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                if ((scopeFilter == "ALL" || scopeFilter == "HISTORY") && histHits.isNotEmpty()) {
                    item { Text("HTTP History (${histHits.size})", style = MaterialTheme.typography.titleSmall, color = CyberCyan) }
                    items(histHits, key = { "gh_${it.id}" }) { h ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier.fillMaxWidth().clickable {
                                vm.setSelectedHistoryId(h.id)
                                vm.setTrafficTabIndex(0)
                                vm.navigateTo(MainNavDestination.TRAFFIC)
                            }
                        ) {
                            Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                MethodBadge(h.method)
                                StatusBadge(h.statusCode)
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(h.url, fontFamily = MonoFontFamily, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                if ((scopeFilter == "ALL" || scopeFilter == "FINDINGS") && findingHits.isNotEmpty()) {
                    item { Text("Findings (${findingHits.size})", style = MaterialTheme.typography.titleSmall, color = CoralRed) }
                    items(findingHits, key = { "gf_${it.id}" }) { f ->
                        Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, BorderSubtle), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("[${f.severity}] ${f.title}", style = MaterialTheme.typography.titleSmall)
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(f.url, fontFamily = MonoFontFamily, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                if ((scopeFilter == "ALL" || scopeFilter == "REPEATER") && tabHits.isNotEmpty()) {
                    item { Text("Repeater Tabs (${tabHits.size})", style = MaterialTheme.typography.titleSmall, color = BurpOrange) }
                    items(tabHits, key = { "gr_${it.first}" }) { (idx, t) ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier.fillMaxWidth().clickable {
                                vm.selectRepeaterTab(idx)
                                vm.navigateTo(MainNavDestination.REPEATER)
                            }
                        ) {
                            Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                MethodBadge(t.method)
                                Text(t.title, style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                }
                if ((scopeFilter == "ALL" || scopeFilter == "NOTES") && noteHits.isNotEmpty()) {
                    item { Text("Notes (${noteHits.size})", style = MaterialTheme.typography.titleSmall, color = EmeraldOk) }
                    items(noteHits, key = { "gn_${it.id}" }) { n ->
                        Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, BorderSubtle), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(n.title, style = MaterialTheme.typography.titleSmall)
                                Text(n.contentMarkdown, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NotesEvidenceToolScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val notes by vm.notes.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()

    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var attachmentUri by remember { mutableStateOf("") }
    var linkedHistoryId by remember { mutableStateOf<Long?>(null) }
    var filterQuery by remember { mutableStateOf("") }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) attachmentUri = uri.toString()
    }

    val filtered = remember(notes, filterQuery) {
        if (filterQuery.isBlank()) notes
        else notes.filter { it.title.contains(filterQuery, true) || it.contentMarkdown.contains(filterQuery, true) || it.tags.contains(filterQuery, true) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(
            title = s.toolNotesTitle,
            subtitle = s.toolNotesSub,
            onBack = onBack,
            trailing = {
                if (notes.isNotEmpty()) {
                    IconButton(onClick = {
                        val md = notes.joinToString("\n\n---\n\n") { n ->
                            "# ${n.title}\nTags: ${n.tags}\n${if (n.attachmentUri.isNotBlank()) "Attachment: ${n.attachmentUri}\n" else ""}\n${n.contentMarkdown}"
                        }
                        ShareHelper.shareTextFile(context, "burpdroid_notes.md", md, "text/markdown")
                    }) {
                        Icon(Icons.Outlined.Share, contentDescription = s.export, tint = CyberCyan)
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
                Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large, border = BorderStroke(1.dp, BorderSubtle), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Note title") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("note_title_input"))
                        OutlinedTextField(value = tags, onValueChange = { tags = it }, label = { Text("Tags (comma separated)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Markdown notes & evidence") }, minLines = 3, maxLines = 8, modifier = Modifier.fillMaxWidth().testTag("note_body_input"))
                        if (history.isNotEmpty()) {
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(selected = linkedHistoryId == null, onClick = { linkedHistoryId = null }, label = { Text("No link", maxLines = 1) })
                                history.take(5).forEach { h ->
                                    FilterChip(
                                        selected = linkedHistoryId == h.id,
                                        onClick = { linkedHistoryId = h.id },
                                        label = { Text("${h.method} ${h.path.take(12)}", maxLines = 1) }
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (attachmentUri.isBlank()) "Attach Photo" else "Photo Linked", maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    vm.addNote(title, body, tags, linkedHistoryId, attachmentUri)
                                    title = ""; body = ""; tags = ""; attachmentUri = ""; linkedHistoryId = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = BurpOrange, contentColor = Color(0xFF1A0900)),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("note_save_btn")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(s.save, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            item {
                OutlinedTextField(value = filterQuery, onValueChange = { filterQuery = it }, placeholder = { Text(s.search) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            items(filtered, key = { it.id }) { n ->
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, BorderSubtle), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text(n.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            IconButton(onClick = { vm.deleteNote(n.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = s.delete, tint = CoralRed, modifier = Modifier.size(18.dp))
                            }
                        }
                        if (n.tags.isNotBlank()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                n.tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { PillTag(it, CyberCyan) }
                            }
                        }
                        if (n.attachmentUri.isNotBlank()) {
                            PillTag("Photo Attached", EmeraldOk)
                        }
                        Text(n.contentMarkdown, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
fun ApiWorkspaceToolScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val s = LocalAppStrings.current
    val history by vm.history.collectAsStateWithLifecycle()
    var bearerToken by remember { mutableStateOf("") }
    var openApiText by remember { mutableStateOf("") }

    val groupedEndpoints = remember(history) {
        history.groupBy { "${it.method} ${it.scheme}://${it.host}${it.path.ifBlank { "/" }}" }
            .map { (key, list) ->
                val sample = list.first()
                val params = list.flatMap { h ->
                    h.query.split("&").mapNotNull { kv -> kv.substringBefore("=").takeIf { it.isNotBlank() } }
                }.toSet()
                Triple(sample, list.size, params)
            }
            .sortedByDescending { it.second }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(title = s.toolApiWorkspaceTitle, subtitle = s.toolApiWorkspaceSub, onBack = onBack)
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large, border = BorderStroke(1.dp, BorderSubtle), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(value = bearerToken, onValueChange = { bearerToken = it }, label = { Text("Bearer Token Helper (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = openApiText, onValueChange = { openApiText = it }, label = { Text(s.openApiHint) }, textStyle = MonoCodeStyle, minLines = 2, maxLines = 6, modifier = Modifier.fillMaxWidth())
                        }
                        Button(onClick = {
                            val n = vm.importOpenApiSpec(openApiText)
                            if (n > 0) openApiText = "" else vm.showToast("No endpoints parsed")
                        }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text(s.importOpenApi) }
                    }
                }
            }
            item { Text("Discovered Endpoints (${groupedEndpoints.size})", style = MaterialTheme.typography.titleSmall) }
            if (groupedEndpoints.isEmpty()) {
                item { EmptyStateCard(Icons.Outlined.Search, s.siteMapEmptyTitle, s.siteMapEmptySubtitle) }
            } else {
                items(groupedEndpoints, key = { "${it.first.method}_${it.first.host}_${it.first.path}" }) { (sample, count, params) ->
                    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, BorderSubtle), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                MethodBadge(sample.method)
                                StatusBadge(sample.statusCode)
                                PillTag("×$count", CyberCyan)
                                Spacer(Modifier.weight(1f))
                                OutlinedButton(onClick = {
                                    val hdrs = if (bearerToken.isNotBlank()) "${sample.requestHeaders}\nAuthorization: Bearer ${bearerToken.trim()}".trim() else sample.requestHeaders
                                    vm.sendRawToRepeater(sample.method, sample.url, hdrs, sample.requestBody)
                                }) { Text(s.sendToRepeater, maxLines = 1) }
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text("${sample.scheme}://${sample.host}${sample.path}", fontFamily = MonoFontFamily, fontSize = 11.sp, color = CyberCyan)
                                if (params.isNotEmpty()) {
                                    Text("Query params: ${params.joinToString(", ")}", fontFamily = MonoFontFamily, fontSize = 10.sp, color = AmberWarn)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SessionInspectorToolScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val s = LocalAppStrings.current
    val history by vm.history.collectAsStateWithLifecycle()

    val authEntries = remember(history) {
        history.mapNotNull { h ->
            val authLines = h.requestHeaders.lines().filter {
                it.startsWith("Authorization:", true) || it.startsWith("Cookie:", true) ||
                    it.startsWith("X-CSRF", true) || it.startsWith("X-API-Key", true)
            }
            val setCookies = h.responseHeaders.lines().filter { it.startsWith("Set-Cookie:", true) }
            if (authLines.isEmpty() && setCookies.isEmpty()) null
            else Triple(h, authLines, setCookies)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(title = s.toolSessionInspectorTitle, subtitle = s.toolSessionInspectorSub, onBack = onBack)
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (authEntries.isEmpty()) {
                item { Text("No Authorization, Cookie, CSRF, or Set-Cookie headers observed in history yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items(authEntries, key = { it.first.id }) { (h, reqAuth, setCookies) ->
                    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, BorderSubtle), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                MethodBadge(h.method)
                                StatusBadge(h.statusCode)
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(h.host + h.path, fontFamily = MonoFontFamily, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            reqAuth.forEach { ln ->
                                val key = ln.substringBefore(":")
                                val valPart = ln.substringAfter(":", "").trim()
                                val redacted = if (valPart.length > 10) "${valPart.take(6)}…${valPart.takeLast(4)}" else "****"
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text("REQ $key: $redacted", fontFamily = MonoFontFamily, fontSize = 10.sp, color = CyberCyan)
                                }
                            }
                            setCookies.forEach { sc ->
                                val low = sc.lowercase()
                                val missingFlags = buildList {
                                    if (!low.contains("httponly")) add("HttpOnly")
                                    if (!low.contains("secure")) add("Secure")
                                    if (!low.contains("samesite")) add("SameSite")
                                }
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    PillTag(sc.substringAfter(":").trim().substringBefore("="), BurpOrange)
                                    if (missingFlags.isEmpty()) PillTag("Flags OK", EmeraldOk)
                                    else missingFlags.forEach { PillTag("Missing $it", CoralRed) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class WorkflowStepDef(
    val id: String,
    val label: String,
    val method: String,
    val url: String,
    val status: String = "IDLE"
)

@Composable
fun WorkflowsToolScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val s = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val scopeRules by vm.scopeRuleModels.collectAsStateWithLifecycle()

    var newLabel by remember { mutableStateOf("Health Check") }
    var newMethod by remember { mutableStateOf("GET") }
    var newUrl by remember { mutableStateOf("http://127.0.0.1:8080/health") }
    var steps by remember {
        mutableStateOf(
            listOf(
                WorkflowStepDef("1", "Probe Health", "GET", "http://127.0.0.1:8080/health"),
                WorkflowStepDef("2", "Probe API Info", "GET", "http://127.0.0.1:8080/api/info")
            )
        )
    }
    var runJob by remember { mutableStateOf<Job?>(null) }
    val running = runJob?.isActive == true

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(title = s.toolWorkflowsTitle, subtitle = s.toolWorkflowsSub, onBack = onBack)
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large, border = BorderStroke(1.dp, BorderSubtle), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = newLabel, onValueChange = { newLabel = it }, label = { Text("Step name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(value = newMethod, onValueChange = { newMethod = it.uppercase() }, label = { Text(s.methodLabel) }, singleLine = true, modifier = Modifier.weight(0.4f))
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                OutlinedTextField(value = newUrl, onValueChange = { newUrl = it }, label = { Text(s.targetUrl) }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = {
                                if (newUrl.isNotBlank()) {
                                    steps = steps + WorkflowStepDef(java.util.UUID.randomUUID().toString(), newLabel.ifBlank { "Step" }, newMethod.ifBlank { "GET" }, newUrl.trim())
                                }
                            }, modifier = Modifier.height(48.dp)) { Text(s.add, maxLines = 1) }
                            Button(
                                onClick = {
                                    if (running) {
                                        runJob?.cancel()
                                        runJob = null
                                    } else {
                                        runJob = scope.launch {
                                            for (i in steps.indices) {
                                                val step = steps[i]
                                                val eval = ScopeEngine.evaluate(step.url, scopeRules)
                                                if (!eval.isInScope) {
                                                    steps = steps.mapIndexed { idx, st -> if (idx == i) st.copy(status = "BLOCKED (OOS)") else st }
                                                    continue
                                                }
                                                steps = steps.mapIndexed { idx, st -> if (idx == i) st.copy(status = "RUNNING") else st }
                                                val res = vm.container.replayEngine.send(step.method, step.url, "Accept: */*", "", source = "WORKFLOW", recordHistory = true)
                                                val label = if (res.success) "${res.statusCode} (${res.durationMs}ms)" else "ERR: ${res.errorMessage?.take(24)}"
                                                steps = steps.mapIndexed { idx, st -> if (idx == i) st.copy(status = label) else st }
                                            }
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = if (running) CoralRed else BurpOrange, contentColor = Color(0xFF1A0900)),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("workflow_run_btn")
                            ) {
                                Icon(if (running) Icons.Outlined.Stop else Icons.Outlined.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(if (running) s.stop else "Run Sequence", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            items(steps, key = { it.id }) { st ->
                val inScope = ScopeEngine.evaluate(st.url, scopeRules).isInScope
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, BorderSubtle), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                MethodBadge(st.method)
                                Text(st.label, style = MaterialTheme.typography.titleSmall)
                                ScopeBadge(inScope)
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(st.url, fontFamily = MonoFontFamily, fontSize = 10.sp, color = CyberCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            PillTag(st.status, when {
                                st.status.startsWith("2") -> EmeraldOk
                                st.status.contains("BLOCK") || st.status.startsWith("ERR") -> CoralRed
                                st.status == "RUNNING" -> AmberWarn
                                else -> CyberCyan
                            })
                        }
                        IconButton(onClick = { steps = steps.filterNot { it.id == st.id } }) {
                            Icon(Icons.Outlined.Delete, contentDescription = s.delete, tint = CoralRed, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
