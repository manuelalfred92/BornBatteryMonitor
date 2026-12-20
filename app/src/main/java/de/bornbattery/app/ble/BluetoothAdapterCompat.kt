package de.bornbattery.app.ble

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/** Kleiner Helfer, damit Bluetooth-Adapter und Rechte pruefung an einer Stelle sitzen. */
object BluetoothAdapterCompat {

    /** Der Adapter des Telefons, oder null wenn das Geraet keines hat. */
    fun manager(app: Context): BluetoothAdapter? =
        (app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    fun bluetoothEnabled(app: Context): Boolean = manager(app)?.isEnabled == true

    /** Scan-Rechte: ab Android 12 BLUETOOTH_SCAN, darunter feiner Standort. */
    fun hasScanPermission(app: Context): Boolean {
        val needed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(Manifest.permission.BLUETOOTH_SCAN)
        } else {
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        return needed.all {
            ContextCompat.checkSelfPermission(app, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    /** Recht fuer Verbindung und Merkmale. */
    fun hasConnectPermission(app: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(app, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true // unter Android 12 durch die Manifest-Rechte abgedeckt
        }

    /** Rechte, die die App zum Laufen braucht, in der passenden Android-Version. */
    fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
}
