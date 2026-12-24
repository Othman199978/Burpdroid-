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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.common.ScopeEngine
import com.example.engine.ConformanceCheckType
import com.example.ui.MainViewModel
import com.example.ui.components.CodePanel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PillTag
import com.example.ui.components.ScopeBadge
import com.example.ui.components.ShareHelper
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BurpOrange
import com.example.ui.theme.CoralDark
import com.example.ui.theme.CoralRed
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.MonoFontFamily

@Composable
fun ConformanceScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val scopeRules by vm.scopeRuleModels.collectAsStateWithLifecycle()
    val observations by vm.observations.collectAsStateWithLifecycle()
    val isRunning by vm.conformanceRunning.collectAsStateWithLifecycle()
    val statusMsg by vm.conformanceStatus.collectAsStateWithLifecycle()

    var targetUrl by remember { mutableStateOf("http://127.0.0.1:8080/") }
    var includeRateLimit by remember { mutableStateOf(false) }
    var selectedChecks by remember {
        mutableStateOf(
            ConformanceCheckType.entries
                .filterNot { it == ConformanceCheckType.RATE_LIMIT_OBSERVATION }
                .toSet()
        )
    }
    var showConfirmDialog by remember { mutableStateOf(false) }

    val eval = remember(targetUrl, scopeRules) { ScopeEngine.evaluate(targetUrl.trim(), scopeRules) }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(
            title = s.toolConformanceTitle,
            subtitle = s.toolConformanceSub,
            onBack = onBack,
            trailing = {
                if (observations.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            ShareHelper.shareTextFile(
                                context,
                                "conformance_observations.json",
                                vm.exportObservationsJson(),
                                "application/json"
                            )
                        },
                        modifier = Modifier.testTag("conformance_export_btn")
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
                    border = BorderStroke(1.dp, if (eval.isInScope) EmeraldOk.copy(alpha = 0.45f) else CoralRed.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ScopeBadge(eval.isInScope)
                            Text(
                                text = eval.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (eval.isInScope) EmeraldOk else CoralRed,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(
                                value = targetUrl,
                                onValueChange = { targetUrl = it },
                                label = { Text(s.targetUrl) },
                                textStyle = MonoCodeStyle,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("conformance_url_input")
                            )
                        }
                        ConformanceCheckType.entries
                            .filterNot { it == ConformanceCheckType.RATE_LIMIT_OBSERVATION }
                            .forEach { check ->
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Checkbox(
                                        checked = check in selectedChecks,
                                        onCheckedChange = { checked ->
                                            selectedChecks = if (checked) selectedChecks + check else selectedChecks - check
                                        }
                                    )
                                    Text(check.displayName, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    PillTag(if (check.isActive) "ACTIVE" else "PASSIVE", if (check.isActive) AmberWarn else CyberCyan)
                                }
                            }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(s.conformanceRateLimitToggle, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Switch(checked = includeRateLimit, onCheckedChange = { includeRateLimit = it })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { showConfirmDialog = true },
                                enabled = !isRunning && selectedChecks.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(containerColor = BurpOrange, contentColor = Color(0xFF1A0900)),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("conformance_run_btn")
                            ) {
                                if (isRunning) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF1A0900))
                                    Spacer(Modifier.width(6.dp))
                                    Text(s.sending, maxLines = 1)
                                } else {
                                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(s.conformanceRunBtn, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                            if (observations.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { vm.clearObservations() },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(s.clear, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            if (statusMsg != null) {
                item {
                    Surface(
                        color = if (statusMsg!!.contains("OUT OF SCOPE", true) || statusMsg!!.contains("refused", true)) CoralDark else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Block, contentDescription = null, tint = AmberWarn, modifier = Modifier.size(18.dp))
                            Text(statusMsg!!, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            if (observations.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.VerifiedUser,
                        title = s.conformanceEmpty,
                        subtitle = s.toolConformanceSub
                    )
                }
            } else {
                items(observations, key = { it.id }) { obs ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    PillTag("OBSERVATION", CyberCyan)
                                    PillTag(obs.severity, if (obs.severity == "MEDIUM") AmberWarn else EmeraldOk)
                                    PillTag("Conf: ${obs.confidence}", BurpOrange)
                                    if (obs.cweId.isNotBlank()) PillTag(obs.cweId, CyberCyan)
                                }
                                IconButton(onClick = { vm.deleteObservation(obs.id) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = s.delete, tint = CoralRed, modifier = Modifier.size(18.dp))
                                }
                            }
                            Text(obs.checkName, style = MaterialTheme.typography.titleSmall)
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    "${obs.method} ${obs.url}",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            CodePanel(text = obs.evidenceRequest, wrapLines = true)
                            CodePanel(text = obs.evidenceResponse, wrapLines = true)
                        }
                    }
                }
            }
        }
    }

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text(s.conformanceConfirmTitle) },
            text = { Text(s.conformanceConfirmBody) },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        vm.runConformanceChecks(
                            url = targetUrl,
                            checks = selectedChecks,
                            includeRateLimit = includeRateLimit,
                            userConfirmed = true
                        )
                    },
                    modifier = Modifier.testTag("conformance_confirm_run_btn")
                ) { Text(s.conformanceRunBtn) }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) { Text(s.cancel) }
            }
        )
    }
}
