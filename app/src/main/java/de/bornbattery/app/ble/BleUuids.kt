package de.bornbattery.app.ble

import java.util.UUID

/**
 * BLE-Dienst- und Merkmal-UUIDs von typischen ELM327-Adaptern.
 *
 * Der vLinker MC+, der OBDLink CX und die China-Klone verwenden alle die
 * Classic-BLE-Schnittstelle: Dienst 0xFFE1, Merkmal 0xFFE1 als Notify
 * (Adapter -> App) und 0xFFE2 als Write (App -> Adapter). Einige Adapter
 * nutzen stattdessen den Nordic-Dienst 6E400001-...
 *
 * Die App sucht beim Verbinden beide Moeglichkeiten ab, weil die Adapter
 * in dieser Hinsicht nicht einheitlich sind.
 */
object BleUuids {
    val SERVICE_ELM: UUID = UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb")
    val CHAR_NOTIFY: UUID = UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb")
    val CHAR_WRITE: UUID = UUID.fromString("0000ffe2-0000-1000-8000-00805f9b34fb")

    val SERVICE_NORDIC: UUID = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
    val CHAR_NORDIC_TX: UUID = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")
    val CHAR_NORDIC_RX: UUID = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")

    /** Descriptor fuer "Notifications an". */
    val CHAR_DESCRIPTOR: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    /**
     * Namen, die auf einen OBD-Adapter hindeuten. Der vLinker heisst
     * "vLinkster...", OBDLink heisst "OBDLink...", China-Klone heissen
     * zumeist "ELM327", "OBD2", "MCI" oder "VCI".
     */
    private val HINTS = listOf(
        "vlink", "obdlink", "obd2", "obd-", "elm327", "elm 327", "mci", "vci",
        "eca", "iseem", "dkg", "rc", "fastec"
    )

    /** True, wenn der Name plausibel nach einem OBD-Adapter klingt. */
    fun looksLikeObdAdapter(name: String?): Boolean {
        val n = name?.lowercase()?.trim() ?: return false
        if (n.isEmpty()) return false
        return HINTS.any { n.contains(it) }
    }
}
