package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Cable
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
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
import com.example.common.BodyViewMode
import com.example.common.HttpDirection
import com.example.common.HttpFormatters
import com.example.common.InterceptAction
import com.example.common.InterceptedMessage
import com.example.common.ResourceCategory
import com.example.data.HttpHistoryEntity
import com.example.ui.MainViewModel
import com.example.ui.components.CategoryBadge
import com.example.ui.components.CodePanel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MethodBadge
import com.example.ui.components.PillTag
import com.example.ui.components.ScopeBadge
import com.example.ui.components.ShareHelper
import com.example.ui.components.StatusBadge
import com.example.ui.components.SyntaxCodeEditor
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

@Composable
fun TrafficScreen(vm: MainViewModel, modifier: Modifier = Modifier) {
    val s = LocalAppStrings.current
    val selectedTab by vm.trafficTabIndex.collectAsStateWithLifecycle()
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
                    onClick = { vm.setTrafficTabIndex(idx) },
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
    val filter by vm.historyFilter.collectAsStateWithLifecycle()
    val showAllCaptures by vm.showAllCaptures.collectAsStateWithLifecycle()
    val selectedHistoryId by vm.selectedHistoryId.collectAsStateWithLifecycle()
    val syntaxLight by vm.syntaxLightTheme.collectAsStateWithLifecycle()
    var showAdvancedFilters by remember { mutableStateOf(false) }

    val selectedItem = remember(history, selectedHistoryId) {
        selectedHistoryId?.let { id -> history.firstOrNull { it.id == id } }
    }

    val savedPos = remember { vm.getScrollPosition("history_list") }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = savedPos.first,
        initialFirstVisibleItemScrollOffset = savedPos.second
    )
    DisposableEffect(Unit) {
        onDispose {
            vm.saveScrollPosition(
                "history_list",
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset
            )
        }
    }

    val mainCount = remember(history) { history.count { it.starred || it.captureClass != "NOISE" } }
    val noiseHiddenCount = history.size - mainCount
    val filtered = remember(history, filter, showAllCaptures) {
        val showUnfiltered = showAllCaptures || filter.showAllUnfiltered
        history.filter { item ->
            val smartOk = showUnfiltered || item.starred || item.captureClass != "NOISE"
            if (showUnfiltered && filter.search.isBlank() && filter.selectedMethod == "ALL" && !filter.inScopeOnly && filter.selectedStatusClass == "ALL" && filter.selectedCategory == null && filter.mimeFilter.isBlank()) {
                return@filter true
            }
            val q = filter.search.trim()
            val qOk = q.isEmpty() ||
                item.host.contains(q, ignoreCase = true) ||
                item.url.contains(q, ignoreCase = true) ||
                item.requestBody.contains(q, ignoreCase = true) ||
                item.responseBody.contains(q, ignoreCase = true) ||
                item.sourceApp.contains(q, ignoreCase = true) ||
                item.statusCode.toString().contains(q)

            val mOk = filter.selectedMethod == "ALL" ||
                item.method.equals(filter.selectedMethod, ignoreCase = true)

            val sOk = !filter.inScopeOnly || item.inScope

            val statusOk = when (filter.selectedStatusClass) {
                "2xx" -> item.statusCode in 200..299
                "3xx" -> item.statusCode in 300..399
                "4xx" -> item.statusCode in 400..499
                "5xx" -> item.statusCode >= 500
                else -> true
            }

            val cat = ResourceCategory.entries.firstOrNull { it.name == item.resourceCategory }
                ?: ResourceCategory.OTHER
            val staticOk = showUnfiltered || item.starred || !filter.hideStatic || !cat.isStaticOrBackground
            val catOk = filter.selectedCategory == null || cat == filter.selectedCategory

            val mimeQ = filter.mimeFilter.trim()
            val mimeOk = mimeQ.isEmpty() ||
                item.mimeType.contains(mimeQ, ignoreCase = true) ||
                item.contentType.contains(mimeQ, ignoreCase = true)

            smartOk && qOk && mOk && sOk && statusOk && staticOk && catOk && mimeOk
        }
    }

    if (selectedItem != null) {
        HistoryDetailView(
            item = selectedItem,
            defaultLightTheme = syntaxLight,
            onClose = { vm.setSelectedHistoryId(null) },
            onSendToRepeater = { vm.sendToRepeater(it) },
            onSendToIntruder = { vm.sendToIntruder(it) },
            onSendToComparer = { item, right -> vm.sendToComparer(item.responseBody, toRight = right) },
            onToggleStar = { vm.toggleHistoryStar(it) }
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
                    value = filter.search,
                    onValueChange = { q -> vm.updateHistoryFilter { it.copy(search = q, showAllUnfiltered = false) } },
                    placeholder = { Text(s.searchPlaceholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = s.search) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("history_search_input")
                )
                IconButton(
                    onClick = { showAdvancedFilters = !showAdvancedFilters },
                    modifier = Modifier.testTag("history_toggle_adv_filters")
                ) {
                    Icon(
                        Icons.Outlined.FilterList,
                        contentDescription = s.categoryFilterLabel,
                        tint = if (showAdvancedFilters) BurpOrange else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { vm.clearHistory() },
                    modifier = Modifier.testTag("history_clear_button")
                ) {
                    Icon(Icons.Outlined.DeleteSweep, contentDescription = s.clear, tint = CoralRed)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Main Captures vs All Captures tabs (Section 5.13)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !showAllCaptures && !filter.showAllUnfiltered,
                    onClick = {
                        vm.setShowAllCaptures(false)
                        vm.updateHistoryFilter { it.copy(showAllUnfiltered = false) }
                    },
                    label = { Text("${s.tabMainCaptures} ($mainCount)", maxLines = 1) },
                    modifier = Modifier.testTag("history_tab_main_captures")
                )
                FilterChip(
                    selected = showAllCaptures || filter.showAllUnfiltered,
                    onClick = {
                        vm.setShowAllCaptures(true)
                        vm.updateHistoryFilter { it.copy(showAllUnfiltered = true, hideStatic = false) }
                    },
                    label = { Text("${s.tabAllCaptures} (${history.size})", maxLines = 1) },
                    modifier = Modifier.testTag("history_tab_all_captures")
                )
                FilterChip(
                    selected = showAllCaptures || filter.showAllUnfiltered,
                    onClick = {
                        val next = !(showAllCaptures || filter.showAllUnfiltered)
                        vm.setShowAllCaptures(next)
                        vm.updateHistoryFilter {
                            it.copy(
                                showAllUnfiltered = next,
                                hideStatic = if (next) false else it.hideStatic
                            )
                        }
                    },
                    label = { Text(s.showAllCapturesToggle, maxLines = 1) },
                    modifier = Modifier.testTag("history_filter_show_all")
                )
            }
            if (!showAllCaptures && !filter.showAllUnfiltered && noiseHiddenCount > 0) {
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    color = AmberWarn.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            vm.setShowAllCaptures(true)
                            vm.updateHistoryFilter { it.copy(showAllUnfiltered = true, hideStatic = false) }
                        }
                        .testTag("history_noise_hidden_banner")
                ) {
                    Text(
                        text = "$noiseHiddenCount ${s.captureNoiseHiddenBanner}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberWarn,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))

            // Primary scrollable filter bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = filter.hideStatic && !filter.showAllUnfiltered,
                    onClick = {
                        vm.updateHistoryFilter {
                            it.copy(hideStatic = !it.hideStatic, showAllUnfiltered = false)
                        }
                    },
                    label = { Text(s.hideStaticChip, maxLines = 1) },
                    modifier = Modifier.testTag("history_filter_hide_static")
                )
                FilterChip(
                    selected = filter.inScopeOnly && !filter.showAllUnfiltered,
                    onClick = {
                        vm.updateHistoryFilter {
                            it.copy(inScopeOnly = !it.inScopeOnly, showAllUnfiltered = false)
                        }
                    },
                    label = { Text(s.inScopeChip, maxLines = 1) },
                    modifier = Modifier.testTag("history_filter_scope")
                )
                listOf("ALL", "GET", "POST", "PUT", "DELETE", "OPTIONS").forEach { m ->
                    FilterChip(
                        selected = !filter.showAllUnfiltered && filter.selectedMethod == m,
                        onClick = {
                            vm.updateHistoryFilter { it.copy(selectedMethod = m, showAllUnfiltered = false) }
                        },
                        label = { Text(if (m == "ALL") s.all else m, maxLines = 1) },
                        modifier = Modifier.testTag("history_filter_$m")
                    )
                }
            }

            // Advanced filters: Status code class + Resource Category + MIME
            if (showAdvancedFilters) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${s.statusFilterLabel}:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    listOf("ALL", "2xx", "3xx", "4xx", "5xx").forEach { st ->
                        FilterChip(
                            selected = !filter.showAllUnfiltered && filter.selectedStatusClass == st,
                            onClick = {
                                vm.updateHistoryFilter { it.copy(selectedStatusClass = st, showAllUnfiltered = false) }
                            },
                            label = { Text(if (st == "ALL") s.all else st, maxLines = 1) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${s.categoryFilterLabel}:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilterChip(
                        selected = filter.selectedCategory == null && !filter.showAllUnfiltered,
                        onClick = {
                            vm.updateHistoryFilter { it.copy(selectedCategory = null, showAllUnfiltered = false) }
                        },
                        label = { Text(s.all, maxLines = 1) }
                    )
                    ResourceCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = !filter.showAllUnfiltered && filter.selectedCategory == cat,
                            onClick = {
                                vm.updateHistoryFilter { it.copy(selectedCategory = cat, showAllUnfiltered = false) }
                            },
                            label = { Text(if (s.isRtl) cat.labelAr else cat.labelEn, maxLines = 1) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = filter.mimeFilter,
                    onValueChange = { mime -> vm.updateHistoryFilter { it.copy(mimeFilter = mime, showAllUnfiltered = false) } },
                    placeholder = { Text(s.mimeFilterPlaceholder, maxLines = 1) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${filtered.size} / ${history.size} ${s.historyCountShown}",
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))

            if (filtered.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Outlined.SwapHoriz,
                    title = s.noHistoryTitle,
                    subtitle = s.noHistorySubtitle
                )
            } else {
                LazyColumn(
                    state = listState,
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
                                .clickable { vm.setSelectedHistoryId(item.id) }
                                .testTag("history_item_${item.id}")
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    MethodBadge(item.method)
                                    StatusBadge(item.statusCode)
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = item.host,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    CategoryBadge(item.resourceCategory)
                                    Text(
                                        text = "${item.durationMs}ms",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = item.path + if (item.query.isNotEmpty()) "?${item.query}" else "",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 12.sp,
                                        color = CyberCyan,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (item.inScope) PillTag(s.inScopeBadge, EmeraldOk)
                                    if (item.sourceApp.isNotBlank()) PillTag(item.sourceApp, BurpOrange)
                                    if (item.captureClass == "NOISE") {
                                        PillTag(if (s.isRtl) "ضوضاء" else "NOISE", AmberWarn)
                                    }
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = buildString {
                                                append("${item.contentLength} B · ${item.source} · ${if (item.isHttps) "HTTPS" else "HTTP"}")
                                                if (item.mimeType.isNotBlank()) append(" · ${item.mimeType}")
                                            },
                                            fontFamily = MonoFontFamily,
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { vm.toggleHistoryStar(item) },
                                        modifier = Modifier.testTag("history_star_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = if (item.starred) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                                            contentDescription = if (item.starred) s.unstarRequest else s.starRequest,
                                            tint = if (item.starred) BurpOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (item.captureClass == "NOISE" && item.captureReason.isNotBlank()) {
                                    Text(
                                        text = "${s.captureReasonPrefix} ${item.captureReason}",
                                        fontSize = 9.sp,
                                        color = AmberWarn,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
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
private fun HistoryDetailView(
    item: HttpHistoryEntity,
    defaultLightTheme: Boolean,
    onClose: () -> Unit,
    onSendToRepeater: (HttpHistoryEntity) -> Unit,
    onSendToIntruder: (HttpHistoryEntity) -> Unit,
    onSendToComparer: (HttpHistoryEntity, Boolean) -> Unit,
    onToggleStar: (HttpHistoryEntity) -> Unit
) {
    BackHandler(onBack = onClose)
    val s = LocalAppStrings.current
    val context = LocalContext.current
    var showRequest by remember { mutableStateOf(false) }
    var viewMode by remember { mutableStateOf(BodyViewMode.PRETTY) }

    val displayText = remember(item, showRequest, viewMode) {
        if (showRequest) {
            val fullPath = item.path + if (item.query.isNotEmpty()) "?${item.query}" else ""
            when (viewMode) {
                BodyViewMode.RAW -> HttpFormatters.formatRawRequest(item.method, fullPath, item.requestHeaders, item.requestBody)
                BodyViewMode.PRETTY -> HttpFormatters.formatRawRequest(item.method, fullPath, item.requestHeaders, HttpFormatters.prettyPrintBody(item.requestBody))
                BodyViewMode.HEX -> HttpFormatters.toHexDump(HttpFormatters.formatRawRequest(item.method, fullPath, item.requestHeaders, item.requestBody))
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                IconButton(onClick = onClose, modifier = Modifier.testTag("history_detail_close")) {
                    Icon(Icons.Outlined.Close, contentDescription = s.close)
                }
                IconButton(onClick = { onToggleStar(item) }, modifier = Modifier.testTag("history_detail_star")) {
                    Icon(
                        imageVector = if (item.starred) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (item.starred) s.unstarRequest else s.starRequest,
                        tint = if (item.starred) BurpOrange else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                MethodBadge(item.method)
                StatusBadge(item.statusCode)
                ScopeBadge(item.inScope)
                CategoryBadge(item.resourceCategory)
                val classColor = when (item.captureClass) {
                    "MEANINGFUL" -> EmeraldOk
                    "NOISE" -> AmberWarn
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val classLabel = when (item.captureClass) {
                    "MEANINGFUL" -> if (s.isRtl) "مهم" else "MEANINGFUL"
                    "NOISE" -> if (s.isRtl) "ضوضاء" else "NOISE"
                    else -> if (s.isRtl) "غير محدد" else "UNKNOWN"
                }
                PillTag(classLabel, classColor)
                if (item.sourceApp.isNotBlank()) PillTag(item.sourceApp, BurpOrange)
                Text("${item.durationMs}ms · ${item.contentLength}B", fontFamily = MonoFontFamily, fontSize = 11.sp)
            }
            if (item.captureReason.isNotBlank()) {
                Text(
                    text = "${s.captureReasonPrefix} ${item.captureReason}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.captureClass == "NOISE") AmberWarn else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                )
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = item.url,
                    fontFamily = MonoFontFamily,
                    fontSize = 12.sp,
                    color = CyberCyan
                )
            }
        }
        // Horizontally scrollable action toolbar (Issue 6)
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                OutlinedButton(
                    onClick = { onSendToRepeater(item) },
                    modifier = Modifier.testTag("send_to_repeater_button")
                ) {
                    Icon(Icons.Outlined.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(s.sendToRepeater, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onSendToIntruder(item) },
                    modifier = Modifier.testTag("send_to_intruder_button")
                ) {
                    Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(s.sendToIntruder, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onSendToComparer(item, false) },
                    modifier = Modifier.testTag("send_to_comparer_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(s.diffLeft, maxLines = 1)
                }
                OutlinedButton(onClick = { onSendToComparer(item, true) }) {
                    Icon(Icons.AutoMirrored.Outlined.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(s.diffRight, maxLines = 1)
                }
                OutlinedButton(onClick = { ShareHelper.copyToClipboard(context, if (showRequest) s.requestTab else s.responseTab, displayText) }) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(s.copy, maxLines = 1)
                }
            }
        }
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                FilterChip(selected = showRequest, onClick = { showRequest = true }, label = { Text(s.requestTab, maxLines = 1) })
                FilterChip(selected = !showRequest, onClick = { showRequest = false }, label = { Text(s.responseTab, maxLines = 1) })
                Spacer(modifier = Modifier.width(6.dp))
                BodyViewMode.entries.forEach { mode ->
                    FilterChip(
                        selected = viewMode == mode,
                        onClick = { viewMode = mode },
                        label = { Text(mode.label, maxLines = 1) }
                    )
                }
            }
        }
        item {
            CodePanel(
                text = displayText,
                language = if (viewMode == BodyViewMode.HEX) SyntaxLanguage.PLAIN else SyntaxLanguage.HTTP,
                contentType = if (showRequest) "" else item.contentType,
                showToolbar = true,
                showLineNumbers = true,
                defaultLightTheme = defaultLightTheme,
                copyLabel = if (showRequest) s.requestTab else s.responseTab
            )
        }
    }
}

@Composable
private fun InterceptTab(vm: MainViewModel) {
    val s = LocalAppStrings.current
    val enabled by vm.interceptEnabled.collectAsStateWithLifecycle()
    val filter by vm.interceptFilter.collectAsStateWithLifecycle()
    val queue by vm.interceptQueue.collectAsStateWithLifecycle()
    val showAllCaptures by vm.showAllCaptures.collectAsStateWithLifecycle()
    val syntaxLight by vm.syntaxLightTheme.collectAsStateWithLifecycle()

    val visibleQueue = remember(queue, showAllCaptures) {
        if (showAllCaptures) queue
        else queue.filter { it.matchedExplicitRule || it.captureClass != com.example.common.CaptureClass.NOISE }
    }

    val savedPos = remember { vm.getScrollPosition("intercept_tab") }
    val listState = rememberLazyListState(savedPos.first, savedPos.second)
    DisposableEffect(Unit) {
        onDispose { vm.saveScrollPosition("intercept_tab", listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) }
    }

    LazyColumn(
        state = listState,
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
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        FilterChip(
                            selected = filter.interceptRequests,
                            onClick = { vm.updateInterceptFilter(filter.copy(interceptRequests = !filter.interceptRequests)) },
                            label = { Text(s.interceptRequests, maxLines = 1) }
                        )
                        FilterChip(
                            selected = filter.interceptResponses,
                            onClick = { vm.updateInterceptFilter(filter.copy(interceptResponses = !filter.interceptResponses)) },
                            label = { Text(s.interceptResponses, maxLines = 1) }
                        )
                        FilterChip(
                            selected = filter.inScopeOnly,
                            onClick = { vm.updateInterceptFilter(filter.copy(inScopeOnly = !filter.inScopeOnly)) },
                            label = { Text(s.inScopeChip, maxLines = 1) }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = filter.urlRegex,
                        onValueChange = { vm.updateInterceptFilter(filter.copy(urlRegex = it)) },
                        label = { Text(s.urlFilterRegex) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = filter.methodFilter,
                            onValueChange = { vm.updateInterceptFilter(filter.copy(methodFilter = it)) },
                            label = { Text(s.methodFilterHint) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = filter.contentTypeFilter,
                            onValueChange = { vm.updateInterceptFilter(filter.copy(contentTypeFilter = it)) },
                            label = { Text(s.contentTypeFilter) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !showAllCaptures,
                    onClick = { vm.setShowAllCaptures(false) },
                    label = { Text("${s.tabMainCaptures} (${queue.count { it.matchedExplicitRule || it.captureClass != com.example.common.CaptureClass.NOISE }})", maxLines = 1) },
                    modifier = Modifier.testTag("intercept_tab_main_captures")
                )
                FilterChip(
                    selected = showAllCaptures,
                    onClick = { vm.setShowAllCaptures(true) },
                    label = { Text("${s.tabAllCaptures} (${queue.size})", maxLines = 1) },
                    modifier = Modifier.testTag("intercept_tab_all_captures")
                )
                FilterChip(
                    selected = showAllCaptures,
                    onClick = { vm.setShowAllCaptures(!showAllCaptures) },
                    label = { Text(s.showAllCapturesToggle, maxLines = 1) }
                )
            }
        }

        if (visibleQueue.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.PauseCircle,
                    title = s.queueEmptyTitle,
                    subtitle = s.queueEmptySubtitle
                )
            }
        } else {
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    OutlinedButton(onClick = { vm.forwardAllIntercepted() }) {
                        Text("${s.forwardAll} (${queue.size})", maxLines = 1)
                    }
                    OutlinedButton(onClick = { vm.dropAllIntercepted() }) {
                        Text(s.dropAll, color = CoralRed, maxLines = 1)
                    }
                }
            }
            items(visibleQueue, key = { it.id }) { msg ->
                InterceptMessageCard(
                    msg = msg,
                    lightTheme = syntaxLight,
                    onResolve = { id, action, headers, body, method, url, toRepeater ->
                        vm.resolveIntercept(id, action, headers, body, method, url, toRepeater)
                    },
                    onCopyToRepeater = { id, headers, body, method, url ->
                        vm.copyInterceptToRepeater(id, headers, body, method, url)
                    }
                )
            }
        }
    }
}

@Composable
private fun InterceptMessageCard(
    msg: InterceptedMessage,
    lightTheme: Boolean,
    onResolve: (String, InterceptAction, String, String, String?, String?, Boolean) -> Unit,
    onCopyToRepeater: (String, String, String, String?, String?) -> Unit
) {
    val s = LocalAppStrings.current
    val isReq = msg.direction == HttpDirection.REQUEST
    var method by remember(msg.id) { mutableStateOf(msg.method) }
    var url by remember(msg.id) { mutableStateOf(msg.url) }
    var headers by remember(msg.id) { mutableStateOf(msg.headersText) }
    var body by remember(msg.id) { mutableStateOf(msg.bodyText) }
    var methodMenuOpen by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                PillTag(
                    text = if (isReq) s.requestTab.uppercase() else "${s.responseTab.uppercase()} ${msg.statusCode}",
                    color = AmberWarn
                )
                CategoryBadge(msg.resourceCategory.name)
                if (msg.sourceApp.isNotBlank()) PillTag(msg.sourceApp, BurpOrange)
            }

            if (isReq) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier
                                .height(54.dp)
                                .clickable { methodMenuOpen = true }
                                .padding(horizontal = 10.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) { MethodBadge(method) }
                        }
                        DropdownMenu(expanded = methodMenuOpen, onDismissRequest = { methodMenuOpen = false }) {
                            listOf("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS").forEach { m ->
                                DropdownMenuItem(
                                    text = { Text(m, fontFamily = MonoFontFamily) },
                                    onClick = { method = m; methodMenuOpen = false }
                                )
                            }
                        }
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = url,
                            onValueChange = { url = it },
                            label = { Text(s.targetUrl) },
                            textStyle = MonoCodeStyle,
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("intercept_url_input")
                        )
                    }
                }
            } else {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = "${msg.method} ${msg.url}",
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        color = CyberCyan,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            SyntaxCodeEditor(
                value = headers,
                onValueChange = { headers = it },
                label = s.headersLabel,
                language = SyntaxLanguage.HTTP,
                lightTheme = lightTheme,
                minHeight = 96.dp,
                maxLines = 10,
                testTag = "intercept_headers_input"
            )
            SyntaxCodeEditor(
                value = body,
                onValueChange = { body = it },
                label = s.bodyLabel,
                language = SyntaxLanguage.AUTO,
                lightTheme = lightTheme,
                minHeight = 96.dp,
                maxLines = 12,
                testTag = "intercept_body_input"
            )

            // Horizontally scrollable action buttons (Forward, Drop, Send to Repeater)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                Button(
                    onClick = {
                        onResolve(msg.id, InterceptAction.FORWARD, headers, body, method, url, false)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldOk, contentColor = Color(0xFF002116)),
                    modifier = Modifier.height(48.dp).testTag("intercept_forward_button")
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(s.forward, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                Button(
                    onClick = {
                        onResolve(msg.id, InterceptAction.DROP, headers, body, method, url, false)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralRed, contentColor = Color(0xFF2B0000)),
                    modifier = Modifier.height(48.dp).testTag("intercept_drop_button")
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(s.drop, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onCopyToRepeater(msg.id, headers, body, method, url) },
                    modifier = Modifier.height(48.dp).testTag("intercept_send_repeater_button")
                ) {
                    Icon(Icons.Outlined.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(s.sendToRepeater, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun SiteMapTab(vm: MainViewModel) {
    val s = LocalAppStrings.current
    val nodes by vm.siteMap.collectAsStateWithLifecycle()
    val savedPos = remember { vm.getScrollPosition("sitemap_tab") }
    val listState = rememberLazyListState(savedPos.first, savedPos.second)
    DisposableEffect(Unit) {
        onDispose { vm.saveScrollPosition("sitemap_tab", listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (nodes.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.AccountTree,
                    title = s.siteMapEmptyTitle,
                    subtitle = s.siteMapEmptySubtitle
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
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = node.host,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = MonoFontFamily
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            Text("${node.paths.size}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        node.paths.forEach { p ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, top = 2.dp)
                            ) {
                                Text("├", fontFamily = MonoFontFamily, color = MaterialTheme.colorScheme.outline)
                                StatusBadge(p.lastStatus)
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = p.path,
                                        fontFamily = MonoFontFamily,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                PillTag(p.methods.joinToString("/"), BurpOrange)
                                Text("×${p.count}", fontFamily = MonoFontFamily, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (p.contentTypes.isNotEmpty() || p.sourceApps.isNotEmpty()) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = buildString {
                                            if (p.contentTypes.isNotEmpty()) append(p.contentTypes.joinToString(", "))
                                            if (p.sourceApps.isNotEmpty()) {
                                                if (isNotEmpty()) append(" · ")
                                                append(p.sourceApps.joinToString(", "))
                                            }
                                        },
                                        fontFamily = MonoFontFamily,
                                        fontSize = 9.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(start = 24.dp)
                                    )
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
private fun WebSocketsTab(vm: MainViewModel) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val frames by vm.wsFrames.collectAsStateWithLifecycle()
    val syntaxLight by vm.syntaxLightTheme.collectAsStateWithLifecycle()
    var wsQuery by remember { mutableStateOf("") }
    var dirFilter by remember { mutableStateOf("ALL") }

    val filtered = remember(frames, wsQuery, dirFilter) {
        frames.filter { f ->
            val dOk = dirFilter == "ALL" || f.direction.startsWith(dirFilter)
            val qOk = wsQuery.isBlank() || f.url.contains(wsQuery, true) || f.payloadPreview.contains(wsQuery, true) || f.opcodeName.contains(wsQuery, true)
            dOk && qOk
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (frames.isNotEmpty()) {
            item {
                OutlinedTextField(
                    value = wsQuery,
                    onValueChange = { wsQuery = it },
                    placeholder = { Text(s.search) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("ALL", "CLIENT", "SERVER").forEach { d ->
                        FilterChip(
                            selected = dirFilter == d,
                            onClick = { dirFilter = d },
                            label = { Text(if (d == "ALL") s.all else d, maxLines = 1) }
                        )
                    }
                    OutlinedButton(onClick = {
                        val txt = filtered.joinToString("\n") { "[${it.direction}] ${it.opcodeName} ${it.url} (${it.lengthBytes}B): ${it.payloadPreview}" }
                        ShareHelper.shareTextFile(context, "burpdroid_ws_frames.txt", txt, "text/plain")
                    }) {
                        Text(s.export, maxLines = 1)
                    }
                    OutlinedButton(onClick = { vm.clearWsFrames() }) {
                        Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(s.clear, maxLines = 1)
                    }
                }
            }
        }
        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.Cable,
                    title = s.wsEmptyTitle,
                    subtitle = s.wsEmptySubtitle
                )
            }
        } else {
            items(filtered, key = { it.id }) { f ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            PillTag(f.opcodeName, CyberCyan)
                            PillTag(f.direction, if (f.direction.startsWith("CLIENT")) BurpOrange else EmeraldOk)
                            Text("${f.lengthBytes}B", fontFamily = MonoFontFamily, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(f.url, fontFamily = MonoFontFamily, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        CodePanel(text = f.payloadPreview, defaultLightTheme = syntaxLight)
                    }
                }
            }
        }
    }
}
