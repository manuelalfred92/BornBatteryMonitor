package de.bornbattery.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import de.bornbattery.app.ble.LinkState
import de.bornbattery.app.data.ObdRepository
import kotlinx.coroutines.launch

/**
 * Tab "Verbinden": Bluetooth-Adapter finden, verbinden, Kennung einstellen.
 *
 * Die Reihenfolge ist absichtlich so: Rechte -> Suchen -> Verbinden ->
 * Initialisieren. Erst nach dem letzten Punkt koennen Daten abgefragt werden.
 *
 * Die Abschnitte sind - wie in der Vorlage - flache Gruppen: Überschrift,
 * Text, Knopfe, dunne Linie. Keine Karten.
 */
@Composable
fun ConnectScreen(repository: ObdRepository) {
    val scope = rememberCoroutineScope()

    val link by repository.transport.state.collectAsState()
    val error by repository.transport.error.collectAsState()
    val device by repository.device.collectAsState()
    val sender by repository.sender.collectAsState()
    val devices by repository.scanner.devices.collectAsState()
    val scanning by repository.scanner.scanning.collectAsState()
    val scanMessage by repository.scanner.message.collectAsState()
    val initReport by repository.lastInit.collectAsState()

    var busy by remember { mutableStateOf(false) }
    var busyLabel by remember { mutableStateOf("") }

    /*
     * Der Fortschritt der drei Schritte. Er steht oben im Tab, weil die Frage
     * "wie weit bin ich?" hier die eigentliche Anzeige ist: Rechte, Verbindung,
     * Kennung - erst danach kommen Daten an.
     */
    val stepPermissions = repository.hasPermissions()
    val stepLink = link == LinkState.Ready
    val stepSender = sender != ObdRepository.Sender.None
    val doneCount = listOf(stepPermissions, stepLink, stepSender).count { it }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        val missing = granted.filter { !it.value }.keys
        if (missing.isEmpty()) {
            repository.scanner.start(scope)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        item {
            StatusBlock(
                link = link,
                device = device,
                sender = sender,
                error = error,
                onDisconnect = { repository.disconnect() }
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "$doneCount von 3 Schritten erledigt  ·  Rechte, Verbindung, Kennung",
                style = MaterialTheme.typography.labelMedium,
                color = if (doneCount == 3) MaterialTheme.colorScheme.good
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            StepTitle(1, "Rechte", stepPermissions)
            InfoLine("Ab Android 12: \"Gerate in der Nahe\" und \"Verbundene Gerate\".")
            Spacer(Modifier.height(8.dp))
            Button(onClick = { permissionLauncher.launch(repository.requiredPermissions()) }) {
                Text("Rechte geben")
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (stepPermissions) "Rechte sind gesetzt." else "Rechte fehlen noch.",
                style = MaterialTheme.typography.bodySmall,
                color = if (stepPermissions) MaterialTheme.colorScheme.good
                else MaterialTheme.colorScheme.warn
            )
            Rule()
        }

        item {
            StepTitle(2, "Adapter suchen", stepLink)
            InfoLine(
                "Adapter ins OBD-Netz stecken, Zuendung an. Gesucht werden ${de.bornbattery.app.ble.BleScanner.SCAN_SECONDS} s, " +
                    "nur Adapter mit OBD-typischen Namen."
            )
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { repository.scanner.start(scope) },
                    enabled = !scanning
                ) {
                    Icon(Icons.AutoMirrored.Filled.BluetoothSearching, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Suchen")
                }
                if (scanning) CircularProgressIndicator(modifier = Modifier.height(20.dp), strokeWidth = 2.dp)
                OutlinedButton(onClick = { repository.scanner.stop(); repository.scanner.clear() }) {
                    Text("Zuruecksetzen")
                }
            }
            if (scanMessage.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(scanMessage, style = MaterialTheme.typography.bodySmall)
            }
            Rule()
        }

        items(devices, key = { it.address }) { scanned ->
            DeviceRow(
                name = scanned.name,
                address = scanned.address,
                rssi = scanned.rssi,
                enabled = !busy && link != LinkState.Connecting
            ) {
                busy = true
                busyLabel = "Verbinde ${scanned.name} ..."
                scope.launch {
                    val ok = repository.connect(scanned)
                    busyLabel = if (ok) "Verbunden. Jetzt initialisieren." else "Verbindung fehlgeschlagen."
                    busy = false
                }
            }
        }

        item {
            StepTitle(3, "Steuergeraet einstellen", stepSender)
            InfoLine(
                "Die Kanalkennung muss zum Steuergeraet passen. Zellspannungen und Temperaturen kommen " +
                    "von der Batterie-Steuerung (FC007B)."
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = link == LinkState.Ready && !busy,
                    onClick = {
                        busy = true
                        busyLabel = "Initialisiere BMS ..."
                        scope.launch {
                            repository.initBms()
                            busyLabel = "BMS eingestellt."
                            busy = false
                        }
                    }
                ) { Text("Batterie (BMS)") }
                Button(
                    enabled = link == LinkState.Ready && !busy,
                    onClick = {
                        busy = true
                        busyLabel = "Initialisiere Cockpit ..."
                        scope.launch {
                            repository.initDash()
                            busyLabel = "Cockpit eingestellt."
                            busy = false
                        }
                    }
                ) { Text("Cockpit") }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                enabled = link == LinkState.Ready && !busy,
                onClick = {
                    busy = true
                    busyLabel = "Initialisiere PowerDist ..."
                    scope.launch {
                        repository.initPowerDist()
                        busyLabel = "PowerDist eingestellt."
                        busy = false
                    }
                }
            ) { Text("Leistungsverteiler (SOH)") }

            if (busy) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.height(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(busyLabel, style = MaterialTheme.typography.bodySmall)
                }
            }
            Rule()
        }

        if (initReport.isNotEmpty()) {
            item {
                Section(
                    title = "Letzte Initialisierung",
                    openByDefault = false,
                    summary = "${initReport.size} Antworten"
                ) {
                    initReport.forEach { line ->
                        Text(
                            line,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(20.dp)) }
    }
}

/**
 * Ueberschrift eines Schritts mit Haken, wenn der Schritt erledigt ist.
 *
 * Der Haken ist mehr als Schmuck: die drei Punkte sind die einzige Reihenfolge,
 * die in dieser App zu Daten fuehrt, und bisher musste man raten, welcher
 * Schritt noch fehlt.
 */
@Composable
private fun StepTitle(step: Int, title: String, done: Boolean) {
    SectionTitle(text = "$step  ·  $title" + if (done) "   ✓" else "")
}

/** Kopf des Tabs: Zustand mit Farbpunkt, Adapter und Kennung als flache Zeilen. */
@Composable
private fun StatusBlock(
    link: LinkState,
    device: de.bornbattery.app.ble.ScannedDevice?,
    sender: ObdRepository.Sender,
    error: String,
    onDisconnect: () -> Unit
) {
    val (label, color) = linkStatus(link)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Filled.Bolt, contentDescription = null, tint = color)
        Text(
            text = label.replaceFirstChar { it.uppercase() },
            style = MaterialTheme.typography.titleLarge,
            color = color
        )
    }
    Spacer(Modifier.height(4.dp))
    ValueTable(
        listOf(
            ValueItem("Adapter", device?.let { "${it.name}  ${it.address}" } ?: "keiner"),
            ValueItem("Kennung", senderNames(sender).second)
        )
    )
    if (error.isNotEmpty()) {
        Spacer(Modifier.height(4.dp))
        Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.bad)
    }
    Spacer(Modifier.height(8.dp))
    OutlinedButton(
        onClick = onDisconnect,
        enabled = link == LinkState.Ready || link == LinkState.Connected
    ) { Text("Trennen") }
}

/** Ein gefundener Adapter als flache Zeile, antippbar. */
@Composable
private fun DeviceRow(
    name: String,
    address: String,
    rssi: Int,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp)
    ) {
        Text(name, style = MaterialTheme.typography.titleMedium)
        Text(
            "$address   $rssi dBm",
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    androidx.compose.material3.HorizontalDivider(
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f)
    )
}
