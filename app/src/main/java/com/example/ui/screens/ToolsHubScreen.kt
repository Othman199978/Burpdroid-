package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.ImportExport
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.NoteAlt
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Token
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.MainViewModel
import com.example.ui.ToolScreen
import com.example.ui.components.SectionHeader
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BurpOrange
import com.example.ui.theme.CoralRed
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.EmeraldOk

private data class ToolEntry(
    val screen: ToolScreen,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color
)

@Composable
fun ToolsRouterScreen(vm: MainViewModel, modifier: Modifier = Modifier) {
    val activeTool by vm.currentTool.collectAsStateWithLifecycle()
    val back: () -> Unit = { vm.closeTool() }

    Box(modifier = modifier.fillMaxSize()) {
        when (activeTool) {
            ToolScreen.HUB -> ToolsHubGrid(vm)
            ToolScreen.SETTINGS -> SettingsScreen(vm, back)
            ToolScreen.WEBVIEW_BROWSER -> WebViewBrowserToolScreen(vm, back)
            ToolScreen.APP_INTERCEPTION -> AppInterceptionScreen(vm, back)
            ToolScreen.QUETTA_EXTENSION -> QuettaExtensionScreen(vm, back)
            ToolScreen.ROOT_FEATURES -> RootToolsScreen(vm, back)
            ToolScreen.INTRUDER -> IntruderToolScreen(vm, back)
            ToolScreen.DECODER -> DecoderToolScreen(back)
            ToolScreen.JWT_INSPECTOR -> JwtInspectorToolScreen(back)
            ToolScreen.COMPARER -> ComparerToolScreen(vm, back)
            ToolScreen.FINDINGS -> FindingsToolScreen(vm, back)
            ToolScreen.MATCH_REPLACE -> MatchReplaceToolScreen(vm, back)
            ToolScreen.COOKIE_EDITOR -> CookieEditorToolScreen(vm, back)
            ToolScreen.SESSION_MANAGER -> SessionManagerToolScreen(vm, back)
            ToolScreen.SEQUENCER -> SequencerToolScreen(back, vm)
            ToolScreen.REPORT_GENERATOR -> ReportGeneratorToolScreen(vm, back)
            ToolScreen.EXPORT_IMPORT -> ExportImportToolScreen(vm, back)
            ToolScreen.PLUGINS -> PluginsToolScreen(vm, back)
            ToolScreen.LOGGER -> LoggerToolScreen(vm, back)
            ToolScreen.GLOBAL_SEARCH -> GlobalSearchToolScreen(vm, back)
            ToolScreen.NOTES -> NotesEvidenceToolScreen(vm, back)
            ToolScreen.API_WORKSPACE -> ApiWorkspaceToolScreen(vm, back)
            ToolScreen.SESSION_INSPECTOR -> SessionInspectorToolScreen(vm, back)
            ToolScreen.WORKFLOWS -> WorkflowsToolScreen(vm, back)
            ToolScreen.NETWORK_DIAGNOSTICS -> NetworkDiagnosticsScreen(vm, back)
            ToolScreen.CONFORMANCE -> ConformanceScreen(vm, back)
            ToolScreen.COLLABORATOR -> CollaboratorScreen(vm, back)
        }
    }
}

@Composable
fun ToolTopBar(title: String, subtitle: String = "", onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("tool_back_button")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = LocalAppStrings.current.back)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            trailing?.invoke()
        }
    }
}

