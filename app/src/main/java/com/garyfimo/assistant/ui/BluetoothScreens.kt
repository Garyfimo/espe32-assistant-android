package com.garyfimo.assistant.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.garyfimo.assistant.UiState
import com.garyfimo.assistant.ble.FoundDevice
import com.garyfimo.assistant.ble.LinkState

/** First-run step 1: find the device and pair with it. */
@Composable
internal fun ScanScreen(state: UiState, devices: List<FoundDevice>, onPick: (FoundDevice) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(8.dp))
        Text("Nearby devices", style = MaterialTheme.typography.titleMedium)
        Text(
            "Power on your device. It shows up here within a few seconds.",
            style = MaterialTheme.typography.bodySmall,
        )
        state.error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(12.dp))
        if (devices.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.height(24.dp))
                Spacer(Modifier.padding(6.dp))
                Text("Searching…")
            }
        }
        LazyColumn {
            items(devices, key = { it.address }) { d ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { onPick(d) }) {
                    Column(Modifier.padding(16.dp)) {
                        Text(d.name, style = MaterialTheme.typography.titleMedium)
                        Text("${d.address}  ·  ${d.rssi} dBm", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

/** Shown while connecting or pairing (also on the automatic reconnect at app start). */
@Composable
internal fun ConnectingScreen(state: UiState, onCancel: () -> Unit) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        if (state.link == LinkState.Pairing) {
            Text("Pairing", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text(
                "Look at the device screen: it shows a 6-digit code. Type it into the Bluetooth pairing request that appears on this phone.",
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            Text("Connecting to ${state.savedName ?: "your device"}…", style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onCancel) { Text("Cancel") }
    }
}

/** The remembered device can't be reached (switched off, out of range). */
@Composable
internal fun ReconnectScreen(state: UiState, onRetry: () -> Unit, onChooseOther: () -> Unit) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Can't reach ${state.savedName ?: "your device"}", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            state.error ?: "Make sure it is powered on and nearby.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRetry) { Text("Try again") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onChooseOther) { Text("Choose another device") }
    }
}

/** Connected but the device has not reported its state yet. */
@Composable
internal fun LoadingScreen(text: String) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
