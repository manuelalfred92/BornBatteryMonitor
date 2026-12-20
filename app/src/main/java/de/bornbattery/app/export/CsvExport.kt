package de.bornbattery.app.export

import de.bornbattery.app.model.CellScanResult
import de.bornbattery.app.model.LiveSnapshot
import de.bornbattery.app.model.TempScanResult
import de.bornbattery.app.obd.MebDids
import java.util.Locale

/**
 * CSV-Text fuer die Tabellen, die die App speichert.
 *
 * Getrennt wird mit Semikolon (deutsche Excel-Einstellung), Dezimalzeichen ist
 * das Komma. Die ersten drei Zeilen sind ein Kopf mit Fahrzeug- und
 * Gerateangaben, damit eine Datei ohne Zusatzzettel zuordenbar bleibt.
 */
object CsvExport {

    val CSV_HEADER = listOf(
        "zeit",
        "quelle",
        "nummer",
        "wert",
        "einheit",
        "rohwert_hex",
        "gueltig"
    )

    private fun num(value: Double?, digits: Int): String =
        if (value == null) "" else String.format(Locale.GERMANY, "%.${digits}f", value)

    private fun stamp(ms: Long): String =
        java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.GERMANY).format(java.util.Date(ms))

    private fun didHex(did: Int): String = "%04X".format(did)

    /** Kopfzeilen mit Rahmenangaben. */
    fun metaLines(vehicleNote: String, deviceName: String, senderName: String): List<String> = listOf(
        "# Born Battery Monitor",
        "# erfasst ${stamp(System.currentTimeMillis())}",
        "# $vehicleNote / Adapter $deviceName / Kennung $senderName"
    )

    /** Eine Zeile pro Zellspannung, mit der DID, die den Wert geliefert hat. */
    fun cellLines(result: CellScanResult): List<String> =
        result.volts.mapIndexed { index, volt ->
            listOf(
                stamp(result.stampMs),
                "BMS " + didHex(MebDids.CELL_FIRST + index),
                (index + 1).toString(),
                num(volt, 3),
                "V",
                result.rawHex.getOrElse(index) { "" },
                (volt != null).toString()
            ).joinToString(";")
        }

    /**
     * Eine Zeile pro Temperatur, inklusive Rohwert fuer die Nachkontrolle.
     *
     * Die ersten acht Temperaturen liegen bei 1EAE bis 1EBD, die weiteren bei
     * 7425 bis 742C - die Spalte "quelle" nennt die jeweils befragte DID.
     */
    fun tempLines(result: TempScanResult): List<String> =
        result.tempsC.mapIndexed { index, temp ->
            val did = if (index < MebDids.TEMP_LAST - MebDids.TEMP_FIRST + 1) {
                MebDids.TEMP_FIRST + index
            } else {
                MebDids.TEMP2_FIRST + (index - (MebDids.TEMP_LAST - MebDids.TEMP_FIRST + 1))
            }
            listOf(
                stamp(result.stampMs),
                "BMS " + didHex(did),
                (index + 1).toString(),
                num(temp, 1),
                "°C",
                result.rawHex.getOrElse(index) { "" },
                (temp != null).toString()
            ).joinToString(";")
        }

    /** Die Kernwerte als eigene Zeilen, pro Wert der Rohwert dazu. */
    fun snapshotLines(snapshot: LiveSnapshot): List<String> {
        val stamp = stamp(snapshot.stampMs)
        fun row(source: String, did: Int?, value: Double?, unit: String, digits: Int): String =
            listOf(
                stamp,
                source,
                did?.let { didHex(it) } ?: "",
                num(value, digits),
                unit,
                did?.let { snapshot.rawHex[it] } ?: "",
                (value != null).toString()
            ).joinToString(";")

        return listOf(
            row("SoC Cockpit Naeherung", MebDids.SOC, snapshot.soc, "%", 1),
            row("SoC Anzeige", MebDids.SOC, snapshot.displayedSoc, "%", 1),
            row("Hochspannung", MebDids.HV_VOLTAGE, snapshot.hvVoltage, "V", 2),
            row("Strom", MebDids.HV_CURRENT, snapshot.hvCurrent, "A", 1),
            row("Zellspannung Summe", MebDids.CELL_SUM, snapshot.cellSum, "V", 2),
            row("Zellspannung hoch", MebDids.MAX_CELL, snapshot.maxCellVolts, "V", 3),
            row("Zellspannung tief", MebDids.MIN_CELL, snapshot.minCellVolts, "V", 3),
            row("Temperatur hoch", MebDids.MAX_TEMP, snapshot.maxTemp, "°C", 1),
            row("Temperatur tief", MebDids.MIN_TEMP, snapshot.minTemp, "°C", 1),
            row("Ladegrenze", MebDids.LIMIT_HIGH, snapshot.limitCharge, "A", 0),
            row("Entladegrenze", MebDids.LIMIT_LOW, snapshot.limitDischarge, "A", 0),
            row("Kilometerstand", MebDids.ODOMETER, snapshot.odometerKm?.toDouble(), "km", 0)
        )
    }

    /** Der ganze Dateiinhalt: Kopf, Kernwerte, Zellspannungen, Temperaturen. */
    fun build(
        vehicleNote: String,
        deviceName: String,
        senderName: String,
        snapshot: LiveSnapshot?,
        cells: CellScanResult?,
        temps: TempScanResult?
    ): String = buildString {
        metaLines(vehicleNote, deviceName, senderName).forEach { appendLine(it) }
        appendLine(CSV_HEADER.joinToString(";"))
        if (snapshot != null) snapshotLines(snapshot).forEach { appendLine(it) }
        if (cells != null) cellLines(cells).forEach { appendLine(it) }
        if (temps != null) tempLines(temps).forEach { appendLine(it) }
    }
}