@Composable
private fun ToolsHubGrid(vm: MainViewModel) {
    val s = LocalAppStrings.current
    val activeTools = listOf(
        ToolEntry(ToolScreen.WEBVIEW_BROWSER, s.toolBrowserTitle, s.toolBrowserSub, Icons.Outlined.Language, CyberCyan),
        ToolEntry(ToolScreen.APP_INTERCEPTION, s.toolAppInterceptTitle, s.toolAppInterceptSub, Icons.Outlined.Apps, BurpOrange),
        ToolEntry(ToolScreen.QUETTA_EXTENSION, s.toolQuettaTitle, s.toolQuettaSub, Icons.Outlined.Extension, BurpOrange),
        ToolEntry(ToolScreen.ROOT_FEATURES, s.toolRootTitle, s.toolRootSub, Icons.Outlined.AdminPanelSettings, CoralRed),
        ToolEntry(ToolScreen.INTRUDER, s.toolIntruderTitle, s.toolIntruderSub, Icons.Outlined.Tune, AmberWarn),
        ToolEntry(ToolScreen.MATCH_REPLACE, s.toolMatchReplaceTitle, s.toolMatchReplaceSub, Icons.Outlined.FindReplace, EmeraldOk),
        ToolEntry(ToolScreen.COOKIE_EDITOR, s.toolCookiesTitle, s.toolCookiesSub, Icons.Outlined.Cookie, CyberCyan)
    )
    val analysisTools = listOf(
        ToolEntry(ToolScreen.FINDINGS, s.toolFindingsTitle, s.toolFindingsSub, Icons.Outlined.Security, CoralRed),
        ToolEntry(ToolScreen.CONFORMANCE, s.toolConformanceTitle, s.toolConformanceSub, Icons.Outlined.VerifiedUser, EmeraldOk),
        ToolEntry(ToolScreen.COLLABORATOR, s.toolCollaboratorTitle, s.toolCollaboratorSub, Icons.Outlined.Hub, BurpOrange),
        ToolEntry(ToolScreen.DECODER, s.toolDecoderTitle, s.toolDecoderSub, Icons.Outlined.Code, CyberCyan),
        ToolEntry(ToolScreen.JWT_INSPECTOR, s.toolJwtTitle, s.toolJwtSub, Icons.Outlined.Token, BurpOrange),
        ToolEntry(ToolScreen.COMPARER, s.toolComparerTitle, s.toolComparerSub, Icons.AutoMirrored.Outlined.CompareArrows, EmeraldOk),
        ToolEntry(ToolScreen.SEQUENCER, s.toolSequencerTitle, s.toolSequencerSub, Icons.Outlined.Analytics, AmberWarn),
        ToolEntry(ToolScreen.API_WORKSPACE, s.toolApiWorkspaceTitle, s.toolApiWorkspaceSub, Icons.Outlined.Api, CyberCyan),
        ToolEntry(ToolScreen.SESSION_INSPECTOR, s.toolSessionInspectorTitle, s.toolSessionInspectorSub, Icons.Outlined.VerifiedUser, EmeraldOk),
        ToolEntry(ToolScreen.NETWORK_DIAGNOSTICS, s.networkDiagnosticsTitle, s.networkDiagnosticsSub, Icons.Outlined.NetworkCheck, CyberCyan),
        ToolEntry(ToolScreen.LOGGER, s.toolLoggerTitle, s.toolLoggerSub, Icons.AutoMirrored.Outlined.ReceiptLong, BurpOrange)
    )
    val workflowTools = listOf(
        ToolEntry(ToolScreen.GLOBAL_SEARCH, s.toolGlobalSearchTitle, s.toolGlobalSearchSub, Icons.AutoMirrored.Outlined.ManageSearch, CyberCyan),
        ToolEntry(ToolScreen.NOTES, s.toolNotesTitle, s.toolNotesSub, Icons.Outlined.NoteAlt, AmberWarn),
        ToolEntry(ToolScreen.WORKFLOWS, s.toolWorkflowsTitle, s.toolWorkflowsSub, Icons.Outlined.PlayCircleOutline, EmeraldOk),
        ToolEntry(ToolScreen.SESSION_MANAGER, s.toolSessionsTitle, s.toolSessionsSub, Icons.Outlined.Key, CyberCyan),
        ToolEntry(ToolScreen.REPORT_GENERATOR, s.toolReportsTitle, s.toolReportsSub, Icons.Outlined.Description, BurpOrange),
        ToolEntry(ToolScreen.EXPORT_IMPORT, s.toolExportTitle, s.toolExportSub, Icons.Outlined.ImportExport, EmeraldOk),
        ToolEntry(ToolScreen.PLUGINS, s.toolPluginsTitle, s.toolPluginsSub, Icons.Outlined.Extension, AmberWarn),
        ToolEntry(ToolScreen.SETTINGS, s.settings, s.languageLabel, Icons.Outlined.Settings, Color(0xFF94A3B8))
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(s.toolsTitle, style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = s.toolsSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item { SectionHeader(s.toolsGroupActive) }
            item { ToolCardGrid(activeTools, vm::openTool) }
            item { SectionHeader(s.toolsGroupAnalysis) }
            item { ToolCardGrid(analysisTools, vm::openTool) }
            item { SectionHeader(s.toolsGroupWorkspace) }
            item { ToolCardGrid(workflowTools, vm::openTool) }
        }
    }
}

@Composable
private fun ToolCardGrid(entries: List<ToolEntry>, onOpen: (ToolScreen) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        entries.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { entry ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.large,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onOpen(entry.screen) }
                            .testTag("tool_card_${entry.screen.name.lowercase()}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(entry.accent.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(entry.icon, contentDescription = entry.title, tint = entry.accent, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = entry.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}
