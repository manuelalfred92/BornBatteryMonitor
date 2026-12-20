package de.bornbattery.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.bornbattery.app.data.CellsViewModel
import de.bornbattery.app.data.ObdRepository
import de.bornbattery.app.model.CellScanResult
import de.bornbattery.app.model.TempScanResult
import de.bornbattery.app.obd.MebDids
import java.util.Locale

/**
 * Tab "Zellen": alle 108 Zellspannungen im Pack-Umriss, dazu die Temperaturfelder.
 *
 * Geoeffnet zeigt der Tab nur, was die Zellfrage beantwortet: das Pack mit den
 * 108 Kacheln und die vier Kennzahlen. Temperaturenfelder, Scan-Details und
 * Erlaeuterungen sind Abschnitte und fangen zugeklappt an.
 */
@Composable
fun CellsScreen(repository: ObdRepository, vm: CellsViewModel = viewModel()) {
    val scan by vm.cells.collectAsState()
    val temps by vm.temps.collectAsState()
    val progress by vm.progress.collectAsState()
    val running by vm.running.collectAsState()
    val status by vm.status.collectAsState()
    val saved by vm.saved.collectAsState()

    var selected by remember { mutableStateOf<Int?>(null) }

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
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = { vm.startScan() }, enabled = !running) { Text("Scan starten") }
            OutlinedButton(onClick = { vm.stopScan() }, enabled = running) { Text("Abbrechen") }
        }
        /*
         * Der Scan-Status gehort nicht neben die Knopfe: bei 360 dp blieb dort
         * kaum Platz uebrig und der Text war am Rand abgeschnitten.
         */
        Text(
            text = if (running) "${progress.first} / ${progress.second}" else status,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (running) {
            LinearProgressIndicator(
                progress = { if (progress.second == 0) 0f else progress.first.toFloat() / progress.second },
                modifier = Modifier.fillMaxWidth()
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            if (scan != null) {
                val result = scan!!
                item {
                    SectionTitle("Zellpack  ·  ${result.answeredCount} von ${MebDids.CELL_COUNT} Antworten")
                    BatteryPack(
                        volts = result.volts,
                        mean = result.avgVolt,
                        selected = selected,
                        onSelect = { index -> selected = index },
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    PackLegend()
                    Spacer(Modifier.height(6.dp))
                    SelectedInfo(result, selected)
                }
                item {
                    Rule()
                    StatStrip(
                        listOf(
                            StatItem(
                                "tiefste Zelle",
                                result.minVolt?.let { fmt3(it) + " V" } ?: "--",
                                colorForSpread(result.spreadMv)
                            ),
                            StatItem("hoechste Zelle", result.maxVolt?.let { fmt3(it) + " V" } ?: "--"),
                            StatItem("Mittel", result.avgVolt?.let { fmt3(it) + " V" } ?: "--"),
                            StatItem(
                                "Abstand",
                                result.spreadMv?.let { "${fmt1(it)} mV" } ?: "--",
                                colorForSpread(result.spreadMv)
                            )
                        )
                    )
                    Text(
                        text = "Zelle ${result.minIndex?.plus(1) ?: "--"} tiefst   ·   " +
                            "Zelle ${result.maxIndex?.plus(1) ?: "--"} hoechst",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!result.plausible) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Werte ausserhalb 2,5 bis 4,3 V - Umrechnungsfaktor und Zellreihenfolge am Auto pruefen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.bad
                        )
                    }
                }
            }
            if (temps != null) {
                val tempResult = temps!!
                item {
                    Section(
                        title = "Temperaturen  ·  ${tempResult.valid.size} von ${tempResult.tempsC.size}",
                        openByDefault = false,
                        summary = "${fmt1(tempResult.minC)} .. ${fmt1(tempResult.maxC)} °C",
                        trailing = {
                            Switch(
                                checked = vm.includeTemps,
                                onCheckedChange = { vm.includeTemps = it },
                                modifier = Modifier.padding(start = 4.dp)
                            )
                        }
                    ) {
                        TempGrid(tempResult)
                        Spacer(Modifier.height(4.dp))
                        InfoLine(
                            "Fuehler 1 bis 16 sind die DID 1EAE bis 1EBD. Die BMS-Temperaturen (1E0E/1E0F) " +
                                "zeigt der Live-Tab."
                        )
                    }
                }
            }
            if (scan != null) {
                val result = scan!!
                item {
                    Section(
                        title = "Scan-Details",
                        openByDefault = false,
                        summary = "${result.missingDids.size} ohne Antwort"
                    ) {
                        ScanDetails(result)
                    }
                }
            }
            if (scan == null && !running) {
                item {
                    Text(
                        "Noch kein Scan",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    InfoLine(
                        "Der Scan fragt 108 Zellspannungen und 16 Temperaturen einzeln ab und dauert 30 bis 60 " +
                            "Sekunden. Vorher muss das Auto per Bluetooth verbunden und die Batterie-Steuerung " +
                            "eingestellt sein (Tab Adapter, Punkt 3)."
                    )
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
                    OutlinedButton(onClick = { vm.exportCsv() }, enabled = scan != null) {
                        Text("Als CSV speichern")
                    }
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

/** Angaben zu der angeklickten Kachel: Einzelwert, Rohwert, DID, Abstand. */
@Composable
private fun SelectedInfo(result: CellScanResult, selected: Int?) {
    if (selected == null) {
        InfoLine("Zelle antippen fuer Einzelwert, Rohwert und DID.")
        return
    }
    val volt = result.volts.getOrNull(selected)
    val raw = result.rawHex.getOrNull(selected)
    ValueTable(
        listOf(
            ValueItem("Zelle ${selected + 1}  (DID ${didHex(MebDids.CELL_FIRST + selected)})", fmt3(volt) + " V"),
            ValueItem("Rohwert", raw ?: "--"),
            ValueItem(
                "Abstand zum Mittel",
                if (volt == null || result.avgVolt == null) "--"
                else "${fmt1((volt - result.avgVolt!!) * 1000.0)} mV"
            )
        )
    )
}

/** Farb erklaerung zur Pack-Grafik, in zwei knappen Zeilen. */
@Composable
private fun PackLegend() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LegendSwatch(CellBright, "am Mittel")
        LegendSwatch(CellDeep, "weit")
        LegendSwatch(MaterialTheme.colorScheme.warn, "20-50 mV")
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LegendSwatch(MaterialTheme.colorScheme.bad, "ueber 50 mV")
        LegendSwatch(MaterialTheme.colorScheme.surfaceVariant, "keine Antwort")
    }
}

@Composable
private fun LegendSwatch(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(9.dp)
                .background(color, MaterialTheme.shapes.extraSmall)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Die 16 Temperaturfelder in zwei Spalten, alle auf einen Blick. */
@Composable
private fun TempGrid(temps: TempScanResult) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            temps.tempsC.take(8).forEachIndexed { i, t -> TempRow(i, t) }
        }
        Column(Modifier.weight(1f)) {
            temps.tempsC.drop(8).forEachIndexed { i, t -> TempRow(i + 8, t) }
        }
    }
    Spacer(Modifier.height(4.dp))
    Text(
        text = "tief ${fmt1(temps.minC)} °C   hoch ${fmt1(temps.maxC)} °C   " +
            "Mittel ${fmt1(temps.avgC)} °C   Abstand ${fmt1(temps.spreadC)} °C",
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun TempRow(index: Int, tempC: Double?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "F${index + 1}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(28.dp)
        )
        Text(
            text = fmt1(tempC),
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = tempColor(tempC)
        )
    }
}

/** Fehlende DIDs und die Plausibilitaetsregel des Scans. */
@Composable
private fun ScanDetails(result: CellScanResult) {
    ValueTable(
        listOf(
            ValueItem("Antworten", "${result.answeredCount} von ${MebDids.CELL_COUNT}"),
            ValueItem("DID-Bereich", "${didHex(MebDids.CELL_FIRST)} bis ${didHex(MebDids.CELL_LAST)}"),
            ValueItem("Module", "$PACK_MODULE_ROWS x $PACK_MODULE_COLS zu $PACK_MODULE_CELLS Zellen")
        )
    )
    if (result.missingDids.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        Text(
            "keine Antwort: " + result.missingDids.joinToString(" ") { didHex(it) },
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.warn
        )
    }
    Spacer(Modifier.height(6.dp))
    InfoLine(
        "Ohne Antwort heisst meist: diese Zellspannung meldet das Steuergeraet in dieser Softwareversion " +
            "nicht, oder der Adapter liefert sie nicht. Der Scan bricht nicht ab, er zeigt, was angekommen ist."
    )
}

@Composable
private fun tempColor(tempC: Double?): Color = when {
    tempC == null -> MaterialTheme.colorScheme.surfaceVariant
    tempC < 5 -> MaterialTheme.colorScheme.warn
    tempC > 45 -> MaterialTheme.colorScheme.bad
    else -> CellMid
}

@Composable
private fun colorForSpread(spreadMv: Double?): Color? = when {
    spreadMv == null -> null
    spreadMv < 50 -> MaterialTheme.colorScheme.good
    spreadMv < 150 -> MaterialTheme.colorScheme.warn
    else -> MaterialTheme.colorScheme.bad
}

private fun fmt1(value: Double?) = if (value == null) "--" else String.format(Locale.GERMANY, "%.1f", value)
private fun fmt3(value: Double?) = if (value == null) "--" else String.format(Locale.GERMANY, "%.3f", value)
private fun didHex(did: Int) = did.toString(16).uppercase().padStart(4, '0')
