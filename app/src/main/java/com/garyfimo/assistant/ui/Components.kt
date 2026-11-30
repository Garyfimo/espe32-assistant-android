package com.garyfimo.assistant.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.garyfimo.assistant.UiState
import com.garyfimo.assistant.WifiStatus

/** Centered title + text + one button. */
@Composable
internal fun Message(title: String, body: String, button: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onClick) { Text(button) }
    }
}

internal fun wifiText(state: UiState): String = when (state.wifi) {
    WifiStatus.Connected -> "Connected${state.ip?.let { " ($it)" } ?: ""}"
    WifiStatus.Connecting -> "Connecting…"
    WifiStatus.Failed -> "Failed — check the password"
    WifiStatus.NotSetUp -> "Not set up"
    WifiStatus.Disconnected -> "Disconnected"
    WifiStatus.Unknown -> "…"
}

/** The same 32x32 pixel art the device shows, as a selectable tile. */
@Composable
internal fun AvatarTile(art: AvatarArt, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        border = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(112.dp)) {
                val cell = size.width / 32f
                art.rows.forEachIndexed { y, row ->
                    row.forEachIndexed { x, ch ->
                        AvatarPalette.colors[ch]?.let { argb ->
                            drawRect(Color(argb), Offset(x * cell, y * cell), Size(cell + 0.6f, cell + 0.6f))
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(art.title, style = MaterialTheme.typography.titleMedium)
            if (selected) {
                Text("Selected", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
internal fun PasswordDialog(
    ssid: String,
    editableSsid: Boolean,
    onDismiss: () -> Unit,
    onConnect: (ssid: String, password: String) -> Unit,
) {
    var name by remember { mutableStateOf(ssid) }
    var pw by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editableSsid) "Join network" else "Join \"$ssid\"") },
        text = {
            Column {
                if (editableSsid) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Network name") })
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = pw, onValueChange = { pw = it }, singleLine = true,
                    label = { Text("Password (leave empty if open)") },
                    visualTransformation = PasswordVisualTransformation(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConnect(name, pw) }, enabled = name.isNotBlank()) { Text("Connect") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Gemini key field; the key is only ever sent to the device, never stored on the phone. */
@Composable
internal fun KeyEntry(keySet: Boolean?, onSave: (String) -> Unit) {
    var key by remember { mutableStateOf("") }
    Column {
        Text("Gemini API key", style = MaterialTheme.typography.titleMedium)
        Text(
            "Stored on the device only. Get a key at aistudio.google.com.",
            style = MaterialTheme.typography.bodySmall,
        )
        OutlinedTextField(
            value = key, onValueChange = { key = it }, singleLine = true,
            label = { Text(if (keySet == true) "Replace saved key" else "API key") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        Button(
            onClick = { onSave(key); key = "" },
            enabled = key.isNotBlank(),
            modifier = Modifier.padding(top = 8.dp),
        ) { Text("Save key") }
    }
}
