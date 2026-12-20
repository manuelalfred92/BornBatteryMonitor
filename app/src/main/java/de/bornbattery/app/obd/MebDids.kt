package de.bornbattery.app.obd

/**
 * Datenidentifikatoren (DIDs) des MEB, mit den Umrechnungen aus der
 * Community (gsnw.de, meinid.com, EVNotify, OpenVWOC, ov70-cell-pulse).
 *
 * Der Adapter antwortet auf Service 22 mit:
 *
 *     62 hi lo  p0 p1 p2 ...
 *
 * Die Nutzdaten [p] beginnen nach den drei Bytes 62 hi lo. Alles hier arbeitet
 * auf genau diesem Rest, immer Big-Endian.
 *
 * Wichtige Unsicherheit: Die Werte stammen aus MEB-Software 3.8 (ID.3, Enyaq).
 * Ein Cupra Born Endurance 2026 kann an der einen oder anderen Stelle einen
 * anderen Faktor haben. Deshalb zeigt die App zu jedem Wert auch den
 * unveraenderten Rohwert: so laesst sich am Auto nachpruefen, ob die
 * Umrechnung stimmt.
 */
object MebDids {

    // ---- Kernwerte ---------------------------------------------------------
    const val SOC = 0x028C                 // Ladezustand in Prozent
    const val ODOMETER = 0x02BD            // Kilometerstand (Nutzdaten ab Byte 2)
    const val BMS_STATE = 0x7448           // Zustand der Steuerung
    const val HV_VOLTAGE = 0x1E3B          // Spannung des Hochvoltsystems
    const val CELL_SUM = 0x1E3C            // Summe aller Zellspannungen
    const val HV_CURRENT = 0x1E3D          // Strom, 150000 = 0 A
    const val MAX_CELL = 0x1E33            // hoechste Zellspannung plus Zellnummer
    const val MIN_CELL = 0x1E34            // niedrigste Zellspannung plus Zellnummer
    const val MAX_TEMP = 0x1E0E            // hoechste Temperatur
    const val MIN_TEMP = 0x1E0F            // niedrigste Temperatur
    const val LIMIT_HIGH = 0x1E1B          // maximaler Ladestrom
    const val LIMIT_LOW = 0x1E1C           // maximaler Entladestrom
    const val MAX_CELL_SOC = 0x1E2C        // hoechster Zell-Ladezustand plus Zellnummer
    const val MIN_CELL_SOC = 0x1E2D        // niedrigster Zell-Ladezustand plus Zellnummer
    const val COUNTERS = 0x1E32            // geladene/entladene Amperestunden und Kilowattstunden
    const val SERIAL = 0x0500              // Serialnummer (Mehrfachrahmen, ASCII)

    // ---- Kombiinstrument ---------------------------------------------------
    const val DASH_ODOMETER = 0x295A       // Kilometerstand des Cockpits
    const val VIN = 0xF190                 // Fahrgestellnummer

    // ---- Kapazitaet / SOH ueber den Leistungsverteiler ---------------------
    const val CAPACITY_KWH = 0x2AB2        // nutzbare Kapazitaet, Faktor 50 / 1000

    /** Erste Zellspannung (Zelle 1) = 1E40, letzte (Zelle 108) = 1EAB. */
    const val CELL_FIRST = 0x1E40
    const val CELL_LAST = 0x1EAB

    /** Erste Zelltemperatur = 1EAE, letzte = 1EBD (8 Werte), danach 7425 bis 742C. */
    const val TEMP_FIRST = 0x1EAE
    const val TEMP_LAST = 0x1EBD
    const val TEMP2_FIRST = 0x7425
    const val TEMP2_LAST = 0x742C

    /** Zahl der Zellspannungs-DIDs (1E40 bis 1EAB = 108 Stueck). */
    val CELL_COUNT: Int get() = CELL_LAST - CELL_FIRST + 1

    // ---- Nummern lesen -----------------------------------------------------

    /**
     * Ganzzahl aus [len] Bytes ab [off], Big-Endian, vorzeichenlos.
     *
     * Die MEB-Antworten sind unterschiedlich lang (manchmal 3, manchmal 4
     * Bytes fuer denselben Wert), Deshalb wird die Laenge uebergeben und die
     * vorhandenen Bytes begrenzt verwendet.
     */
    fun number(payload: ByteArray, off: Int, len: Int): Long? {
        if (off < 0 || payload.size < off + 1) return null
        val usable = len.coerceAtMost(payload.size - off)
        if (usable <= 0) return null
        var value = 0L
        for (i in off until off + usable) {
            value = (value shl 8) or (payload[i].toInt() and 0xFF).toLong()
        }
        return value
    }

    /** Vorzeichenbehaftete 32-Bit-Zahl aus vier Bytes. */
    fun signed32(payload: ByteArray, off: Int): Int? {
        val raw = number(payload, off, 4) ?: return null
        return raw.toInt()
    }

    // ---- Umrechnungen ------------------------------------------------------

    /** Ladezustand in Prozent. */
    fun soc(payload: ByteArray): Double? =
        number(payload, 0, 2)?.let { it / 2.5 }

    /** Hochspannung in Volt (Rohwert / 4). */
    fun hvVoltage(payload: ByteArray): Double? =
        number(payload, 0, 2)?.let { it / 4.0 }

    /** Zellspannungs-Summe in Volt (Rohwert / 4096). */
    fun cellSumVoltage(payload: ByteArray): Double? =
        number(payload, 0, 4)?.let { it / 4096.0 }

