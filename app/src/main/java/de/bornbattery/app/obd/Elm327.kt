package de.bornbattery.app.obd

import de.bornbattery.app.ble.BleTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Antwort auf einen AT-Befehl: die Textzeilen vor dem naechsten Prompt. */
data class AtResponse(val lines: List<String>, val timedOut: Boolean) {
    val text: String get() = lines.joinToString(" ")
    val hasOk: Boolean get() = lines.any { it.equals("OK", ignoreCase = true) }
}

/** Eine Zeile im Terminal-Protokoll. */
data class LogLine(val fromAdapter: Boolean, val text: String)

/**
 * AT-Befehle und rohe CAN-Rahmen ueber den Adapter.
 *
 * Ein ELM327 ist ein kleiner Text-Computer: Befehle gehen als Zeilen hinein,
 * Antworten kommen als Zeilen zurueck, und das Ende einer Antwort zeigt der
 * Prompt ">" an. Das ist die einzige Stelle, die den Prompt erkennt.
 *
 * Zwei Tuecken:
 *  - Bei Mehrfachrahmen (zum Beispiel Session 10 03 und danach 22 2AB2)
 *    dauert es, bis der letzte Rahmen da ist. Die Abfrage wartet deshalb
 *    bis [quietMs] Millisekunden lang nichts mehr kommt.
 *  - Der Adapter sendet unaufgeforderte CAN-Rahmen, wenn im Auto gerade
 *    Verkehr ist. Solche Zeilen sind kein Fehler.
 */
class Elm327(private val transport: BleTransport) {

    private companion object {
        const val PROMPT = "\u0000prompt"
        const val MAX_LOG = 400
    }

    private val lines = Channel<String>(Channel.UNLIMITED)
    private var reader: Job? = null

    private val _transcript = MutableStateFlow<List<LogLine>>(emptyList())
    val transcript: StateFlow<List<LogLine>> = _transcript.asStateFlow()

    /** Beginnt, Zeichen vom Adapter zu Zeilen zusammenzusetzen. */
    fun start(scope: CoroutineScope) {
        reader?.cancel()
        reader = scope.launch {
            val buffer = StringBuilder()
            for (c in transport.rx) {
                when (c) {
                    '\r', '\n' -> {
                        val s = buffer.toString().trim()
                        buffer.setLength(0)
                        if (s.isNotEmpty()) lines.send(s)
                    }
                    '>' -> {
                        val s = buffer.toString().trim()
                        buffer.setLength(0)
                        if (s.isNotEmpty()) lines.send(s)
                        lines.send(PROMPT)
                    }
                    else -> buffer.append(c)
                }
            }
        }
    }

    fun stop() {
        reader?.cancel()
        reader = null
    }

    /** Verwirft alles, was vor einer neuen Abfrage noch in der Schlange steht. */
    private fun drain() {
        while (lines.tryReceive().isSuccess) {
            // absichtlich leer
        }
    }

    /**
     * Sendet eine Zeile (AT-Befehl oder Hex-Rahmen) und sammelt die Antwort.
     *
     * [quietMs] ist die Zeit, die nichts kommen darf, damit die Antwort als
     * fertig gilt. Bei Mehrfachrahmen groesser waehlen.
     */
    suspend fun request(
        line: String,
        quietMs: Long = 450,
        totalMs: Long = 3000
    ): AtResponse {
        drain()
        log(fromAdapter = false, line)
        transport.queueWrite(line)

        val collected = mutableListOf<String>()
        val started = System.currentTimeMillis()
        while (System.currentTimeMillis() - started < totalMs) {
            val received = withTimeoutOrNull(quietMs) { lines.receiveCatching().getOrNull() }
            if (received == null) break
            if (received == PROMPT) {
                if (collected.isNotEmpty()) break
                continue // Prompt ohne Text davor: ignorieren
            }
            if (received.equals(line, ignoreCase = true)) continue // Befehls-Echo
            log(fromAdapter = true, received)
            collected.add(received)
        }
        return AtResponse(collected, timedOut = collected.isEmpty())
    }

