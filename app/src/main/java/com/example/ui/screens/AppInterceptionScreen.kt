package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.InstalledAppEntry
import com.example.engine.RootState
import com.example.ui.MainViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PillTag
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BurpOrange
import com.example.ui.theme.CoralRed
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.MonoFontFamily

@Composable
fun AppInterceptionScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val s = LocalAppStrings.current

    val rootStatus by vm.rootStatus.collectAsStateWithLifecycle()
    val cfg by vm.proxyConfig.collectAsStateWithLifecycle()
    val apps by vm.launchableApps.collectAsStateWithLifecycle()
    val selectedPackages by vm.selectedInterceptPackages.collectAsStateWithLifecycle()
    val activeRedirects by vm.redirectedApps.collectAsStateWithLifecycle()
    val isRestoring by vm.isRestoringNetwork.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    var browsersOnly by remember { mutableStateOf(false) }

    val savedScroll = remember { vm.getScrollPosition("app_interception") }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = savedScroll.first,
        initialFirstVisibleItemScrollOffset = savedScroll.second
    )
    DisposableEffect(Unit) {
        onDispose {
            vm.saveScrollPosition(
                "app_interception",
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset
            )
        }
    }

    LaunchedEffect(Unit) {
        vm.detectRoot()
        vm.loadLaunchableApps()
    }

    val isRootGranted = rootStatus.state == RootState.GRANTED
    val filteredApps = remember(apps, query, browsersOnly, selectedPackages) {
        val q = query.trim().lowercase()
        apps.filter { app ->
            (!browsersOnly || app.isBrowserLike) &&
                (q.isEmpty() ||
                    app.label.lowercase().contains(q) ||
                    app.packageName.lowercase().contains(q))
        }.sortedWith(
            compareByDescending<InstalledAppEntry> { it.packageName in selectedPackages }
                .thenByDescending { it.isBrowserLike }
                .thenBy { it.label.lowercase() }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ToolTopBar(
            title = s.appInterceptTitle,
            subtitle = "${selectedPackages.size} ${s.appInterceptSelectedCount} · ${activeRedirects.size} ${s.appInterceptActiveCount}",
            onBack = onBack,
            trailing = {
                IconButton(
                    onClick = {
                        vm.detectRoot()
                        vm.loadLaunchableApps()
                    },
                    modifier = Modifier.testTag("app_intercept_refresh_btn")
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = s.refresh)
                }
            }
        )

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Status & Honest Safety Disclosure Card
                item {
                    val accent = if (isRootGranted) EmeraldOk else AmberWarn
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.large,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = if (isRootGranted) Icons.Outlined.CheckCircle else Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = s.appInterceptSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PillTag(rootStatus.state.name, accent)
                                PillTag("${selectedPackages.size} ${s.appInterceptSelectedCount}", CyberCyan)
                                PillTag("${activeRedirects.size} ${s.appInterceptActiveCount}", if (activeRedirects.isNotEmpty()) BurpOrange else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = if (isRootGranted) s.appInterceptRootNote else s.appInterceptNonRootNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = AmberWarn,
                                    modifier = Modifier.size(16.dp).padding(top = 1.dp)
                                )
                                Text(
                                    text = s.appInterceptUninstallNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberWarn
                                )
                            }
                        }
                    }
                }

                // Horizontally Scrollable Action Bar
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { vm.applySelectedAppRedirects(cfg.port) },
                            enabled = isRootGranted,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BurpOrange,
                                contentColor = Color(0xFF1A0900)
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("app_intercept_apply_btn")
                        ) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.appInterceptApplyBtn, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { vm.clearAllAppRedirects() },
                            enabled = isRootGranted || activeRedirects.isNotEmpty(),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("app_intercept_clear_rules_btn")
                        ) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.appInterceptClearAll, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { vm.emergencyRestoreNetwork() },
                            enabled = !isRestoring,
                            border = BorderStroke(1.dp, CoralRed.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("app_intercept_emergency_restore_btn")
                        ) {
                            Icon(Icons.Outlined.Restore, contentDescription = null, tint = CoralRed, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.emergencyRestoreShort, color = CoralRed, maxLines = 1)
                        }
                    }
                }

                // Search & Quick Filters
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        placeholder = { Text(s.appInterceptSearchHint) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_intercept_search_input")
                    )
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !browsersOnly,
                            onClick = { browsersOnly = false },
                            label = { Text("${s.all} (${apps.size})", maxLines = 1) },
                            modifier = Modifier.testTag("app_filter_all")
                        )
                        FilterChip(
                            selected = browsersOnly,
                            onClick = { browsersOnly = true },
                            label = {
                                Text(
                                    "${s.appInterceptBrowsersOnly} (${apps.count { it.isBrowserLike }})",
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.testTag("app_filter_browsers")
                        )
                        if (selectedPackages.isNotEmpty()) {
                            FilterChip(
                                selected = false,
                                onClick = { vm.clearSelectedInterceptPackages() },
                                label = { Text(s.clear, maxLines = 1) },
                                modifier = Modifier.testTag("app_filter_clear_selection")
                            )
                        }
                    }
                }

                if (filteredApps.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Outlined.Apps,
                            title = s.appInterceptNoApps,
                            subtitle = s.appInterceptSearchHint
                        )
                    }
                } else {
                    items(filteredApps, key = { "${it.packageName}:${it.uid}" }) { entry ->
                        val isSelected = entry.packageName in selectedPackages
                        val isActiveNat = activeRedirects.any { it.uid == entry.uid }
                        AppInterceptRow(
                            entry = entry,
                            isSelected = isSelected,
                            isActiveNat = isActiveNat,
                            onToggle = { enabled ->
                                vm.toggleSelectedInterceptPackage(entry.packageName, enabled)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppInterceptRow(
    entry: InstalledAppEntry,
    isSelected: Boolean,
    isActiveNat: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val s = LocalAppStrings.current
    val iconBitmap = remember(entry.packageName, entry.icon) {
        entry.icon?.let { drawableToImageBitmap(it) }
    }
    val borderColor = when {
        isActiveNat -> EmeraldOk.copy(alpha = 0.65f)
        isSelected -> BurpOrange.copy(alpha = 0.65f)
        else -> BorderSubtle
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!isSelected) }
            .testTag("app_row_${entry.packageName}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = entry.label,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(CyberCyan.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Apps,
                        contentDescription = entry.label,
                        tint = CyberCyan,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = entry.label,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (entry.isBrowserLike) {
                        PillTag(s.appInterceptBrowserTag, CyberCyan)
                    }
                    if (isActiveNat) {
                        PillTag("NAT", EmeraldOk)
                    }
                }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = "${entry.packageName} · uid=${entry.uid}",
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Switch(
                checked = isSelected,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag("app_switch_${entry.packageName}")
            )
        }
    }
}

private fun drawableToImageBitmap(drawable: Drawable, sizePx: Int = 96): ImageBitmap? {
    return try {
        val bitmap = if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
            drawable.bitmap
        } else {
            val w = drawable.intrinsicWidth.coerceAtLeast(1).coerceAtMost(sizePx * 2)
            val h = drawable.intrinsicHeight.coerceAtLeast(1).coerceAtMost(sizePx * 2)
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bmp ->
                val canvas = Canvas(bmp)
                drawable.setBounds(0, 0, canvas.width, canvas.height)
                drawable.draw(canvas)
            }
        }
        bitmap.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}
