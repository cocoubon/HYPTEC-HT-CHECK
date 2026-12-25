package com.hyptec.evcheck

import android.Manifest
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatusBadge: TextView
    private lateinit var ringSoh: GaugeRingView
    private lateinit var ringSoc: GaugeRingView
    private lateinit var ring12v: GaugeRingView
    private lateinit var ringMotor: GaugeRingView
    private lateinit var tvSohValue: TextView
    private lateinit var tvSocValue: TextView
    private lateinit var tvHvVoltage: TextView
    private lateinit var progressHvPack: ProgressBar
    private lateinit var tv12vValue: TextView
    private lateinit var tvMotorTemp: TextView
    private lateinit var tvVin: TextView
    private lateinit var tvDtc: TextView
    private lateinit var tvCellSummary: TextView

    private lateinit var obdReader: ObdReadOnlyReader

    private val btPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        obdReader.connectBondedVlink()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        applySystemBarInsets()
        bindViews()

        obdReader = ObdReadOnlyReader(this) { state ->
            runOnUiThread { renderState(state) }
        }

        findViewById<Button>(R.id.btnDemoNormal).setOnClickListener {
            renderState(EvTelemetryState.demoNormal())
        }
        findViewById<Button>(R.id.btnDemoAlert).setOnClickListener {
            renderState(EvTelemetryState.demoCellAlert())
        }
        findViewById<Button>(R.id.btnClearData).setOnClickListener {
            renderState(EvTelemetryState())
        }
        findViewById<Button>(R.id.btnConnectObd).setOnClickListener {
            btPermLauncher.launch(
                arrayOf(
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT
                )
            )
        }

        renderState(EvTelemetryState())
        btPermLauncher.launch(
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        )
    }

    private fun applySystemBarInsets() {
        val root = findViewById<View>(R.id.rootScroll)
        val basePad = (16 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.updatePadding(
                left = basePad + bars.left,
                top = basePad + bars.top,
                right = basePad + bars.right,
                bottom = basePad + bars.bottom
            )
            insets
        }
    }

    private fun bindViews() {
        tvStatusBadge = findViewById(R.id.tvStatusBadge)
        ringSoh = findViewById(R.id.ringSoh)
        ringSoc = findViewById(R.id.ringSoc)
        ring12v = findViewById(R.id.ring12v)
        ringMotor = findViewById(R.id.ringMotor)
        tvSohValue = findViewById(R.id.tvSohValue)
        tvSocValue = findViewById(R.id.tvSocValue)
        tvHvVoltage = findViewById(R.id.tvHvVoltage)
        progressHvPack = findViewById(R.id.progressHvPack)
        tv12vValue = findViewById(R.id.tv12vValue)
        tvMotorTemp = findViewById(R.id.tvMotorTemp)
        tvVin = findViewById(R.id.tvVin)
        tvDtc = findViewById(R.id.tvDtc)
        tvCellSummary = findViewById(R.id.tvCellSummary)
    }

    private fun renderState(state: EvTelemetryState) {
        val green = ContextCompat.getColor(this, R.color.accent_green)
        val cyan = ContextCompat.getColor(this, R.color.accent_cyan)
        val amber = ContextCompat.getColor(this, R.color.accent_amber)

        tvStatusBadge.text = state.statusBadge

        tvSohValue.text = state.sohPercent?.let {
            String.format(Locale.US, "%.1f%%", it)
        } ?: "--%"
        ringSoh.setProgress(state.sohPercent?.div(100.0)?.toFloat(), green)

        tvSocValue.text = state.socPercent?.let {
            String.format(Locale.US, "%.0f%%", it)
        } ?: "--%"
        ringSoc.setProgress(state.socPercent?.div(100.0)?.toFloat(), cyan)

        val hv = state.hvVoltage
        tvHvVoltage.text = hv?.let { String.format(Locale.US, "%.1f V", it) } ?: "-- V"
        progressHvPack.progress = hv?.let {
            (((it - 500.0) / (850.0 - 500.0)) * 100.0).coerceIn(0.0, 100.0).toInt()
        } ?: 0

        val v12 = state.voltage12V
        tv12vValue.text = v12?.let { String.format(Locale.US, "%.1f V", it) } ?: "-- V"
        val v12Color = if (v12 != null && v12 < 12.4) amber else green
        ring12v.setProgress(v12?.let { ((it - 10.0) / 5.0).toFloat() }, v12Color)

        val temp = state.motorTempC
        tvMotorTemp.text = temp?.let { String.format(Locale.US, "%.0f°C", it) } ?: "--°C"
        val motorColor = if (temp != null && temp >= 80.0) amber else amber
        ringMotor.setProgress(temp?.let { (it / 120.0).toFloat() }, motorColor)

        tvVin.text = state.vin ?: "--"
        tvDtc.text = state.dtcCode
        tvCellSummary.text = state.cellSummary
    }

    override fun onDestroy() {
        obdReader.disconnect()
        super.onDestroy()
    }
}
