package com.hyptec.evcheck

data class EvTelemetryState(
    val statusBadge: String = "WAIT OBD",
    val bleConnected: Boolean = false,
    val sohPercent: Double? = null,
    val socPercent: Double? = null,
    val hvVoltage: Double? = null,
    val voltage12V: Double? = null,
    val motorTempC: Double? = null,
    val vin: String? = null,
    val dtcCode: String = "22F190",
    val cellSummary: String = "ยังไม่มีข้อมูลรายเซลล์จาก OBD2",
    val isAlertDemo: Boolean = false
) {
    companion object {
        fun demoNormal(): EvTelemetryState = EvTelemetryState(
            statusBadge = "DEMO READY",
            bleConnected = false,
            sohPercent = 98.8,
            socPercent = 73.0,
            hvVoltage = 751.0,
            voltage12V = 14.1,
            motorTempC = 61.0,
            vin = "LW4HYPTEC620DEMO",
            dtcCode = "22F190",
            cellSummary = "เซลล์ปกติ · ΔV 0.012V · Tmax 31°C",
            isAlertDemo = false
        )

        fun demoCellAlert(): EvTelemetryState = EvTelemetryState(
            statusBadge = "DEMO ALERT",
            bleConnected = false,
            sohPercent = 94.2,
            socPercent = 28.0,
            hvVoltage = 718.4,
            voltage12V = 12.1,
            motorTempC = 89.0,
            vin = "LW4HYPTEC620ALERT",
            dtcCode = "22F190",
            cellSummary = "แจ้งเตือนจำลอง: เซลล์ตก ΔV 0.140V / อุณหภูมิสูง 89°C",
            isAlertDemo = true
        )
    }
}
