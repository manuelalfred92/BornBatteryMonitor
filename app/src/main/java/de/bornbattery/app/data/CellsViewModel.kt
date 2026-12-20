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
import de.bornbattery.app.model.CellScanResult
import de.bornbattery.app.model.LiveSnapshot
import de.bornbattery.app.model.TempScanResult
import de.bornbattery.app.obd.DidAnswer
import de.bornbattery.app.obd.MebDids
import de.bornbattery.app.obd.MebQuery
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Scan aller 108 Zellspannungen und der 16 Temperaturen.
 *
 * Dafuer sind 124 Einzelabfragen noetig. Der Adapter arbeitet die der Reihe
 * nach ab, der Scan dauert dadurch gut eine halbe Minute. Eine Pause zwischen
 * den Abfragen haelt den Bus ruhig und gibt dem Adapter Zeit, den
 * Flow-Control-Rahmen zu senden.
 */
class CellsViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = (app as BornApp).repository
    private val query = MebQuery(repo)

    private val _cells = MutableStateFlow<CellScanResult?>(null)
    val cells: StateFlow<CellScanResult?> = _cells.asStateFlow()

    private val _temps = MutableStateFlow<TempScanResult?>(null)
    val temps: StateFlow<TempScanResult?> = _temps.asStateFlow()

    private val _progress = MutableStateFlow(0 to 0)
    val progress: StateFlow<Pair<Int, Int>> = _progress.asStateFlow()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _status = MutableStateFlow("noch kein Scan")
    val status: StateFlow<String> = _status.asStateFlow()

    private val _saved = MutableStateFlow<String?>(null)
    val saved: StateFlow<String?> = _saved.asStateFlow()

    var includeTemps by mutableStateOf(true)
    var pauseMs by mutableStateOf(120L)

    private var job: Job? = null

    fun startScan() {
        if (job?.isActive == true) return
        job = viewModelScope.launch { scan() }
    }

    fun stopScan() {
        job?.cancel()
        job = null
        _running.value = false
        _status.value = "Scan abgebrochen"
    }

    private suspend fun scan() {
        _running.value = true
        _saved.value = null
        _status.value = "Steuergeraet wird eingestellt ..."
        repo.ensureSender(ObdRepository.Sender.Bms)
        query.openSession()

        val cellDids = (MebDids.CELL_FIRST..MebDids.CELL_LAST).toList()
        val tempDids = (MebDids.TEMP_FIRST..MebDids.TEMP_LAST).toList() +
            (MebDids.TEMP2_FIRST..MebDids.TEMP2_LAST).toList()
        val total = cellDids.size + if (includeTemps) tempDids.size else 0
        _progress.value = 0 to total

        val volts = ArrayList<Double?>(cellDids.size)
        val rawHex = ArrayList<String>(cellDids.size)
        val missingCells = ArrayList<Int>()

        for ((index, did) in cellDids.withIndex()) {
            if (!repo.transport.isConnected) break
            val raw = rawValue(did)
            volts.add(raw?.let { MebDids.cellVoltage(it) })
            rawHex.add(raw?.let { "%04X".format(it) } ?: "")
            if (raw == null) missingCells.add(did)
            _progress.value = (index + 1) to total
            delay(pauseMs)
        }

        val cellResult = CellScanResult(
            stampMs = System.currentTimeMillis(),
            volts = volts,
            rawHex = rawHex,
            missingDids = missingCells
        )
        _cells.value = cellResult

        if (includeTemps) {
            val tempsC = ArrayList<Double?>(tempDids.size)
            val tempRaw = ArrayList<String>(tempDids.size)
            val missingTemps = ArrayList<Int>()
            for ((index, did) in tempDids.withIndex()) {
                if (!repo.transport.isConnected) break
                val raw = rawValue(did)
                tempsC.add(raw?.let { MebDids.cellTemp(it) })
                tempRaw.add(raw?.let { "%04X".format(it) } ?: "")
                if (raw == null) missingTemps.add(did)
                _progress.value = (_progress.value.first + 1) to total
                delay(pauseMs)
            }
            _temps.value = TempScanResult(
                stampMs = System.currentTimeMillis(),
                tempsC = tempsC,
                rawHex = tempRaw,
                missingDids = missingTemps
            )
        }

        _running.value = false
        _status.value = cellResult.answeredCount.toString() + " von " + MebDids.CELL_COUNT +
            " Zellspannungen" + (if (includeTemps) " und " + (_temps.value?.valid?.size ?: 0) + " Temperaturen" else "")
    }

    /** Ein DID abfragen und den 16-Bit-Rohwert zurueckgeben. */
    private suspend fun rawValue(did: Int): Int? =
        when (val answer = query.ask(did)) {
            is DidAnswer.Ok -> {
                val payload = answer.payload
                if (payload.size >= 2) ((payload[0].toInt() and 0xFF) shl 8) or (payload[1].toInt() and 0xFF) else null
            }
            else -> null
        }

    fun exportCsv() {
        val cellResult = _cells.value ?: return
        val context = getApplication<Application>()
        val deviceName = repo.device.value?.name ?: "unbekannt"
        val senderName = when (repo.sender.value) {
            ObdRepository.Sender.Bms -> "FC007B"
            ObdRepository.Sender.Dash -> "FC0076"
            ObdRepository.Sender.PowerDist -> "710"
            ObdRepository.Sender.None -> "keine"
        }
        val text = CsvExport.build(
            vehicleNote = "Cupra Born Endurance 2026",
            deviceName = deviceName,
            senderName = senderName,
            snapshot = null,
            cells = cellResult,
            temps = _temps.value
        )
        val savedFile = CsvSaver.save(context, "zellen", text)
        _saved.value = savedFile.location
    }

    /** Kernwerte aus der Live-Anzeige mitexportieren. */
    fun exportWithLive(snapshot: LiveSnapshot) {
        val context = getApplication<Application>()
        val deviceName = repo.device.value?.name ?: "unbekannt"
        val text = CsvExport.build(
            vehicleNote = "Cupra Born Endurance 2026",
            deviceName = deviceName,
            senderName = "gemischt",
            snapshot = snapshot,
            cells = _cells.value,
            temps = _temps.value
        )
        _saved.value = CsvSaver.save(context, "komplett", text).location
    }

    override fun onCleared() {
        stopScan()
        super.onCleared()
    }
}
