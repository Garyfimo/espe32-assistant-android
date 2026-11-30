package com.garyfimo.assistant.ui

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.garyfimo.assistant.AssistantViewModel
import com.garyfimo.assistant.UiState

/** Rarely needed: change WiFi, change the key, or forget the device. */
@Composable
internal fun SettingsScreen(state: UiState, vm: AssistantViewModel) {
    var confirmForget by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(8.dp))

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("WiFi", style = MaterialTheme.typography.titleMedium)
                Text(wifiText(state), style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = vm::openWifi) { Text("Change WiFi") }
                    OutlinedButton(onClick = vm::forgetWifi) { Text("Forget WiFi") }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) { KeyEntry(state.keySet, vm::saveGeminiKey) }
        }

        Spacer(Modifier.height(16.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Device", style = MaterialTheme.typography.titleMedium)
                Text(state.savedName ?: "Assistant device", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = { confirmForget = true }, Modifier.padding(top = 8.dp)) { Text("Forget this device") }
            }
        }

        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = vm::closeSettings) { Text("Back") }
        Spacer(Modifier.height(24.dp))
    }

    if (confirmForget) {
        AlertDialog(
            onDismissRequest = { confirmForget = false },
            title = { Text("Forget this device?") },
            text = { Text("The app will go back to the first-time setup. The device keeps its WiFi settings.") },
            confirmButton = { TextButton(onClick = { confirmForget = false; vm.forgetDevice() }) { Text("Forget") } },
            dismissButton = { TextButton(onClick = { confirmForget = false }) { Text("Cancel") } },
        )
    }
}
