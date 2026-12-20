package de.bornbattery.app.model

/**
 * Ergebnis eines Zellscans: 108 Zellspannungen, plus die Rohwerte fuer die
 * Nachkontrolle. null heisst "diese Zelle hat nicht geantwortet".
 */
data class CellScanResult(
    val stampMs: Long,
    val volts: List<Double?>,
    val rawHex: List<String>,
    val missingDids: List<Int> = emptyList()
) {
    val validVolts: List<Double> get() = volts.filterNotNull()

    val minVolt: Double? get() = validVolts.minOrNull()
    val maxVolt: Double? get() = validVolts.maxOrNull()
    val avgVolt: Double? get() = validVolts.ifEmpty { null }?.average()

    val minIndex: Int?
        get() {
            val low = minVolt ?: return null
            return volts.indexOfFirst { it != null && it == low }.takeIf { it >= 0 }
        }

    val maxIndex: Int?
        get() {
            val high = maxVolt ?: return null
            return volts.indexOfFirst { it != null && it == high }.takeIf { it >= 0 }
        }

    /** Spannungsdifferenz der beiden Extremwerte in Millivolt. */
    val spreadMv: Double?
        get() {
            val high = maxVolt ?: return null
            val low = minVolt ?: return null
            return (high - low) * 1000.0
        }

    val answeredCount: Int get() = validVolts.size

    /**
     * True, wenn alle Antworten im Bereich einer Lithiumzelle liegen
     * (2,5 bis 4,3 V). Ein Scan ausserhalb dieses Bereichs deutet auf einen
     * falschen Umrechnungsfaktor oder eine falsche Zellreihenfolge - die App
     * warnt dann statt die Werte als "in Ordnung" zu faerben.
     */
    val plausible: Boolean
        get() = validVolts.isNotEmpty() && validVolts.all { it in 2.5..4.3 }
}

/** Ergebnis eines Temperatur-scans (16 Fuehler). */
data class TempScanResult(
    val stampMs: Long,
    val tempsC: List<Double?>,
    val rawHex: List<String>,
    val missingDids: List<Int> = emptyList()
) {
    val valid: List<Double> get() = tempsC.filterNotNull()
    val minC: Double? get() = valid.minOrNull()
    val maxC: Double? get() = valid.maxOrNull()
    val avgC: Double? get() = valid.ifEmpty { null }?.average()
    val spreadC: Double?
        get() {
            val low = minC ?: return null
            val high = maxC ?: return null
            return high - low
        }
}
