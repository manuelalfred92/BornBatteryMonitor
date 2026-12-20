package de.bornbattery.app.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.content.Context
import java.util.ArrayDeque
import java.util.UUID
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull

/** Verbindungszustand der BLE-Ebene. */
enum class LinkState { Disconnected, Connecting, Connected, Ready }

/**
 * BLE-Verbindung zu einem ELM327-Adapter.
 *
 * Die Klasse fuehrt genau eine GATT-Verbindung. Sie uebergibt alles, was der
 * Adapter funkt, zeichenweise weiter (Kanal [rx]); der Adapter spricht
 * naemlich ASCII-Text mit Zeilenvorschueben und einem ">"-Eingabeprompt.
 *
 * Schreiben happens uber eine Warteschlange, denn die BLE-Schreibzugriffe
 * selbst sind asynchron: immer nur ein Schreibvorgang darf offen sein,
 * sonst verwirft der Adapter Daten.
 */
@SuppressLint("MissingPermission") // wird in der UI-Schicht geprueft
class BleTransport(private val app: Context) {

    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var notifyChar: BluetoothGattCharacteristic? = null

    private val _state = MutableStateFlow(LinkState.Disconnected)
    val state: StateFlow<LinkState> = _state.asStateFlow()

    private var lastError: String = ""
    private val _error = MutableStateFlow("")
    val error: StateFlow<String> = _error.asStateFlow()

    /** Rohzeichen vom Adapter, unbegrenzt gepuffert. */
    val rx = Channel<Char>(Channel.UNLIMITED)

    private val writeQueue = ArrayDeque<String>()
    private var writeInFlight = false
    private var connectDeferred: CompletableDeferred<Boolean>? = null

    val isConnected: Boolean get() = _state.value == LinkState.Connected || _state.value == LinkState.Ready

    /** Verbindet und uebergibt true, wenn schreibfertige Merkmale gefunden sind. */
    suspend fun connect(macAddress: String): Boolean {
        disconnect()
        val manager = BluetoothAdapterCompat.manager(app) ?: run {
            fail("Kein Bluetooth-Adapter auf diesem Geraet.")
            return false
        }
        val device = try {
            manager.getRemoteDevice(macAddress)
        } catch (e: IllegalArgumentException) {
            fail("Ungueltige MAC-Adresse: $macAddress")
            return false
        }

        _state.value = LinkState.Connecting
        val deferred = CompletableDeferred<Boolean>()
        connectDeferred = deferred

        gatt = try {
            device.connectGatt(app, /* autoConnect = */ false, callback, BluetoothDevice.TRANSPORT_LE)
        } catch (e: SecurityException) {
            fail("Keine Bluetooth-Berechtigung: ${e.message}")
            _state.value = LinkState.Disconnected
            return false
        }

        val ok = withTimeoutOrNull(15_000) { deferred.await() } ?: false
        if (!ok) {
            fail("Verbindungsaufbau nach 15 s abgebrochen.")
            disconnect()
        }
        return ok
    }

    fun disconnect() {
        val g = gatt
        gatt = null
        writeChar = null
        notifyChar = null
        synchronized(writeQueue) { writeQueue.clear() }
        writeInFlight = false
        try {
            g?.disconnect()
            g?.close()
        } catch (_: SecurityException) {
        }
        connectDeferred?.complete(false)
        connectDeferred = null
        _state.value = LinkState.Disconnected
    }

    /** Stellt eine Textzeile (ohne Zeilenumbruch) dem Adapter bereit. */
    fun queueWrite(line: String) {
        synchronized(writeQueue) { writeQueue.addLast(line) }
        flushWrites()
    }

