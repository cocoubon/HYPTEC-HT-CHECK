package com.hyptec.evcheck

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.ArrayAdapter
import android.widget.ListView

object BlePickerDialog {

    data class PickedDevice(
        val device: BluetoothDevice,
        val label: String,
        val isBle: Boolean
    )

    @SuppressLint("MissingPermission")
    fun show(context: Context, onSelected: (PickedDevice) -> Unit) {
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val btAdapter: BluetoothAdapter? = btManager?.adapter
        if (btAdapter == null || !btAdapter.isEnabled) {
            AlertDialog.Builder(context)
                .setTitle("Bluetooth ปิดอยู่")
                .setMessage("กรุณาเปิด Bluetooth ก่อนสแกนหา IOS-VLink")
                .setPositiveButton("ตกลง", null)
                .show()
            return
        }

        val items = mutableListOf<PickedDevice>()
        val labels = mutableListOf<String>()
        val seen = mutableSetOf<String>()

        btAdapter.bondedDevices?.forEach { bonded ->
            val addr = bonded.address.orEmpty()
            if (addr.isNotEmpty() && seen.add("CL:$addr")) {
                val name = bonded.name ?: "Classic Device"
                val text = "$name  [Classic / $addr]"
                items.add(PickedDevice(bonded, text, isBle = false))
                labels.add(text)
            }
        }

        val listAdapter = ArrayAdapter(context, android.R.layout.simple_list_item_1, labels)
        val listView = ListView(context).apply { adapter = listAdapter }

        val dialog = AlertDialog.Builder(context)
            .setTitle("เลือกอุปกรณ์ BLE OBD (ในแอป)")
            .setView(listView)
            .setNegativeButton("ปิด", null)
            .create()

        val scanner = btAdapter.bluetoothLeScanner
        val handler = Handler(Looper.getMainLooper())

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val dev = result.device ?: return
                val addr = dev.address.orEmpty()
                if (addr.isEmpty() || !seen.add("BLE:$addr")) return

                val name = dev.name ?: result.scanRecord?.deviceName ?: "BLE Device"
                val text = "$name  [BLE ${result.rssi} dBm / $addr]"

                handler.post {
                    items.add(0, PickedDevice(dev, text, isBle = true))
                    labels.add(0, text)
                    listAdapter.notifyDataSetChanged()
                }
            }
        }

        listView.setOnItemClickListener { _, _, position, _ ->
            runCatching { scanner?.stopScan(callback) }
            handler.removeCallbacksAndMessages(null)
            dialog.dismiss()
            onSelected(items[position])
        }

        dialog.setOnDismissListener {
            runCatching { scanner?.stopScan(callback) }
            handler.removeCallbacksAndMessages(null)
        }

        dialog.show()

        scanner?.startScan(
            null,
            ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),
            callback
        )
        handler.postDelayed({ runCatching { scanner?.stopScan(callback) } }, 15_000L)
    }
}
