package com.hyptec.evcheck

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : ComponentActivity() {

    private lateinit var statusText: TextView
    private lateinit var reader: ObdReadOnlyReader

    private val btPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.all { it }) {
            openBlePicker()
        } else {
            Toast.makeText(this, "ต้องอนุญาตสิทธิ์ Bluetooth เพื่อสแกน OBD", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 48)
        }

        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left + 32, bars.top + 24, bars.right + 32, bars.bottom + 24)
            insets
        }

        statusText = TextView(this).apply {
            text = "สถานะ: รอเชื่อมต่อ OBD"
            setPadding(0, 0, 0, 24)
        }

        val btnScan = Button(this).apply {
            text = "สแกนและเลือกช่อง BLE (ในแอป)"
            setOnClickListener { ensurePermissionsAndScan() }
        }

        val btnDisconnect = Button(this).apply {
            text = "ตัดการเชื่อมต่อ"
            setOnClickListener {
                reader.disconnect()
                statusText.text = "สถานะ: ตัดการเชื่อมต่อแล้ว"
            }
        }

        root.addView(statusText)
        root.addView(btnScan)
        root.addView(btnDisconnect)
        setContentView(root)

        reader = ObdReadOnlyReader(this) { state ->
            runOnUiThread {
                val v12 = state.voltage12V?.let { String.format("%.2fV", it) } ?: "-"
                statusText.text = "สถานะ: ${state.statusBadge} | VIN: ${state.vin} | 12V: $v12"
            }
        }
    }

    private fun ensurePermissionsAndScan() {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        val missing = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            openBlePicker()
        } else {
            btPermLauncher.launch(missing.toTypedArray())
        }
    }

    private fun openBlePicker() {
        BlePickerDialog.show(this) { picked ->
            statusText.text = "กำลังเชื่อม: ${picked.label}"
            reader.connectDevice(picked.device)
        }
    }

    override fun onDestroy() {
        reader.disconnect()
        super.onDestroy()
    }
}
