package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.MainNavDestination
import com.example.ui.MainViewModel
import com.example.ui.ToolScreen
import com.example.ui.components.MetricCard
import com.example.ui.components.PillTag
import com.example.ui.components.SectionHeader
import com.example.ui.components.ShareHelper
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BurpOrange
import com.example.ui.theme.CoralRed
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SurfaceElevated
import kotlinx.coroutines.launch

@Composable
fun DashboardScreen(vm: MainViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = LocalAppStrings.current

    val isRunning by vm.proxyRunning.collectAsStateWithLifecycle()
    val statusText by vm.proxyStatusText.collectAsStateWithLifecycle()
    val config by vm.proxyConfig.collectAsStateWithLifecycle()
    val activeConns by vm.activeConnections.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val interceptQueue by vm.interceptQueue.collectAsStateWithLifecycle()
    val interceptedCount by vm.interceptedCount.collectAsStateWithLifecycle()
    val findings by vm.findings.collectAsStateWithLifecycle()
    val scopeRules by vm.scopeRules.collectAsStateWithLifecycle()
    val auditLogs by vm.auditLogs.collectAsStateWithLifecycle()
    val projects by vm.projects.collectAsStateWithLifecycle()
    val activeProjectId by vm.activeProjectId.collectAsStateWithLifecycle()
    val caFingerprint by vm.caFingerprint.collectAsStateWithLifecycle()
    val caHealth by vm.caHealth.collectAsStateWithLifecycle()
    val leafResult by vm.lastLeafVerification.collectAsStateWithLifecycle()
    val redirectedApps by vm.redirectedApps.collectAsStateWithLifecycle()
    var showVerifyLeafDialog by remember { mutableStateOf(false) }
    var leafHostInput by remember { mutableStateOf("localhost") }

    val savedPos = remember { vm.getScrollPosition("dashboard") }
    val listState = rememberLazyListState(savedPos.first, savedPos.second)
    DisposableEffect(Unit) {
        onDispose { vm.saveScrollPosition("dashboard", listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) }
    }

    val activeProjectName = projects.firstOrNull { it.id == activeProjectId }?.name ?: "Default Lab"
    val enabledIncludeCount = scopeRules.count { it.enabled && it.isInclude }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        vm.toggleProxy()
    }

    val onToggleProxyClick = {
        if (!isRunning && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            vm.toggleProxy()
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = "BurpDroid",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            PillTag(text = activeProjectName, color = CyberCyan)
                            PillTag(
                                text = "$enabledIncludeCount ${s.scopeRulesSuffix}",
                                color = if (enabledIncludeCount > 0) EmeraldOk else AmberWarn
                            )
                        }
                    }
                    IconButton(
                        onClick = { vm.openTool(ToolScreen.SETTINGS) },
                        modifier = Modifier.testTag("dashboard_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = s.settings,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Hero Proxy Control Card
            item {
                ProxyHeroCard(
                    isRunning = isRunning,
                    endpoint = "${config.bindHost}:${config.port}",
                    statusText = statusText,
                    activeConns = activeConns,
                    interceptPending = interceptQueue.size,
                    redirectedCount = redirectedApps.size,
                    onToggle = onToggleProxyClick
                )
            }

            // KPI Stats Grid (2x2)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricCard(
                            label = s.historyLabel,
                            value = history.size.toString(),
                            icon = Icons.Outlined.SwapHoriz,
                            accent = CyberCyan,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            label = s.interceptedLabel,
                            value = interceptedCount.toString(),
                            icon = Icons.Outlined.PauseCircle,
                            accent = AmberWarn,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricCard(
                            label = s.findingsLabel,
                            value = findings.size.toString(),
                            icon = Icons.Outlined.Security,
                            accent = CoralRed,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            label = s.inScopeHits,
                            value = history.count { it.inScope }.toString(),
                            icon = Icons.Outlined.VerifiedUser,
                            accent = EmeraldOk,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Local CA Certificate Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Shield,
                                    contentDescription = s.localRootCa,
                                    tint = BurpOrange,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = s.localRootCa,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            PillTag(text = "RSA-2048", color = EmeraldOk)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = "SHA-256: ${caFingerprint.take(47)}${if (caFingerprint.length > 47) "…" else ""}",
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            caHealth?.let { h ->
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Serial: ${h.serialHex} · SHA-1: ${h.fingerprintSha1.take(29)}… · Leaf cache: ${h.cachedLeafHostsCount}",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2
                                )
                                Text(
                                    text = "Valid: ${h.validFrom.take(16)} → ${h.validUntil.take(16)}",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    color = if (h.isCurrentlyValid) EmeraldOk else CoralRed,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = h.trustNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AmberWarn
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val pem = vm.getCaPem()
                                        ShareHelper.shareTextFile(context, "burpdroid_ca.pem", pem, "application/x-pem-file")
                                    }
                                },
                                modifier = Modifier.testTag("export_ca_button")
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(s.exportPem, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { showVerifyLeafDialog = true },
                                modifier = Modifier.testTag("verify_leaf_ca_button")
                            ) {
                                Icon(Icons.Outlined.VerifiedUser, contentDescription = s.caVerifyLeafBtn, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(s.caVerifyLeafBtn, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { ShareHelper.copyToClipboard(context, "CA SHA-256", caFingerprint) },
                                modifier = Modifier.testTag("copy_ca_fp_button")
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = s.copy, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(s.copy, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { vm.regenerateCa() },
                                modifier = Modifier.testTag("regen_ca_button")
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = s.regenerateCa, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(s.regenerateCa, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Quick Actions (horizontally scrollable so labels never truncate/crowd)
            item { SectionHeader(title = s.quickLaunch) }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(s.toolBrowserTitle, Icons.Outlined.Language, CyberCyan, "browser") {
                        vm.openTool(ToolScreen.WEBVIEW_BROWSER)
                    }
                    QuickActionTile(s.toolAppInterceptTitle, Icons.Outlined.Apps, BurpOrange, "apps") {
                        vm.openTool(ToolScreen.APP_INTERCEPTION)
                    }
                    QuickActionTile(s.navRepeater, Icons.Outlined.Radar, AmberWarn, "repeater") {
                        vm.navigateTo(MainNavDestination.REPEATER)
                    }
                    QuickActionTile(s.toolQuettaTitle, Icons.Outlined.Security, EmeraldOk, "quetta") {
                        vm.openTool(ToolScreen.QUETTA_EXTENSION)
                    }
                    QuickActionTile(s.toolRootTitle, Icons.Outlined.Code, CoralRed, "root") {
                        vm.openTool(ToolScreen.ROOT_FEATURES)
                    }
                }
            }

            // Safety Scope Reminder if empty
            if (enabledIncludeCount == 0) {
                item {
                    Surface(
                        color = AmberWarn.copy(alpha = 0.09f),
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.navigateTo(MainNavDestination.SCOPE) }
                            .testTag("scope_warning_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = AmberWarn)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(s.scopeEmptyTitle, style = MaterialTheme.typography.titleSmall, color = AmberWarn)
                                Text(s.scopeEmptySubtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // Recent Audit Log
            item { SectionHeader(title = s.recentAuditTitle) }
            if (auditLogs.isEmpty()) {
                item {
                    Text(
                        text = s.noAuditEvents,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            } else {
                items(auditLogs.take(6), key = { it.id }) { log ->
                    val levelColor = when (log.level) {
                        "BLOCKED" -> CoralRed
                        "WARN" -> AmberWarn
                        else -> CyberCyan
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PillTag(text = log.level, color = levelColor)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = log.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (log.url.isNotBlank()) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = log.url,
                                            fontFamily = MonoFontFamily,
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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

    if (showVerifyLeafDialog) {
        AlertDialog(
            onDismissRequest = { showVerifyLeafDialog = false },
            title = { Text(s.caVerifyLeafBtn) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = leafHostInput,
                            onValueChange = { leafHostInput = it },
                            label = { Text(s.caVerifyHostHint) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        leafResult?.let { lr ->
                            val ok = lr.signedByRootCa && lr.validDates && lr.matchesSan
                            Surface(
                                color = (if (ok) EmeraldOk else CoralRed).copy(alpha = 0.1f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (ok) EmeraldOk else CoralRed),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("${lr.host} — ${if (ok) "VERIFIED" else "CHECK FAILED"}", fontWeight = FontWeight.Bold, color = if (ok) EmeraldOk else CoralRed, fontSize = 12.sp)
                                    Text("Signed by Root CA: ${lr.signedByRootCa} · Valid Dates: ${lr.validDates} · SAN Match: ${lr.matchesSan}", fontFamily = MonoFontFamily, fontSize = 10.sp)
                                    Text("SANs: ${lr.sanEntries.joinToString(", ")}", fontFamily = MonoFontFamily, fontSize = 10.sp)
                                    Text("Serial: ${lr.serialHex}", fontFamily = MonoFontFamily, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { vm.verifyLeafHost(leafHostInput) }) {
                    Text(s.caVerifyLeafBtn)
                }
            },
            dismissButton = {
                TextButton(onClick = { showVerifyLeafDialog = false }) {
                    Text(s.close)
                }
            }
        )
    }
}

@Composable
private fun ProxyHeroCard(
    isRunning: Boolean,
    endpoint: String,
    statusText: String,
    activeConns: Int,
    interceptPending: Int,
    redirectedCount: Int,
    onToggle: () -> Unit
) {
    val s = LocalAppStrings.current
    val pulse = rememberInfiniteTransition(label = "proxy_pulse")
    val scale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = if (isRunning) 1.45f else 1f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "pulse_scale"
    )
    val accent = if (isRunning) EmeraldOk else BurpOrange

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        border = BorderStroke(1.dp, accent.copy(alpha = if (isRunning) 0.55f else 0.35f)),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        listOf(
                            accent.copy(alpha = 0.16f),
                            SurfaceElevated,
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .padding(18.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(18.dp)) {
                            if (isRunning) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .scale(scale)
                                        .clip(CircleShape)
                                        .background(EmeraldOk.copy(alpha = 0.25f))
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (isRunning) EmeraldOk else Color(0xFF64748B))
                            )
                        }
                        Column {
                            Text(
                                text = if (isRunning) s.proxyActive else s.proxyStandby,
                                style = MaterialTheme.typography.labelMedium,
                                color = accent
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = endpoint,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onToggle,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRunning) CoralRed else BurpOrange,
                            contentColor = if (isRunning) Color(0xFF2B0000) else Color(0xFF1A0900)
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("proxy_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (isRunning) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                            contentDescription = if (isRunning) s.stop else s.start,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isRunning) s.stop else s.start, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PillTag(text = if (isRunning) s.active else s.standby, color = if (isRunning) EmeraldOk else Color(0xFF94A3B8))
                    PillTag(text = "$activeConns ${s.connectionsSuffix}", color = CyberCyan)
                    if (interceptPending > 0) {
                        PillTag(text = "$interceptPending ${s.pausedSuffix}", color = AmberWarn)
                    }
                    if (redirectedCount > 0) {
                        PillTag(text = "$redirectedCount ${s.appRedirectBadge}", color = BurpOrange)
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    label: String,
    icon: ImageVector,
    accent: Color,
    tagSuffix: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .widthIn(min = 104.dp)
            .height(78.dp)
            .clickable(onClick = onClick)
            .testTag("quick_action_$tagSuffix"),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = accent, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
