package com.hyptec.evcheck

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.Executors

class ObdReadOnlyReader(
    private val context: Context,
    private val onState: (EvTelemetryState) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioExecutor = Executors.newSingleThreadExecutor()

    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var notifyChar: BluetoothGattCharacteristic? = null
    private var scanning = false

    private val responseBuffer = StringBuilder()
    private var currentState = EvTelemetryState()
    private var pendingCommand = ""

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val dev = result.device ?: return
            val name = dev.name ?: result.scanRecord?.deviceName.orEmpty()
            if (isVgateDevice(name)) {
                stopBleScan()
                updateBadge("FOUND $name")
                connectBleDevice(dev)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun connectBondedVlink() {
        disconnect()
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter: BluetoothAdapter? = btManager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            updateBadge("BT OFF")
            return
        }
        startBleScan(adapter)
    }

    @SuppressLint("MissingPermission")
    fun connectDevice(device: BluetoothDevice) {
        disconnect()
        val name = device.name ?: "IOS-VLink"
        updateBadge("CONNECT $name")
        connectBleDevice(device)
    }

    @SuppressLint("MissingPermission")
    private fun startBleScan(adapter: BluetoothAdapter) {
        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            updateBadge("NO BLE")
            return
        }
        scanning = true
        updateBadge("SCAN BLE...")
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        scanner.startScan(null, settings, scanCallback)

        mainHandler.postDelayed({
            if (scanning) {
                stopBleScan()
                updateBadge("NOT FOUND")
            }
        }, 12_000L)
    }

    @SuppressLint("MissingPermission")
    private fun stopBleScan() {
        if (!scanning) return
        scanning = false
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        runCatching { btManager?.adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
    }

    @SuppressLint("MissingPermission")
    private fun connectBleDevice(device: BluetoothDevice) {
        updateBadge("CONNECTING...")
        gatt = device.connectGatt(context, false, object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    updateBadge("DISCOVERING...")
                    g.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    updateBadge("DISCONNECTED")
                }
            }

            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    updateBadge("GATT ERR")
                    return
                }
                bindVgateCharacteristics(g)
            }

            override fun onDescriptorWrite(
                g: BluetoothGatt,
                descriptor: BluetoothGattDescriptor,
                status: Int
            ) {
                updateBadge("OBD LIVE")
                startPollingSequence()
            }

            @Deprecated("Deprecated in Java")
            override fun onCharacteristicChanged(
                g: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic
            ) {
                val chunk = characteristic.value?.toString(StandardCharsets.UTF_8).orEmpty()
                handleIncomingChunk(chunk)
            }
        }, BluetoothDevice.TRANSPORT_LE)
    }

    @SuppressLint("MissingPermission")
    private fun bindVgateCharacteristics(g: BluetoothGatt) {
        var foundWrite: BluetoothGattCharacteristic? = null
        var foundNotify: BluetoothGattCharacteristic? = null

        for (service in g.services) {
            for (ch in service.characteristics) {
                val props = ch.properties
                val canWrite = (props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0 ||
                    (props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                val canNotify = (props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0 ||
                    (props and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0

                if (canWrite && foundWrite == null) foundWrite = ch
                if (canNotify && foundNotify == null) foundNotify = ch
            }
        }

        if (foundWrite == null || foundNotify == null) {
            updateBadge("NO UART CHAR")
            return
        }

        writeChar = foundWrite
        notifyChar = foundNotify

        g.setCharacteristicNotification(foundNotify, true)
        val cccd = foundNotify.getDescriptor(CCCD_UUID)
        if (cccd != null) {
            cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            g.writeDescriptor(cccd)
        } else {
            updateBadge("OBD LIVE")
            startPollingSequence()
        }
    }

    private fun startPollingSequence() {
        ioExecutor.execute {
            val commands = listOf(
                "ATZ",
                "ATE0",
                "ATL0",
                "ATS0",
                "ATH0",
                "ATSP6",
                "22F190",
                "0142",
                "220101"
            )
            for (cmd in commands) {
                sendCommand(cmd)
                Thread.sleep(450L)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun sendCommand(cmd: String) {
        val g = gatt ?: return
        val w = writeChar ?: return
        pendingCommand = cmd
        responseBuffer.clear()
        w.value = "$cmd\r".toByteArray(StandardCharsets.UTF_8)
        g.writeCharacteristic(w)
    }

    private fun handleIncomingChunk(chunk: String) {
        responseBuffer.append(chunk)
        if (!responseBuffer.contains(">")) return

        val raw = responseBuffer.toString()
            .replace("\r", " ")
            .replace("\n", " ")
            .replace(">", "")
            .trim()
        responseBuffer.clear()

        parseObdResponse(pendingCommand, raw)
    }

    private fun parseObdResponse(cmd: String, raw: String) {
        if (raw.isEmpty() || raw.contains("NO DATA") || raw.contains("ERROR")) return

        if (cmd == "22F190" && raw.contains("62F190")) {
            val hex = raw.substringAfter("62F190").replace(" ", "")
            val vin = hexToAscii(hex).filter { it.isLetterOrDigit() }
            if (vin.length >= 10) {
                currentState = currentState.copy(vin = vin, dtcCode = "22F190 OK")
                onState(currentState)
            }
        } else if (cmd == "0142" && raw.contains("4142")) {
            val hex = raw.substringAfter("4142").replace(" ", "")
            if (hex.length >= 4) {
                val a = hex.substring(0, 2).toIntOrNull(16) ?: 0
                val b = hex.substring(2, 4).toIntOrNull(16) ?: 0
                val v12 = ((a * 256) + b) / 1000.0
                if (v12 in 9.0..16.5) {
                    currentState = currentState.copy(voltage12V = v12)
                    onState(currentState)
                }
            }
        }
    }

    private fun hexToAscii(hex: String): String {
        val out = StringBuilder()
        var i = 0
        while (i + 1 < hex.length) {
            val code = hex.substring(i, i + 2).toIntOrNull(16) ?: break
            if (code in 32..126) out.append(code.toChar())
            i += 2
        }
        return out.toString()
    }

    private fun isVgateDevice(name: String): Boolean {
        return name.contains("IOS-VLink", ignoreCase = true) ||
            name.contains("Vlink", ignoreCase = true) ||
            name.contains("Vgate", ignoreCase = true)
    }

    private fun updateBadge(badge: String) {
        currentState = currentState.copy(statusBadge = badge)
        onState(currentState)
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        stopBleScan()
        runCatching { gatt?.disconnect() }
        runCatching { gatt?.close() }
        gatt = null
        writeChar = null
        notifyChar = null
    }

    companion object {
        private val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
