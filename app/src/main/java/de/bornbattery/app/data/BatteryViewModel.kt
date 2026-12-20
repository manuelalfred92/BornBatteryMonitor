package de.bornbattery.app.data

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.bornbattery.app.BornApp
import de.bornbattery.app.export.CsvExport
import de.bornbattery.app.export.CsvSaver
import de.bornbattery.app.obd.DidAnswer
import de.bornbattery.app.obd.MebDids
import de.bornbattery.app.obd.MebQuery
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Tab "Batterie": nutzbare Kapazitaet, der Zustand der Zellen ueber die
 * Lademengen, und die Fahrzeugnummern.
 *
 * Die Kapazitaet kommt von einem anderen Steuergeraet als die Zellspannungen:
 * sie liegt beim Leistungsverteiler (Kennung 710, 11-Bit). Die App stellt die
 * Kanalkennung fuer diese Messung um und danach wieder zurueck.
 */
class BatteryViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = (app as BornApp).repository
    private val query = MebQuery(repo)

    /** Nutzbare Kapazitaet des Cupra Born Endurance in kWh. */
    var nominalKwh by mutableStateOf(79.0)

    private val _capacityKwh = MutableStateFlow<Double?>(null)
    val capacityKwh: StateFlow<Double?> = _capacityKwh.asStateFlow()

    private val _rawCapacity = MutableStateFlow<Int?>(null)
    val rawCapacity: StateFlow<Int?> = _rawCapacity.asStateFlow()

    private val _counters = MutableStateFlow<MebDids.Counters?>(null)
    val counters: StateFlow<MebDids.Counters?> = _counters.asStateFlow()

    private val _serial = MutableStateFlow<String?>(null)
    val serial: StateFlow<String?> = _serial.asStateFlow()

    private val _vin = MutableStateFlow<String?>(null)
    val vin: StateFlow<String?> = _vin.asStateFlow()

    private val _dashOdometer = MutableStateFlow<Long?>(null)
    val dashOdometer: StateFlow<Long?> = _dashOdometer.asStateFlow()

    private val _status = MutableStateFlow("noch nichts gelesen")
    val status: StateFlow<String> = _status.asStateFlow()

    private val _note = MutableStateFlow("")
    val note: StateFlow<String> = _note.asStateFlow()

    private val _saved = MutableStateFlow<String?>(null)
    val saved: StateFlow<String?> = _saved.asStateFlow()

    var busy by mutableStateOf(false)
        private set

    /**
     * Kapazitaet ueber den Leistungsverteiler lesen: Kennung umstellen,
     * Session oeffnen, DID 2AB2 abfragen, Kennung zuruecksetzen.
     *
     * Rueckgesetzt wird auf die Kennung, die vor der Messung galt - nicht
     * stur auf die Batterie-Steuerung. Und nur, wenn sie sich unterscheidet:
     * ein voller Initialisierungsdurchlauf kostet mehrere Sekunden.
     */
    fun readCapacity() {
        run("Kapazitaet wird gelesen ...") {
            val previous = repo.sender.value
            if (!repo.ensureSender(ObdRepository.Sender.PowerDist)) {
                _note.value = "Leistungsverteiler nicht erreichbar (ATSH 710 ohne OK)"
                return@run
            }
            query.openSession()
            when (val answer = query.ask(MebDids.CAPACITY_KWH)) {
                is DidAnswer.Ok -> {
                    val raw = MebDids.number(answer.payload, 0, 2)?.toInt()
                    val kwh = MebDids.capacityKwh(answer.payload)
                    _capacityKwh.value = kwh
                    _rawCapacity.value = raw
                    _note.value = if (kwh == null) {
                        "Antwort ohne verwertbaren Wert: " + hexOf(answer.payload)
                    } else {
                        "Rohwert " + raw + " -> " + kwh + " kWh (Faktor 50 / 1000). " +
                            "SOH = Wert / " + nominalKwh + " kWh."
                    }
                }
                is DidAnswer.Negative -> _note.value = "abgelehnt, Code ${answer.senseCode}"
                is DidAnswer.Missing -> _note.value = "keine Antwort auf 22 2AB2"
            }
            repo.ensureSender(previous)
        }
    }

    /** Lade- und Entlademengen von der Batterie-Steuerung. */
    fun readCounters() {
        run("Mengen werden gelesen ...") {
            ensureBms()
            query.openSession()
            when (val answer = query.ask(MebDids.COUNTERS)) {
                is DidAnswer.Ok -> {
                    _counters.value = MebDids.counters(answer.payload)
                    _note.value = "Rohdaten: " + hexOf(answer.payload)
                }
                is DidAnswer.Negative -> _note.value = "1E32 abgelehnt, Code ${answer.senseCode}"
                is DidAnswer.Missing -> _note.value = "keine Antwort auf 1E32"
            }
        }
    }

    /** Serialnummer der Batterie und Fahrgestellnummer. */
    fun readIdentifiers() {
        run("Nummern werden gelesen ...") {
            val previous = repo.sender.value
            ensureBms()
            query.openSession()
            when (val answer = query.ask(MebDids.SERIAL)) {
                is DidAnswer.Ok -> _serial.value = ascii(answer.payload)
                is DidAnswer.Negative -> _serial.value = null
                is DidAnswer.Missing -> _serial.value = null
            }
            repo.ensureSender(ObdRepository.Sender.Dash)
            query.openSession()
            when (val answer = query.ask(MebDids.VIN)) {
                is DidAnswer.Ok -> _vin.value = ascii(answer.payload)
                else -> _vin.value = null
            }
            when (val answer = query.ask(MebDids.DASH_ODOMETER)) {
                is DidAnswer.Ok -> _dashOdometer.value = MebDids.dashOdometer(answer.payload)
                else -> _dashOdometer.value = null
            }
            repo.ensureSender(previous)
        }
    }

    /** Der Stand der Kapazitaet in Prozent der Nennkapazitaet. */
    val soh: Double?
        get() = _capacityKwh.value?.let { it / nominalKwh * 100.0 }

    fun exportCsv() {
        val context = getApplication<Application>()
        val deviceName = repo.device.value?.name ?: "unbekannt"
        val kwh = _capacityKwh.value
        val lines = buildString {
            CsvExport.metaLines("Cupra Born Endurance 2026", deviceName, repo.sender.value.name).forEach {
                appendLine(it)
            }
            appendLine("wert;einheit;text")
            appendLine("${fmt(kwh, 2)};kWh;nutzbare Kapazitaet (Rohwert ${_rawCapacity.value})")
            appendLine("${fmt(soh, 1)};%;Zustand der Batterie gegenueber ${nominalKwh} kWh")
            appendLine("${fmt(_counters.value?.chargedAh, 1)};Ah;geladen")
            appendLine("${fmt(_counters.value?.dischargedAh, 1)};Ah;entladen")
            appendLine("${fmt(_counters.value?.chargedKwh, 1)};kWh;geladen")
            appendLine("${fmt(_counters.value?.dischargedKwh, 1)};kWh;entladen")
            appendLine("${_serial.value ?: ""};;Serialnummer Batterie")
            appendLine("${_vin.value ?: ""};;Fahrgestellnummer")
            appendLine("${_dashOdometer.value ?: ""};km;Cockpit")
        }
        _saved.value = CsvSaver.save(context, "batterie", lines).location
    }

    private suspend fun ensureBms() {
        repo.ensureSender(ObdRepository.Sender.Bms)
    }

    private fun run(label: String, block: suspend () -> Unit) {
        _status.value = label
        busy = true
        viewModelScope.launch {
            try {
                block()
            } catch (e: Exception) {
                _note.value = "Fehler: ${e.message}"
            } finally {
                busy = false
                _status.value = "fertig"
            }
        }
    }

    private fun ascii(payload: ByteArray): String =
        payload.map { (it.toInt() and 0xFF).toChar() }.joinToString("").trim { it <= ' ' || it == '\u0000' }

    private fun hexOf(payload: ByteArray) =
        payload.joinToString(" ") { (it.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0') }

    private fun fmt(value: Double?, digits: Int) =
        if (value == null) "--" else String.format(java.util.Locale.GERMANY, "%.${digits}f", value)
}
