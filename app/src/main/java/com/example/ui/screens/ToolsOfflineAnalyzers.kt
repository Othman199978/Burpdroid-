package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.common.CodecMode
import com.example.common.ComparerEngine
import com.example.common.DecoderEngine
import com.example.common.DiffType
import com.example.common.JwtInspector
import com.example.common.JwtSignatureStatus
import com.example.common.SequencerEngine
import com.example.ui.MainViewModel
import com.example.ui.components.CodePanel
import com.example.ui.components.PillTag
import com.example.ui.components.ShareHelper
import com.example.ui.components.SyntaxLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BurpOrange
import com.example.ui.theme.CoralDark
import com.example.ui.theme.CoralRed
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.MonoFontFamily

@Composable
fun DecoderToolScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val s = LocalAppStrings.current
    var input by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(CodecMode.URL) }
    var chainSteps by remember { mutableStateOf<List<Pair<CodecMode, Boolean>>>(emptyList()) }
    val smart = remember(input) { DecoderEngine.smartDecode(input) }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(title = s.toolDecoderTitle, subtitle = s.toolDecoderSub, onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = { Text(s.decoderInputLabel) },
                        textStyle = MonoCodeStyle,
                        minLines = 3,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth().testTag("decoder_input")
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CodecMode.entries.forEach { m ->
                        FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.label, maxLines = 1) })
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { output = DecoderEngine.decode(input, mode) },
                        colors = ButtonDefaults.buttonColors(containerColor = BurpOrange, contentColor = Color(0xFF1A0900)),
                        modifier = Modifier.height(48.dp).testTag("decoder_decode_btn")
                    ) { Text(if (s.isRtl) "فك الترميز" else "Decode", fontWeight = FontWeight.Bold, maxLines = 1) }
                    OutlinedButton(
                        onClick = { output = DecoderEngine.encode(input, mode) },
                        modifier = Modifier.height(48.dp).testTag("decoder_encode_btn")
                    ) { Text(if (s.isRtl) "ترميز" else "Encode", maxLines = 1) }
                    OutlinedButton(
                        onClick = {
                            chainSteps = chainSteps + (mode to false)
                            output = DecoderEngine.applyChain(input, chainSteps)
                        },
                        modifier = Modifier.height(48.dp)
                    ) { Text("+Dec Chain", maxLines = 1) }
                    OutlinedButton(
                        onClick = {
                            chainSteps = chainSteps + (mode to true)
                            output = DecoderEngine.applyChain(input, chainSteps)
                        },
                        modifier = Modifier.height(48.dp)
                    ) { Text("+Enc Chain", maxLines = 1) }
                    if (chainSteps.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { chainSteps = emptyList() },
                            modifier = Modifier.height(48.dp)
                        ) { Text(s.clear, maxLines = 1) }
                    }
                }
            }
            if (chainSteps.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${s.decoderChainLabel}:", style = MaterialTheme.typography.labelSmall)
                        chainSteps.forEachIndexed { idx, (m, isEnc) ->
                            PillTag("${idx + 1}. ${if (isEnc) "Enc" else "Dec"}(${m.label})", CyberCyan)
                        }
                    }
                }
            }
            item {
                val inBytes = input.toByteArray(Charsets.UTF_8).size
                val outBytes = output.toByteArray(Charsets.UTF_8).size
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "${s.decoderOutputLabel} ($inBytes B → $outBytes B)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (output.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = { ShareHelper.copyToClipboard(context, s.decoderOutputLabel, output) }) {
                                Text(s.copy, maxLines = 1)
                            }
                            OutlinedButton(onClick = { ShareHelper.shareTextFile(context, "decoded_output.txt", output, "text/plain") }) {
                                Text(s.share, maxLines = 1)
                            }
                        }
                    }
                }
                CodePanel(text = output, wrapLines = true, showToolbar = true, copyLabel = s.decoderOutputLabel)
            }
            if (smart.isNotEmpty()) {
                item {
                    Text(
                        if (s.isRtl) "اقتراحات فك الترميز الذكي" else "Smart Decode Suggestions",
                        style = MaterialTheme.typography.titleSmall,
                        color = CyberCyan
                    )
                }
                items(smart) { (m, decoded) ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            PillTag(m.label, CyberCyan)
                            Spacer(modifier = Modifier.height(4.dp))
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(decoded, fontFamily = MonoFontFamily, fontSize = 11.sp, maxLines = 6)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun JwtInspectorToolScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val s = LocalAppStrings.current
    var tokenInput by remember { mutableStateOf("") }
    var secretOrPem by remember { mutableStateOf("") }
    val result = remember(tokenInput) {
        if (tokenInput.isBlank()) null else JwtInspector.inspect(tokenInput)
    }
    val verifyResult = remember(tokenInput, secretOrPem) {
        if (tokenInput.isBlank() || secretOrPem.isBlank()) null
        else JwtInspector.verifySignature(tokenInput, secretOrPem)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(title = s.toolJwtTitle, subtitle = s.toolJwtSub, onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text(s.jwtInputLabel) },
                        textStyle = MonoCodeStyle,
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("jwt_input")
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = secretOrPem,
                        onValueChange = { secretOrPem = it },
                        label = { Text("Optional HMAC secret or RSA public key PEM (offline verify)") },
                        textStyle = MonoCodeStyle,
                        minLines = 1,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("jwt_secret_input")
                    )
                }
            }
            if (result != null && !result.validFormat) {
                item {
                    Surface(color = CoralDark, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, CoralRed)) {
                        Text(result.error ?: s.jwtInvalidMsg, color = CoralRed, modifier = Modifier.padding(12.dp))
                    }
                }
            } else if (result != null) {
                item {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PillTag("ALG: ${result.algorithm}", if (result.algorithm.equals("none", true)) CoralRed else CyberCyan)
                        if (result.tokenType.isNotBlank()) PillTag(result.tokenType, BurpOrange)
                        PillTag(result.expiryStatus, if (result.isExpired) AmberWarn else EmeraldOk)
                        verifyResult?.let { vr ->
                            val vc = when (vr.status) {
                                JwtSignatureStatus.VALID -> EmeraldOk
                                JwtSignatureStatus.INVALID -> CoralRed
                                JwtSignatureStatus.UNSUPPORTED, JwtSignatureStatus.ERROR -> AmberWarn
                                JwtSignatureStatus.UNVERIFIED -> CyberCyan
                            }
                            PillTag(vr.status.label, vc)
                        }
                    }
                    verifyResult?.let { vr ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(vr.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (result.warnings.isNotEmpty()) {
                    item { Text(s.jwtWarningsLabel, style = MaterialTheme.typography.titleSmall, color = AmberWarn) }
                    items(result.warnings) { w ->
                        Surface(
                            color = AmberWarn.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(w, style = MaterialTheme.typography.bodySmall, color = AmberWarn, modifier = Modifier.padding(10.dp))
                        }
                    }
                }
                item {
                    Text(s.jwtHeaderLabel, style = MaterialTheme.typography.titleSmall, color = CyberCyan)
                    CodePanel(result.headerJson, language = SyntaxLanguage.JSON, showToolbar = true, copyLabel = s.jwtHeaderLabel)
                }
                item {
                    Text(s.jwtPayloadLabel, style = MaterialTheme.typography.titleSmall, color = EmeraldOk)
                    CodePanel(result.payloadJson, language = SyntaxLanguage.JSON, showToolbar = true, copyLabel = s.jwtPayloadLabel)
                }
                item { Text(if (s.isRtl) "الادعاءات المفكوكة" else "Decoded Claims", style = MaterialTheme.typography.titleSmall) }
                items(result.claims) { c ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(c.key, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, color = BurpOrange, fontSize = 12.sp)
                                }
                                Text(c.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(c.value, fontFamily = MonoFontFamily, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ComparerToolScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val s = LocalAppStrings.current
    val left by vm.comparerLeft.collectAsStateWithLifecycle()
    val right by vm.comparerRight.collectAsStateWithLifecycle()
    var sideBySide by remember { mutableStateOf(false) }
    val diff = remember(left, right) { ComparerEngine.diff(left, right) }
    val httpSummary = remember(left, right) { ComparerEngine.summarizeHttpComparison(left, right) }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(title = s.toolComparerTitle, subtitle = s.toolComparerSub, onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = left,
                        onValueChange = { vm.updateComparerTexts(it, right) },
                        label = { Text(s.comparerLeftLabel) },
                        textStyle = MonoCodeStyle,
                        minLines = 3,
                        maxLines = 7,
                        modifier = Modifier.fillMaxWidth().testTag("comparer_left_input")
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = right,
                        onValueChange = { vm.updateComparerTexts(left, it) },
                        label = { Text(s.comparerRightLabel) },
                        textStyle = MonoCodeStyle,
                        minLines = 3,
                        maxLines = 7,
                        modifier = Modifier.fillMaxWidth().testTag("comparer_right_input")
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(selected = !sideBySide, onClick = { sideBySide = false }, label = { Text("Unified", maxLines = 1) })
                    FilterChip(selected = sideBySide, onClick = { sideBySide = true }, label = { Text("Side-by-Side", maxLines = 1) })
                    PillTag("+${diff.addedCount}", EmeraldOk)
                    PillTag("-${diff.removedCount}", CoralRed)
                    PillTag("~${diff.modifiedCount}", AmberWarn)
                    PillTag("=${diff.equalCount}", CyberCyan)
                    if (left.isNotBlank()) {
                        OutlinedButton(onClick = { vm.sendRawToRepeater("GET", "http://127.0.0.1:8080/", "", left) }) {
                            Text("L → ${s.sendToRepeater}", maxLines = 1)
                        }
                    }
                }
            }
            if (left.isNotBlank() || right.isNotBlank()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "Length: ${httpSummary.leftLength} B → ${httpSummary.rightLength} B (Δ ${if (httpSummary.lengthDelta >= 0) "+" else ""}${httpSummary.lengthDelta} B)",
                                    fontFamily = MonoFontFamily, fontSize = 11.sp, color = CyberCyan
                                )
                                if (httpSummary.leftStatus != "—" || httpSummary.rightStatus != "—") {
                                    Text(
                                        "Status: ${httpSummary.leftStatus} → ${httpSummary.rightStatus}",
                                        fontFamily = MonoFontFamily, fontSize = 11.sp,
                                        color = if (httpSummary.statusChanged) AmberWarn else EmeraldOk
                                    )
                                }
                                if (httpSummary.changedHeaders.isNotEmpty()) {
                                    Text(
                                        "Changed headers: ${httpSummary.changedHeaders.joinToString(", ")}",
                                        fontFamily = MonoFontFamily, fontSize = 10.sp, color = BurpOrange
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (diff.addedCount == 0 && diff.removedCount == 0 && diff.modifiedCount == 0 && (left.isNotEmpty() || right.isNotEmpty())) {
                item {
                    Text(s.comparerNoDiff, style = MaterialTheme.typography.bodySmall, color = EmeraldOk)
                }
            }
            items(diff.lines) { line ->
                val bg = when (line.type) {
                    DiffType.ADDED -> EmeraldDark
                    DiffType.REMOVED -> CoralDark
                    DiffType.MODIFIED -> AmberWarn.copy(alpha = 0.14f)
                    DiffType.EQUAL -> Color.Transparent
                }
                val prefix = when (line.type) {
                    DiffType.ADDED -> "+"
                    DiffType.REMOVED -> "-"
                    DiffType.MODIFIED -> "~"
                    DiffType.EQUAL -> " "
                }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    if (sideBySide) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(bg, RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = line.leftText,
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                color = if (line.type == DiffType.REMOVED || line.type == DiffType.MODIFIED) CoralRed else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = line.rightText,
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                color = if (line.type == DiffType.ADDED || line.type == DiffType.MODIFIED) EmeraldOk else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(bg, RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            if (line.type == DiffType.MODIFIED) {
                                Text("- ${line.leftText}", fontFamily = MonoFontFamily, fontSize = 11.sp, color = CoralRed)
                                Text("+ ${line.rightText}", fontFamily = MonoFontFamily, fontSize = 11.sp, color = EmeraldOk)
                            } else {
                                Text(
                                    "$prefix ${if (line.type == DiffType.ADDED) line.rightText else line.leftText}",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp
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
fun SequencerToolScreen(onBack: () -> Unit, vm: MainViewModel? = null) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val history = vm?.history?.collectAsStateWithLifecycle()?.value.orEmpty()
    var samples by remember { mutableStateOf("") }
    var extractKey by remember { mutableStateOf("JSESSIONID") }
    val analysis = remember(samples) { SequencerEngine.analyze(samples) }
    val disclaimer = remember(analysis.sampleCount) { SequencerEngine.sampleSizeDisclaimer(analysis.sampleCount) }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(title = s.toolSequencerTitle, subtitle = s.toolSequencerSub, onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (history.isNotEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Extract from HTTP History (${history.size})", style = MaterialTheme.typography.labelLarge)
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                OutlinedTextField(
                                    value = extractKey,
                                    onValueChange = { extractKey = it },
                                    label = { Text("Cookie / Header / JSON field / Regex") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(onClick = {
                                    val vals = SequencerEngine.extractFromCookieHeader(history.map { it.responseHeaders }, extractKey)
                                    if (vals.isNotEmpty()) samples = vals.joinToString("\n")
                                }) { Text("Cookie", maxLines = 1) }
                                OutlinedButton(onClick = {
                                    val vals = SequencerEngine.extractFromHeader(history.map { it.responseHeaders }, extractKey)
                                    if (vals.isNotEmpty()) samples = vals.joinToString("\n")
                                }) { Text("Header", maxLines = 1) }
                                OutlinedButton(onClick = {
                                    val vals = SequencerEngine.extractFromJsonField(history.map { it.responseBody }, extractKey)
                                    if (vals.isNotEmpty()) samples = vals.joinToString("\n")
                                }) { Text("JSON", maxLines = 1) }
                                OutlinedButton(onClick = {
                                    val vals = SequencerEngine.extractFromRegex(history.map { it.responseBody + "\n" + it.responseHeaders }, extractKey)
                                    if (vals.isNotEmpty()) samples = vals.joinToString("\n")
                                }) { Text("Regex", maxLines = 1) }
                            }
                        }
                    }
                }
            }
            item {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = samples,
                        onValueChange = { samples = it },
                        label = { Text(s.sequencerInputLabel) },
                        placeholder = { Text(s.sequencerHint) },
                        textStyle = MonoCodeStyle,
                        minLines = 4,
                        maxLines = 9,
                        modifier = Modifier.fillMaxWidth().testTag("sequencer_input")
                    )
                }
            }
            if (analysis.sampleCount > 0) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.large,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (s.isRtl) "تقييم الإنتروبي" else "Entropy Rating",
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                PillTag(
                                    analysis.rating,
                                    if (analysis.estimatedTotalBits >= 80) EmeraldOk else if (analysis.estimatedTotalBits >= 48) AmberWarn else CoralRed
                                )
                            }
                            Text(disclaimer, style = MaterialTheme.typography.bodySmall, color = AmberWarn)
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    "Samples: ${analysis.sampleCount} (${analysis.uniqueCount} unique) · Avg Len: ${"%.1f".format(analysis.avgLength)}",
                                    fontFamily = MonoFontFamily, fontSize = 11.sp
                                )
                                Text(
                                    "Shannon: ${"%.2f".format(analysis.shannonEntropyPerChar)} bits/char · Total: ${"%.1f".format(analysis.estimatedTotalBits)} bits · Bit balance: ${"%.1f".format(analysis.bitBalanceRatio * 100)}%",
                                    fontFamily = MonoFontFamily, fontSize = 11.sp, color = CyberCyan
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (analysis.hasLower) PillTag("a-z", EmeraldOk)
                                    if (analysis.hasUpper) PillTag("A-Z", CyberCyan)
                                    if (analysis.hasDigits) PillTag("0-9", BurpOrange)
                                    if (analysis.hasSymbols) PillTag("sym", AmberWarn)
                                }
                            }
                            OutlinedButton(onClick = {
                                val report = "Sequencer Report\nSamples: ${analysis.sampleCount} (${analysis.uniqueCount} unique)\nRating: ${analysis.rating}\nShannon: ${"%.2f".format(analysis.shannonEntropyPerChar)} bits/char\nEstimated Bits: ${"%.1f".format(analysis.estimatedTotalBits)}\nNote: $disclaimer"
                                ShareHelper.shareTextFile(context, "sequencer_report.txt", report, "text/plain")
                            }) { Text(s.export, maxLines = 1) }
                        }
                    }
                }
                item {
                    Text(
                        if (s.isRtl) "أكثر الأحرف تكراراً" else "Top Character Frequency",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Canvas(modifier = Modifier.fillMaxWidth().height(120.dp)) {
                                    val bars = analysis.topFrequencies
                                    if (bars.isEmpty()) return@Canvas
                                    val barW = (size.width / bars.size) * 0.72f
                                    val gap = (size.width / bars.size) * 0.28f
                                    bars.forEachIndexed { i, item ->
                                        val h = size.height * item.ratio.coerceIn(0.05f, 1f)
                                        val x = i * (barW + gap) + gap / 2f
                                        drawRect(
                                            color = if (i % 2 == 0) BurpOrange else CyberCyan,
                                            topLeft = Offset(x, size.height - h),
                                            size = Size(barW, h)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    analysis.topFrequencies.take(12).forEach {
                                        Text(it.label, fontFamily = MonoFontFamily, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
