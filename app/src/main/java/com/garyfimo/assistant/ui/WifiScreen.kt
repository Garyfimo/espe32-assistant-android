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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.garyfimo.assistant.AssistantViewModel
import com.garyfimo.assistant.Network
import com.garyfimo.assistant.UiState

/** First-run step 2 (and "Change WiFi" from Settings): choose a network, optionally add the Gemini key. */
@Composable
internal fun WifiScreen(state: UiState, vm: AssistantViewModel) {
    var picked by remember { mutableStateOf<Network?>(null) }
    var manual by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.scanWifi() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(8.dp))
        Text(
            if (state.setupComplete) "Choose a new network"
            else "Your device needs WiFi to reach Gemini. Pick your network.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(8.dp))
        Text("WiFi: ${wifiText(state)}", style = MaterialTheme.typography.bodyMedium)

        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("WiFi networks", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = vm::scanWifi, enabled = !state.scanning) {
                Text(if (state.scanning) "Scanning…" else "Rescan")
            }
        }
        Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Column {
                if (state.networks.isEmpty()) {
                    Text(
                        if (state.scanning) "Looking for networks…" else "No networks found. Tap Rescan.",
                        Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium,
                    )
                }
                state.networks.forEachIndexed { i, n ->
                    if (i > 0) HorizontalDivider()
                    Row(
                        Modifier.fillMaxWidth().clickable { picked = n }.padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(n.ssid, style = MaterialTheme.typography.bodyLarge)
                        Text("${n.rssi} dBm", style = MaterialTheme.typography.bodySmall)
                    }
                }
                HorizontalDivider()
                TextButton(onClick = { manual = true }, Modifier.padding(horizontal = 8.dp)) { Text("Other / hidden network…") }
            }
        }

        if (state.keySet != true) {
            Spacer(Modifier.height(24.dp))
            KeyEntry(state.keySet, vm::saveGeminiKey)
        }

        if (state.setupComplete) {
            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = vm::closeWifi) { Text("Back") }
        }
        Spacer(Modifier.height(24.dp))
    }

    picked?.let { n ->
        PasswordDialog(
            ssid = n.ssid, editableSsid = false,
            onDismiss = { picked = null },
            onConnect = { _, pw -> vm.connectWifi(n.ssid, pw); picked = null },
        )
    }
    if (manual) {
        PasswordDialog(
            ssid = "", editableSsid = true,
            onDismiss = { manual = false },
            onConnect = { s, pw -> vm.connectWifi(s, pw); manual = false },
        )
    }
}
