package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.common.ResourceCategory
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberDark
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.BgObsidian
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BurpOrange
import com.example.ui.theme.BurpOrangeDark
import com.example.ui.theme.CoralDark
import com.example.ui.theme.CoralRed
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberCyanDark
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextSecondary
import java.io.File

@Composable
fun LtrTechnical(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(modifier = modifier) { content() }
    }
}

@Composable
fun MethodBadge(method: String, modifier: Modifier = Modifier) {
    val (bg, fg) = when (method.uppercase()) {
        "GET" -> CyberCyanDark to CyberCyan
        "POST" -> EmeraldDark to EmeraldOk
        "PUT" -> AmberDark to AmberWarn
        "PATCH" -> Color(0xFF312E81) to Color(0xFFA5B4FC)
        "DELETE" -> CoralDark to CoralRed
        "HEAD" -> Color(0xFF1E3A5F) to Color(0xFF93C5FD)
        "OPTIONS" -> Color(0xFF3B1F4A) to Color(0xFFD8B4FE)
        "CONNECT" -> BurpOrangeDark to BurpOrange
        else -> SurfaceElevated to TextSecondary
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Surface(
            modifier = modifier,
            color = bg,
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(0.5.dp, fg.copy(alpha = 0.35f))
        ) {
            Text(
                text = method.uppercase().take(7),
                color = fg,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
fun StatusBadge(code: Int, modifier: Modifier = Modifier) {
    val (bg, fg) = when {
        code in 200..299 -> EmeraldDark to EmeraldOk
        code in 300..399 -> AmberDark to AmberWarn
        code in 400..499 -> BurpOrangeDark to BurpOrange
        code >= 500 -> CoralDark to CoralRed
        else -> SurfaceElevated to TextSecondary
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Surface(
            modifier = modifier,
            color = bg,
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(
                text = if (code > 0) code.toString() else "—",
                color = fg,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
fun CategoryBadge(categoryName: String, modifier: Modifier = Modifier) {
    val s = LocalAppStrings.current
    val cat = ResourceCategory.entries.firstOrNull { it.name == categoryName } ?: ResourceCategory.OTHER
    val color = when (cat) {
        ResourceCategory.DOCUMENT -> CyberCyan
        ResourceCategory.API_XHR -> EmeraldOk
        ResourceCategory.SCRIPT -> AmberWarn
        ResourceCategory.STYLESHEET -> Color(0xFFC084FC)
        ResourceCategory.IMAGE, ResourceCategory.FAVICON -> Color(0xFFFB7185)
        ResourceCategory.FONT, ResourceCategory.MEDIA -> BurpOrange
        ResourceCategory.OTHER -> TextSecondary
    }
    val label = if (s.isRtl) cat.labelAr else cat.labelEn
    PillTag(text = label, color = color, modifier = modifier)
}

@Composable
fun SeverityBadge(severity: String, modifier: Modifier = Modifier) {
    val s = LocalAppStrings.current
    val (bg, fg, label) = when (severity.uppercase()) {
        "HIGH" -> Triple(CoralDark, CoralRed, if (s.isRtl) "عالٍ" else "HIGH")
        "MEDIUM" -> Triple(AmberDark, AmberWarn, if (s.isRtl) "متوسط" else "MEDIUM")
        "LOW" -> Triple(CyberCyanDark, CyberCyan, if (s.isRtl) "منخفض" else "LOW")
        else -> Triple(SurfaceElevated, TextSecondary, if (s.isRtl) "معلومة" else "INFO")
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(0.5.dp, fg.copy(alpha = 0.4f))
    ) {
        Text(
            text = label,
            color = fg,
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun ScopeBadge(inScope: Boolean, modifier: Modifier = Modifier) {
    val s = LocalAppStrings.current
    val bg = if (inScope) EmeraldDark else CoralDark
    val fg = if (inScope) EmeraldOk else CoralRed
    val label = if (inScope) s.inScopeBadge else s.outOfScopeBadge
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(0.5.dp, fg.copy(alpha = 0.4f))
    ) {
        Text(
            text = label,
            color = fg,
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun PillTag(text: String, color: Color = CyberCyan, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

/**
 * Multi-color syntax-highlighted code/HTTP viewer with always-LTR technical direction,
 * optional line numbers, wrap toggle, copy action, and Dark/Light syntax theme toggle.
 */
@Composable
fun CodePanel(
    text: String,
    modifier: Modifier = Modifier,
    wrapLines: Boolean = false,
    language: SyntaxLanguage = SyntaxLanguage.AUTO,
    contentType: String = "",
    showToolbar: Boolean = false,
    showLineNumbers: Boolean = false,
    defaultLightTheme: Boolean = false,
    copyLabel: String = "Code"
) {
    val s = LocalAppStrings.current
    val context = LocalContext.current
    var wrap by remember(wrapLines) { mutableStateOf(wrapLines) }
    var light by remember(defaultLightTheme) { mutableStateOf(defaultLightTheme) }
    val palette = if (light) SyntaxPalette.LIGHT else SyntaxPalette.DARK
    val resolvedLang = remember(text, language, contentType) {
        if (language == SyntaxLanguage.AUTO) SyntaxHighlighter.detectLanguage(text, contentType) else language
    }
    val annotated = remember(text, resolvedLang, contentType, light) {
        SyntaxHighlighter.highlight(text.ifEmpty { s.emptyLabel }, resolvedLang, contentType, light)
    }
    val hScroll = rememberScrollState()

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = palette.background,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (light) Color(0xFFCBD5E1) else BorderSubtle)
    ) {
        Column {
            if (showToolbar) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (light) Color(0xFFE2E8F0) else SurfaceElevated)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PillTag(text = resolvedLang.label, color = if (light) Color(0xFF0369A1) else CyberCyan)
                    Spacer(Modifier.width(4.dp))
                    IconButton(onClick = { wrap = !wrap }) {
                        Icon(
                            Icons.AutoMirrored.Filled.WrapText,
                            contentDescription = s.wrapLines,
                            tint = if (wrap) BurpOrange else palette.punctuation,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = { light = !light }) {
                        Icon(
                            if (light) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                            contentDescription = s.toggleSyntaxTheme,
                            tint = palette.punctuation,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = { ShareHelper.copyToClipboard(context, copyLabel, text) }) {
                        Icon(
                            Icons.Filled.ContentCopy,
                            contentDescription = s.copy,
                            tint = palette.punctuation,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                SelectionContainer {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (!wrap) Modifier.horizontalScroll(hScroll) else Modifier)
                            .padding(12.dp)
                    ) {
                        if (showLineNumbers && text.isNotEmpty()) {
                            val lineCount = remember(text) { text.count { it == '\n' } + 1 }
                            val nums = remember(lineCount) { (1..lineCount.coerceAtMost(2000)).joinToString("\n") }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = nums,
                                    style = MonoCodeStyle.copy(color = palette.lineNumber),
                                    softWrap = false
                                )
                                Text(
                                    text = annotated,
                                    style = MonoCodeStyle.copy(color = palette.plain),
                                    softWrap = wrap
                                )
                            }
                        } else {
                            Text(
                                text = annotated,
                                style = MonoCodeStyle.copy(color = palette.plain),
                                softWrap = wrap
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Live syntax-highlighted multiline editor (preserves cursor, selection, copy/paste, scrolling).
 */
@Composable
fun SyntaxCodeEditor(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    language: SyntaxLanguage = SyntaxLanguage.AUTO,
    contentType: String = "",
    lightTheme: Boolean = false,
    minHeight: Dp = 140.dp,
    maxLines: Int = 24,
    testTag: String = ""
) {
    val visual = remember(language, contentType, lightTheme) {
        SyntaxHighlightVisualTransformation(language, contentType, lightTheme)
    }
    val palette = if (lightTheme) SyntaxPalette.LIGHT else SyntaxPalette.DARK
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            textStyle = MonoCodeStyle.copy(color = palette.plain),
            visualTransformation = visual,
            minLines = 4,
            maxLines = maxLines,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = palette.background,
                unfocusedContainerColor = palette.background,
                focusedBorderColor = BurpOrange,
                unfocusedBorderColor = if (lightTheme) Color(0xFFCBD5E1) else BorderSubtle,
                cursorColor = BurpOrange
            ),
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
                .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
        )
    }
}

@Composable
fun MetricCard(
    label: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(accent.copy(alpha = 0.14f), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = MonoFontFamily
            )
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(BurpOrange.copy(alpha = 0.12f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = BurpOrange,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(16.dp)
                    .background(BurpOrange, RoundedCornerShape(2.dp))
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailing?.invoke()
    }
}

/**
 * Compact scrollable chip selector row preventing crowding on narrow screens.
 */
@Composable
fun ScrollableFilterChips(
    items: List<Pair<String, Boolean>>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items.forEachIndexed { idx, (label, selected) ->
            FilterChip(
                selected = selected,
                onClick = { onSelect(idx) },
                label = { Text(label, maxLines = 1) }
            )
        }
    }
}

object ShareHelper {
    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "$label ✓", Toast.LENGTH_SHORT).show()
    }

    fun shareTextFile(context: Context, filename: String, content: String, mimeType: String = "text/plain") {
        try {
            val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(exportsDir, filename)
            file.writeText(content, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, filename))
        } catch (e: Exception) {
            Toast.makeText(context, e.message ?: "Share error", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareBinaryFile(context: Context, filename: String, bytes: ByteArray, mimeType: String = "application/octet-stream") {
        try {
            val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(exportsDir, filename)
            file.writeBytes(bytes)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, filename))
        } catch (e: Exception) {
            Toast.makeText(context, e.message ?: "Share error", Toast.LENGTH_SHORT).show()
        }
    }
}
