package com.garyfimo.assistant.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.garyfimo.assistant.AssistantViewModel
import com.garyfimo.assistant.UiState
import com.garyfimo.assistant.WifiStatus

/** Expressions the device can show, in button order: id sent to the device, label. */
private val Expressions = listOf(
    "smile" to "\uD83D\uDE0A Smile",
    "cry" to "\uD83D\uDE22 Cry",
    "love" to "\uD83D\uDE0D Love",
    "listen" to "\uD83D\uDC42 Listen",
    "speak" to "\uD83D\uDDE3\uFE0F Speak",
)

/** What you see every day: pick the avatar and play with it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeScreen(state: UiState, vm: AssistantViewModel) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(8.dp))
        Text(
            "${state.savedName ?: "Device"} · WiFi ${wifiText(state).lowercase()}",
            style = MaterialTheme.typography.bodySmall,
        )

        if (state.wifi != WifiStatus.Connected) {
            Spacer(Modifier.height(8.dp))
            Text(
                "The device isn't on WiFi right now. It reconnects on its own; if not, open Settings.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
            )
        }
        if (state.keySet == false) {
            Spacer(Modifier.height(12.dp))
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Add your Gemini key", style = MaterialTheme.typography.titleMedium)
                    Text("Without it your device can't answer questions.", style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = vm::openSettings, Modifier.padding(top = 8.dp)) { Text("Add key") }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("Choose your avatar", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AvatarList.forEach { art ->
                AvatarTile(art, selected = state.avatar == art.id, modifier = Modifier.weight(1f)) { vm.selectAvatar(art.id) }
            }
        }

        Spacer(Modifier.height(24.dp))
        Text("Expressions", style = MaterialTheme.typography.titleMedium)
        Text("Shown on the device for a few seconds, with a matching sound.", style = MaterialTheme.typography.bodySmall)
        FlowRow(
            Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Expressions.forEach { (id, label) -> Button(onClick = { vm.express(id) }) { Text(label) } }
        }

        if (state.wifi == WifiStatus.Connected && state.keySet == true) {
            Spacer(Modifier.height(20.dp))
            Text(
                "Press the BOOT button on the device and ask something.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}
