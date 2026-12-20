package de.bornbattery.app.obd

import de.bornbattery.app.data.ObdRepository

/** Ergebnis einer DID-Abfrage. */
sealed class DidAnswer {
    /** Antwort mit Nutzdaten (die Bytes nach 62 hi lo). */
    data class Ok(val did: Int, val payload: ByteArray, val frames: List<String>) : DidAnswer()

    /** Das Steuergeraet lehnt ab (7F 22 <code>). */
    data class Negative(val did: Int, val senseCode: Int, val frames: List<String>) : DidAnswer()

    /** Keine passende Antwort bekommen. */
    data class Missing(val did: Int, val frames: List<String>) : DidAnswer()
}

/**
 * Abfragen an ein MEB-Steuergeraet ueber den Adapter.
 *
 * Die Klasse uebergibt den Rostrahmen, sammelt die Antworten (auch
 * Mehrfachrahmen) und zerlegt sie in "positiv", "abgelehnt" oder "keine
 * Antwort". Fur Mehrfachrahmen wird nach der ersten Anfrage der
 * Flow-Control-Rahmen hinterhergeschickt, weil manche Adapter ihn nicht
 * selbst senden.
 */
class MebQuery(private val repo: ObdRepository) {

    /** Session oeffnen (10 03). True, wenn der Adapter mit 50 03 antwortet. */
    suspend fun openSession(): Boolean {
        // Erst die saubere Einzelframe-Form, dann die Community-Varianten.
        for (candidate in listOf(
            IsoTp.SESSION_REQUEST_SINGLE,
            IsoTp.SESSION_REQUEST,
            IsoTp.SESSION_REQUEST_KURZ
        )) {
            val response = repo.request(candidate, quietMs = 600, totalMs = 3000)
            if (hasPositiveSession(response.lines)) return true
        }
        // Manchen Adaptern fehlt der automatische Flow-Control-Rahmen.
        val follow = repo.request(IsoTp.FLOW_CONTROL, quietMs = 600, totalMs = 3000)
        return hasPositiveSession(follow.lines)
    }

    private fun hasPositiveSession(lines: List<String>): Boolean {
        val assembler = IsoTp.Assembler()
        for (line in lines) {
            val frame = IsoTp.parse(line) ?: continue
            val payload = assembler.feed(frame) ?: continue
            if (payload.isNotEmpty() && (payload[0].toInt() and 0xFF) == 0x50) return true
        }
        return false
    }

    /** Eine DID abfragen. */
    suspend fun ask(did: Int): DidAnswer {
        val first = repo.request(IsoTp.didRequest(did), quietMs = 350, totalMs = 2500)
        read(first.lines, did)?.let { return it }

        // Mehrfachrahmen brauchen oft einen eigenen Flow-Control-Rahmen.
        val follow = repo.request(IsoTp.FLOW_CONTROL, quietMs = 600, totalMs = 3000)
        read(follow.lines, did)?.let { return it }

        return DidAnswer.Missing(did, first.lines + follow.lines)
    }

    /** Mehrere DIDs der Reihe nach. */
    suspend fun askAll(dids: List<Int>): Map<Int, DidAnswer> =
        dids.associateWith { ask(it) }

    private fun read(lines: List<String>, wanted: Int): DidAnswer? {
        val assembler = IsoTp.Assembler()
        for (line in lines) {
            val frame = IsoTp.parse(line) ?: continue
            val payload = assembler.feed(frame) ?: continue
            if (payload.size < 3) continue

            val head = payload[0].toInt() and 0xFF
            if (head == 0x7F) {
                // Negativantwort auf Service 22: 7F 22 <DID hi> <DID lo> <NRC>.
                // payload[1] ist der abgelehnte Service (0x22), die DID steht
                // in payload[2..3], der Fehlercode (NRC) in payload[4].
                if (payload.size >= 4) {
                    val requested = ((payload[2].toInt() and 0xFF) shl 8) or (payload[3].toInt() and 0xFF)
                    val code = if (payload.size >= 5) payload[4].toInt() and 0xFF else -1
                    if (requested == wanted) {
                        return DidAnswer.Negative(wanted, code, lines)
                    }
                }
                continue
            }
            if (head != 0x62) continue

            val got = ((payload[1].toInt() and 0xFF) shl 8) or (payload[2].toInt() and 0xFF)
            if (got != wanted) continue
            return DidAnswer.Ok(wanted, payload.copyOfRange(3, payload.size), lines)
        }
        return null
    }
}