    /**
     * Hochstrom in Ampere: (Rohwert - 150000) / 100.
     *
     * Zwei Punkte sind an dieser DID unsicher:
    -  Die Community-liste nennt drei Bytes fuer den Rohwert, EVNotify rechnet
     *   mit vier. Die App nimmt, was die Antwort hergibt.
     *  - Die Richtung (Laden oder Entladen) ist in den Quellen widerspruechlich
     *   angegeben. Deshalb gibt es [invertSign], und die App zeigt zusaetzlich
     *   den Rohwert, damit sich das am Auto nachpruefen laesst.
     */
    fun hvCurrent(payload: ByteArray, invertSign: Boolean = false): Double? {
        val raw = number(payload, 0, 4) ?: return null
        var amps = (raw - 150_000L).toDouble() / 100.0
        if (invertSign) amps = -amps
        return amps
    }

    /** Zellspannung in Volt: Rohwert / 1000 + 1. Ueber 0x0F00 = kein Wert. */
    fun cellVoltage(raw: Int): Double? =
        if (raw > 0x0F00) null else raw / 1000.0 + 1.0

    /** Zellnummer aus dem Anhang der Max/Min-Antwort. */
    fun cellNumber(payload: ByteArray, off: Int): Int? =
        number(payload, off, 1)?.toInt()

    /** Max/Min-Zellspannung: Wert und Zellnummer. */
    fun maxMinCell(payload: ByteArray): Pair<Double, Int>? {
        val raw = number(payload, 0, 2) ?: return null
        val volt = raw / 4096.0
        val cell = number(payload, 3, 1)?.toInt() ?: return null
        return volt to cell
    }

    /**
     * Temperatur in Grad Celsius aus dem Rohwert einer Zelltemperatur:
     * Rohwert * 0,125 - 40. Ueber 0x0FF0 = kein Wert.
     */
    fun cellTemp(raw: Int): Double? =
        if (raw > 0x0FF0) null else raw * 0.125 - 40.0

    /**
     * BMS-Temperaturen (1E0E und 1E0F): Community-Faktor Rohwert / 64.
     *
     * Ob 1E0E die hoechste und 1E0F die niedrigste Temperatur ist, ist in den
     * Quellen uneins. Die App zeigt beide Werte mit ihren DID-Namen.
     */
    fun bmsTemp(payload: ByteArray): Double? =
        number(payload, 0, 2)?.let { it / 64.0 }

    /** Stromgrenzen in Ampere (Rohwert / 5). */
    fun currentLimit(payload: ByteArray): Double? =
        number(payload, 0, 2)?.let { it / 5.0 }

    /** Zell-Ladezustand in Prozent mit Zellnummer. */
    fun maxMinCellSoc(payload: ByteArray): Pair<Double, Int>? {
        val raw = number(payload, 0, 2) ?: return null
        val cell = number(payload, 2, 2)?.toInt() ?: return null
        return raw / 100.0 to cell
    }

    /** Kilometerstand aus der BMS-Antwort (Nutzdaten ab Byte 2). */
    fun odometer(payload: ByteArray): Long? = number(payload, 2, 4)

    /** Kilometerstand aus der Cockpit-Antwort (24 Bit ab Byte 0). */
    fun dashOdometer(payload: ByteArray): Long? = number(payload, 0, 3)

    /**
     * Nutzbare Kapazitaet in Kilowattstunden: Rohwert * 50 / 1000.
     *
     * Beispiel aus der Community: 0x0591 = 1425 -> 71,25 kWh.
     */
    fun capacityKwh(payload: ByteArray): Double? =
        number(payload, 0, 2)?.let { it * 50.0 / 1000.0 }

    /**
     * Zahlensatz der Lade- und Entlademengen (1E32).
     *
     * Community: Amperestunden / 549,3164 und Kilowattstunden / 8583,0712.
     */
    data class Counters(
        val chargedAh: Double?,
        val dischargedAh: Double?,
        val chargedKwh: Double?,
        val dischargedKwh: Double?
    )

    fun counters(payload: ByteArray): Counters = Counters(
        chargedAh = signed32(payload, 0)?.let { it / 549.3164 },
        dischargedAh = signed32(payload, 4)?.let { it / 549.3164 },
        chargedKwh = signed32(payload, 8)?.let { it / 8583.0712 },
        dischargedKwh = signed32(payload, 12)?.let { it / 8583.0712 }
    )

    /** Zustand der Batterie-Steuerung, lesbar gemacht. */
    fun stateLabel(code: Int): String = when (code) {
        0 -> "Standby"
        1 -> "Fahren"
        2 -> "Standby 2"
        3 -> "Wake"
        4 -> "Laden (Wechselstrom / Klima)"
        5 -> "Warten"
        6 -> "Schnellladen (Gleichstrom)"
        7 -> "Modus 7"
        8 -> "Modus 8"
        9 -> "Modus 9"
        10 -> "Modus 10"
        11 -> "Modus 11"
        12 -> "Modus 12"
        13 -> "Modus 13"
        14 -> "Modus 14"
        15 -> "Modus 15"
        16 -> "Modus 16"
        17 -> "Modus 17"
        18 -> "Modus 18"
        19 -> "Modus 19"
        else -> "Code $code"
    }

    /**
     * AnzeigesoC, wie ihn das Cockpit zeigt (Naeherung aus dem ID.3):
     * Anzeige = BMS-SoC * 51 / 46 - 6,4.
     */
    fun displayedSoc(bmsSoc: Double): Double = bmsSoc * 51.0 / 46.0 - 6.4
}