    private fun flushWrites() {
        val g = gatt ?: return
        val c = writeChar ?: return
        if (writeInFlight) return
        val next = synchronized(writeQueue) { writeQueue.poll() } ?: return
        writeInFlight = true
        val accepted = try {
            writeCharacteristic(g, c, next.toByteArray(Charsets.US_ASCII))
        } catch (e: SecurityException) {
            fail("Keine Bluetooth-Berechtigung zum Schreiben: ${e.message}")
            false
        }
        if (!accepted) {
            writeInFlight = false
            fail("BLE-Schreibzugriff vom Adapter abgelehnt: $next")
            flushWrites()
        }
    }

    /** API-33 und hoeher, darunter die alte Variante. */
    private fun writeCharacteristic(
        g: BluetoothGatt,
        c: BluetoothGattCharacteristic,
        value: ByteArray
    ): Boolean =
        @Suppress("DEPRECATION")
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            g.writeCharacteristic(
                c, value, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            ) == BluetoothGatt.GATT_SUCCESS
        } else {
            c.value = value
            g.writeCharacteristic(c)
        }

    private fun fail(message: String) {
        lastError = message
        _error.value = message
    }

    private val callback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                _state.value = LinkState.Connected
                try {
                    g.discoverServices()
                } catch (_: SecurityException) {
                    fail("Keine Bluetooth-Berechtigung zum Dienste-Suchen.")
                    connectDeferred?.complete(false)
                }
            } else {
                _state.value = LinkState.Disconnected
                fail("Getrennt (Statuscode $status).")
                connectDeferred?.complete(false)
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val chars = findCharacteristics(g)
            if (chars == null) {
                fail("Adapter bietet keinen schreibbaren Merkmal fuer AT-Befehle.")
                connectDeferred?.complete(false)
                return
            }
            writeChar = chars.write
            notifyChar = chars.notify

            notifyChar?.let { n ->
                try {
                    g.setCharacteristicNotification(n, true)
                    val descriptor = n.getDescriptor(BleUuids.CHAR_DESCRIPTOR)
                    if (descriptor != null) writeDescriptor(g, descriptor)
                } catch (_: SecurityException) {
                    fail("Keine Berechtigung fuer Notify.")
                }
            }
            // MTU anfragen, damit Mehrfachrahmen in einem Stueck ankommen.
            try {
                g.requestMtu(64)
            } catch (_: SecurityException) {
                ready()
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            ready()
        }

        override fun onDescriptorWrite(
            g: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            if (writeQueue.isNotEmpty()) flushWrites()
        }

        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            val bytes = characteristic.value ?: return
            for (b in bytes) {
                val c = b.toInt().toChar()
                if (c.code in 32..126 || c == '\r' || c == '\n') rx.trySend(c)
            }
        }

        override fun onCharacteristicWrite(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            writeInFlight = false
            flushWrites()
        }
    }

    private fun writeDescriptor(g: BluetoothGatt, descriptor: BluetoothGattDescriptor) {
        @Suppress("DEPRECATION")
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            g.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
        } else {
            descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            g.writeDescriptor(descriptor)
        }
    }

    private fun ready() {
        _state.value = LinkState.Ready
        connectDeferred?.complete(true)
    }

    private class CharPair(val write: BluetoothGattCharacteristic, val notify: BluetoothGattCharacteristic?)

    /** Sucht Schreib- und Notify-Merkmal, erst im ELM-Dienst, dann Nordic. */
    private fun findCharacteristics(g: BluetoothGatt): CharPair? {
        val services = listOf(
            g.getService(BleUuids.SERVICE_ELM),
            g.getService(BleUuids.SERVICE_NORDIC)
        ) + g.services.filter { it.uuid != BleUuids.SERVICE_ELM && it.uuid != BleUuids.SERVICE_NORDIC }

        for (service in services) {
            service ?: continue
            val write = service.characteristics.firstOrNull {
                it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0 ||
                    it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0
            }
            if (write == null) continue
            val notify = service.characteristics.firstOrNull {
                it.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0 ||
                    it.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0
            }
            return CharPair(write, notify)
        }
        return null
    }
}
