package com.garyfimo.assistant.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/** Must match main/app_ble.c in the firmware. */
object Uuids {
    val SERVICE: UUID = UUID.fromString("5ea10001-0000-4000-8000-00155d000001")
    val CONFIG: UUID = UUID.fromString("5ea10002-0000-4000-8000-00155d000001")
    val STATUS: UUID = UUID.fromString("5ea10003-0000-4000-8000-00155d000001")
    val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
}

data class FoundDevice(val name: String, val address: String, val rssi: Int, val device: BluetoothDevice)

enum class LinkState { Idle, Connecting, Pairing, Ready, Failed }

/**
 * Minimal BLE client for the Assistant device: scan -> connect -> passkey bond -> MTU ->
 * discover -> subscribe to status notifications. Writes are serialized (one GATT op at a time).
 */
@SuppressLint("MissingPermission") // The UI only calls in here after permissions are granted.
class BleClient(private val context: Context, private val scope: CoroutineScope) {

    private val manager = context.getSystemService(BluetoothManager::class.java)
    private val adapter get() = manager.adapter

    private var gatt: BluetoothGatt? = null
    private var configChar: BluetoothGattCharacteristic? = null
    private val writeMutex = Mutex()

    private val _devices = MutableStateFlow<List<FoundDevice>>(emptyList())
    val devices: StateFlow<List<FoundDevice>> = _devices.asStateFlow()

    private val _link = MutableStateFlow(LinkState.Idle)
    val link: StateFlow<LinkState> = _link.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _lines = MutableSharedFlow<String>(extraBufferCapacity = 128)
    /** Text lines notified by the device (see app_prov.c / app_wifi.h in the firmware). */
    val lines: SharedFlow<String> = _lines.asSharedFlow()

    private var connectD: CompletableDeferred<Boolean>? = null
    private var bondD: CompletableDeferred<Boolean>? = null
    private var mtuD: CompletableDeferred<Unit>? = null
    private var servicesD: CompletableDeferred<Boolean>? = null
    private var descD: CompletableDeferred<Int>? = null
    private var writeD: CompletableDeferred<Int>? = null
    private var scanning = false

    fun isBluetoothOn(): Boolean = adapter?.isEnabled == true

    // ---- scanning -------------------------------------------------------------------------

