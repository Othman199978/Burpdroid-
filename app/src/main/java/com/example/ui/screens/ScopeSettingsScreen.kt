package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.common.ScopeEngine
import com.example.common.UpstreamProxyType
import com.example.ui.MainViewModel
import com.example.ui.ToolScreen
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PillTag
import com.example.ui.components.ScopeBadge
import com.example.ui.components.SectionHeader
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BurpOrange
import com.example.ui.theme.CoralRed
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.MonoFontFamily

@Composable
fun ScopeScreen(vm: MainViewModel, modifier: Modifier = Modifier) {
    val s = LocalAppStrings.current
    val rules by vm.scopeRules.collectAsStateWithLifecycle()
    val ruleModels by vm.scopeRuleModels.collectAsStateWithLifecycle()
    val auditLogs by vm.auditLogs.collectAsStateWithLifecycle()

    var patternInput by remember { mutableStateOf("") }
    var isInclude by remember { mutableStateOf(true) }
    var noteInput by remember { mutableStateOf("") }
    var testUrl by remember { mutableStateOf("https://127.0.0.1:8080/api/health") }

    val testEval = remember(testUrl, ruleModels) { ScopeEngine.evaluate(testUrl, ruleModels) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Text(s.targetScopeTitle, style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = s.targetScopeSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { vm.openTool(ToolScreen.SETTINGS) }) {
                        Icon(Icons.Outlined.Settings, contentDescription = s.settings)
                    }
                }
            }

            // Add Scope Rule Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.addScopePattern, style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = isInclude,
                                onClick = { isInclude = true },
                                label = { Text(s.include) },
                                modifier = Modifier.testTag("scope_type_include")
                            )
                            FilterChip(
                                selected = !isInclude,
                                onClick = { isInclude = false },
                                label = { Text(s.exclude) },
                                modifier = Modifier.testTag("scope_type_exclude")
                            )
                        }
                        OutlinedTextField(
                            value = patternInput,
                            onValueChange = { patternInput = it },
                            label = { Text("Domain / Wildcard (e.g. *.lab.local or 127.0.0.1)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("scope_pattern_input")
                        )
                        OutlinedTextField(
                            value = noteInput,
                            onValueChange = { noteInput = it },
                            label = { Text("Note (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    vm.addScopeRule(patternInput, isInclude, noteInput)
                                    patternInput = ""; noteInput = ""
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = BurpOrange, contentColor = Color(0xFF1A0900)),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("scope_add_button")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(s.addRule, fontWeight = FontWeight.Bold)
                            }
                        }
                        // Quick lab presets
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { vm.addScopeRule("127.0.0.1", true, "Loopback") }) {
                                Text("+ 127.0.0.1", fontSize = 11.sp)
                            }
                            OutlinedButton(onClick = { vm.addScopeRule("localhost", true, "Localhost") }) {
                                Text("+ localhost", fontSize = 11.sp)
                            }
                            OutlinedButton(onClick = { vm.addScopeRule("10.0.2.2", true, "Emulator Host") }) {
                                Text("+ 10.0.2.2", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // Live Scope Tester
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, if (testEval.isInScope) EmeraldOk.copy(alpha = 0.45f) else CoralRed.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(s.scopeTester, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            ScopeBadge(testEval.isInScope)
                        }
                        OutlinedTextField(
                            value = testUrl,
                            onValueChange = { testUrl = it },
                            label = { Text(s.urlToEvaluate) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("scope_tester_input")
                        )
                        Text(
                            text = testEval.reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (testEval.isInScope) EmeraldOk else CoralRed
                        )
                    }
                }
            }

            item { SectionHeader("${s.configuredRules} (${rules.size})") }
            if (rules.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.VerifiedUser,
                        title = "No Scope Rules Yet",
                        subtitle = "Active tools (Repeater, Intruder) will refuse all requests until you authorize a target host."
                    )
                }
            } else {
                items(rules, key = { it.id }) { rule ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PillTag(
                                text = if (rule.isInclude) "INCLUDE" else "EXCLUDE",
                                color = if (rule.isInclude) EmeraldOk else CoralRed
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.pattern, fontFamily = MonoFontFamily, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                if (rule.note.isNotBlank()) {
                                    Text(rule.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Switch(checked = rule.enabled, onCheckedChange = { vm.toggleScopeRule(rule) })
                            IconButton(onClick = { vm.deleteScopeRule(rule.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete rule", tint = CoralRed, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = s.blockedAuditLog,
                    trailing = {
                        if (auditLogs.isNotEmpty()) {
                            OutlinedButton(onClick = { vm.clearAuditLogs() }) { Text(s.clear) }
                        }
                    }
                )
            }
            items(auditLogs.take(15), key = { it.id }) { log ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillTag(log.level, if (log.level == "BLOCKED") CoralRed else CyberCyan)
                        Text(log.message, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val s = LocalAppStrings.current
    val cfg by vm.proxyConfig.collectAsStateWithLifecycle()
    val autoAnalyze by vm.autoAnalyze.collectAsStateWithLifecycle()
    val languageCode by vm.languageCode.collectAsStateWithLifecycle()
    val projects by vm.projects.collectAsStateWithLifecycle()
    val activeProjectId by vm.activeProjectId.collectAsStateWithLifecycle()

    var bindHost by remember(cfg) { mutableStateOf(cfg.bindHost) }
    var portStr by remember(cfg) { mutableStateOf(cfg.port.toString()) }
    var connectTimeout by remember(cfg) { mutableStateOf(cfg.connectTimeoutMs.toString()) }
    var readTimeout by remember(cfg) { mutableStateOf(cfg.readTimeoutMs.toString()) }
    var keepAlive by remember(cfg) { mutableStateOf(cfg.keepAlive) }
    var upType by remember(cfg) { mutableStateOf(cfg.upstreamType) }
    var upHost by remember(cfg) { mutableStateOf(cfg.upstreamHost) }
    var upPort by remember(cfg) { mutableStateOf(cfg.upstreamPort.toString()) }
    var upUser by remember(cfg) { mutableStateOf(cfg.upstreamUser) }
    var upPass by remember(cfg) { mutableStateOf(cfg.upstreamPass) }
    var newProjName by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = s.back)
            }
            Text(s.settingsTitle, style = MaterialTheme.typography.headlineSmall)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Language Selector (English / العربية)
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, BurpOrange.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().testTag("language_selector_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.languageLabel, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = s.languageSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            FilterChip(
                                selected = languageCode == "en",
                                onClick = { vm.setLanguageCode("en") },
                                label = { Text(s.english, fontWeight = FontWeight.SemiBold) },
                                modifier = Modifier.weight(1f).testTag("lang_chip_en")
                            )
                            FilterChip(
                                selected = languageCode == "ar",
                                onClick = { vm.setLanguageCode("ar") },
                                label = { Text(s.arabic, fontWeight = FontWeight.SemiBold) },
                                modifier = Modifier.weight(1f).testTag("lang_chip_ar")
                            )
                        }
                    }
                }
            }

            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.localProxyServer, style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = bindHost, onValueChange = { bindHost = it }, label = { Text(s.bindHost) }, singleLine = true, modifier = Modifier.weight(1.4f))
                            OutlinedTextField(value = portStr, onValueChange = { portStr = it }, label = { Text(s.port) }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = connectTimeout, onValueChange = { connectTimeout = it }, label = { Text(s.connectMs) }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = readTimeout, onValueChange = { readTimeout = it }, label = { Text(s.readMs) }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(s.keepAlive, style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = keepAlive, onCheckedChange = { keepAlive = it })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(s.autoPassiveAnalysis, style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = autoAnalyze, onCheckedChange = { vm.setAutoAnalyze(it) })
                        }
                    }
                }
            }

            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.upstreamProxy, style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            UpstreamProxyType.entries.forEach { t ->
                                FilterChip(selected = upType == t, onClick = { upType = t }, label = { Text(t.name) })
                            }
                        }
                        if (upType != UpstreamProxyType.NONE) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = upHost, onValueChange = { upHost = it }, label = { Text("Upstream Host") }, singleLine = true, modifier = Modifier.weight(1.5f))
                                OutlinedTextField(value = upPort, onValueChange = { upPort = it }, label = { Text("Port") }, singleLine = true, modifier = Modifier.weight(0.8f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = upUser, onValueChange = { upUser = it }, label = { Text("User (opt)") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = upPass, onValueChange = { upPass = it }, label = { Text("Pass (opt)") }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                        }
                        Button(
                            onClick = {
                                vm.updateProxyConfig(
                                    cfg.copy(
                                        bindHost = bindHost,
                                        port = portStr.toIntOrNull() ?: 8080,
                                        connectTimeoutMs = connectTimeout.toIntOrNull() ?: 15_000,
                                        readTimeoutMs = readTimeout.toIntOrNull() ?: 30_000,
                                        keepAlive = keepAlive,
                                        upstreamType = upType,
                                        upstreamHost = upHost,
                                        upstreamPort = upPort.toIntOrNull() ?: 8888,
                                        upstreamUser = upUser,
                                        upstreamPass = upPass
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BurpOrange, contentColor = Color(0xFF1A0900)),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_save_button")
                        ) {
                            Text(s.saveProxySettings, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Project Manager
            item { SectionHeader(s.projectManager) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newProjName,
                        onValueChange = { newProjName = it },
                        label = { Text(s.newProjectName) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        vm.createProject(newProjName)
                        newProjName = ""
                    }) {
                        Text(s.create)
                    }
                }
            }
            items(projects, key = { it.id }) { proj ->
                val isActive = proj.id == activeProjectId
                Surface(
                    color = if (isActive) BurpOrange.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (isActive) BurpOrange else BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Outlined.Folder, contentDescription = null, tint = if (isActive) BurpOrange else CyberCyan)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(proj.name, style = MaterialTheme.typography.titleSmall)
                            if (proj.description.isNotBlank()) {
                                Text(proj.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (isActive) {
                            PillTag(s.active, EmeraldOk)
                        } else {
                            OutlinedButton(onClick = { vm.switchProject(proj.id) }) { Text(s.switchAction) }
                            IconButton(onClick = { vm.deleteProject(proj.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = s.delete, tint = CoralRed, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
