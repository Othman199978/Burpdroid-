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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.MainViewModel
import com.example.ui.components.PillTag
import com.example.ui.components.SectionHeader
import com.example.ui.components.ShareHelper
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BurpOrange
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.MonoFontFamily

@Composable
fun QuettaExtensionScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val s = LocalAppStrings.current

    val cfg by vm.proxyConfig.collectAsStateWithLifecycle()
    val proxyRunning by vm.proxyRunning.collectAsStateWithLifecycle()
    val ingestCount by vm.extensionIngestCount.collectAsStateWithLifecycle()
    val artifact by vm.extensionArtifact.collectAsStateWithLifecycle()

    var bridgeHost by remember(cfg.bindHost) { mutableStateOf(cfg.bindHost) }
    var bridgePortStr by remember(cfg.port) { mutableStateOf(cfg.port.toString()) }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(
            title = s.quettaTitle,
            subtitle = s.quettaSubtitle,
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live Loopback Companion Bridge Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, if (proxyRunning) EmeraldOk.copy(alpha = 0.55f) else AmberWarn.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(s.quettaBridgeTitle, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            PillTag(
                                text = if (proxyRunning) s.quettaStatusRunning else s.quettaStatusStopped,
                                color = if (proxyRunning) EmeraldOk else AmberWarn
                            )
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = "http://${bridgeHost.ifBlank { "127.0.0.1" }}:${bridgePortStr.ifBlank { "8080" }}/__burpdroid/{status,ingest,intercept/toggle}",
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                color = CyberCyan
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                        ) {
                            PillTag("${s.quettaIngestCount}: $ingestCount", CyberCyan)
                            if (!proxyRunning) {
                                OutlinedButton(
                                    onClick = { vm.toggleProxy() },
                                    modifier = Modifier.height(48.dp).testTag("quetta_start_proxy_btn")
                                ) {
                                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(s.browserStartProxy, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // Generator Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Extension, contentDescription = null, tint = BurpOrange)
                            Text(
                                if (s.isRtl) "مولّد CRX3 (Manifest V3)" else "CRX3 Generator (Manifest V3)",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = bridgeHost,
                                    onValueChange = { bridgeHost = it },
                                    label = { Text(s.bindHost) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.4f).testTag("quetta_host_input")
                                )
                                OutlinedTextField(
                                    value = bridgePortStr,
                                    onValueChange = { bridgePortStr = it },
                                    label = { Text(s.port) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("quetta_port_input")
                                )
                            }
                        }
                        Button(
                            onClick = {
                                val p = bridgePortStr.toIntOrNull() ?: cfg.port
                                vm.generateQuettaExtension(bridgeHost, p)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BurpOrange, contentColor = Color(0xFF1A0900)),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("quetta_generate_crx_btn")
                        ) {
                            Icon(Icons.Outlined.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(s.quettaGenerateCrx, fontWeight = FontWeight.Bold)
                        }

                        artifact?.let { art ->
                            Surface(
                                color = EmeraldOk.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, EmeraldOk.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = EmeraldOk, modifier = Modifier.size(18.dp))
                                        Text(
                                            if (s.isRtl) "burpdroid.crx جاهز (${art.crxBytes.size / 1024} KB)" else "burpdroid.crx ready (${art.crxBytes.size / 1024} KB)",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = EmeraldOk
                                        )
                                    }
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text("ID: ${art.extensionId}", fontFamily = MonoFontFamily, fontSize = 10.sp, color = CyberCyan, modifier = Modifier.weight(1f))
                                            OutlinedButton(onClick = { ShareHelper.copyToClipboard(context, "Extension ID", art.extensionId) }) {
                                                Icon(Icons.Outlined.ContentCopy, contentDescription = s.copy, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                        Text(
                                            text = "CRX3 (RSA-2048 SHA256withRSA) · ${art.host}:${art.port}",
                                            fontFamily = MonoFontFamily,
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                                    ) {
                                        Button(
                                            onClick = {
                                                ShareHelper.shareBinaryFile(
                                                    context = context,
                                                    filename = "burpdroid.crx",
                                                    bytes = art.crxBytes,
                                                    mimeType = "application/x-chrome-extension"
                                                )
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = Color(0xFF002026)),
                                            modifier = Modifier.height(48.dp).testTag("quetta_share_crx_btn")
                                        ) {
                                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(s.quettaExportCrx, maxLines = 1, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                ShareHelper.shareBinaryFile(
                                                    context = context,
                                                    filename = "burpdroid-extension-unpacked.zip",
                                                    bytes = art.zipBytes,
                                                    mimeType = "application/zip"
                                                )
                                            },
                                            modifier = Modifier.height(48.dp).testTag("quetta_share_zip_btn")
                                        ) {
                                            Icon(Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(s.quettaExportZip, maxLines = 1, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // API Compatibility Card
            item { SectionHeader(s.quettaCompatTitle) }
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val supported = if (s.isRtl) "مدعوم" else "SUPPORTED"
                        val checked = if (s.isRtl) "تحقق تلقائي" else "FEATURE-CHECKED"
                        val viaProxy = if (s.isRtl) "عبر الوكيل" else "VIA PROXY ENGINE"
                        CompatRow("Manifest V3 + Service Worker", supported, EmeraldOk)
                        CompatRow("chrome.webRequest", supported, EmeraldOk)
                        CompatRow("chrome.storage.local", supported, EmeraldOk)
                        CompatRow("chrome.proxy.settings", checked, AmberWarn)
                        CompatRow(if (s.isRtl) "محتوى الاستجابة الكامل" else "Response body capture", viaProxy, CyberCyan)
                        Text(
                            text = if (s.isRtl) {
                                "لا يسمح Chromium MV3 بقراءة محتوى الاستجابة مباشرة داخل webRequest، لذلك تُلتقط الترويسات وطلبات الإرسال من الإضافة، وتُلتقط الاستجابات الكاملة (مع فك GZIP/Brotli) عند تفعيل توجيه الوكيل + شهادة BurpDroid CA."
                            } else {
                                "Chromium MV3 webRequest exposes URL, method, request/response headers, status codes, and request bodies directly. Full response bodies (GZIP/Brotli decoded) are captured when proxy routing + BurpDroid CA trust are enabled."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Installation Steps Card
            item { SectionHeader(s.quettaInstallTitle) }
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        s.quettaInstallSteps.lines().forEach { step ->
                            Text(step, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompatRow(label: String, badge: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        PillTag(badge, color)
    }
}
