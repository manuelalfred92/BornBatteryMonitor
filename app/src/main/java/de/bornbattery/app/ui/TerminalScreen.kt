package de.bornbattery.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import de.bornbattery.app.data.ObdRepository
import de.bornbattery.app.obd.IsoTp
import de.bornbattery.app.obd.LogLine
import kotlinx.coroutines.launch

/**
 * Tab "Terminal": rohe Befehle und rohe Antworten.
 *
 * Mit diesem Tab wird die App am Auto kalibriert: Wenn eine DID nicht
 * antwortet, steht hier, was der Adapter tatsaechlich zurueckschickt. Die
 * Knopfe unten sind die Bausteine, die der MEB erwartet.
 *
 * Die Vorlagen stehen in `FlowRow`-Gruppen: sechs Knopfe in einer festen Reihe
 * sind auf einem schmalen Display breiter als der Bildschirm und werden
 * abgeschnitten. `FlowRow` umbreicht die Reihe, deshalb sind alle Vorlagen
 * erreichbar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TerminalScreen(repository: ObdRepository) {
    val scope = rememberCoroutineScope()
    val transcript by repository.elm.transcript.collectAsState()
    var input by remember { mutableStateOf("ATZ") }
    var busy by remember { mutableStateOf(false) }
    var lastResult by remember { mutableStateOf("") }

    val listState = rememberLazyListState()
    LaunchedEffect(transcript.size) {
        if (transcript.isNotEmpty()) listState.animateScrollToItem(transcript.size - 1)
    }

    fun send(line: String) {
        if (line.isBlank() || busy) return
        input = ""
        busy = true
        scope.launch {
            val response = repository.request(line, quietMs = 700, totalMs = 6000)
            lastResult = if (response.timedOut) {
                "keine Antwort"
            } else {
                response.lines.joinToString("  |  ")
            }
            busy = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LinkStrip(repository)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("Befehl") },
                singleLine = true,
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send(input.trim()) }),
                textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace)
            )
            TextButton(onClick = { send(input.trim()) }, enabled = !busy) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Senden")
            }
            TextButton(onClick = { repository.elm.clearLog() }) {
                Icon(Icons.Filled.Clear, contentDescription = "Protokoll loeschen")
            }
        }

        SectionTitle("Vorlagen  ·  Adapter")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PresetChip("ATZ") { send("ATZ") }
            PresetChip("ATSP7") { send("ATSP7") }
            PresetChip("ATDP") { send("ATDP") }
            PresetChip("ATAT1") { send("ATAT1") }
        }
        SectionTitle("Vorlagen  ·  Kennung und Filter")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PresetChip("BMS-Kennung") { send("ATSH FC007B") }
            PresetChip("Praefix") { send("ATCP 17") }
            PresetChip("Header aus") { send("ATCAF0") }
            PresetChip("Flow Ctrl") { send("ATCF 17FE7") }
            PresetChip("Filter an") { send("ATCRA17FE007B") }
        }
        SectionTitle("Vorlagen  ·  Sitzung und DIDs")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PresetChip("Session 02 10 03") { send(IsoTp.SESSION_REQUEST_SINGLE) }
            PresetChip("Session 1003 (Community)") { send(IsoTp.SESSION_REQUEST) }
            PresetChip("Flow senden") { send(IsoTp.FLOW_CONTROL) }
            PresetChip("DID 028C (SOC)") { send(IsoTp.didRequest(0x028C)) }
            PresetChip("DID 1E3B (Spannung)") { send(IsoTp.didRequest(0x1E3B)) }
            PresetChip("DID 1E40 (Zelle 1)") { send(IsoTp.didRequest(0x1E40)) }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Text(
                text = when {
                    busy -> "warte auf Antwort ..."
                    lastResult.isEmpty() -> "letzter Antworttext erscheint hier"
                    else -> lastResult
                },
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace
            )
        }

        HorizontalDivider()

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            items(transcript.size) { index ->
                LogRow(transcript[index])
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PresetChip(label: String, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = {
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    )
}

@Composable
private fun LogRow(line: LogLine) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            text = if (line.fromAdapter) "<< " else ">> ",
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = if (line.fromAdapter) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = line.text,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.widthIn(max = 400.dp)
        )
    }
}
