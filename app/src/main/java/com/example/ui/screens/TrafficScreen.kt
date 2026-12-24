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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Cable
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.common.BodyViewMode
import com.example.common.HttpDirection
import com.example.common.HttpFormatters
import com.example.common.InterceptAction
import com.example.common.InterceptedMessage
import com.example.data.HttpHistoryEntity
import com.example.ui.MainViewModel
import com.example.ui.components.CodePanel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MethodBadge
import com.example.ui.components.PillTag
import com.example.ui.components.ScopeBadge
import com.example.ui.components.StatusBadge
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BurpOrange
import com.example.ui.theme.CoralRed
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.MonoFontFamily

@Composable
fun TrafficScreen(vm: MainViewModel, modifier: Modifier = Modifier) {
    val s = LocalAppStrings.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val interceptQueue by vm.interceptQueue.collectAsStateWithLifecycle()
    val wsFrames by vm.wsFrames.collectAsStateWithLifecycle()

    val tabs = listOf(
        s.tabHistory,
        if (interceptQueue.isEmpty()) s.tabIntercept else "${s.tabIntercept} (${interceptQueue.size})",
        s.tabSiteMap,
        if (wsFrames.isEmpty()) s.tabWs else "${s.tabWs} (${wsFrames.size})"
    )

    Column(modifier = modifier.fillMaxSize()) {
        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = BurpOrange
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    modifier = Modifier.testTag("traffic_tab_$idx"),
                    text = {
                        Text(
                            text = title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                )
            }
        }
        when (selectedTab) {
            0 -> HistoryTab(vm)
            1 -> InterceptTab(vm)
            2 -> SiteMapTab(vm)
            3 -> WebSocketsTab(vm)
        }
    }
}

