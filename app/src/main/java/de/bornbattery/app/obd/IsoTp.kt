package de.bornbattery.app.obd

/**
 * ISO-TP (ISO 15765-2) ueber CAN-Rahmen, wie sie der ELM327 als Text liefert.
 *
 * Der Adapter meldet jeden CAN-Rahmen als Textzeile, zum Beispiel
 *
 *     17FE007B 05 62 1E 3B 06 87 AA AA
 *
 * Das ist der Rahmen mit der Kennung 17FE007B und acht Datenbytes. Die ersten
 * vier Bits von Byte 0 sind der PCI (Protocol Control Information):
 *
 *   0 = Single Frame,        1 = First Frame,
 *   2 = Consecutive Frame,   3 = Flow Control
 *
 * Die Klasse [Assembler] fuettert Rahmen hinein und bekommt fertige,
 * Zusammengesetzte Meldungen zurueck. Die Nachfuellbytes (AA, 55, 00) werden
 * abgeschnitten, weil sie nur den CAN-Rahmen auf acht Bytes fuellen.
 *
 * Reine Logik ohne Android-Anteil, damit sie mit unit tests pruefbar ist.
 */
object IsoTp {

    /** Ein CAN-Rahmen als Hex-Kennung und Datenbytes. */
    data class CanFrame(val id: String, val data: ByteArray)

    /** Textzeile des Adapters in einen Rahmen umwandeln, null bei Muell. */
    fun parse(line: String): CanFrame? {
        val parts = line.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.size < 2) return null
        val id = parts[0]
        if (!id.matches(Regex("[0-9A-Fa-f]{3,8}"))) return null
        val data = ArrayList<Byte>(parts.size - 1)
        for (token in parts.drop(1)) {
            if (!token.matches(Regex("[0-9A-Fa-f]{2}"))) return null
            data.add(token.toInt(16).toByte())
        }
        if (data.isEmpty()) return null
        return CanFrame(id.uppercase(), data.toByteArray())
    }

    /** True, wenn die Zeile wie ein CAN-Datenauftrag aussieht. */
    fun looksLikeFrame(line: String): Boolean = parse(line) != null

    /**
     * Rahmen fuer eine DID-Abfrage im Modus "ohne Header" (ATCAF0=0):
     * PCI 0x03, dann 22 hi lo, aufgefuellt mit 55.
     */
    fun didRequest(did: Int): String {
        val hi = (did shr 8) and 0xFF
        val lo = did and 0xFF
        return "0322%02X%02X55555555".format(hi, lo)
    }

    /**
     * Rahmen fuer "Session oeffnen" (DiagnosticSessionControl 10 03).
     *
     * 10 03 ist eine Zwei-Byte-Meldung. Die saubere Form ist ein Einzelrahmen
     * [SESSION_REQUEST_SINGLE] = 02 10 03. Die Community-Skripte (EVNotify)
     * senden stattdessen roh "1003" (First Frame mit Laenge 3, ohne Nutzdaten)
     * oder mit Auffuellbytes "10 03 33 55 ..." ([SESSION_REQUEST]). Beides ist
     * kein sauberes ISO-TP, wird aber vom MEB-Diagnosekern geduldet, weil er
     * die ersten zwei Bytes als Service + Subfunktion liest.
     *
     * [MebQuery.openSession] probiert zuerst die saubere Form und faellt dann
     * auf die Community-Varianten zurueck.
     */
    const val SESSION_REQUEST_SINGLE = "02100355555555"

    /** Community-Variante mit Auffuellbytes (EVNotify). */
    const val SESSION_REQUEST = "10033355555555"

    /** Die knappe Variante der Community-Skripte (ELM fuellt selbst auf). */
    const val SESSION_REQUEST_KURZ = "1003"

    /** Flow-Control-Rahmen "30 00 00", wie von EVNotify ueberliefert. */
    const val FLOW_CONTROL = "30000055555555"

    /**
     * Sammelt Rahmen zu vollstaendigen Meldungen.
     *
     * [feed] gibt die fertige Meldung zurueck, wenn der letzte Teil da ist,
     * sonst null.
     */
    class Assembler {
        private var total = -1
        private var expectedSeq = 1
        private val buffer = ArrayList<Byte>(64)

        fun reset() {
            total = -1
            expectedSeq = 1
            buffer.clear()
        }

        fun feed(frame: CanFrame): ByteArray? {
            if (frame.data.isEmpty()) return null
            val first = frame.data[0].toInt() and 0xFF
            val pci = first shr 4
            val lower = first and 0x0F

            when (pci) {
                0 -> {
                    // Single Frame: Laenge in den unteren vier Bits.
                    val len = lower.coerceAtMost(frame.data.size - 1)
                    return frame.data.copyOfRange(1, 1 + len)
                }

                1 -> {
                    // First Frame: Laenge 12 Bit, bei 0x0F folgen 24 Bit.
                    buffer.clear()
                    val payloadStart: Int
                    if (lower == 0x0F) {
                        if (frame.data.size < 5) return null
                        total = ((frame.data[2].toInt() and 0xFF) shl 16) or
                            ((frame.data[3].toInt() and 0xFF) shl 8) or
                            (frame.data[4].toInt() and 0xFF)
                        payloadStart = 5
                    } else {
                        if (frame.data.size < 2) return null
                        total = (lower shl 8) or (frame.data[1].toInt() and 0xFF)
                        payloadStart = 2
                    }
                    expectedSeq = 1
                    if (frame.data.size > payloadStart) {
                        buffer.addAll(frame.data.copyOfRange(payloadStart, frame.data.size).toList())
                    }
                    return checkComplete()
                }

                2 -> {
                    if (total < 0) return null
                    val seq = lower
                    if (seq != expectedSeq) {
                        // Reihenfolge kaputt: Sammeln von vorn beginnen.
                        reset()
                        return null
                    }
                    expectedSeq = (expectedSeq + 1) and 0x0F
                    if (frame.data.size > 1) {
                        buffer.addAll(frame.data.copyOfRange(1, frame.data.size).toList())
                    }
                    return checkComplete()
                }

                else -> {
                    // Flow Control: der Adapter schickt ihn selbst, uns interessiert er nicht.
                    return null
                }
            }
        }

        private fun checkComplete(): ByteArray? {
            if (total >= 0 && buffer.size >= total) {
                val out = buffer.take(total).map { it.toByte() }.toByteArray()
                reset()
                return out
            }
            return null
        }
    }

    /** Prueft, ob die Payload mit einer positiven Antwort auf Service 22 beginnt. */
    fun isPositiveDidAnswer(payload: ByteArray): Boolean =
        payload.size >= 3 && (payload[0].toInt() and 0xFF) == 0x62
}
