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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.common.CodecMode
import com.example.common.ComparerEngine
import com.example.common.DecoderEngine
import com.example.common.DiffType
import com.example.common.JwtInspector
import com.example.common.SequencerEngine
import com.example.ui.MainViewModel
import com.example.ui.components.CodePanel
import com.example.ui.components.PillTag
import com.example.ui.components.ShareHelper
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
    var input by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(CodecMode.URL) }
    val smart = remember(input) { DecoderEngine.smartDecode(input) }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(title = "Decoder", subtitle = "Offline URL, Base64, Hex, HTML, Unicode & JWT", onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("Input text") },
                    textStyle = MonoCodeStyle,
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth().testTag("decoder_input")
                )
            }
            item {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CodecMode.entries.forEach { m ->
                        FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.label) })
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { output = DecoderEngine.decode(input, mode) },
                        colors = ButtonDefaults.buttonColors(containerColor = BurpOrange, contentColor = Color(0xFF1A0900)),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("decoder_decode_btn")
                    ) { Text("Decode", fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = { output = DecoderEngine.encode(input, mode) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("decoder_encode_btn")
                    ) { Text("Encode") }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Output", style = MaterialTheme.typography.titleSmall)
                    if (output.isNotEmpty()) {
                        OutlinedButton(onClick = { ShareHelper.copyToClipboard(context, "Decoded", output) }) {
                            Text("Copy")
                        }
                    }
                }
                CodePanel(text = output, wrapLines = true)
            }
            if (smart.isNotEmpty()) {
                item { Text("Smart Decode Suggestions", style = MaterialTheme.typography.titleSmall, color = CyberCyan) }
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
                            Text(decoded, fontFamily = MonoFontFamily, fontSize = 11.sp, maxLines = 6)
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
    var tokenInput by remember { mutableStateOf("") }
    val result = remember(tokenInput) {
        if (tokenInput.isBlank()) null else JwtInspector.inspect(tokenInput)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(title = "JWT Inspector", subtitle = "Offline header, payload, claims & expiry audit", onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text("Paste JWT (or Bearer <token>)") },
                    textStyle = MonoCodeStyle,
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth().testTag("jwt_input")
                )
            }
            if (result != null && !result.validFormat) {
                item {
                    Surface(color = CoralDark, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, CoralRed)) {
                        Text(result.error ?: "Invalid JWT", color = CoralRed, modifier = Modifier.padding(12.dp))
                    }
                }
            } else if (result != null) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillTag("ALG: ${result.algorithm}", if (result.algorithm.equals("none", true)) CoralRed else CyberCyan)
                        if (result.tokenType.isNotBlank()) PillTag(result.tokenType, BurpOrange)
                        PillTag(result.expiryStatus, if (result.isExpired) AmberWarn else EmeraldOk)
                    }
                }
                if (result.warnings.isNotEmpty()) {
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
                    Text("Header", style = MaterialTheme.typography.titleSmall, color = CyberCyan)
                    CodePanel(result.headerJson)
                }
                item {
                    Text("Payload", style = MaterialTheme.typography.titleSmall, color = EmeraldOk)
                    CodePanel(result.payloadJson)
                }
                item { Text("Decoded Claims", style = MaterialTheme.typography.titleSmall) }
                items(result.claims) { c ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(c.key, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, color = BurpOrange, fontSize = 12.sp)
                                Text(c.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(c.value, fontFamily = MonoFontFamily, fontSize = 12.sp)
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
    val left by vm.comparerLeft.collectAsStateWithLifecycle()
    val right by vm.comparerRight.collectAsStateWithLifecycle()
    val diff = remember(left, right) { ComparerEngine.diff(left, right) }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(title = "Comparer", subtitle = "Line & character-level text diff", onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = left,
                    onValueChange = { vm.updateComparerTexts(it, right) },
                    label = { Text("Original (Left / A)") },
                    textStyle = MonoCodeStyle,
                    minLines = 3,
                    maxLines = 7,
                    modifier = Modifier.fillMaxWidth().testTag("comparer_left_input")
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = right,
                    onValueChange = { vm.updateComparerTexts(left, it) },
                    label = { Text("Modified (Right / B)") },
                    textStyle = MonoCodeStyle,
                    minLines = 3,
                    maxLines = 7,
                    modifier = Modifier.fillMaxWidth().testTag("comparer_right_input")
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillTag("+${diff.addedCount} added", EmeraldOk)
                    PillTag("-${diff.removedCount} removed", CoralRed)
                    PillTag("~${diff.modifiedCount} modified", AmberWarn)
                    PillTag("=${diff.equalCount} same", CyberCyan)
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

@Composable
fun SequencerToolScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var samples by remember { mutableStateOf("") }
    val analysis = remember(samples) { SequencerEngine.analyze(samples) }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(title = "Sequencer", subtitle = "Token entropy & character frequency analysis", onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = samples,
                    onValueChange = { samples = it },
                    label = { Text("Paste tokens (one sample per line)") },
                    textStyle = MonoCodeStyle,
                    minLines = 4,
                    maxLines = 9,
                    modifier = Modifier.fillMaxWidth().testTag("sequencer_input")
                )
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
                                Text("Entropy Rating", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                PillTag(
                                    analysis.rating,
                                    if (analysis.estimatedTotalBits >= 80) EmeraldOk else if (analysis.estimatedTotalBits >= 48) AmberWarn else CoralRed
                                )
                            }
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
                    }
                }
                item {
                    Text("Top Character Frequency", style = MaterialTheme.typography.titleSmall)
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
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
