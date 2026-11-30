package com.garyfimo.assistant

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.garyfimo.assistant.ble.BleClient
import com.garyfimo.assistant.ble.FoundDevice
import com.garyfimo.assistant.ble.LinkState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class Network(val ssid: String, val rssi: Int)

enum class WifiStatus { Unknown, NotSetUp, Connecting, Connected, Failed, Disconnected }

data class UiState(
    // live link to the device
    val link: LinkState = LinkState.Idle,
    val error: String? = null,
    val networks: List<Network> = emptyList(),
    val scanning: Boolean = false,
    val wifi: WifiStatus = WifiStatus.Unknown,
    val ip: String? = null,
    val keySet: Boolean? = null,
    val avatar: String? = null,
    val notice: String? = null,
    // remembered between launches
    val savedName: String? = null,
    val savedAddress: String? = null,
    val setupComplete: Boolean = false,
    // navigation
    val showWifi: Boolean = false,
    val showSettings: Boolean = false,
    val autoTried: Boolean = false,
)

class AssistantViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    private val ble = BleClient(app, viewModelScope)

    /** Device we are connecting to; saved once the link is fully up. */
    private var pending: Pair<String, String>? = null // name, address

    val devices: StateFlow<List<FoundDevice>> = ble.devices

    private val _state = MutableStateFlow(
        UiState(
            savedName = prefs.deviceName,
            savedAddress = prefs.deviceAddress,
            setupComplete = prefs.setupComplete,
        ),
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            ble.link.collect { link ->
                _state.update { it.copy(link = link) }
                when (link) {
                    LinkState.Ready -> {
                        pending?.let { (name, address) ->
                            prefs.deviceName = name
                            prefs.deviceAddress = address
                            _state.update { it.copy(savedName = name, savedAddress = address) }
                        }
                        scanWifi()
                    }
                    LinkState.Idle, LinkState.Failed ->
                        _state.update {
                            it.copy(wifi = WifiStatus.Unknown, keySet = null, avatar = null, networks = emptyList(), scanning = false)
                        }
                    else -> Unit
                }
            }
        }
        viewModelScope.launch { ble.error.collect { e -> _state.update { it.copy(error = e) } } }
        viewModelScope.launch { ble.lines.collect(::onLine) }
        viewModelScope.launch {
            _state.map { it.avatar }.distinctUntilChanged().collect { id ->
                if (id != null) LauncherIcon.request(getApplication(), id)
            }
        }
    }

    private fun onLine(line: String) {
        when {
            line.startsWith("ap:") -> {
                val p = line.split(":", limit = 3) // SSIDs may contain ':'
                val rssi = p.getOrNull(1)?.toIntOrNull()
                val ssid = p.getOrNull(2)
                if (rssi != null && !ssid.isNullOrEmpty()) {
                    _state.update { s ->
                        s.copy(networks = (s.networks.filter { it.ssid != ssid } + Network(ssid, rssi)).sortedByDescending { it.rssi })
                    }
                }
            }
            line == "wifi:scanning" -> _state.update { it.copy(scanning = true, networks = emptyList()) }
            line == "wifi:scan_done" -> _state.update { it.copy(scanning = false) }
            line == "wifi:connecting" -> _state.update { it.copy(wifi = WifiStatus.Connecting, ip = null) }
            line.startsWith("wifi:connected:") -> {
                val wasJoining = _state.value.wifi == WifiStatus.Connecting
                prefs.setupComplete = true
                _state.update {
                    it.copy(
                        wifi = WifiStatus.Connected,
                        ip = line.removePrefix("wifi:connected:"),
                        setupComplete = true,
                        showWifi = if (wasJoining) false else it.showWifi, // done joining -> back to Home
                        notice = if (wasJoining) "WiFi connected" else it.notice,
                    )
                }
            }
            line == "wifi:failed" -> _state.update { it.copy(wifi = WifiStatus.Failed, notice = "Could not join the network. Check the password.") }
            line == "wifi:unconfigured" -> _state.update { it.copy(wifi = WifiStatus.NotSetUp) }
            line == "wifi:disconnected" -> _state.update { it.copy(wifi = WifiStatus.Disconnected) }
            line == "wifi:forgot" -> _state.update { it.copy(notice = "WiFi settings erased from the device") }
            line.startsWith("avatar:") -> {
                val id = line.removePrefix("avatar:")
                _state.update { it.copy(avatar = id.takeIf { v -> v != "error" } ?: it.avatar) }
            }
            line == "key:set" -> _state.update { it.copy(keySet = true) }
            line == "key:missing" -> _state.update { it.copy(keySet = false) }
        }
    }

    // ---- Bluetooth / connection ------------------------------------------------------------

    fun bluetoothOn() = ble.isBluetoothOn()
    fun startScan() = ble.startScan()
    fun stopScan() = ble.stopScan()

    fun connect(d: FoundDevice) {
        pending = d.name to d.address
        ble.connect(d)
    }

    /** Reconnects to the remembered device (called once automatically per app launch). */
    fun autoConnect() {
        _state.update { it.copy(autoTried = true) }
        retry()
    }

    fun retry() {
        val address = _state.value.savedAddress ?: return
        pending = (_state.value.savedName ?: "Assistant device") to address
        _state.update { it.copy(autoTried = true) }
        ble.connectAddress(address)
    }

    fun cancelConnect() = ble.disconnect()

    /** Forgets the paired device; the app returns to the first-run flow. */
    fun forgetDevice() {
        ble.disconnect()
        prefs.clear()
        pending = null
        _state.update {
            it.copy(savedName = null, savedAddress = null, setupComplete = false, showSettings = false, showWifi = false, autoTried = false)
        }
    }

    fun refreshStatus() {
        viewModelScope.launch { ble.send("status") }
    }

    // ---- navigation ------------------------------------------------------------------------

    fun openSettings() = _state.update { it.copy(showSettings = true) }
    fun closeSettings() = _state.update { it.copy(showSettings = false) }
    fun openWifi() = _state.update { it.copy(showSettings = false, showWifi = true) }
    fun closeWifi() = _state.update { it.copy(showWifi = false) }
    fun clearNotice() = _state.update { it.copy(notice = null) }

    // ---- device commands -------------------------------------------------------------------

    fun scanWifi() {
        viewModelScope.launch { ble.send("scan") }
    }

    fun connectWifi(ssid: String, password: String) {
        viewModelScope.launch {
            ble.send("ssid=$ssid")
            ble.send("pass=$password")
            ble.send("connect")
        }
    }

    fun saveGeminiKey(key: String) {
        viewModelScope.launch {
            if (ble.send("gkey=${key.trim()}")) _state.update { it.copy(notice = "Gemini key saved on the device") }
        }
    }

    fun selectAvatar(id: String) {
        _state.update { it.copy(avatar = id) }   // optimistic; the device confirms with "avatar:<id>"
        viewModelScope.launch { ble.send("avatar=$id") }
    }

    /** Shows an expression on the device for a few seconds, with its sound: smile, cry, love, listen, speak. */
    fun express(id: String) {
        viewModelScope.launch { ble.send("expr=$id") }
    }

    fun forgetWifi() {
        viewModelScope.launch { ble.send("forget") }
    }

    override fun onCleared() {
        ble.close()
    }
}
