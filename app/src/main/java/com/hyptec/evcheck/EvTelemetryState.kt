package com.hyptec.evcheck

data class EvTelemetryState(
    val statusBadge: String = "IDLE",
    val vin: String = "-",
    val voltage12V: Double? = null,
    val socPercent: Double? = null,
    val sohPercent: Double? = null,
    val hvVoltage: Double? = null,
    val motorTempC: Double? = null,
    val dtcCode: String = "-"
)
