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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.example.ui.MainViewModel
import com.example.ui.components.CodePanel
import com.example.ui.components.EmptyStateCard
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
fun CollaboratorScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val isRunning by vm.collaboratorRunning.collectAsStateWithLifecycle()
    val boundPort by vm.collaboratorPort.collectAsStateWithLifecycle()
    val lanIp by vm.collaboratorLanIp.collectAsStateWithLifecycle()
    val tokens by vm.collaboratorTokens.collectAsStateWithLifecycle()
    val interactions by vm.collaboratorInteractions.collectAsStateWithLifecycle()
    val unknownPaths by vm.collaboratorUnknownLogs.collectAsStateWithLifecycle()
    val lastError by vm.collaboratorLastError.collectAsStateWithLifecycle()

    var listenOnLan by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(
            title = s.toolCollaboratorTitle,
            subtitle = s.toolCollaboratorSub,
            onBack = onBack,
            trailing = {
                if (interactions.isNotEmpty() || unknownPaths.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            ShareHelper.shareTextFile(
                                context,
                                "collaborator_logs.json",
                                vm.exportCollaboratorJson(),
                                "application/json"
                            )
                        },
                        modifier = Modifier.testTag("collaborator_export_btn")
                    ) {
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
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, if (isRunning) EmeraldOk.copy(alpha = 0.5f) else BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PillTag(if (isRunning) "LISTENING" else "STOPPED", if (isRunning) EmeraldOk else CoralRed)
                            if (isRunning && boundPort > 0) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text("127.0.0.1:$boundPort", fontFamily = MonoFontFamily, fontSize = 12.sp, color = CyberCyan)
                                }
                            }
                        }
                        if (isRunning && !lanIp.isNullOrBlank() && listenOnLan) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text("LAN: http://$lanIp:$boundPort/c/<token>/", fontFamily = MonoFontFamily, fontSize = 11.sp, color = EmeraldOk)
                            }
                        }
                        Text(s.collaboratorTunnelNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(s.collaboratorLanToggle, style = MaterialTheme.typography.bodySmall)
                            Switch(checked = listenOnLan, onCheckedChange = { listenOnLan = it }, enabled = !isRunning)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            Button(
                                onClick = { if (isRunning) vm.stopCollaborator() else vm.startCollaborator(0, listenOnLan) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isRunning) CoralRed else BurpOrange,
                                    contentColor = if (isRunning) Color(0xFF2B0000) else Color(0xFF1A0900)
                                ),
                                modifier = Modifier.height(48.dp).testTag("collaborator_toggle_btn")
                            ) {
                                Icon(if (isRunning) Icons.Outlined.Stop else Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isRunning) s.collaboratorStopBtn else s.collaboratorStartBtn, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { vm.generateCollaboratorToken() },
                                modifier = Modifier.height(48.dp).testTag("collaborator_gen_token_btn")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(s.collaboratorGenTokenBtn, maxLines = 1)
                            }
                            if (interactions.isNotEmpty() || unknownPaths.isNotEmpty()) {
                                OutlinedButton(onClick = { vm.clearCollaboratorLogs() }, modifier = Modifier.height(48.dp)) {
                                    Text(s.clear, maxLines = 1)
                                }
                            }
                        }
                        if (!lastError.isNullOrBlank()) {
                            Text(lastError!!, style = MaterialTheme.typography.bodySmall, color = CoralRed)
                        }
                    }
                }
            }

            if (tokens.isNotEmpty()) {
                item { Text("Tokens (${tokens.size})", style = MaterialTheme.typography.titleSmall) }
                items(tokens, key = { it.token }) { tk ->
                    val url = if (boundPort > 0) vm.collaboratorCallbackUrl(tk.token, useLanIp = listenOnLan) else "/c/${tk.token}/"
                    val hits = interactions.count { it.token == tk.token }
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(url, fontFamily = MonoFontFamily, fontSize = 11.sp, color = CyberCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text("Hits: $hits", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { ShareHelper.copyToClipboard(context, "Collaborator URL", url) }) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = s.copy, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            if (interactions.isEmpty() && unknownPaths.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.Hub,
                        title = s.collaboratorEmpty,
                        subtitle = s.toolCollaboratorSub
                    )
                }
            } else {
                items(interactions, key = { it.id }) { ev ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, EmeraldOk.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                PillTag(ev.method, BurpOrange)
                                PillTag("token: ${ev.token}", EmeraldOk)
                                PillTag("src: ${ev.sourceIp}", CyberCyan)
                            }
                            val detail = buildString {
                                appendLine("${ev.method} ${ev.path}")
                                ev.headers.forEach { (k, v) -> appendLine("$k: $v") }
                                if (ev.body.isNotBlank()) {
                                    appendLine()
                                    append(ev.body)
                                }
                            }.trimEnd()
                            CodePanel(text = detail, wrapLines = true)
                        }
                    }
                }
                if (unknownPaths.isNotEmpty()) {
                    item { Text("${s.collaboratorUnknownTitle} (${unknownPaths.size})", style = MaterialTheme.typography.titleSmall, color = AmberWarn) }
                    items(unknownPaths, key = { it.id }) { ev ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    "${ev.method} ${ev.path} from ${ev.sourceIp}",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    color = AmberWarn,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
