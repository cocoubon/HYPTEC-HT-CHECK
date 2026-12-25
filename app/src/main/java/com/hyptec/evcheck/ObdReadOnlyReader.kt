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
import android.content.Context
import java.util.UUID

class ObdReadOnlyReader(
    private val context: Context,
    private val onStateChanged: (EvTelemetryState) -> Unit
) {
    private var gatt: BluetoothGatt? = null
    private var current = EvTelemetryState()

    @SuppressLint("MissingPermission")
    fun connectBondedVlink() {
        val mgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter: BluetoothAdapter? = mgr.adapter
        val device: BluetoothDevice? = adapter?.bondedDevices?.firstOrNull {
            it.name?.contains("Vlink", ignoreCase = true) == true
        }

        if (device == null) {
            current = current.copy(statusBadge = "WAIT OBD", bleConnected = false)
            onStateChanged(current)
            return
        }

        current = current.copy(statusBadge = "CONNECTING", bleConnected = false)
        onStateChanged(current)

        gatt?.close()
        gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                current = current.copy(statusBadge = "BLE CONNECTED", bleConnected = true)
                onStateChanged(current)
                g.discoverServices()
            } else {
                current = current.copy(statusBadge = "WAIT OBD", bleConnected = false)
                onStateChanged(current)
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return
            for (service in g.services) {
                for (ch in service.characteristics) {
                    val props = ch.properties
                    if ((props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
                        g.setCharacteristicNotification(ch, true)
                        val cccd = ch.getDescriptor(CCCD_UUID)
                        if (cccd != null) {
                            cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                            g.writeDescriptor(cccd)
                        }
                    }
                    if ((props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0 ||
                        (props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
                    ) {
                        // Read-only polling hook: ขยาย DID/CAN Frame ของ GAC Hyptec HT ในขั้นถัดไป
                        ch.value = "0100\r".toByteArray()
                        g.writeCharacteristic(ch)
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        runCatching { gatt?.disconnect() }
        runCatching { gatt?.close() }
        gatt = null
    }

    companion object {
        private val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
