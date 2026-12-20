package de.bornbattery.app.data

import android.app.Application
import de.bornbattery.app.ble.BleScanner
import de.bornbattery.app.ble.BleTransport
import de.bornbattery.app.ble.BluetoothAdapterCompat
import de.bornbattery.app.ble.ScannedDevice
import de.bornbattery.app.obd.AtResponse
import de.bornbattery.app.obd.Elm327
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Die einzige Verbindung zum Auto, alle Screens teilen sie.
 *
 * Sie haelt Adapter, AT-Schicht und Scanner zusammen und merkt sich, welche
 * Initialisierung (BMS, Cockpit, PowerDist) gerade aktiv ist. Der Wechsel
 * der Absender-Kennung ist noetig, weil Cockpit und Leistungsverteiler
 * andere Kennungen haben als die Batterie-Steuerung.
 */
class ObdRepository(private val app: Application) {

    /** Welche Steuergeraete-Kennung gerade eingestellt ist. */
    enum class Sender { None, Bms, Dash, PowerDist }

    val transport = BleTransport(app)
    val elm = Elm327(transport)
    val scanner = BleScanner(app)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _sender = MutableStateFlow(Sender.None)
    val sender: StateFlow<Sender> = _sender.asStateFlow()

    private val _device = MutableStateFlow<ScannedDevice?>(null)
    val device: StateFlow<ScannedDevice?> = _device.asStateFlow()

    private val _lastInit = MutableStateFlow<List<String>>(emptyList())
    val lastInit: StateFlow<List<String>> = _lastInit.asStateFlow()

    fun start() {
        elm.start(scope)
    }

    fun shutdown() {
        transport.disconnect()
        elm.stop()
        scope.cancel()
    }

    suspend fun connect(device: ScannedDevice): Boolean {
        val ok = transport.connect(device.address)
        if (ok) {
            _device.value = device
            _sender.value = Sender.None
        }
        return ok
    }

    fun disconnect() {
        transport.disconnect()
        elm.stop()
        _device.value = null
        _sender.value = Sender.None
    }

    /** Setzt die Kennung auf die Batterie-Steuerung (FC007B). */
    suspend fun initBms(): List<String> {
        val report = elm.initMebBms()
        _sender.value = Sender.Bms
        _lastInit.value = report
        return report
    }

    /** Setzt die Kennung auf das Cockpit (FC0076). */
    suspend fun initDash(): List<String> {
        val report = elm.initMebDash()
        _sender.value = Sender.Dash
        _lastInit.value = report
        return report
    }

    /** Setzt die Kennung auf den Leistungsverteiler (11-Bit, 710). */
    suspend fun initPowerDist(): List<String> {
        val report = elm.initMebPowerDist()
        _sender.value = Sender.PowerDist
        _lastInit.value = report
        return report
    }

    /**
     * Stellt die Steuergeraete-Kennung nur um, wenn sie nicht schon gilt.
     *
     * Ein voller Initialisierungsdurchlauf setzt den Adapter neu auf (ATD, ATZ,
     * Protokoll, Kennung, Filter) und kostet mehrere Sekunden. Tab-Schleifen,
     * die bei jeder Runde dieselbe Kennung setzen wuerden, werden damit
     * unnötig langsam - diese Methode laesst den Adapter in Ruhe, wenn die
     * gewuenschte Kennung schon eingestellt ist.
     */
    suspend fun ensureSender(target: Sender): Boolean {
        if (_sender.value == target) return true
        val report = when (target) {
            Sender.Bms -> initBms()
            Sender.Dash -> initDash()
            Sender.PowerDist -> initPowerDist()
            Sender.None -> {
                elm.request("ATCN")
                _lastInit.value = listOf("ATCN  ->  Kennung zurueckgenommen")
                return true
            }
        }
        // Erfolg daran gemessen, ob der Absender-Rahmen (ATSH) mit OK quittiert.
        return report.any {
            it.trim().startsWith("ATSH", ignoreCase = true) && it.contains("OK", ignoreCase = true)
        }
    }

    /** Rohe Zeile an den Adapter (AT-Befehl oder Hex-Rahmen). */
    suspend fun request(line: String, quietMs: Long = 450, totalMs: Long = 3000): AtResponse =
        elm.request(line, quietMs, totalMs)

    fun hasPermissions(): Boolean =
        BluetoothAdapterCompat.hasScanPermission(app) && BluetoothAdapterCompat.hasConnectPermission(app)

    fun requiredPermissions(): Array<String> = BluetoothAdapterCompat.requiredPermissions()

    fun bluetoothEnabled(): Boolean = BluetoothAdapterCompat.bluetoothEnabled(app)
}
