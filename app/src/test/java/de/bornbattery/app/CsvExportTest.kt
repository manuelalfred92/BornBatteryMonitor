package de.bornbattery.app

import de.bornbattery.app.export.CsvExport
import de.bornbattery.app.model.CellScanResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Prueft den CSV-Text: deutsche Zahlenform, Semikolon als Trennung, Kopf vorweg.
 */
class CsvExportTest {

    private val result = CellScanResult(
        stampMs = 1_700_000_000_000L,
        volts = listOf(2.0, 3.9, 3.91, null),
        rawHex = listOf("03E8", "0E02", "0E03", ""),
        missingDids = listOf(0x1E43)
    )

    @Test
    fun `datei hat einen kommentarkopf und eine kopfzeile`() {
        val text = CsvExport.build("Cupra Born", "vLinker", "FC007B", null, result, null)
        val lines = text.lines().filter { it.isNotBlank() }
        assertTrue(lines[0].startsWith("# Born Battery Monitor"))
        assertTrue(lines[1].startsWith("# erfasst"))
        assertTrue(lines[2].contains("vLinker"))
        assertEquals(
            "zeit;quelle;nummer;wert;einheit;rohwert_hex;gueltig",
            lines[3]
        )
    }

    @Test
    fun `zellen erscheinen mit nummer, wert und rohwert`() {
        val text = CsvExport.build("Cupra Born", "vLinker", "FC007B", null, result, null)
        // Die Spalte "quelle" nennt die echte DID der Zelle (1E40, 1E41, ...).
        val cellLines = text.lines().filter { it.contains("BMS 1E4") }
        assertEquals(4, cellLines.size)
        assertTrue(cellLines[0].contains("BMS 1E40;1;2,000;V;03E8;true"))
        assertTrue(cellLines[1].contains("BMS 1E41;2;3,900;V;0E02;true"))
        assertTrue(cellLines[3].contains("BMS 1E43;4;;V;;false"))
    }

    @Test
    fun `temperaturen bekommen eigene zeilen mit rohwert`() {
        val temps = de.bornbattery.app.model.TempScanResult(
            stampMs = 1_700_000_000_000L,
            tempsC = listOf(21.25, null),
            rawHex = listOf("0155", ""),
            missingDids = listOf(0x1EAF)
        )
        val text = CsvExport.build("Cupra Born", "vLinker", "FC007B", null, null, temps)
        val tempLines = text.lines().filter { it.contains("BMS 1EAE") || it.contains("BMS 1EAF") }
        assertEquals(2, tempLines.size)
        assertTrue(tempLines[0].contains("BMS 1EAE;1;21,3;°C;0155;true"))
        assertTrue(tempLines[1].contains("BMS 1EAF;2;;°C;;false"))
    }

    @Test
    fun `kopf des Schnellspeichers nennt die Kennung`() {
        val text = CsvExport.build("Cupra Born", "vLinker", "710", null, null, null)
        assertTrue(text.lines()[2].contains("710"))
    }
}
