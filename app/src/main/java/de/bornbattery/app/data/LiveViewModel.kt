package de.bornbattery.app.data

import android.app.Application
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.bornbattery.app.BornApp
import de.bornbattery.app.model.LiveSnapshot
import de.bornbattery.app.obd.DidAnswer
import de.bornbattery.app.obd.MebDids
import de.bornbattery.app.obd.MebQuery
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Abfrage-Schleife fuer die Live-Anzeige.
 *
 * Die App fragt die DIDs der Reihe nach ab, nicht gleichzeitig: Der Adapter
 * kann nur eine Anfrage auf einmal schicken, und der Bus soll nicht zustossen.
 *
 * Der Zyklus: Steuergeraet-Kennung sichern -> Session oeffnen -> alle Live-DIDs
 * abfragen -> Pause -> von vorn.
 */
class LiveViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = (app as BornApp).repository
    private val query = MebQuery(repo)

    /** Die DIDs, die fuer die Live-Anzeige der Reihe nach abgefragt werden. */
    private val liveDids = listOf(
        MebDids.SOC,
        MebDids.HV_VOLTAGE,
        MebDids.HV_CURRENT,
        MebDids.CELL_SUM,
        MebDids.MAX_CELL,
        MebDids.MIN_CELL,
        MebDids.MAX_TEMP,
        MebDids.MIN_TEMP,
        MebDids.BMS_STATE,
        MebDids.LIMIT_HIGH,
        MebDids.LIMIT_LOW,
        MebDids.ODOMETER
    )

    private val _snapshot = MutableStateFlow(LiveSnapshot())
    val snapshot: StateFlow<LiveSnapshot> = _snapshot.asStateFlow()

    private val _polling = MutableStateFlow(false)
    val polling: StateFlow<Boolean> = _polling.asStateFlow()

    private val _status = MutableStateFlow("bereit")
    val status: StateFlow<String> = _status.asStateFlow()

    private val _log = MutableStateFlow<List<String>>(emptyList())
    val log: StateFlow<List<String>> = _log.asStateFlow()

    /** Stromrichtung umschalten, weil die Community-liste hier widerspruechlich ist. */
    var invertCurrent by mutableStateOf(false)

    /** Abfragepause in Millisekunden. */
    var intervalMs by mutableStateOf(2000L)

    /** Rohwerte unter den Werten anzeigen. */
    var showRaw by mutableStateOf(false)

    private var job: Job? = null
    private var missingCount = 0

    fun togglePolling() {
        if (_polling.value) stop() else start()
    }

    fun start() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            _polling.value = true
            missingCount = 0
            _status.value = "Steuergeraet wird eingestellt ..."
            repo.ensureSender(ObdRepository.Sender.Bms)
            _status.value = "Session wird geoeffnet ..."
            val session = query.openSession()
            _status.value = if (session) "Session offen" else "keine Session-Antwort, Daten kommen trotzdem versucht"
            addLog("Session: " + if (session) "offen" else "keine Antwort")

            // "isActive" ist die Eigenschaft des Coroutinebereichs: sie wird
            // false, sobald stop() den Auftrag abbricht.
            while (isActive) {
                val started = System.currentTimeMillis()
                pollOnce()
                val elapsed = System.currentTimeMillis() - started
                _status.value = if (missingCount == 0) {
                    "rund in ${elapsed} ms"
                } else {
                    "rund in ${elapsed} ms, $missingCount DID(s) ohne Antwort"
                }
                delay(intervalMs)
            }
            _polling.value = false
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        _polling.value = false
        _status.value = "angehalten"
    }

    private suspend fun pollOnce() {
        var snap = LiveSnapshot(stampMs = System.currentTimeMillis())
        for (did in liveDids) {
            when (val answer = query.ask(did)) {
                is DidAnswer.Ok -> {
                    snap = apply(snap, did, answer.payload)
                    addLog("${didHex(did)} -> ${answer.payload.joinToString(" ") { byteHex(it) }}")
                }
                is DidAnswer.Negative -> {
                    missingCount++
                    addLog("${didHex(did)} -> abgelehnt (Code ${answer.senseCode})")
                }
                is DidAnswer.Missing -> {
                    missingCount++
                    addLog("${didHex(did)} -> keine Antwort")
                }
            }
        }
        _snapshot.value = snap
    }

    /** Decodierung: eine DID in den Snapshot einbauen. */
    private fun apply(snap: LiveSnapshot, did: Int, payload: ByteArray): LiveSnapshot {
        val rawEntry = snap.rawHex + (did to payload.joinToString(" ") { byteHex(it) })
        val base = snap.copy(rawHex = rawEntry)
        return when (did) {
            MebDids.SOC -> {
                val soc = MebDids.soc(payload)
                base.copy(soc = soc, displayedSoc = soc?.let { MebDids.displayedSoc(it) })
            }
            MebDids.HV_VOLTAGE -> base.copy(hvVoltage = MebDids.hvVoltage(payload))
            MebDids.HV_CURRENT -> base.copy(hvCurrent = MebDids.hvCurrent(payload, invertCurrent))
            MebDids.CELL_SUM -> base.copy(cellSum = MebDids.cellSumVoltage(payload))
            MebDids.MAX_CELL -> {
                val pair = MebDids.maxMinCell(payload)
                base.copy(maxCellVolts = pair?.first, maxCellNumber = pair?.second)
            }
            MebDids.MIN_CELL -> {
                val pair = MebDids.maxMinCell(payload)
                base.copy(minCellVolts = pair?.first, minCellNumber = pair?.second)
            }
            MebDids.MAX_TEMP -> base.copy(maxTemp = MebDids.bmsTemp(payload))
            MebDids.MIN_TEMP -> base.copy(minTemp = MebDids.bmsTemp(payload))
            MebDids.LIMIT_HIGH -> base.copy(limitCharge = MebDids.currentLimit(payload))
            MebDids.LIMIT_LOW -> base.copy(limitDischarge = MebDids.currentLimit(payload))
            MebDids.BMS_STATE -> base.copy(stateCode = MebDids.number(payload, 0, 1)?.toInt())
            MebDids.ODOMETER -> base.copy(odometerKm = MebDids.odometer(payload))
            else -> base
        }
    }

    private fun addLog(line: String) {
        _log.value = (_log.value + line).takeLast(50)
    }

    private fun didHex(did: Int) = did.toString(16).uppercase().padStart(4, '0')

    private fun byteHex(b: Byte) = (b.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0')

    override fun onCleared() {
        stop()
        super.onCleared()
    }
}