    fun log(fromAdapter: Boolean, text: String) {
        _transcript.value = (_transcript.value + LogLine(fromAdapter, text)).let {
            if (it.size > MAX_LOG) it.takeLast(MAX_LOG) else it
        }
    }

    fun clearLog() {
        _transcript.value = emptyList()
    }

    /**
     * Standard-Initialisierung fuer MEB-Steuergeraete (Daten aus dem
     * EVNotify-Projekt und dem OpenVWOC-Projekt, identisch bei beiden).
     *
     * Danach koennen DIDs ueber die BMS-Kennung FC007B abgefragt werden.
     */
    suspend fun initMebBms(): List<String> {
        val steps = listOf(
            InitStep("ATD", "Adapter auf Werkeinstellungen"),
            InitStep("ATZ", "Adapter zuruecksetzen", quietMs = 900, totalMs = 6000),
            InitStep("ATE0", "Echo aus"),
            InitStep("ATL0", "Zeilenvorschub an"),
            InitStep("ATSP7", "Protokoll ISO 15765-2, 29-Bit"),
            InitStep("ATBI", "Kennung der verbundenen Kanale"),
            InitStep("ATSH FC007B", "Absender setzen: BMS"),
            InitStep("ATCP 17", "Praefix 17 vor die Antworten"),
            InitStep("ATCAF0", "Header der Anfrage aus"),
            InitStep("ATCF 17FE7", "Flow-Control-Kennung"),
            InitStep("ATCRA17FE007B", "Nur Antworten der BMS hoeren")
        )
        return runSteps(steps)
    }

    /** Initialisierung fuer das Kombiinstrument (Kenner 17FE0076). */
    suspend fun initMebDash(): List<String> {
        val steps = listOf(
            InitStep("ATSP7", "Protokoll"),
            InitStep("ATSH FC0076", "Absender setzen: Cockpit"),
            InitStep("ATCP 17", "Praefix"),
            InitStep("ATCAF0", "Header aus"),
            InitStep("ATCF 17FE7", "Flow Control"),
            InitStep("ATCRA 17FE0076", "Nur Antworten des Cockpits hoeren")
        )
        return runSteps(steps)
    }

    /**
     * Initialisierung fuer die Leistungsverteiler-Kennung (11-Bit, 0x710).
     *
     * Fuer den Weg zur Kapazitaet (SOH) noetig. Die Flow-Control-Werte sind
     * aus OVMS und der Torque-Sammlung ueberliefert.
     */
    suspend fun initMebPowerDist(): List<String> {
        val steps = listOf(
            InitStep("ATSP6", "Protokoll ISO 15765-2, 11-Bit"),
            InitStep("ATSH 710", "Absender setzen: PowerDist"),
            InitStep("ATCRA 77A", "Nur Antworten von 77A hoeren"),
            InitStep("ATFCSH 710", "Flow-Control-Absender"),
            InitStep("ATFCSD 300000", "Flow-Control-Daten"),
            InitStep("ATFCSM1", "Flow-Control automatisch")
        )
        return runSteps(steps)
    }

    /** Befehlssatz mit einer Kennung: Schritt fuer Schritt, Antwort fuer Antwort. */
    private data class InitStep(
        val command: String,
        val note: String,
        val quietMs: Long = 450,
        val totalMs: Long = 3000
    )

    private suspend fun runSteps(steps: List<InitStep>): List<String> {
        val report = mutableListOf<String>()
        for (step in steps) {
            val response = request(step.command, step.quietMs, step.totalMs)
            val mark = when {
                response.timedOut -> "keine Antwort"
                response.hasOk -> "OK"
                else -> response.text
            }
            report.add("${step.command}  ->  $mark   (${step.note})")
        }
        return report
    }
}