@Composable
private fun HistoryTab(vm: MainViewModel) {
    val s = LocalAppStrings.current
    val history by vm.history.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var methodFilter by remember { mutableStateOf("ALL") }
    var scopeOnly by remember { mutableStateOf(false) }
    var selectedItem by remember { mutableStateOf<HttpHistoryEntity?>(null) }

    val filtered = remember(history, query, methodFilter, scopeOnly) {
        history.filter { item ->
            val qOk = query.isBlank() ||
                item.url.contains(query, ignoreCase = true) ||
                item.requestBody.contains(query, ignoreCase = true) ||
                item.responseBody.contains(query, ignoreCase = true) ||
                item.statusCode.toString().contains(query)
            val mOk = methodFilter == "ALL" || item.method.equals(methodFilter, ignoreCase = true)
            val sOk = !scopeOnly || item.inScope
            qOk && mOk && sOk
        }
    }

    if (selectedItem != null) {
        HistoryDetailView(
            item = selectedItem!!,
            onClose = { selectedItem = null },
            onSendToRepeater = { vm.sendToRepeater(it) },
            onSendToIntruder = { vm.sendToIntruder(it) },
            onSendToComparer = { vm.sendToComparer(it.responseBody, toRight = false) }
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(s.searchPlaceholder) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = s.searchPlaceholder) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("history_search_input")
                )
                IconButton(
                    onClick = { vm.clearHistory() },
                    modifier = Modifier.testTag("history_clear_button")
                ) {
                    Icon(Icons.Outlined.DeleteSweep, contentDescription = s.clear, tint = CoralRed)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("ALL", "GET", "POST", "PUT", "DELETE").forEach { m ->
                    FilterChip(
                        selected = methodFilter == m,
                        onClick = { methodFilter = m },
                        label = { Text(m) },
                        modifier = Modifier.testTag("history_filter_$m")
                    )
                }
                FilterChip(
                    selected = scopeOnly,
                    onClick = { scopeOnly = !scopeOnly },
                    label = { Text(s.inScopeChip) },
                    modifier = Modifier.testTag("history_filter_scope")
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (filtered.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Outlined.SwapHoriz,
                    title = s.noHistoryTitle,
                    subtitle = s.noHistorySubtitle
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(filtered, key = { it.id }) { item ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedItem = item }
                                .testTag("history_item_${item.id}")
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    MethodBadge(item.method)
                                    StatusBadge(item.statusCode)
                                    Text(
                                        text = item.host,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (item.inScope) PillTag("SCOPE", EmeraldOk)
                                    Text(
                                        text = "${item.durationMs}ms",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = item.path + if (item.query.isNotEmpty()) "?${item.query}" else "",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 12.sp,
                                    color = CyberCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${item.contentLength} B · ${item.source} · ${if (item.isHttps) "HTTPS" else "HTTP"}",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryDetailView(
    item: HttpHistoryEntity,
    onClose: () -> Unit,
    onSendToRepeater: (HttpHistoryEntity) -> Unit,
    onSendToIntruder: (HttpHistoryEntity) -> Unit,
    onSendToComparer: (HttpHistoryEntity) -> Unit
) {
    var showRequest by remember { mutableStateOf(false) }
    var viewMode by remember { mutableStateOf(BodyViewMode.PRETTY) }

    val displayText = remember(item, showRequest, viewMode) {
        if (showRequest) {
            when (viewMode) {
                BodyViewMode.RAW -> HttpFormatters.formatRawRequest(item.method, item.path, item.requestHeaders, item.requestBody)
                BodyViewMode.PRETTY -> HttpFormatters.formatRawRequest(item.method, item.path, item.requestHeaders, HttpFormatters.prettyPrintBody(item.requestBody))
                BodyViewMode.HEX -> HttpFormatters.toHexDump(HttpFormatters.formatRawRequest(item.method, item.path, item.requestHeaders, item.requestBody))
            }
        } else {
            when (viewMode) {
                BodyViewMode.RAW -> HttpFormatters.formatRawResponse(item.statusCode, item.reasonPhrase, item.responseHeaders, item.responseBody)
                BodyViewMode.PRETTY -> HttpFormatters.formatRawResponse(item.statusCode, item.reasonPhrase, item.responseHeaders, HttpFormatters.prettyPrintBody(item.responseBody, item.contentType))
                BodyViewMode.HEX -> HttpFormatters.toHexDump(HttpFormatters.formatRawResponse(item.statusCode, item.reasonPhrase, item.responseHeaders, item.responseBody))
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = onClose, modifier = Modifier.testTag("history_detail_close")) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close detail")
                }
                MethodBadge(item.method)
                StatusBadge(item.statusCode)
                ScopeBadge(item.inScope)
                Spacer(modifier = Modifier.weight(1f))
                Text("${item.durationMs}ms · ${item.contentLength}B", fontFamily = MonoFontFamily, fontSize = 11.sp)
            }
            Text(
                text = item.url,
                fontFamily = MonoFontFamily,
                fontSize = 12.sp,
                color = CyberCyan
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { onSendToRepeater(item) },
                    modifier = Modifier.weight(1f).testTag("send_to_repeater_button")
                ) {
                    Icon(Icons.Outlined.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Repeater", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onSendToIntruder(item) },
                    modifier = Modifier.weight(1f).testTag("send_to_intruder_button")
                ) {
                    Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Intruder", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onSendToComparer(item) },
                    modifier = Modifier.testTag("send_to_comparer_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.CompareArrows, contentDescription = "Send to Comparer", modifier = Modifier.size(18.dp))
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = showRequest, onClick = { showRequest = true }, label = { Text("Request") })
                FilterChip(selected = !showRequest, onClick = { showRequest = false }, label = { Text("Response") })
                Spacer(modifier = Modifier.weight(1f))
                BodyViewMode.entries.forEach { mode ->
                    FilterChip(
                        selected = viewMode == mode,
                        onClick = { viewMode = mode },
                        label = { Text(mode.label) }
                    )
                }
            }
        }
        item {
            CodePanel(text = displayText)
        }
    }
}

@Composable
private fun InterceptTab(vm: MainViewModel) {
    val s = LocalAppStrings.current
    val enabled by vm.interceptEnabled.collectAsStateWithLifecycle()
    val filter by vm.interceptFilter.collectAsStateWithLifecycle()
    val queue by vm.interceptQueue.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, if (enabled) AmberWarn.copy(alpha = 0.55f) else BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (enabled) s.interceptOnTitle else s.interceptOffTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (enabled) AmberWarn else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = s.interceptDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = { vm.setInterceptEnabled(it) },
                            modifier = Modifier.testTag("intercept_master_switch")
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = filter.interceptRequests,
                            onClick = { vm.updateInterceptFilter(filter.copy(interceptRequests = !filter.interceptRequests)) },
                            label = { Text("Requests") }
                        )
                        FilterChip(
                            selected = filter.interceptResponses,
                            onClick = { vm.updateInterceptFilter(filter.copy(interceptResponses = !filter.interceptResponses)) },
                            label = { Text("Responses") }
                        )
                        FilterChip(
                            selected = filter.inScopeOnly,
                            onClick = { vm.updateInterceptFilter(filter.copy(inScopeOnly = !filter.inScopeOnly)) },
                            label = { Text("In-Scope") }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = filter.urlRegex,
                        onValueChange = { vm.updateInterceptFilter(filter.copy(urlRegex = it)) },
                        label = { Text("URL Regex Filter (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = filter.methodFilter,
                            onValueChange = { vm.updateInterceptFilter(filter.copy(methodFilter = it)) },
                            label = { Text("Methods (GET,POST)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = filter.contentTypeFilter,
                            onValueChange = { vm.updateInterceptFilter(filter.copy(contentTypeFilter = it)) },
                            label = { Text("Content-Type") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (queue.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.PauseCircle,
                    title = if (enabled) "Waiting for Matching Traffic" else "Intercept Queue Clear",
                    subtitle = "Paused requests and responses will appear here for live inspection and editing."
                )
            }
        } else {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.forwardAllIntercepted() }, modifier = Modifier.weight(1f)) {
                        Text("${s.forwardAll} (${queue.size})")
                    }
                    OutlinedButton(onClick = { vm.dropAllIntercepted() }, modifier = Modifier.weight(1f)) {
                        Text(s.dropAll, color = CoralRed)
                    }
                }
            }
            items(queue, key = { it.id }) { msg ->
                InterceptMessageCard(msg = msg, onResolve = vm::resolveIntercept)
            }
        }
    }
}

@Composable
private fun InterceptMessageCard(
    msg: InterceptedMessage,
    onResolve: (String, InterceptAction, String, String) -> Unit
) {
    val s = LocalAppStrings.current
    var headers by remember(msg.id) { mutableStateOf(msg.headersText) }
    var body by remember(msg.id) { mutableStateOf(msg.bodyText) }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillTag(
                    text = if (msg.direction == HttpDirection.REQUEST) "REQUEST" else "RESPONSE ${msg.statusCode}",
                    color = AmberWarn
                )
                MethodBadge(msg.method)
                Text(
                    text = msg.url,
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    color = CyberCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = headers,
                onValueChange = { headers = it },
                label = { Text("Headers") },
                textStyle = MonoCodeStyle,
                minLines = 3,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text("Body") },
                textStyle = MonoCodeStyle,
                minLines = 3,
                maxLines = 10,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onResolve(msg.id, InterceptAction.FORWARD, headers, body) },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldOk, contentColor = Color(0xFF002116)),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("intercept_forward_button")
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(s.forward, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { onResolve(msg.id, InterceptAction.DROP, headers, body) },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralRed, contentColor = Color(0xFF2B0000)),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("intercept_drop_button")
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(s.drop, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SiteMapTab(vm: MainViewModel) {
    val nodes by vm.siteMap.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (nodes.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.AccountTree,
                    title = "Site Map Empty",
                    subtitle = "Hosts and paths are automatically discovered from your captured HTTP history."
                )
            }
        } else {
            items(nodes, key = { "${it.scheme}://${it.host}" }) { node ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PillTag(node.scheme.uppercase(), if (node.scheme == "https") EmeraldOk else CyberCyan)
                            Text(
                                text = node.host,
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = MonoFontFamily,
                                modifier = Modifier.weight(1f)
                            )
                            Text("${node.paths.size} paths", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        node.paths.forEach { p ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, top = 2.dp)
                            ) {
                                Text("├", fontFamily = MonoFontFamily, color = MaterialTheme.colorScheme.outline)
                                StatusBadge(p.lastStatus)
                                Text(
                                    text = p.path,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                PillTag(p.methods.joinToString("/"), BurpOrange)
                                Text("×${p.count}", fontFamily = MonoFontFamily, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WebSocketsTab(vm: MainViewModel) {
    val frames by vm.wsFrames.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (frames.isNotEmpty()) {
            item {
                OutlinedButton(onClick = { vm.clearWsFrames() }) {
                    Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Clear Frames")
                }
            }
        }
        if (frames.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.Cable,
                    title = "No WebSocket Frames",
                    subtitle = "WebSocket upgrades (HTTP 101) tunneled through the local proxy will log opcode, direction, and payload here."
                )
            }
        } else {
            items(frames, key = { it.id }) { f ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            PillTag(f.opcodeName, CyberCyan)
                            PillTag(f.direction, if (f.direction.startsWith("CLIENT")) BurpOrange else EmeraldOk)
                            Text("${f.lengthBytes}B", fontFamily = MonoFontFamily, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(f.url, fontFamily = MonoFontFamily, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        CodePanel(text = f.payloadPreview)
                    }
                }
            }
        }
    }
}
