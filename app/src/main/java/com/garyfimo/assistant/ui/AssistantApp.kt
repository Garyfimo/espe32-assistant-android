package com.garyfimo.assistant.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.garyfimo.assistant.AssistantViewModel
import com.garyfimo.assistant.UiState
import com.garyfimo.assistant.WifiStatus
import com.garyfimo.assistant.ble.LinkState
import kotlinx.coroutines.delay

/**
 * Screens, in first-run order: Permission/BtOff -> Scan (pair) -> Wifi -> Home.
 * After setup the app reconnects by itself and opens straight on Home.
 */
internal enum class Route { Permission, BtOff, Scan, Connecting, Reconnect, Loading, Wifi, Home, Settings }

internal fun routeOf(s: UiState, granted: Boolean, btOn: Boolean): Route = when {
    !granted -> Route.Permission
    !btOn -> Route.BtOff
    s.link == LinkState.Idle || s.link == LinkState.Failed ->
        when {
            s.savedAddress == null -> Route.Scan                 // first run (or device forgotten)
            !s.autoTried -> Route.Connecting                     // about to reconnect automatically
            else -> Route.Reconnect                              // device unreachable
        }
    s.link == LinkState.Connecting || s.link == LinkState.Pairing -> Route.Connecting
    s.showSettings -> Route.Settings
    s.showWifi -> Route.Wifi
    s.wifi == WifiStatus.Unknown -> Route.Loading                // waiting for the device's status
    !s.setupComplete -> if (s.wifi == WifiStatus.Connected) Route.Home else Route.Wifi
    s.wifi == WifiStatus.NotSetUp -> Route.Wifi                  // WiFi was erased
    else -> Route.Home
}

private fun requiredPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= 31) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

private fun hasPermissions(ctx: Context) = requiredPermissions().all {
    ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
}

private fun titleFor(r: Route) = when (r) {
    Route.Permission, Route.BtOff, Route.Scan, Route.Connecting, Route.Reconnect -> "Connect your device"
    Route.Wifi -> "WiFi"
    Route.Settings -> "Settings"
    Route.Home, Route.Loading -> "Assistant"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantApp(vm: AssistantViewModel = viewModel()) {
    val ctx = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val devices by vm.devices.collectAsStateWithLifecycle()

    var granted by remember { mutableStateOf(hasPermissions(ctx)) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = hasPermissions(ctx)
    }
    var btOn by remember { mutableStateOf(granted && vm.bluetoothOn()) }
    val btLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        btOn = vm.bluetoothOn()
    }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.notice) {
        state.notice?.let { snackbar.showSnackbar(it); vm.clearNotice() }
    }

    val route = routeOf(state, granted, btOn)

    // Reconnect to the remembered device once per launch.
    LaunchedEffect(granted, btOn, state.savedAddress, state.link, state.autoTried) {
        if (granted && btOn && state.savedAddress != null && state.link == LinkState.Idle && !state.autoTried) {
            vm.autoConnect()
        }
    }
    // Only scan while the pairing screen is showing.
    LaunchedEffect(route) { if (route == Route.Scan) vm.startScan() else vm.stopScan() }

    BackHandler(enabled = route == Route.Settings || (route == Route.Wifi && state.setupComplete)) {
        if (route == Route.Settings) vm.closeSettings() else vm.closeWifi()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(titleFor(route)) },
                actions = { if (route == Route.Home) TextButton(onClick = vm::openSettings) { Text("Settings") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp)) {
            when (route) {
                Route.Permission -> Message(
                    "Bluetooth permission needed",
                    "Allow Bluetooth access so the app can find and pair with your Assistant device.",
                    "Allow",
                ) { permLauncher.launch(requiredPermissions()) }

                Route.BtOff -> Message("Bluetooth is off", "Turn Bluetooth on to find your device.", "Turn on") {
                    btLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                }

                Route.Scan -> ScanScreen(state, devices, vm::connect)
                Route.Connecting -> ConnectingScreen(state, vm::cancelConnect)
                Route.Reconnect -> ReconnectScreen(state, vm::retry, vm::forgetDevice)

                Route.Loading -> {
                    // The device normally answers within a moment; ask again if it doesn't.
                    LaunchedEffect(Unit) { repeat(3) { delay(3000); vm.refreshStatus() } }
                    LoadingScreen("Reading your device…")
                }

                Route.Wifi -> WifiScreen(state, vm)
                Route.Home -> HomeScreen(state, vm)
                Route.Settings -> SettingsScreen(state, vm)
            }
        }
    }
}
