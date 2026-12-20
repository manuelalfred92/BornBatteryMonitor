package de.bornbattery.app.model

import de.bornbattery.app.obd.MebDids

/**
 * Ein momentaner Stand der Batterie, zusammengewuerfelt aus mehreren DIDs.
 *
 * Alle Felder sind nullable: Ein Wert fehlt, wenn seine DID nicht geantwortet
 * hat. [raw] haelt pro DID den Rohwert (hex), damit sich Umrechnungen am Auto
 * pruefen lassen.
 */
data class LiveSnapshot(
    val stampMs: Long = 0L,
    val soc: Double? = null,
    val displayedSoc: Double? = null,
    val hvVoltage: Double? = null,
    val hvCurrent: Double? = null,
    val cellSum: Double? = null,
    val maxCellVolts: Double? = null,
    val maxCellNumber: Int? = null,
    val minCellVolts: Double? = null,
    val minCellNumber: Int? = null,
    val maxTemp: Double? = null,
    val minTemp: Double? = null,
    val limitCharge: Double? = null,
    val limitDischarge: Double? = null,
    val odometerKm: Long? = null,
    val stateCode: Int? = null,
    val rawHex: Map<Int, String> = emptyMap()
) {
    val cellSpreadMv: Double?
        get() {
            val high = maxCellVolts ?: return null
            val low = minCellVolts ?: return null
            return (high - low) * 1000.0
        }

    val stateLabel: String?
        get() = stateCode?.let { MebDids.stateLabel(it) }
}
