package com.example.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.RepeaterScreen
import com.example.ui.screens.ScopeScreen
import com.example.ui.screens.ToolsRouterScreen
import com.example.ui.screens.TrafficScreen
import com.example.ui.theme.BurpOrange
import com.example.ui.theme.BurpOrangeDark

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
    val toastMessage by vm.toastMessage.collectAsStateWithLifecycle()
    val languageCode by vm.languageCode.collectAsStateWithLifecycle()
    val strings = remember(languageCode) { AppStrings.forCode(languageCode) }
    val layoutDirection = if (strings.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    LaunchedEffect(toastMessage) {
        toastMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.consumeToast()
        }
    }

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
                                label = { Text(label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = BurpOrange,
                                    selectedTextColor = BurpOrange,
                                    indicatorColor = BurpOrangeDark
                                ),
                                modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                            )
                        }
                    }
                    ScreenContent(vm, currentNav, Modifier.weight(1f))
                }
            } else {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets.safeDrawing,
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
                                        selectedIconColor = BurpOrange,
                                        selectedTextColor = BurpOrange,
                                        indicatorColor = BurpOrangeDark
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    ScreenContent(vm, currentNav, Modifier.padding(innerPadding))
                }
            }
        }
    }
}

@Composable
private fun ScreenContent(vm: MainViewModel, currentNav: MainNavDestination, modifier: Modifier) {
    Box(modifier = modifier.fillMaxSize()) {
        when (currentNav) {
            MainNavDestination.DASHBOARD -> DashboardScreen(vm)
            MainNavDestination.TRAFFIC -> TrafficScreen(vm)
            MainNavDestination.REPEATER -> RepeaterScreen(vm)
            MainNavDestination.TOOLS -> ToolsRouterScreen(vm)
            MainNavDestination.SCOPE -> ScopeScreen(vm)
        }
    }
}
