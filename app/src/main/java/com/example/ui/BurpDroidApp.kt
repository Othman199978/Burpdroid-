package com.example.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.RepeaterScreen
import com.example.ui.screens.ScopeScreen
import com.example.ui.screens.ToolsRouterScreen
import com.example.ui.screens.TrafficScreen
import com.example.ui.theme.AmberDark
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BurpOrange
import com.example.ui.theme.BurpOrangeDark
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceSlate
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

private fun navIcon(dest: MainNavDestination, selected: Boolean): ImageVector = when (dest) {
    MainNavDestination.DASHBOARD -> if (selected) Icons.Filled.Dashboard else Icons.Outlined.Dashboard
    MainNavDestination.TRAFFIC -> if (selected) Icons.Filled.SwapHoriz else Icons.Outlined.SwapHoriz
    MainNavDestination.REPEATER -> if (selected) Icons.Filled.Radar else Icons.Outlined.Radar
    MainNavDestination.TOOLS -> if (selected) Icons.Filled.Build else Icons.Outlined.Build
    MainNavDestination.SCOPE -> if (selected) Icons.Filled.VerifiedUser else Icons.Outlined.VerifiedUser
}

private fun navLabel(dest: MainNavDestination, s: AppStrings): String = when (dest) {
    MainNavDestination.DASHBOARD -> s.navDashboard
    MainNavDestination.TRAFFIC -> s.navTraffic
    MainNavDestination.REPEATER -> s.navRepeater
    MainNavDestination.TOOLS -> s.navTools
    MainNavDestination.SCOPE -> s.navScope
}

@Composable
fun BurpDroidApp(vm: MainViewModel) {
    val context = LocalContext.current
    val currentNav by vm.currentNav.collectAsStateWithLifecycle()
    val backStack by vm.backStack.collectAsStateWithLifecycle()
    val toastMessage by vm.toastMessage.collectAsStateWithLifecycle()
    val languageCode by vm.languageCode.collectAsStateWithLifecycle()
    val strings = remember(languageCode) { AppStrings.forCode(languageCode) }
    val layoutDirection = if (strings.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    var showRestoreDialog by remember { mutableStateOf(false) }

    LaunchedEffect(toastMessage) {
        toastMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.consumeToast()
        }
    }

    // Proper back stack pop handling for Android system back button (Issue 6)
    BackHandler(enabled = backStack.size > 1) {
        vm.popBack()
    }

    val stateHolder = rememberSaveableStateHolder()

    CompositionLocalProvider(
        LocalAppStrings provides strings,
        LocalLayoutDirection provides layoutDirection
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            val useRail = maxWidth >= 600.dp

            if (useRail) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.testTag("navigation_rail")
                    ) {
                        MainNavDestination.entries.forEach { dest ->
                            val selected = currentNav == dest
                            val label = navLabel(dest, strings)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { vm.navigateTo(dest) },
                                icon = { Icon(navIcon(dest, selected), contentDescription = label) },
                                label = { Text(label, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                        GlobalWorkbenchBar(vm = vm, onRequestRestore = { showRestoreDialog = true })
                        ScreenContent(vm, currentNav, stateHolder, Modifier.weight(1f))
                    }
                }
            } else {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    topBar = {
                        GlobalWorkbenchBar(vm = vm, onRequestRestore = { showRestoreDialog = true })
                    },
                    bottomBar = {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            windowInsets = WindowInsets.navigationBars,
                            modifier = Modifier.testTag("navigation_bar")
                        ) {
                            MainNavDestination.entries.forEach { dest ->
                                val selected = currentNav == dest
                                val label = navLabel(dest, strings)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { vm.navigateTo(dest) },
                                    icon = { Icon(navIcon(dest, selected), contentDescription = label) },
                                    label = { Text(label, maxLines = 1) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    ScreenContent(vm, currentNav, stateHolder, Modifier.padding(innerPadding))
                }
            }
        }

        if (showRestoreDialog) {
            AlertDialog(
                onDismissRequest = { showRestoreDialog = false },
                title = { Text(strings.emergencyRestoreConfirmTitle) },
                text = { Text(strings.emergencyRestoreConfirmBody) },
                confirmButton = {
                    Button(
                        onClick = {
                            showRestoreDialog = false
                            vm.emergencyRestoreNetwork()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CoralRed),
                        modifier = Modifier.testTag("confirm_emergency_restore_btn")
                    ) {
                        Text(strings.emergencyRestoreShort)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRestoreDialog = false }) {
                        Text(strings.cancel)
                    }
                }
            )
        }
    }
}

