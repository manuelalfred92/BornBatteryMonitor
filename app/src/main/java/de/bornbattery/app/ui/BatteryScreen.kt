package de.bornbattery.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.bornbattery.app.data.BatteryViewModel
import de.bornbattery.app.data.ObdRepository
import java.util.Locale

/**
 * Tab "Batterie": Kapazitaet, Zustand, Lademengen und die Fahrzeugnummern.
 *
 * Oben die Zahl, um die es in diesem Tab geht: die nutzbare Kapazitaet mit dem
 * Zustand dahinter. Alles Weitere - Lademengen, Nummern, die Nennkapazitaet als
 * Rechengrundlage, die letzte Antwort - steht in Abschnitten, damit der Tab mit
 * einem Blick zu lesen ist.
 *
 * Die Knopfe sprechen jeweils ein anderes Steuergeraet an. Die App stellt die
 * Kanalkennung dabei selbst um, weil Leistungsverteiler, Cockpit und
 * Batterie-Steuerung unterschiedliche Kennungen haben.
 */
@Composable
fun BatteryScreen(repository: ObdRepository, vm: BatteryViewModel = viewModel()) {
    val capacity by vm.capacityKwh.collectAsState()
    val rawCapacity by vm.rawCapacity.collectAsState()
    val counters by vm.counters.collectAsState()
    val serial by vm.serial.collectAsState()
    val vin by vm.vin.collectAsState()
    val dashOdometer by vm.dashOdometer.collectAsState()
    val status by vm.status.collectAsState()
    val note by vm.note.collectAsState()
    val saved by vm.saved.collectAsState()

    val soh = vm.soh
    val sohColor = colorForSoh(soh)
    val capacityFill = MaterialTheme.colorScheme.good

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        LinkStrip(repository)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            /*
             * Die drei Knopfe sind knapp gepolstert: mit dem Standardpolster
             * (24 dp je Seite) waren sie bei 360 dp zusammen zu breit und das
             * letzte Wort brach allein in eine zweite Zeile.
             */
            val kompakt = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            Button(onClick = { vm.readCapacity() }, enabled = !vm.busy, contentPadding = kompakt) {
                Text("Kapazitaet")
            }
            Button(onClick = { vm.readCounters() }, enabled = !vm.busy, contentPadding = kompakt) {
                Text("Mengen")
            }
            Button(onClick = { vm.readIdentifiers() }, enabled = !vm.busy, contentPadding = kompakt) {
                Text("Nummern")
            }
            if (vm.busy) CircularProgressIndicator(modifier = Modifier.height(20.dp), strokeWidth = 2.dp)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.weight(1f)) {
                BigNumber(
                    value = bigNumber(capacity, 2, " kWh"),
                    caption = "nutzbar",
                    tint = if (capacity == null) null else MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(6.dp))
                Text("Zustand (SOH)", style = MaterialTheme.typography.labelMedium)
                Text(
                    text = bigNumber(soh, 1, " %"),
                    style = MaterialTheme.typography.headlineSmall,
                    color = sohColor
                )
            }
            PackGauge(
                fraction = if (vm.nominalKwh > 0.0) capacity?.let { it / vm.nominalKwh } else null,
                fill = capacityFill,
                modifier = Modifier.size(width = 110.dp, height = 64.dp)
            ) {
                Text(
                    text = capacity?.let { "${it.toInt()} / ${vm.nominalKwh.toInt()}" } ?: "--",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = textOn(capacityFill)
                )
            }
        }
        /*
         * Der Balken zeigt den SOH. Ohne Messung ware ein leerer Balken ein
         * gezeichneter Wert von null Prozent - also bleibt er weg, solange
         * keine Kapazitaet gelesen ist.
         */
        if (soh != null) {
            LinearProgressIndicator(
                progress = { (soh / 100.0).coerceIn(0.0, 1.0).toFloat() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp),
                color = sohColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
        Text(
            text = "SOH gegenueber ${fmt(vm.nominalKwh, 1)} kWh Nennkapazitaet",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            item {
                Section(
                    title = "Kapazitaet  ·  Kennung 710 / DID 2AB2",
                    summary = rawCapacity?.toString()
                ) {
                    ValueTable(
                        listOf(
                            ValueItem("Rohwert 2AB2", rawCapacity?.toString() ?: "--"),
                            ValueItem("Umrechnung", "x 50 / 1000")
                        )
                    )
                    Spacer(Modifier.height(4.dp))
                    InfoLine(
                        "Der Faktor 50 / 1000 kommt aus einer einzigen Community-Quelle und ist am Born noch " +
                            "zu bestaetigen. Darum steht der Rohwert dabei."
                    )
                }
            }
            item {
                Section(
                    title = "Lade- und Entlademengen  ·  DID 1E32",
                    openByDefault = false,
                    summary = counters?.chargedAh?.let { "${fmt(it, 0)} Ah geladen" }
                ) {
                    ValueTable(
                        listOf(
                            ValueItem(
                                "geladen",
                                "${fmt(counters?.chargedAh, 1)} Ah   ${fmt(counters?.chargedKwh, 1)} kWh",
                                MaterialTheme.colorScheme.charge
                            ),
                            ValueItem(
                                "entladen",
                                "${fmt(counters?.dischargedAh, 1)} Ah   ${fmt(counters?.dischargedKwh, 1)} kWh"
                            )
                        )
                    )
                    Spacer(Modifier.height(4.dp))
                    InfoLine(
                        "Die Amperestunden sagen mehr als jede SOH-Zahl: eine Batterie, die ueber ihre " +
                            "Lebenszeit deutlich weniger Ah umgesetzt hat als eine gleiche, ist kaum gefahren."
                    )
                }
            }
            item {
                Section(
                    title = "Nummern",
                    openByDefault = false,
                    summary = serial?.take(8)
                ) {
                    ValueTable(
                        listOf(
                            ValueItem("Serialnummer Batterie", serial ?: "--"),
                            ValueItem("Fahrgestellnummer", vin ?: "--"),
                            ValueItem("Cockpit-Kilometer", dashOdometer?.let { "$it km" } ?: "--")
                        )
                    )
                }
            }
            item {
                Section(
                    title = "Rechengrundlage",
                    openByDefault = false,
                    summary = "${fmt(vm.nominalKwh, 1)} kWh"
                ) {
                    /*
                     * Die Nennkapazitaet: Der Text liegt in einem eigenen
                     * Feldzustand, nicht direkt in der Double-Zahl des
                     * ViewModels. Eine Double-Zahl ist als Feldtext nicht
                     * rundefest - "77," wird zu 77.0 und beim Zurueckformatieren
                     * zu "77,0", das Feld springt waehrend des Tippens.
                     */
                    var kwhText by remember { mutableStateOf(fmt(vm.nominalKwh, 1)) }
                    OutlinedTextField(
                        value = kwhText,
                        onValueChange = { raw ->
                            kwhText = raw
                            val clean = raw.replace(',', '.').trim()
                            clean.toDoubleOrNull()?.let { value ->
                                if (value in 10.0..200.0) vm.nominalKwh = value
                            }
                        },
                        label = { Text("Nennkapazitaet in kWh") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        supportingText = {
                            Text(
                                "Fuer den SOH: nutzbare Kapazitaet geteilt durch diesen Wert. " +
                                    "Der Cupra Born Endurance hat 79 kWh.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            item {
                Section(
                    title = "Letzte Antwort",
                    openByDefault = false,
                    summary = status.take(28)
                ) {
                    Text(
                        status,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (note.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(note, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = { vm.exportCsv() }) { Text("Als CSV speichern") }
                    if (saved != null) {
                        Text(
                            "gespeichert: $saved",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.good
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun colorForSoh(soh: Double?): Color = when {
    soh == null -> MaterialTheme.colorScheme.onSurfaceVariant
    soh >= 95 -> MaterialTheme.colorScheme.good
    soh >= 85 -> MaterialTheme.colorScheme.warn
    else -> MaterialTheme.colorScheme.bad
}

private fun bigNumber(value: Double?, digits: Int, suffix: String) =
    if (value == null) "--$suffix" else fmt(value, digits) + suffix

private fun fmt(value: Double?, digits: Int) =
    if (value == null) "--" else String.format(Locale.GERMANY, "%.${digits}f", value)
