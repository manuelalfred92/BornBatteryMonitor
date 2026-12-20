package de.bornbattery.app.ui

import androidx.compose.foundation.background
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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.bornbattery.app.data.LiveViewModel
import de.bornbattery.app.data.ObdRepository
import de.bornbattery.app.model.LiveSnapshot
import kotlin.math.abs

/**
 * Tab "Live": laufende Kernwerte der Batterie-Steuerung.
 *
 * Die Reihenfolge folgt dem Alltagsgebrauch: erst der Verbindungszustand
 * (Streifen oben), dann die eine grosse Zahl mit dem Pack als Fuellstand,
 * dann die vier Werte, die beim Fahren interessieren, dann der Rest in
 * Abschnitten - die unbrauchbaren davon zugeklappt.
 */
@Composable
fun LiveScreen(repository: ObdRepository, vm: LiveViewModel = viewModel()) {
    val snapshot by vm.snapshot.collectAsState()
    val polling by vm.polling.collectAsState()
    val status by vm.status.collectAsState()
    val log by vm.log.collectAsState()

    val socColor = colorForSoc(snapshot.soc)
    val currentColor = colorForCurrent(snapshot.hvCurrent)
    val spreadColor = colorForSpread(snapshot.cellSpreadMv)
    val gaugeFill = currentColor ?: MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        LinkStrip(repository)

        /* Kopf: Ladezustand als grosse Zahl, daneben das Pack als Fuellstand. */
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.weight(1f)) {
                BigNumber(
                    value = fmt(snapshot.soc, 1, " %"),
                    caption = "SoC BMS",
                    tint = socColor
                )
                Text(
                    text = "Cockpit ${fmt(snapshot.displayedSoc, 1, " %")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            PackGauge(
                fraction = snapshot.soc?.let { it / 100.0 },
                fill = gaugeFill,
                modifier = Modifier
                    .size(width = 118.dp, height = 68.dp)
            ) {
                Text(
                    text = snapshot.soc?.let { "${it.toInt()} %" } ?: "--",
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = FontFamily.Monospace,
                    color = textOn(gaugeFill)
                )
            }
        }

        Rule()

        StatStrip(
            listOf(
                StatItem("Spannung", fmt(snapshot.hvVoltage, 1, " V")),
                StatItem("Strom", fmt(snapshot.hvCurrent, 1, " A"), currentColor),
                StatItem("Zell-Diff", snapshot.cellSpreadMv?.let { fmt(it, 0, " mV") } ?: "--", spreadColor),
                StatItem("Temperatur °C", tempRange(snapshot.minTemp, snapshot.maxTemp))
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Abfrage", style = MaterialTheme.typography.bodySmall)
            Switch(checked = polling, onCheckedChange = { vm.togglePolling() })
            listOf(1000L, 2000L, 5000L).forEach { ms ->
                AssistChip(onClick = { vm.intervalMs = ms }, label = { Text("${ms / 1000}s") })
            }
        }
        Text(
            text = status,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            item {
                Section("Batterie") {
                    ValueTable(
                        listOf(
                            ValueItem("Ladezustand Cockpit (Naeherung)", fmt(snapshot.displayedSoc, 1, " %")),
                            ValueItem("Zellspannung summe", fmt(snapshot.cellSum, 2, " V")),
                            ValueItem("Status", snapshot.stateLabel ?: "--"),
                            ValueItem("Kilometerstand", snapshot.odometerKm?.let { "$it km" } ?: "--")
                        )
                    )
                    Spacer(Modifier.height(4.dp))
                    InfoLine("Lade- und Entlademengen (DID 1E32) laufen hier nicht mit: 16 Byte, kostet Zeit. Im Tab Batterie.")
                }
            }
            item {
                Section(
                    title = "Zellen und Temperaturen",
                    summary = snapshot.cellSpreadMv?.let { "Diff ${fmt(it, 0, " mV")}" }
                ) {
                    ValueTable(
                        listOf(
                            ValueItem("Zelle hoch", cellText(snapshot.maxCellVolts, snapshot.maxCellNumber)),
                            ValueItem("Zelle tief", cellText(snapshot.minCellVolts, snapshot.minCellNumber)),
                            ValueItem("Temperatur hoch", fmt(snapshot.maxTemp, 1, " °C")),
                            ValueItem("Temperatur tief", fmt(snapshot.minTemp, 1, " °C")),
                            ValueItem("Laden bis", fmt(snapshot.limitCharge, 0, " A")),
                            ValueItem("Entladen bis", fmt(snapshot.limitDischarge, 0, " A"))
                        )
                    )
                }
            }
            item {
                Section(
                    title = "Anzeige",
                    openByDefault = false,
                    summary = buildString {
                        if (vm.invertCurrent) append("Strom invertiert")
                        if (vm.showRaw) {
                            if (isNotEmpty()) append(" · ")
                            append("Rohwerte")
                        }
                    }.ifEmpty { null }
                ) {
                    SwitchRow(
                        label = "Stromrichtung invertieren",
                        checked = vm.invertCurrent,
                        onChange = { vm.invertCurrent = it }
                    )
                    SwitchRow(
                        label = "Rohwerte der letzten Runde zeigen",
                        checked = vm.showRaw,
                        onChange = { vm.showRaw = it }
                    )
                    Spacer(Modifier.height(4.dp))
                    InfoLine(
                        "Der Stromwert (DID 1E3D) ist in den Community-Listen uneinheitlich vorzeichenbehaftet. " +
                            "Der Schalter dreht das Vorzeichen, der Rohwert bleibt sichtbar."
                    )
                    if (vm.showRaw) {
                        Spacer(Modifier.height(6.dp))
                        RawBlock(snapshot)
                    }
                }
            }
            item {
                Section(
                    title = "Letzte Antworten",
                    openByDefault = false,
                    summary = log.lastOrNull()?.take(22)
                ) {
                    LogBlock(log.takeLast(14))
                }
            }
        }
    }
}

