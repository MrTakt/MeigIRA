package com.meig.link

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import com.meig.link.ui.MainViewModel
import com.meig.link.ui.screens.DevicesScreen
import com.meig.link.ui.screens.HomeScreen
import com.meig.link.ui.screens.LoginScreen
import com.meig.link.ui.screens.SettingsScreen
import com.meig.link.ui.screens.WifiScreen
import com.meig.link.ui.theme.BrandBlue
import com.meig.link.ui.theme.BrandBlueSoft
import com.meig.link.ui.theme.CardWhite
import com.meig.link.ui.theme.MeiGLinkTheme
import com.meig.link.ui.theme.SurfaceBg

private enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Beranda", Icons.Rounded.Home),
    DEVICES("Perangkat", Icons.Rounded.Devices),
    WIFI("Wi-Fi", Icons.Rounded.Wifi),
    SETTINGS("Pengaturan", Icons.Rounded.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MeiGLinkTheme {
                MeiGLinkApp()
            }
        }
    }
}

@Composable
private fun MeiGLinkApp(vm: MainViewModel = viewModel()) {
    val uiState by vm.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by remember { mutableStateOf(Tab.HOME) }

    LaunchedEffect(uiState.message, uiState.error) {
        val text = uiState.message ?: uiState.error
        if (!text.isNullOrBlank()) {
            snackbarHostState.showSnackbar(text)
            vm.clearMessages()
        }
    }

    if (!uiState.isAuthenticated) {
        LoginScreen(
            isLoading = uiState.isLoading,
            error = uiState.error,
            onLogin = vm::login,
            onDemoMode = vm::enterDemoMode
        )
        return
    }

    Scaffold(
        containerColor = SurfaceBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(containerColor = CardWhite) {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = BrandBlue,
                            selectedTextColor = BrandBlue,
                            indicatorColor = BrandBlueSoft
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (currentTab) {
                Tab.HOME -> HomeScreen(
                    state = uiState.dashboard,
                    onToggleData = vm::toggleDataSwitch,
                    onToggleRoam = vm::toggleRoamSwitch,
                    onNavigateDevices = { currentTab = Tab.DEVICES },
                    onNavigateWifi = { currentTab = Tab.WIFI }
                )
                Tab.DEVICES -> DevicesScreen(
                    devices = uiState.dashboard.devices,
                    onToggleBlock = vm::toggleBlockDevice
                )
                Tab.WIFI -> WifiScreen(
                    wifi5g = uiState.dashboard.wifi5g,
                    wifi24g = uiState.dashboard.wifi24g,
                    wpsStatus = uiState.dashboard.wpsStatus,
                    onSaveBand = vm::saveWifiConfig,
                    onTriggerWps = vm::triggerWps
                )
                Tab.SETTINGS -> SettingsScreen(
                    state = uiState.dashboard,
                    onToggleData = vm::toggleDataSwitch,
                    onToggleRoam = vm::toggleRoamSwitch,
                    onToggleUpnp = vm::toggleUpnp,
                    onChangeLanguage = vm::changeLanguage,
                    onClearStatistics = vm::clearStatistics,
                    onReboot = vm::rebootRouter,
                    onLogout = vm::logout
                )
            }
        }
    }
}
