package de.bornbattery.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Flache Bausteine der Anzeige.
 *
 * Die Vorlage ("electrified") zeigt Werte als Tabelle: links die Bezeichnung,
 * rechts der Wert, dazwischen eine dunne Linie. Kein Karten-Schatten, keine
 * Kasten-Optik. Diese Datei bündelt genau diese Bausteine, damit alle Tabs
 * gleich aussehen.
 *
 * Dazu die drei Elemente, die die Tabs uebersichtlich machen: [Section]
 * (zusammenklappbarer Abschnitt), [StatStrip] (die vier Kernwerte in einer
 * Reihe) und [InfoLine] (einzeilige Erlaeuterung statt Absatz).
 */

/** Überschrift einer Abschnittsgruppe, klein und grau. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(top = 4.dp)
    )
}

/**
 * Ein zusammenklappbarer Abschnitt.
 *
 * Der Kopf nennt den Titel, rechts eine Kurzsumme (sichtbar, wenn zugeklappt)
 * und einen Pfeil. Ein Tab zeigt damit erst die Zahlen, die jeden Tag
 * gebraucht werden; Rohwerte, Verlaufsprotokolle und Erlaeuterungen sind
 * eingeklappt und bleiben einen Tipp entfernt.
 *
 * Der Kopf ist kein beliebiger Klickbereich, sondern ein Schalter
 * (`Role.Switch`): Screenreader sagen damit den Zustand an, und der
 * Zugriff ist auch ohne Bildschirmmoeglichkeit moeglich.
 */
@Composable
fun Section(
    title: String,
    modifier: Modifier = Modifier,
    openByDefault: Boolean = true,
    summary: String? = null,
    trailing: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    var open by rememberSaveable(title) { mutableStateOf(openByDefault) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = open,
                    role = Role.Switch,
                    onValueChange = { open = it }
                )
                .padding(vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            if (!open && summary != null) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = muted
                )
            }
            if (trailing != null) trailing()
            Icon(
                imageVector = if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = if (open) "Abschnitt schliessen" else "Abschnitt oeffnen",
                tint = muted,
                modifier = Modifier.size(18.dp)
            )
        }
        if (open) {
            content()
            Spacer(Modifier.height(4.dp))
        }
        HorizontalDivider(color = muted.copy(alpha = 0.18f))
    }
}

/** Ein Kernwert der Zahlenreihe oben im Tab. */
data class StatItem(val label: String, val value: String, val tint: Color? = null)

/**
 * Die Kernwerte in einer Reihe: kleine Bezeichnung, darunter die Zahl in
 * Monospace. Vier Werte pro Reihe, wie die Messwertfelder der Vorlage.
 */
@Composable
fun StatStrip(stats: List<StatItem>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        stats.chunked(4).forEach { rowStats ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowStats.forEach { item ->
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = item.value,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = item.tint ?: MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                // Reihen mit weniger als vier Werten behalten die gleiche Breite
                repeat(4 - rowStats.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * Eine Zeile "Bezeichnung ...... Wert".
 *
 * Der Wert steht rechts in Monospace, damit die Zahlen untereinander stehen.
 * [tint] faerbt nur den Wert, nie die Bezeichnung.
 */
@Composable
fun ValueRow(
    label: String,
    value: String,
    tint: Color? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1.25f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold
            ),
            color = tint ?: MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * Wertetabelle aus Bezeichnung/Wert-Paaren, durchzogen von dunnen Linien -
 * so wie die Tabellen der Vorlage.
 */
@Composable
fun ValueTable(rows: List<ValueItem>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        rows.forEachIndexed { index, row ->
            ValueRow(row.label, row.value, row.tint)
            if (index < rows.lastIndex) HorizontalDivider(
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f)
            )
        }
    }
}

/** Ein Eintrag für [ValueTable]. [tint] ist kein Compose-Wert, deshalb wird
 * die Farbe beim Aufbau der Liste ermittelt und hier nur weitergereicht. */
data class ValueItem(val label: String, val value: String, val tint: Color? = null)

/**
 * Einzeilige Erlaeuterung mit kleinem "i".
 *
 * Die Begruendung fuer Umrechnungsfaktoren und Annahmen ist lang. Als Absatz
 * nimmt sie halbe Tabs ein; hier steht nur der Kern, der Rest gehört in einen
 * Abschnitt.
 */
@Composable
fun InfoLine(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier
                .size(14.dp)
                .padding(top = 1.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
    }
}

/** Dunner Trenner mit Luft darüber und darunter. */
@Composable
fun Rule(modifier: Modifier = Modifier) {
    Spacer(Modifier.height(2.dp).then(modifier))
    HorizontalDivider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f))
    Spacer(Modifier.height(2.dp))
}

/** Block-Überschrift wie in der Vorlage: grobe Zahl plus kleiner Klammertext. */
@Composable
fun BigNumber(value: String, caption: String, tint: Color?, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
            color = tint ?: MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = caption,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 6.dp)
        )
    }
}
