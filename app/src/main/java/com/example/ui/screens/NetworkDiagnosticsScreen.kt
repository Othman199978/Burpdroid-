package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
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
import com.example.engine.TunnelState
import com.example.ui.MainViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MetricCard
import com.example.ui.components.PillTag
import com.example.ui.components.ShareHelper
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BurpOrange
import com.example.ui.theme.CoralRed
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.MonoFontFamily

@Composable
fun NetworkDiagnosticsScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val snap by vm.diagnosticsSnapshot.collectAsStateWithLifecycle()

    val stateColor = when (snap.tunnelState) {
        TunnelState.ACTIVE -> EmeraldOk
        TunnelState.STARTING, TunnelState.STOPPING -> AmberWarn
        TunnelState.FAILED -> CoralRed
        TunnelState.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(
            title = s.networkDiagnosticsTitle,
            subtitle = s.networkDiagnosticsSub,
            onBack = onBack,
            trailing = {
                IconButton(
                    onClick = {
                        ShareHelper.shareTextFile(
                            context,
                            "burpdroid_network_diagnostics.txt",
                            snap.exportText(),
                            "text/plain"
                        )
                    },
                    modifier = Modifier.testTag("diagnostics_export_btn")
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = s.diagnosticsExportBtn, tint = CyberCyan)
                }
            }
        )
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().widthIn(max = 860.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.large,
                        border = BorderStroke(1.dp, stateColor.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                PillTag(if (s.isRtl) snap.tunnelState.labelAr else snap.tunnelState.labelEn, stateColor)
                                PillTag("DNS ${snap.dnsResolver}", CyberCyan)
                                if (snap.captureAllMode) PillTag(s.vpnCaptureAllLabel, AmberWarn)
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(snap.routeSummary, fontFamily = MonoFontFamily, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                                if (snap.boundAddresses.isNotEmpty()) {
                                    Text(
                                        "Bound: ${snap.boundAddresses.joinToString(", ")}",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 10.sp,
                                        color = CyberCyan
                                    )
                                }
                            }
                            if (snap.lastError.isNotBlank()) {
                                Text(snap.lastError, style = MaterialTheme.typography.bodySmall, color = CoralRed)
                            }
                            if (snap.vpnConflictDetected) {
                                OutlinedButton(
                                    onClick = {
                                        runCatching { context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS)) }
                                    }
                                ) {
                                    Text(s.vpnConflictOpenSettings)
                                }
                            }
                        }
                    }
                }

                if (snap.privateDnsWarning) {
                    item {
                        Surface(
                            color = AmberWarn.copy(alpha = 0.1f),
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = AmberWarn, modifier = Modifier.size(18.dp))
                                Text(s.diagnosticsPrivateDnsWarn, style = MaterialTheme.typography.bodySmall, color = AmberWarn)
                            }
                        }
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        MetricCard("Req / 60s", snap.capturedLastMinute.toString(), Icons.Outlined.NetworkCheck, CyberCyan, Modifier.weight(1f))
                        MetricCard("QUIC Drop", snap.droppedQuicCount.toString(), Icons.Outlined.WarningAmber, AmberWarn, Modifier.weight(1f))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        MetricCard("DNS (53)", snap.interceptedDnsCount.toString(), Icons.Outlined.NetworkCheck, EmeraldOk, Modifier.weight(1f))
                        MetricCard("TLS Fail", snap.tlsFailureCount.toString(), Icons.Outlined.WarningAmber, CoralRed, Modifier.weight(1f))
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        Button(
                            onClick = {
                                ShareHelper.shareTextFile(
                                    context,
                                    "burpdroid_network_diagnostics.txt",
                                    snap.exportText(),
                                    "text/plain"
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BurpOrange, contentColor = Color(0xFF1A0900)),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.diagnosticsExportBtn, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        OutlinedButton(onClick = { vm.clearDiagnostics() }, modifier = Modifier.height(48.dp)) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.clear, maxLines = 1)
                        }
                    }
                }

                if (snap.perAppStats.isNotEmpty()) {
                    items(snap.perAppStats.values.sortedBy { it.packageName }, key = { "stat_${it.packageName}" }) { st ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(st.packageName, fontFamily = MonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        "req=${st.capturedRequests} · quicDrop=${st.droppedQuicPackets} · dns=${st.dnsQueries} · tls=${st.tlsSuccess}/${st.tlsFailures}",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (st.lastTlsReason.isNotBlank()) {
                                        Text(st.lastTlsReason, fontFamily = MonoFontFamily, fontSize = 10.sp, color = CoralRed, maxLines = 2)
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = s.diagnosticsKnownLimits,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (snap.recentEvents.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Outlined.NetworkCheck,
                            title = s.networkDiagnosticsTitle,
                            subtitle = s.noAuditEvents
                        )
                    }
                } else {
                    items(snap.recentEvents, key = { it.id }) { ev ->
                        val color = when (ev.category) {
                            "TLS_FAIL", "ERROR" -> CoralRed
                            "QUIC_DROP" -> AmberWarn
                            "TLS_OK" -> EmeraldOk
                            else -> CyberCyan
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PillTag(ev.category, color)
                                    if (ev.appPackage.isNotBlank()) PillTag(ev.appPackage, BurpOrange)
                                }
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text("${ev.host} ${ev.detail}".trim(), fontFamily = MonoFontFamily, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