/**
 * Persistent Burp Suite-style global top bar providing instant Intercept ON/OFF toggle,
 * queue count, proxy status dot, and Emergency Network Restoration across all screens.
 */
@Composable
private fun GlobalWorkbenchBar(vm: MainViewModel, onRequestRestore: () -> Unit) {
    val s = LocalAppStrings.current
    val proxyRunning by vm.proxyRunning.collectAsStateWithLifecycle()
    val proxyConfig by vm.proxyConfig.collectAsStateWithLifecycle()
    val interceptOn by vm.interceptEnabled.collectAsStateWithLifecycle()
    val queue by vm.interceptQueue.collectAsStateWithLifecycle()

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Brand + live proxy dot
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.clickable { vm.navigateTo(MainNavDestination.DASHBOARD) }
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .background(if (proxyRunning) EmeraldOk else TextMuted, CircleShape)
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = "BurpDroid",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = "${proxyConfig.bindHost}:${proxyConfig.port}",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                Spacer(Modifier.width(4.dp))

                // Persistent Global Intercept ON/OFF pill
                Surface(
                    onClick = { vm.setInterceptEnabled(!interceptOn) },
                    color = if (interceptOn) AmberDark else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, if (interceptOn) AmberWarn else MaterialTheme.colorScheme.outline),
                    modifier = Modifier.testTag("global_intercept_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (interceptOn) Icons.Filled.PauseCircle else Icons.Filled.PlayArrow,
                            contentDescription = if (interceptOn) s.globalInterceptOn else s.globalInterceptOff,
                            tint = if (interceptOn) AmberWarn else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (interceptOn) {
                                if (queue.isNotEmpty()) "${s.globalInterceptOn} (${queue.size})" else s.globalInterceptOn
                            } else s.globalInterceptOff,
                            color = if (interceptOn) AmberWarn else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Queue shortcut if paused messages exist
                if (queue.isNotEmpty()) {
                    Surface(
                        onClick = {
                            vm.setTrafficTabIndex(1)
                            vm.navigateTo(MainNavDestination.TRAFFIC)
                        },
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.testTag("global_queue_badge")
                    ) {
                        Text(
                            text = "${queue.size} ${s.pausedSuffix}",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            maxLines = 1
                        )
                    }
                }

                // Emergency Network Restore button
                IconButton(
                    onClick = onRequestRestore,
                    modifier = Modifier.testTag("global_emergency_restore_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.HealthAndSafety,
                        contentDescription = s.emergencyRestore,
                        tint = CoralRed,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.outlineVariant)
                    .padding(top = 0.5.dp)
            )
        }
    }
}

@Composable
private fun ScreenContent(
    vm: MainViewModel,
    currentNav: MainNavDestination,
    stateHolder: androidx.compose.runtime.saveable.SaveableStateHolder,
    modifier: Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        stateHolder.SaveableStateProvider(key = currentNav.name) {
            when (currentNav) {
                MainNavDestination.DASHBOARD -> DashboardScreen(vm)
                MainNavDestination.TRAFFIC -> TrafficScreen(vm)
                MainNavDestination.REPEATER -> RepeaterScreen(vm)
                MainNavDestination.TOOLS -> ToolsRouterScreen(vm)
                MainNavDestination.SCOPE -> ScopeScreen(vm)
            }
        }
    }
}