    private val scanCb = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, r: ScanResult) {
            val name = r.scanRecord?.deviceName ?: r.device.name ?: "Assistant device"
            val found = FoundDevice(name, r.device.address, r.rssi, r.device)
            _devices.update { list -> (list.filter { it.address != found.address } + found).sortedByDescending { it.rssi } }
        }

        override fun onScanFailed(errorCode: Int) {
            scanning = false
            _error.value = "Scan failed ($errorCode)"
        }
    }

    fun startScan() {
        if (scanning) return
        val scanner = adapter?.bluetoothLeScanner ?: return
        _devices.value = emptyList()
        _error.value = null
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(Uuids.SERVICE)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        scanner.startScan(listOf(filter), settings, scanCb)
        scanning = true
    }

    fun stopScan() {
        if (!scanning) return
        adapter?.bluetoothLeScanner?.stopScan(scanCb)
        scanning = false
    }

    // ---- connecting -----------------------------------------------------------------------

    private val bondReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val state = i.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR)
            val prev = i.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, BluetoothDevice.ERROR)
            when {
                state == BluetoothDevice.BOND_BONDED -> bondD?.complete(true)
                state == BluetoothDevice.BOND_NONE && prev == BluetoothDevice.BOND_BONDING -> bondD?.complete(false)
            }
        }
    }
    private var receiverRegistered = false

    private val gattCb = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                connectD?.complete(true)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                connectD?.complete(false)
                bondD?.complete(false)
                servicesD?.complete(false)
                g.close()
                if (gatt === g) gatt = null
                configChar = null
                if (_link.value == LinkState.Ready) {
                    _error.value = "Device disconnected"
                    _link.value = LinkState.Failed
                }
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) { mtuD?.complete(Unit) }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            servicesD?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            descD?.complete(status)
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            writeD?.complete(status)
        }

        // Android 13+
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            if (c.uuid == Uuids.STATUS) _lines.tryEmit(value.toString(Charsets.UTF_8))
        }

        // Android 12 and below
        @Deprecated("Used on API < 33")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < 33 && c.uuid == Uuids.STATUS) {
                _lines.tryEmit((c.value ?: ByteArray(0)).toString(Charsets.UTF_8))
            }
        }
    }

    fun connect(dev: FoundDevice) {
        scope.launch {
            try {
                connectInternal(dev.device)
            } catch (e: Throwable) {
                fail(e.message ?: "Connection failed")
            }
        }
    }

    /** Reconnects to a device we already know (no scan needed). */
    fun connectAddress(address: String) {
        val dev = try {
            adapter.getRemoteDevice(address)
        } catch (e: IllegalArgumentException) {
            fail("Invalid device address")
            return
        }
        scope.launch {
            try {
                connectInternal(dev)
            } catch (e: Throwable) {
                fail(e.message ?: "Connection failed")
            }
        }
    }

    private fun fail(msg: String) {
        _error.value = msg
        _link.value = LinkState.Failed
        gatt?.disconnect()
    }

    private suspend fun connectInternal(d: BluetoothDevice) {
        stopScan()
        _error.value = null
        _link.value = LinkState.Connecting
        if (!receiverRegistered) {
            ContextCompat.registerReceiver(
                context, bondReceiver, IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            receiverRegistered = true
        }

        connectD = CompletableDeferred()
        gatt = d.connectGatt(context, false, gattCb, BluetoothDevice.TRANSPORT_LE)
        if (withTimeoutOrNull(15_000) { connectD!!.await() } != true) error("Could not connect to the device")

        if (d.bondState != BluetoothDevice.BOND_BONDED) {
            // The device shows a 6-digit code; Android pops up a dialog to type it.
            _link.value = LinkState.Pairing
            bondD = CompletableDeferred()
            if (!d.createBond()) error("Could not start pairing")
            if (withTimeoutOrNull(90_000) { awaitBond(d) } != true) {
                error("Pairing failed. If this phone paired before, remove \"${d.name}\" in Bluetooth settings and retry.")
            }
            delay(800) // let the link re-encrypt
        }
        _link.value = LinkState.Connecting

        val g = gatt ?: error("Disconnected")
        mtuD = CompletableDeferred()
        if (g.requestMtu(247)) withTimeoutOrNull(5_000) { mtuD!!.await() }

        servicesD = CompletableDeferred()
        g.discoverServices()
        if (withTimeoutOrNull(10_000) { servicesD!!.await() } != true) error("Service discovery failed")
        val svc = g.getService(Uuids.SERVICE) ?: error("This is not an Assistant device")
        configChar = svc.getCharacteristic(Uuids.CONFIG) ?: error("Missing config characteristic")
        val status = svc.getCharacteristic(Uuids.STATUS) ?: error("Missing status characteristic")

        g.setCharacteristicNotification(status, true)
        val cccd = status.getDescriptor(Uuids.CCCD) ?: error("Missing notification descriptor")
        descD = CompletableDeferred()
        if (Build.VERSION.SDK_INT >= 33) {
            g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
        } else {
            @Suppress("DEPRECATION")
            run {
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                g.writeDescriptor(cccd)
            }
        }
        if (withTimeoutOrNull(8_000) { descD!!.await() } != BluetoothGatt.GATT_SUCCESS) {
            error("Could not subscribe to the device (pairing may be out of sync)")
        }
        _link.value = LinkState.Ready
        send("status")
    }

    /**
     * Waits for the bond to finish. Polls the bond state as well as listening to the broadcast,
     * because the broadcast is not delivered reliably on every Android version.
     */
    private suspend fun awaitBond(d: BluetoothDevice): Boolean {
        var sawBonding = false
        while (true) {
            when (d.bondState) {
                BluetoothDevice.BOND_BONDED -> return true
                BluetoothDevice.BOND_BONDING -> sawBonding = true
                BluetoothDevice.BOND_NONE -> if (sawBonding) return false
            }
            if (bondD?.isCompleted == true) return bondD!!.await()
            delay(250)
        }
    }

    // ---- writing --------------------------------------------------------------------------

    /** Sends one text command to the device's config characteristic. Returns true on success. */
    suspend fun send(command: String): Boolean = writeMutex.withLock {
        val g = gatt ?: return false
        val c = configChar ?: return false
        val bytes = command.toByteArray(Charsets.UTF_8)
        writeD = CompletableDeferred()
        val started = if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(c, bytes, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) ==
                BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            run {
                c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                c.value = bytes
                g.writeCharacteristic(c)
            }
        }
        if (!started) return false
        withTimeoutOrNull(5_000) { writeD!!.await() } == BluetoothGatt.GATT_SUCCESS
    }

    fun disconnect() {
        gatt?.disconnect()
        _link.value = LinkState.Idle
        _error.value = null
    }

    fun close() {
        stopScan()
        gatt?.close()
        gatt = null
        if (receiverRegistered) {
            context.unregisterReceiver(bondReceiver)
            receiverRegistered = false
        }
    }
}