/** Die letzten Rahmen der Live-Schleife, klein und in Monospace. */
@Composable
private fun LogBlock(lines: List<String>) {
    Column(Modifier.fillMaxWidth()) {
        if (lines.isEmpty()) {
            Text(
                text = "noch keine Antwort",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        lines.forEach { line ->
            Text(
                line,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun RawBlock(snapshot: LiveSnapshot) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(10.dp)
    ) {
        Text("Rohwerte der letzten Runde", style = MaterialTheme.typography.labelMedium)
        snapshot.rawHex.toSortedMap().forEach { (did, hex) ->
            Text(
                "%04X  %s".format(did, hex),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

private fun fmt(value: Double?, digits: Int, suffix: String): String =
    if (value == null) "--" else "%.${digits}f%s".format(value, suffix)

private fun tempRange(min: Double?, max: Double?): String = when {
    min == null || max == null -> "--"
    min == max -> fmt(min, 0, "")
    else -> "${fmt(min, 0, "")}..${fmt(max, 0, "")}"
}

private fun cellText(volts: Double?, number: Int?): String =
    if (volts == null || number == null) "--" else "${fmt(volts, 3, " V")} (Zelle $number)"

/**
 * Der Ladezustand bekommt nur bei niedrigem Wert eine Farbe: die Vorlage
 * faerbt Werte nur, wenn sie eine Warnung tragen.
 */
@Composable
private fun colorForSoc(soc: Double?): Color? =
    if (soc != null && soc <= 20) MaterialTheme.colorScheme.warn else null

/** Laden ist das helle Gruen der Vorlage, Entladen das Akzentblau. */
@Composable
private fun colorForCurrent(current: Double?): Color? = when {
    current == null -> null
    abs(current) < 1.0 -> null
    current > 0 -> MaterialTheme.colorScheme.charge
    else -> MaterialTheme.colorScheme.primary
}

@Composable
private fun colorForSpread(spreadMv: Double?): Color? = when {
    spreadMv == null -> null
    spreadMv < 50 -> MaterialTheme.colorScheme.good
    spreadMv < 150 -> MaterialTheme.colorScheme.warn
    else -> MaterialTheme.colorScheme.bad
}
