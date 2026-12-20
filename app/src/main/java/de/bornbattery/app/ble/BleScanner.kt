package de.bornbattery.app.ble

import android.annotation.SuppressLint
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Ein bei der BLE-Suche gefundener Adapter. */
data class ScannedDevice(
    val name: String,
    val address: String,
    val rssi: Int
)

/**
 * Kurzer BLE-Scan, der nur Adapter anzeigt, deren Namen nach OBD klingen.
 *
 * Der Scan endet nach [SCAN_SECONDS] Sekunden von allein: BLE-Scanner
 * ziehen Strom, und Android drosselt Dauer-Scans ohnehin.
 */
@SuppressLint("MissingPermission")
class BleScanner(private val app: Context) {

    companion object {
        const val SCAN_SECONDS = 12
    }

    private val _devices = MutableStateFlow<List<ScannedDevice>>(emptyList())
    val devices: StateFlow<List<ScannedDevice>> = _devices.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private val _message = MutableStateFlow("")
    val message: StateFlow<String> = _message.asStateFlow()

    private var scanner: BluetoothLeScanner? = null
    private var autoStop: Job? = null

    private val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val name = try {
                device.name ?: result.scanRecord?.deviceName
            } catch (_: SecurityException) {
                null
            }
            if (!BleUuids.looksLikeObdAdapter(name)) return
            val entry = ScannedDevice(
                name = name ?: "OBD-Adapter",
                address = device.address,
                rssi = result.rssi
            )
            _devices.value = _devices.value.filter { it.address != device.address } + entry
        }

        override fun onScanFailed(errorCode: Int) {
            _message.value = "Scan fehlgeschlagen (Code $errorCode). Bluetooth an, Scan-Recht gesetzt?"
            _scanning.value = false
        }
    }

    /** Startet die Suche. Nach [SCAN_SECONDS] Sekunden bricht sie ab. */
    fun start(scope: CoroutineScope) {
        if (!BluetoothAdapterCompat.hasScanPermission(app)) {
            _message.value = "Der App fehlen die Scan-Rechte."
            return
        }
        if (!BluetoothAdapterCompat.bluetoothEnabled(app)) {
            _message.value = "Bluetooth ist am Telefon ausgeschaltet."
            return
        }
        val adapter = BluetoothAdapterCompat.manager(app) ?: return
        val le = adapter.bluetoothLeScanner ?: run {
            _message.value = "Kein BLE-Scanner vorhanden."
            return
        }

        _devices.value = emptyList()
        scanner = le
        _scanning.value = true
        _message.value = "Suche Adapter (${SCAN_SECONDS} s) ..."

        try {
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            le.startScan(null, settings, callback)
        } catch (e: SecurityException) {
            _message.value = "Scan-Recht fehlt: ${e.message}"
            _scanning.value = false
            return
        }

        autoStop?.cancel()
        autoStop = scope.launch {
            delay(SCAN_SECONDS * 1000L)
            stop()
        }
    }

    fun stop() {
        val le = scanner ?: return
        scanner = null
        autoStop?.cancel()
        autoStop = null
        try {
            le.stopScan(callback)
        } catch (_: SecurityException) {
        }
        _scanning.value = false
        if (_message.value.startsWith("Suche")) {
            _message.value = "Suche beendet (${_devices.value.size} Adapter gefunden)."
        }
    }

    fun clear() {
        _devices.value = emptyList()
        _message.value = ""
    }
}
