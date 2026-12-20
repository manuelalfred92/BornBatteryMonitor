package de.bornbattery.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.bornbattery.app.ble.LinkState
import de.bornbattery.app.data.ObdRepository

/**
 * Der schmale Zustandsstreifen oben auf jedem Tab.
 *
 * Frueher stand der Verbindungszustand nur im Tab "Verbinden". Beim Live- und
 * beim Zellscan ist aber genau die Frage "komme ich gerade an die Batterie-
 * Steuerung?" die wichtige: ohne sie sind alle Zahlen Striche. Der Streifen
 * nennt in einer Zeile: Zustand (Farbpunkt), Adapter, eingestellte Kennung.
 */
@Composable
fun LinkStrip(repository: ObdRepository, modifier: Modifier = Modifier) {
    val link by repository.transport.state.collectAsState()
    val device by repository.device.collectAsState()
    val sender by repository.sender.collectAsState()

    val (label, color) = linkStatus(link)

    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                Modifier
                    .size(9.dp)
                    .background(color, CircleShape)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = color
            )
            Text(
                text = device?.let { it.name } ?: "kein Adapter",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = senderLabel(sender),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.15f))
    }
}

/**
 * Der Verbindungszustand als (Text, Farbe).
 *
 * Der Streifen und der Tab "Verbinden" denselben Zustand zeigen, deshalb liegt
 * die Zuordnung an einer Stelle.
 */
@Composable
fun linkStatus(link: LinkState): Pair<String, Color> = when (link) {
    LinkState.Disconnected -> "getrennt" to MaterialTheme.colorScheme.bad
    LinkState.Connecting -> "verbinde ..." to MaterialTheme.colorScheme.warn
    LinkState.Connected -> "verbunden, Merkmale folgen" to MaterialTheme.colorScheme.warn
    LinkState.Ready -> "bereit" to MaterialTheme.colorScheme.good
}

private fun senderLabel(sender: ObdRepository.Sender): String = senderNames(sender).first

/**
 * Die Kanalkennung mit ihrem Steuergeraet, in der knappen und der ausfuehrlichen
 * Form.
 *
 * Der Zustandsstreifen braucht die knappe, der Tab "Verbinden" die ausfuehrliche
 * Fassung. Beide stehen absichtlich beieinander: die Kennungen sind der Punkt,
 * an dem die App am Auto am leichtesten falsch liegt, und zwei getrennte
 * Aufzaehlungen laufen mit der Zeit auseinander.
 */
fun senderNames(sender: ObdRepository.Sender): Pair<String, String> = when (sender) {
    ObdRepository.Sender.None -> "keine Kennung" to "keine"
    ObdRepository.Sender.Bms -> "BMS FC007B" to "Batterie-Steuerung FC007B"
    ObdRepository.Sender.Dash -> "Cockpit FC0076" to "Cockpit FC0076"
    ObdRepository.Sender.PowerDist -> "Verteiler 710" to "Leistungsverteiler 710 (11-Bit)"
}
