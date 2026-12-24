package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.engine.RootState
import com.example.ui.MainViewModel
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
import kotlinx.coroutines.launch

@Composable
fun RootToolsScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = LocalAppStrings.current

    val rootStatus by vm.rootStatus.collectAsStateWithLifecycle()
    val cfg by vm.proxyConfig.collectAsStateWithLifecycle()
    val apps by vm.launchableApps.collectAsStateWithLifecycle()
    val redirected by vm.redirectedApps.collectAsStateWithLifecycle()
    val logs by vm.rootCommandLogs.collectAsStateWithLifecycle()

    var appSearch by remember { mutableStateOf("") }
    var proxyHost by remember(cfg.bindHost) { mutableStateOf(cfg.bindHost) }
    var proxyPortStr by remember(cfg.port) { mutableStateOf(cfg.port.toString()) }

    LaunchedEffect(Unit) {
        vm.detectRoot()
        vm.loadLaunchableApps()
    }

    val isGranted = rootStatus.state == RootState.GRANTED
    val statusColor = when (rootStatus.state) {
        RootState.GRANTED -> EmeraldOk
        RootState.AVAILABLE_NOT_GRANTED -> AmberWarn
        RootState.DENIED -> CoralRed
        RootState.NOT_ROOTED -> Color(0xFF94A3B8)
        RootState.UNKNOWN -> CyberCyan
    }
    val filteredApps = remember(apps, appSearch) {
        if (appSearch.isBlank()) apps.take(30)
        else apps.filter {
            it.label.contains(appSearch, ignoreCase = true) ||
                it.packageName.contains(appSearch, ignoreCase = true)
        }.take(30)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(
            title = s.rootTitle,
            subtitle = s.rootSubtitle,
            onBack = onBack,
            trailing = {
                IconButton(onClick = { vm.detectRoot() }, modifier = Modifier.testTag("root_detect_icon_btn")) {
                    Icon(Icons.Outlined.Refresh, contentDescription = s.rootDetectBtn)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Root Status & Permission Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null, tint = statusColor)
                                Text(s.rootStatusLabel, style = MaterialTheme.typography.titleMedium)
                            }
                            PillTag(rootStatus.state.name, statusColor)
                        }
                        if (rootStatus.suPath.isNotBlank()) {
                            Text("Binary: ${rootStatus.suPath}", fontFamily = MonoFontFamily, fontSize = 11.sp, color = CyberCyan)
                        }
                        if (rootStatus.magiskVersion.isNotBlank()) {
                            Text("Magisk: ${rootStatus.magiskVersion}", fontFamily = MonoFontFamily, fontSize = 11.sp, color = EmeraldOk)
                        }
                        if (rootStatus.uidLine.isNotBlank()) {
                            Text(rootStatus.uidLine, fontFamily = MonoFontFamily, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (rootStatus.state == RootState.NOT_ROOTED) {
                            Text(s.rootNotRootedMsg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else if (rootStatus.state == RootState.DENIED) {
                            Text(s.rootDeniedMsg, style = MaterialTheme.typography.bodySmall, color = CoralRed)
                        } else if (rootStatus.detailMessage.isNotBlank()) {
                            Text(rootStatus.detailMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { vm.requestRoot() },
                                colors = ButtonDefaults.buttonColors(containerColor = BurpOrange, contentColor = Color(0xFF1A0900)),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("root_request_btn")
                            ) {
                                Text(s.rootRequestBtn, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { vm.detectRoot() },
                                modifier = Modifier.height(48.dp).testTag("root_recheck_btn")
                            ) {
                                Text(s.rootDetectBtn, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // System Global HTTP Proxy Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(s.rootSystemProxyTitle, style = MaterialTheme.typography.titleMedium)
                            if (rootStatus.systemProxyValue.isNotBlank()) {
                                PillTag(rootStatus.systemProxyValue, EmeraldOk)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = proxyHost,
                                onValueChange = { proxyHost = it },
                                label = { Text(s.bindHost) },
                                singleLine = true,
                                modifier = Modifier.weight(1.4f)
                            )
                            OutlinedTextField(
                                value = proxyPortStr,
                                onValueChange = { proxyPortStr = it },
                                label = { Text(s.port) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { vm.applyRootSystemProxy(proxyHost, proxyPortStr.toIntOrNull() ?: cfg.port) },
                                enabled = isGranted,
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldOk, contentColor = Color(0xFF002116)),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("root_apply_proxy_btn")
                            ) {
                                Text(s.rootApplyProxy, fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { vm.clearRootSystemProxy() },
                                enabled = isGranted,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("root_clear_proxy_btn")
                            ) {
                                Text(s.rootClearProxy, maxLines = 1, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // System CA Certificate Card (Works for Magisk module export even WITHOUT live root!)
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Security, contentDescription = null, tint = CyberCyan)
                            Text(s.rootCaTitle, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            if (rootStatus.tempCaInstalled) {
                                PillTag("MOUNTED", EmeraldOk)
                            }
                        }
                        Text(
                            text = if (s.isRtl) {
                                "متوافق مع مخزن Android 14+ Conscrypt APEX. التثبيت المؤقت (tmpfs) يختفي تلقائياً عند إعادة التشغيل، أو صدّر وحدة Magisk (.zip) لتثبيت نظيف قابل للإزالة."
                            } else {
                                "Android 14+ Conscrypt APEX aware. Temp CA mount uses tmpfs (vanishes on reboot), or export a flashable Magisk module (.zip) for clean reversible systemless trust."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { vm.installTempSystemCa() },
                                enabled = isGranted,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("root_mount_ca_btn")
                            ) {
                                Text(s.rootInstallTempCa, maxLines = 1, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { vm.removeTempSystemCa() },
                                enabled = isGranted,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("root_unmount_ca_btn")
                            ) {
                                Text(s.rootRemoveTempCa, maxLines = 1, fontSize = 12.sp)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val pair = vm.buildMagiskCaModuleZip()
                                    if (pair != null) {
                                        ShareHelper.shareBinaryFile(context, pair.first, pair.second, "application/zip")
                                    } else {
                                        vm.showToast("Root CA not initialized yet")
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("root_export_magisk_zip_btn")
                        ) {
                            Icon(Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(s.rootExportMagiskModule)
                        }
                    }
                }
            }

            // One-tap Restore All
            if (isGranted) {
                item {
                    OutlinedButton(
                        onClick = { vm.restoreAllRootChanges() },
                        border = BorderStroke(1.dp, CoralRed.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("root_restore_all_btn")
                    ) {
                        Icon(Icons.Outlined.Restore, contentDescription = null, tint = CoralRed)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(s.rootCleanupAll, color = CoralRed, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Per-App iptables Redirection
            item {
                SectionHeader(
                    title = "${s.rootPerAppTitle} (${redirected.size})",
                    trailing = {
                        if (redirected.isNotEmpty()) {
                            OutlinedButton(onClick = { vm.clearAllAppRedirects() }, enabled = isGranted) {
                                Text(s.rootClearIptables, fontSize = 11.sp)
                            }
                        }
                    }
                )
            }
            item {
                OutlinedTextField(
                    value = appSearch,
                    onValueChange = { appSearch = it },
                    placeholder = { Text(s.searchPlaceholder) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("root_app_search")
                )
            }
            items(filteredApps, key = { "${it.packageName}:${it.uid}" }) { entry ->
                val isRedirected = redirected.any { it.uid == entry.uid }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (isRedirected) BurpOrange.copy(alpha = 0.6f) else BorderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = isGranted) {
                            if (isRedirected) vm.disableAppRedirect(entry.uid)
                            else vm.enableAppRedirect(entry, proxyPortStr.toIntOrNull() ?: cfg.port)
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${entry.packageName} · uid=${entry.uid}", fontFamily = MonoFontFamily, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Switch(
                            checked = isRedirected,
                            enabled = isGranted,
                            onCheckedChange = { checked ->
                                if (checked) vm.enableAppRedirect(entry, proxyPortStr.toIntOrNull() ?: cfg.port)
                                else vm.disableAppRedirect(entry.uid)
                            }
                        )
                    }
                }
            }

            // Live Root Command Log
            item {
                SectionHeader(
                    title = s.rootLogTitle,
                    trailing = {
                        if (logs.isNotEmpty()) {
                            IconButton(onClick = { vm.clearRootLogs() }) {
                                Icon(Icons.Outlined.DeleteSweep, contentDescription = s.clear, tint = CoralRed)
                            }
                        }
                    }
                )
            }
            if (logs.isEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        Text("No root commands executed yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                items(logs, key = { it.id }) { log ->
                    val ok = log.exitCode == 0
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                PillTag("exit=${log.exitCode}", if (ok) EmeraldOk else CoralRed)
                                Text(log.command, fontFamily = MonoFontFamily, fontSize = 10.sp, color = CyberCyan, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            }
                            if (log.stdout.isNotBlank()) {
                                Text(log.stdout, fontFamily = MonoFontFamily, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface)
                            }
                            if (log.stderr.isNotBlank()) {
                                Text(log.stderr, fontFamily = MonoFontFamily, fontSize = 10.sp, color = CoralRed)
                            }
                        }
                    }
                }
            }
        }
    }
}
